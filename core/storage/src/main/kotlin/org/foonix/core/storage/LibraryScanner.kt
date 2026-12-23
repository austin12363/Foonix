package org.foonix.core.storage

import android.os.Build
import android.os.FileObserver
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.foonix.core.model.LibraryDirectory
import org.foonix.core.model.Track
import java.io.File
import java.util.Locale

fun interface TagReader {
    fun readTags(path: String): Track?
}

data class ScanResult(
    val addedOrUpdated: List<Track>,
    val removedPaths: List<String>,
    val cueFilesFound: Int,
    val archivesFound: Int,
)

class LibraryScanner(
    private val tagReader: TagReader = TagReader { null },
) {
    fun scanDirectory(
        directory: LibraryDirectory,
        existingByKey: Map<String, Track> = emptyMap(),
        nowMs: Long = System.currentTimeMillis(),
    ): ScanResult {
        val root = File(directory.path)
        if (!root.exists() || !root.isDirectory) {
            return ScanResult(emptyList(), emptyList(), 0, 0)
        }

        val discovered = mutableListOf<Track>()
        val seenKeys = mutableSetOf<String>()
        var cueCount = 0
        var archiveCount = 0

        root.walkTopDown().forEach { file ->
            if (!file.isFile) return@forEach
            val ext = file.extension.lowercase(Locale.ROOT)
            when {
                ext == "cue" -> {
                    cueCount++
                    val sheet = runCatching { CueParser.parseFile(file) }.getOrNull() ?: return@forEach
                    val subTracks = CueParser.toSubsongTracks(
                        sheet = sheet,
                        cuePath = file.absolutePath,
                        libraryId = directory.id,
                    )
                    for (sub in subTracks) {
                        val existing = existingByKey[sub.uniqueKey]
                        seenKeys.add(sub.uniqueKey)
                        if (existing == null || existing.modifiedTimeMs != file.lastModified()) {
                            discovered.add(
                                sub.copy(
                                    id = existing?.id ?: 0L,
                                    modifiedTimeMs = file.lastModified(),
                                    addedTimeMs = existing?.addedTimeMs ?: nowMs,
                                    playCount = existing?.playCount ?: 0,
                                    rating = existing?.rating ?: 0f,
                                ),
                            )
                        }
                    }
                }
                ext in ARCHIVE_EXTENSIONS -> {
                    archiveCount++
                }
                ext in AUDIO_EXTENSIONS -> {
                    val path = file.absolutePath
                    val existing = existingByKey[path]
                    seenKeys.add(path)
                    val mtime = file.lastModified()
                    val size = file.length()
                    if (existing != null && existing.modifiedTimeMs == mtime && existing.fileSize == size) {
                        return@forEach
                    }
                    val parsed = tagReader.readTags(path)
                    val track = (parsed ?: fallbackTrack(file)).copy(
                        id = existing?.id ?: 0L,
                        path = path,
                        fileSize = size,
                        modifiedTimeMs = mtime,
                        addedTimeMs = existing?.addedTimeMs ?: nowMs,
                        playCount = existing?.playCount ?: 0,
                        rating = existing?.rating ?: 0f,
                        firstPlayedMs = existing?.firstPlayedMs ?: 0L,
                        lastPlayedMs = existing?.lastPlayedMs ?: 0L,
                        libraryId = directory.id,
                    )
                    discovered.add(track)
                }
            }
        }

        val removed = existingByKey.keys
            .filter { it !in seenKeys && it.startsWith(directory.path) }

        return ScanResult(
            addedOrUpdated = discovered,
            removedPaths = removed,
            cueFilesFound = cueCount,
            archivesFound = archiveCount,
        )
    }

    fun scanDocumentTree(
        root: DocumentFile,
        libraryId: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
    ): List<Track> {
        val results = mutableListOf<Track>()
        fun walk(doc: DocumentFile) {
            if (doc.isDirectory) {
                doc.listFiles().forEach(::walk)
            } else if (doc.isFile) {
                val name = doc.name.orEmpty()
                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (ext in AUDIO_EXTENSIONS) {
                    results.add(
                        Track(
                            path = doc.uri.toString(),
                            title = name.substringBeforeLast('.'),
                            fileSize = doc.length(),
                            modifiedTimeMs = doc.lastModified(),
                            addedTimeMs = nowMs,
                            codec = ext.uppercase(Locale.ROOT),
                            libraryId = libraryId,
                        ),
                    )
                }
            }
        }
        walk(root)
        return results
    }

    private fun fallbackTrack(file: File): Track = Track(
        path = file.absolutePath,
        title = file.nameWithoutExtension,
        album = file.parentFile?.name.orEmpty(),
        codec = file.extension.uppercase(Locale.ROOT),
    )

    companion object {
        val AUDIO_EXTENSIONS: Set<String> = setOf(
            "flac", "mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "wv", "ape",
            "mpc", "alac", "aiff", "aif", "wma", "dsf", "dff", "tta", "mka", "mp2",
            "spx", "mod", "xm", "it", "s3m", "spc", "nsf", "vgm", "vgz", "gbs",
            "gym", "hes", "kss", "sap", "ay",
        )

        val ARCHIVE_EXTENSIONS: Set<String> = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz")
    }
}

data class FileChangeEvent(
    val directory: String,
    val relativePath: String?,
    val eventMask: Int,
)

class LibraryWatcher(private val directories: List<File>) {
    fun observeChanges(): Flow<FileChangeEvent> = callbackFlow {
        val mask = FileObserver.CREATE or FileObserver.DELETE or
            FileObserver.MODIFY or FileObserver.MOVED_FROM or FileObserver.MOVED_TO

        val observers = mutableListOf<FileObserver>()
        directories.filter { it.exists() && it.isDirectory }.forEach { root ->
            root.walkTopDown().filter { it.isDirectory }.forEach { dir ->
                val observer = createObserver(dir, mask) { event, path ->
                    trySend(FileChangeEvent(dir.absolutePath, path, event))
                }
                observer.startWatching()
                observers.add(observer)
            }
        }

        awaitClose {
            observers.forEach { runCatching { it.stopWatching() } }
        }
    }

    @Suppress("DEPRECATION")
    private fun createObserver(
        dir: File,
        mask: Int,
        onEvent: (Int, String?) -> Unit,
    ): FileObserver {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            object : FileObserver(dir, mask) {
                override fun onEvent(event: Int, path: String?) = onEvent(event, path)
            }
        } else {
            object : FileObserver(dir.absolutePath, mask) {
                override fun onEvent(event: Int, path: String?) = onEvent(event, path)
            }
        }
    }
}
