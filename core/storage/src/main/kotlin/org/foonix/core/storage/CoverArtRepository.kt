package org.foonix.core.storage

import android.content.Context
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.foonix.core.model.Track
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale

fun interface EmbeddedArtExtractor {
    suspend fun extract(path: String): ByteArray?
}

class CoverArtRepository(
    context: Context? = null,
    private val embeddedExtractor: EmbeddedArtExtractor = EmbeddedArtExtractor { null },
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val diskCacheDir: File? = context?.cacheDir?.let { File(it, "cover_art") },
    memoryCacheBytes: Int = 16 * 1024 * 1024,
) {
    private val memoryCache = object : LruCache<String, ByteArray>(memoryCacheBytes) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    suspend fun getCoverArt(track: Track, allowRemoteLookup: Boolean = false): ByteArray? {
        val key = coverCacheKey(track)
        memoryCache.get(key)?.let { return it }

        readDiskCache(key)?.let {
            memoryCache.put(key, it)
            return it
        }

        // 1. Embedded artwork
        val embedded = runCatching { embeddedExtractor.extract(track.path) }.getOrNull()
        if (embedded != null && embedded.isNotEmpty()) {
            cache(key, embedded)
            return embedded
        }

        // 2. Folder artwork
        val folderFile = findFolderCover(track.directoryPath)
        if (folderFile != null) {
            val bytes = withContext(Dispatchers.IO) { runCatching { folderFile.readBytes() }.getOrNull() }
            if (bytes != null && bytes.isNotEmpty()) {
                cache(key, bytes)
                return bytes
            }
        }

        // 3. Optional MusicBrainz + CoverArtArchive lookup
        if (allowRemoteLookup && track.effectiveAlbumArtist.isNotBlank() && track.album.isNotBlank()) {
            val remote = fetchFromCoverArtArchive(track.effectiveAlbumArtist, track.album)
            if (remote != null && remote.isNotEmpty()) {
                cache(key, remote)
                return remote
            }
        }

        return null
    }

    suspend fun getCoverArtFile(track: Track, allowRemoteLookup: Boolean = false): File? {
        val key = coverCacheKey(track)
        diskCacheFile(key)?.takeIf { it.exists() && it.length() > 0L }?.let { return it }

        val embedded = runCatching { embeddedExtractor.extract(track.path) }.getOrNull()
        if (embedded != null && embedded.isNotEmpty()) {
            cache(key, embedded)
            diskCacheFile(key)?.takeIf { it.exists() }?.let { return it }
        }

        val folderFile = findFolderCover(track.directoryPath)
        if (folderFile != null && folderFile.exists()) return folderFile

        if (allowRemoteLookup && track.effectiveAlbumArtist.isNotBlank() && track.album.isNotBlank()) {
            val remote = fetchFromCoverArtArchive(track.effectiveAlbumArtist, track.album)
            if (remote != null && remote.isNotEmpty()) {
                cache(key, remote)
                diskCacheFile(key)?.takeIf { it.exists() }?.let { return it }
            }
        }
        return null
    }

    fun findTypedFolderCovers(directoryPath: String): Map<String, File> {
        if (directoryPath.isBlank()) return emptyMap()
        val dir = File(directoryPath)
        if (!dir.exists() || !dir.isDirectory) return emptyMap()
        val images = dir.listFiles()?.filter {
            it.isFile && it.extension.lowercase(Locale.ROOT) in IMAGE_EXTENSIONS
        }.orEmpty()
        if (images.isEmpty()) return emptyMap()

        val result = mutableMapOf<String, File>()
        fun match(vararg names: String): File? {
            for (n in names) {
                images.firstOrNull { it.nameWithoutExtension.equals(n, ignoreCase = true) }?.let { return it }
                images.firstOrNull { it.nameWithoutExtension.contains(n, ignoreCase = true) }?.let { return it }
            }
            return null
        }
        match("cover", "folder", "front", "album")?.let { result["front"] = it }
        match("back", "rear")?.let { result["back"] = it }
        match("disc", "disk", "cd", "vinyl")?.let { result["disc"] = it }
        match("artist", "band", "portrait")?.let { result["artist"] = it }
        return result
    }

    fun findFolderCover(directoryPath: String): File? {
        if (directoryPath.isBlank()) return null
        val dir = File(directoryPath)
        if (!dir.exists() || !dir.isDirectory) return null
        val files = dir.listFiles()?.filter { it.isFile } ?: return null
        return findBestCoverMatch(files)
    }

    private suspend fun fetchFromCoverArtArchive(artist: String, album: String): ByteArray? =
        withContext(Dispatchers.IO) {
            runCatching {
                val query = URLEncoder.encode("artist:\"$artist\" AND release:\"$album\"", "UTF-8")
                val mbUrl = "https://musicbrainz.org/ws/2/release/?query=$query&limit=1&fmt=json"
                val mbReq = Request.Builder()
                    .url(mbUrl)
                    .header("User-Agent", "Foonix/0.16.2 (https://github.com/fooyin/fooyin)")
                    .build()
                val mbBody = httpClient.newCall(mbReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    resp.body?.string().orEmpty()
                }
                val mbid = Regex("\"id\"\\s*:\\s*\"([0-9a-fA-F-]{36})\"").find(mbBody)?.groupValues?.get(1)
                    ?: return@runCatching null
                val caaReq = Request.Builder()
                    .url("https://coverartarchive.org/release/$mbid/front-500")
                    .build()
                httpClient.newCall(caaReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    resp.body?.bytes()
                }
            }.getOrNull()
        }

    private fun cache(key: String, bytes: ByteArray) {
        memoryCache.put(key, bytes)
        writeDiskCache(key, bytes)
    }

    private fun readDiskCache(key: String): ByteArray? {
        val file = diskCacheFile(key) ?: return null
        return if (file.exists() && file.isFile) runCatching { file.readBytes() }.getOrNull() else null
    }

    private fun writeDiskCache(key: String, bytes: ByteArray) {
        val file = diskCacheFile(key) ?: return
        runCatching {
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
        }
    }

    private fun diskCacheFile(key: String): File? {
        val dir = diskCacheDir ?: return null
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(dir, "$name.bin")
    }

    private fun coverCacheKey(track: Track): String {
        val albumKey = "${track.effectiveAlbumArtist}|${track.album}".trim()
        return if (albumKey.length > 1) "album:$albumKey" else "path:${track.uniqueKey}"
    }

    companion object {
        val COVER_NAMES: List<String> = listOf(
            "cover", "folder", "front", "album", "artist", "disc", "back",
        )
        val IMAGE_EXTENSIONS: Set<String> = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")

        fun findBestCoverMatch(files: List<File>): File? {
            val images = files.filter { it.extension.lowercase(Locale.ROOT) in IMAGE_EXTENSIONS }
            if (images.isEmpty()) return null
            for (name in COVER_NAMES) {
                val exact = images.firstOrNull { it.nameWithoutExtension.equals(name, ignoreCase = true) }
                if (exact != null) return exact
                val partial = images.firstOrNull { it.nameWithoutExtension.contains(name, ignoreCase = true) }
                if (partial != null) return partial
            }
            return null
        }
    }
}
