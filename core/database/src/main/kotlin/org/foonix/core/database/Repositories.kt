package org.foonix.core.database

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.foonix.core.model.AutoPlaylist
import org.foonix.core.model.EncoderProfile
import org.foonix.core.model.LibraryDirectory
import org.foonix.core.model.Playlist
import org.foonix.core.model.Track

class TrackRepository(private val db: FoonixDatabase) {
    fun observeAllTracks(): Flow<List<Track>> =
        db.trackDao().observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAllTracks(): List<Track> = db.trackDao().getAll().map { it.toDomain() }

    suspend fun upsertTracks(tracks: List<Track>): List<Long> =
        db.trackDao().upsertAll(tracks.map { it.toEntity() })

    suspend fun search(query: String): List<Track> {
        val sanitized = query.trim().replace("\"", "")
        if (sanitized.isEmpty()) return getAllTracks()
        val ftsQuery = sanitized.split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ") { "$it*" }
        return db.trackDao().searchFts(ftsQuery).map { it.toDomain() }
    }

    suspend fun recordPlay(track: Track, nowMs: Long = System.currentTimeMillis()) {
        val existing = db.playbackStatsDao().getByKey(track.uniqueKey)
        val firstPlayed = existing?.firstPlayedMs?.takeIf { it > 0L } ?: nowMs
        val newCount = (existing?.playCount ?: track.playCount) + 1
        db.playbackStatsDao().upsert(
            PlaybackStatsEntity(
                trackKey = track.uniqueKey,
                playCount = newCount,
                rating = existing?.rating ?: track.rating,
                firstPlayedMs = firstPlayed,
                lastPlayedMs = nowMs,
                addedTimeMs = existing?.addedTimeMs?.takeIf { it > 0L } ?: track.addedTimeMs,
            ),
        )
        if (track.id > 0L) {
            db.trackDao().upsert(
                track.copy(
                    playCount = newCount,
                    firstPlayedMs = firstPlayed,
                    lastPlayedMs = nowMs,
                ).toEntity(),
            )
        }
    }

    fun observeLibraryDirs(): Flow<List<LibraryDirectory>> =
        db.libraryDirDao().observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun saveLibraryDir(dir: LibraryDirectory): Long =
        db.libraryDirDao().upsert(dir.toEntity())

    suspend fun removeLibraryDir(id: Long) {
        db.trackDao().deleteByLibraryId(id)
        db.libraryDirDao().delete(id)
    }
}

class PlaylistRepository(private val db: FoonixDatabase) {
    fun observePlaylists(): Flow<List<Playlist>> =
        db.playlistDao().observeAll().map { list -> list.map { it.toDomain() } }

    fun observeTracks(playlistId: Long): Flow<List<Track>> =
        db.playlistDao().observePlaylistTracks(playlistId).map { list -> list.map { it.toDomain() } }

    suspend fun createPlaylist(name: String, isAuto: Boolean = false, nowMs: Long = System.currentTimeMillis()): Long =
        db.playlistDao().upsert(
            PlaylistEntity(name = name, isAuto = isAuto, createdAtMs = nowMs, updatedAtMs = nowMs),
        )

    suspend fun replaceItems(playlistId: Long, trackIds: List<Long>, nowMs: Long = System.currentTimeMillis()) {
        db.playlistDao().clearItems(playlistId)
        db.playlistDao().insertItems(
            trackIds.mapIndexed { idx, trackId ->
                PlaylistItemEntity(playlistId = playlistId, trackId = trackId, position = idx, addedAtMs = nowMs)
            },
        )
        db.playlistDao().getById(playlistId)?.let {
            db.playlistDao().update(it.copy(updatedAtMs = nowMs))
        }
    }

    fun observeAutoPlaylists(): Flow<List<AutoPlaylist>> =
        db.autoPlaylistDao().observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun saveAutoPlaylist(autoPlaylist: AutoPlaylist) =
        db.autoPlaylistDao().upsert(autoPlaylist.toEntity())

    suspend fun deletePlaylist(playlistId: Long) {
        db.playlistDao().clearItems(playlistId)
        db.autoPlaylistDao().delete(playlistId)
        db.playlistDao().delete(playlistId)
    }
}

class EncoderProfileRepository(private val db: FoonixDatabase) {
    fun observeProfiles(): Flow<List<EncoderProfile>> =
        db.encoderProfileDao().observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAllProfiles(): List<EncoderProfile> =
        db.encoderProfileDao().getAll().map { it.toDomain() }

    suspend fun saveProfile(profile: EncoderProfile) =
        db.encoderProfileDao().upsert(profile.toEntity())

    suspend fun deleteCustomProfile(id: String) =
        db.encoderProfileDao().deleteCustom(id)
}

class PreferenceRepository(private val db: FoonixDatabase) {
    fun observeAll(): Flow<Map<String, String>> =
        db.appPreferenceDao().observeAll().map { list -> list.associate { it.key to it.value } }

    suspend fun get(key: String, default: String = ""): String =
        db.appPreferenceDao().getValue(key) ?: default

    suspend fun set(key: String, value: String, nowMs: Long = System.currentTimeMillis()) =
        db.appPreferenceDao().setValue(AppPreferenceEntity(key = key, value = value, updatedAtMs = nowMs))
}
