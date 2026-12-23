package org.foonix.core.storage

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.FileObserver
import android.provider.MediaStore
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
    private val archiveEntryLister: ((String) -> List<String>)? = null,
) {
    fun scanDirectory(
        directory: LibraryDirectory,
        existingByKey: Map<String, Track> = emptyMap(),
        nowMs: Long = System.currentTimeMillis(),
        onFileScanned: ((scannedCount: Int, currentPath: String) -> Unit)? = null,
    ): ScanResult {
        val root = File(directory.path)
        if (!root.exists() || !root.isDirectory || root.listFiles() == null) {
            return ScanResult(emptyList(), emptyList(), 0, 0)
        }

        val discovered = mutableListOf<Track>()
        val seenKeys = mutableSetOf<String>()
        var cueCount = 0
        var archiveCount = 0
        var processed = 0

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
                        processed++
                        if (onFileScanned != null && (processed % 5 == 0 || processed == 1)) {
                            onFileScanned(discovered.size, file.name)
                        }
                    }
                }
                ext in ARCHIVE_EXTENSIONS -> {
                    archiveCount++
                    val lister = archiveEntryLister ?: return@forEach
                    val entries = runCatching { lister(file.absolutePath) }.getOrDefault(emptyList())
                    val mtime = file.lastModified()
                    val size = file.length()
                    for (entry in entries) {
                        val entryExt = entry.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        if (entryExt !in AUDIO_EXTENSIONS) continue
                        val virtualPath = "${file.absolutePath}::$entry"
                        val existing = existingByKey[virtualPath]
                        seenKeys.add(virtualPath)
                        if (existing != null && existing.modifiedTimeMs == mtime && existing.fileSize == size) {
                            continue
                        }
                        val entryName = entry.substringAfterLast('/')
                        discovered.add(
                            Track(
                                id = existing?.id ?: 0L,
                                path = virtualPath,
                                title = entryName.substringBeforeLast('.').ifBlank { entryName },
                                album = file.nameWithoutExtension,
                                archivePath = file.absolutePath,
                                archiveEntry = entry,
                                fileSize = size,
                                modifiedTimeMs = mtime,
                                addedTimeMs = existing?.addedTimeMs ?: nowMs,
                                playCount = existing?.playCount ?: 0,
                                rating = existing?.rating ?: 0f,
                                firstPlayedMs = existing?.firstPlayedMs ?: 0L,
                                lastPlayedMs = existing?.lastPlayedMs ?: 0L,
                                codec = entryExt.uppercase(Locale.ROOT),
                                libraryId = directory.id,
                            ),
                        )
                        processed++
                        if (onFileScanned != null && (processed % 5 == 0 || processed == 1)) {
                            onFileScanned(discovered.size, entryName)
                        }
                    }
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
                    val track = (parsed ?: fallbackTrack(file)).let { base ->
                        base.copy(
                            id = existing?.id ?: 0L,
                            path = path,
                            title = base.title.ifBlank { file.nameWithoutExtension },
                            album = base.album.ifBlank { file.parentFile?.name.orEmpty() },
                            codec = base.codec.ifBlank { ext.uppercase(Locale.ROOT) },
                            fileSize = size,
                            modifiedTimeMs = mtime,
                            addedTimeMs = existing?.addedTimeMs ?: nowMs,
                            playCount = existing?.playCount ?: 0,
                            rating = existing?.rating ?: 0f,
                            firstPlayedMs = existing?.firstPlayedMs ?: 0L,
                            lastPlayedMs = existing?.lastPlayedMs ?: 0L,
                            libraryId = directory.id,
                        )
                    }
                    discovered.add(track)
                    processed++
                    if (onFileScanned != null && (processed % 5 == 0 || processed == 1)) {
                        onFileScanned(discovered.size, file.name)
                    }
                }
            }
        }

        val normalizedRoot = directory.path.trimEnd('/') + "/"
        val removed = existingByKey.keys
            .filter { key ->
                key !in seenKeys &&
                    (key.startsWith(normalizedRoot) || key == directory.path) &&
                    existingByKey[key]?.libraryId == directory.id
            }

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
    ): List<Track> = scanDocumentTree(
        context = null,
        root = root,
        libraryId = libraryId,
        existingByKey = emptyMap(),
        nowMs = nowMs,
        onFileScanned = null,
    )

    fun scanDocumentTree(
        context: Context? = null,
        root: DocumentFile,
        libraryId: Long = 0L,
        existingByKey: Map<String, Track> = emptyMap(),
        nowMs: Long = System.currentTimeMillis(),
        onFileScanned: ((scannedCount: Int, currentPath: String) -> Unit)? = null,
    ): List<Track> {
        val results = mutableListOf<Track>()
        var processed = 0
        fun walk(doc: DocumentFile) {
            if (doc.isDirectory) {
                doc.listFiles().forEach(::walk)
            } else if (doc.isFile) {
                val name = doc.name.orEmpty()
                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (ext in AUDIO_EXTENSIONS) {
                    val uriStr = doc.uri.toString()
                    val existing = existingByKey[uriStr]
                    val mtime = doc.lastModified()
                    val size = doc.length()
                    if (existing != null && mtime > 0L && existing.modifiedTimeMs == mtime && existing.fileSize == size) {
                        return
                    }
                    val fallback = Track(
                        id = existing?.id ?: 0L,
                        path = uriStr,
                        title = name.substringBeforeLast('.').ifBlank { name },
                        fileSize = size,
                        modifiedTimeMs = mtime,
                        addedTimeMs = existing?.addedTimeMs ?: nowMs,
                        playCount = existing?.playCount ?: 0,
                        rating = existing?.rating ?: 0f,
                        firstPlayedMs = existing?.firstPlayedMs ?: 0L,
                        lastPlayedMs = existing?.lastPlayedMs ?: 0L,
                        codec = ext.uppercase(Locale.ROOT),
                        libraryId = libraryId,
                    )
                    val track = if (context != null) {
                        enrichFromMediaMetadataRetriever(context, doc.uri, fallback)
                    } else {
                        fallback
                    }
                    results.add(track)
                    processed++
                    if (onFileScanned != null && (processed % 5 == 0 || processed == 1)) {
                        onFileScanned(results.size, name)
                    }
                }
            }
        }
        walk(root)
        return results
    }

    fun scanMediaStore(
        context: Context,
        filterDirPath: String? = null,
        existingByKey: Map<String, Track> = emptyMap(),
        libraryId: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        onFileScanned: ((scannedCount: Int, currentPath: String) -> Unit)? = null,
    ): ScanResult {
        val discovered = mutableListOf<Track>()
        val normalizedFilter = normalizeFilterPrefix(filterDirPath)
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.ALBUM_ARTIST)
            }
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            add(MediaStore.Audio.Media.MIME_TYPE)
        }.toTypedArray()

        val cursor = runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                null,
            )
        }.getOrNull() ?: return ScanResult(emptyList(), emptyList(), 0, 0)

        var processed = 0
        cursor.use { c ->
            val idIdx = c.getColumnIndex(MediaStore.Audio.Media._ID)
            val dataIdx = c.getColumnIndex(MediaStore.Audio.Media.DATA)
            val nameIdx = c.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleIdx = c.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val artistIdx = c.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumIdx = c.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val albumArtistIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                c.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
            } else -1
            val trackIdx = c.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val yearIdx = c.getColumnIndex(MediaStore.Audio.Media.YEAR)
            val durationIdx = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val sizeIdx = c.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val modIdx = c.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
            val mimeIdx = c.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)

            while (c.moveToNext()) {
                val id = if (idIdx >= 0) c.getLong(idIdx) else continue
                val data = if (dataIdx >= 0) c.getString(dataIdx).orEmpty() else ""
                if (!matchesDirectoryFilter(data, normalizedFilter)) continue

                val displayName = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else ""
                val titleCol = if (titleIdx >= 0) c.getString(titleIdx).orEmpty() else ""
                val artistCol = if (artistIdx >= 0) {
                    c.getString(artistIdx).orEmpty().takeUnless { it.equals("<unknown>", ignoreCase = true) }.orEmpty()
                } else ""
                val albumCol = if (albumIdx >= 0) {
                    c.getString(albumIdx).orEmpty().takeUnless { it.equals("<unknown>", ignoreCase = true) }.orEmpty()
                } else ""
                val albumArtistCol = if (albumArtistIdx >= 0) {
                    c.getString(albumArtistIdx).orEmpty().takeUnless { it.equals("<unknown>", ignoreCase = true) }.orEmpty()
                } else ""
                val rawTrackNum = if (trackIdx >= 0) c.getInt(trackIdx) else 0
                val discNum = if (rawTrackNum >= 1000) (rawTrackNum / 1000).toString() else ""
                val trackNum = if (rawTrackNum > 0) (rawTrackNum % 1000).takeIf { it > 0 }?.toString().orEmpty() else ""
                val yearCol = if (yearIdx >= 0) c.getInt(yearIdx) else 0
                val durationCol = if (durationIdx >= 0) c.getLong(durationIdx) else 0L
                val sizeCol = if (sizeIdx >= 0) c.getLong(sizeIdx) else 0L
                val modifiedMs = if (modIdx >= 0) c.getLong(modIdx) * 1000L else 0L
                val mimeCol = if (mimeIdx >= 0) c.getString(mimeIdx).orEmpty() else ""

                val canReadFile = data.isNotBlank() && runCatching { File(data).canRead() }.getOrDefault(false)
                val trackPath = if (canReadFile) {
                    data
                } else {
                    ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
                }
                val ext = (if (data.isNotBlank()) data else displayName)
                    .substringAfterLast('.', "").lowercase(Locale.ROOT)
                val fallbackTitle = titleCol.ifBlank {
                    displayName.substringBeforeLast('.').ifBlank {
                        data.substringAfterLast('/').substringBeforeLast('.')
                    }
                }
                val existing = existingByKey[trackPath]
                if (existing != null && modifiedMs > 0L && existing.modifiedTimeMs == modifiedMs && existing.fileSize == sizeCol) {
                    continue
                }

                val tagged = if (canReadFile) tagReader.readTags(data) else null
                val merged = Track(
                    id = existing?.id ?: 0L,
                    path = trackPath,
                    title = tagged?.title?.ifBlank { fallbackTitle } ?: fallbackTitle,
                    artists = tagged?.artists?.takeIf { it.isNotEmpty() }
                        ?: artistCol.takeIf { it.isNotBlank() }?.let(::listOf).orEmpty(),
                    albumArtist = tagged?.albumArtist?.ifBlank { albumArtistCol } ?: albumArtistCol,
                    album = tagged?.album?.ifBlank { albumCol } ?: albumCol,
                    trackNumber = tagged?.trackNumber?.ifBlank { trackNum } ?: trackNum,
                    trackTotal = tagged?.trackTotal.orEmpty(),
                    discNumber = tagged?.discNumber?.ifBlank { discNum } ?: discNum,
                    discTotal = tagged?.discTotal.orEmpty(),
                    genres = tagged?.genres.orEmpty(),
                    composer = tagged?.composer.orEmpty(),
                    performer = tagged?.performer.orEmpty(),
                    comment = tagged?.comment.orEmpty(),
                    date = tagged?.date?.ifBlank { yearCol.takeIf { it > 0 }?.toString().orEmpty() }
                        ?: yearCol.takeIf { it > 0 }?.toString().orEmpty(),
                    year = tagged?.year?.takeIf { it > 0 } ?: yearCol,
                    durationMs = tagged?.durationMs?.takeIf { it > 0L } ?: durationCol,
                    fileSize = sizeCol,
                    modifiedTimeMs = modifiedMs,
                    addedTimeMs = existing?.addedTimeMs ?: nowMs,
                    bitrate = tagged?.bitrate ?: 0,
                    sampleRate = tagged?.sampleRate ?: 0,
                    bitDepth = tagged?.bitDepth ?: 0,
                    channels = tagged?.channels ?: 0,
                    codec = tagged?.codec?.ifBlank { ext.uppercase(Locale.ROOT) }
                        ?: ext.uppercase(Locale.ROOT),
                    mimeType = mimeCol,
                    playCount = existing?.playCount ?: 0,
                    rating = existing?.rating ?: 0f,
                    firstPlayedMs = existing?.firstPlayedMs ?: 0L,
                    lastPlayedMs = existing?.lastPlayedMs ?: 0L,
                    replayGainTrackGain = tagged?.replayGainTrackGain,
                    replayGainTrackPeak = tagged?.replayGainTrackPeak,
                    replayGainAlbumGain = tagged?.replayGainAlbumGain,
                    replayGainAlbumPeak = tagged?.replayGainAlbumPeak,
                    extraTags = tagged?.extraTags.orEmpty(),
                    libraryId = libraryId,
                )
                discovered.add(merged)
                processed++
                if (onFileScanned != null && (processed % 5 == 0 || processed == 1)) {
                    onFileScanned(discovered.size, displayName.ifBlank { fallbackTitle })
                }
            }
        }
        return ScanResult(discovered, emptyList(), 0, 0)
    }

    private fun enrichFromMediaMetadataRetriever(
        context: Context,
        uri: android.net.Uri,
        fallback: Track,
    ): Track {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            val albumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST).orEmpty()
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
            val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).orEmpty()
            val trackRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER).orEmpty()
            val discRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER).orEmpty()
            val yearRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR).orEmpty()
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
            val sampleRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
            } else 0
            val trackParts = trackRaw.split('/')
            val discParts = discRaw.split('/')
            fallback.copy(
                title = title.ifBlank { fallback.title },
                artists = artist.takeIf { it.isNotBlank() }?.let(::listOf) ?: fallback.artists,
                albumArtist = albumArtist.ifBlank { fallback.albumArtist },
                album = album.ifBlank { fallback.album },
                genres = genre.takeIf { it.isNotBlank() }?.let(::listOf) ?: fallback.genres,
                trackNumber = trackParts.getOrNull(0)?.trim().orEmpty(),
                trackTotal = trackParts.getOrNull(1)?.trim().orEmpty(),
                discNumber = discParts.getOrNull(0)?.trim().orEmpty(),
                discTotal = discParts.getOrNull(1)?.trim().orEmpty(),
                date = yearRaw.ifBlank { fallback.date },
                year = yearRaw.take(4).toIntOrNull() ?: fallback.year,
                durationMs = if (durationMs > 0L) durationMs else fallback.durationMs,
                bitrate = if (bitrateBps > 0) bitrateBps / 1000 else fallback.bitrate,
                sampleRate = if (sampleRate > 0) sampleRate else fallback.sampleRate,
            )
        } catch (_: Throwable) {
            fallback
        } finally {
            runCatching { retriever.release() }
        }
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

        internal fun normalizeFilterPrefix(filterDirPath: String?): String? {
            if (filterDirPath.isNullOrBlank() || filterDirPath.startsWith("content://")) return null
            return filterDirPath.replace('\\', '/').trimEnd('/').lowercase(Locale.ROOT) + "/"
        }

        internal fun matchesDirectoryFilter(filePath: String, normalizedFilterPrefix: String?): Boolean {
            if (normalizedFilterPrefix == null) return true
            if (filePath.isBlank()) return false
            return filePath.replace('\\', '/').lowercase(Locale.ROOT).startsWith(normalizedFilterPrefix)
        }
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
