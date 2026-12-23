package org.foonix.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY album_artist, album, disc_number, track_number, title")
    fun observeAll(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks")
    suspend fun getAll(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :id")
    suspend fun getById(id: Long): TrackEntity?

    @Query("SELECT * FROM tracks WHERE path = :path AND subsong = :subsong")
    suspend fun getByPath(path: String, subsong: Int = -1): TrackEntity?

    @Query("SELECT * FROM tracks WHERE library_id = :libraryId")
    suspend fun getByLibraryId(libraryId: Long): List<TrackEntity>

    @Query(
        """
        SELECT tracks.* FROM tracks
        JOIN tracks_fts ON tracks.id = tracks_fts.rowid
        WHERE tracks_fts MATCH :ftsQuery
        ORDER BY tracks.album_artist, tracks.album, tracks.track_number
        """,
    )
    suspend fun searchFts(ftsQuery: String): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tracks: List<TrackEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: TrackEntity): Long

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM tracks WHERE path = :path")
    suspend fun deleteByPath(path: String)

    @Query("DELETE FROM tracks WHERE library_id = :libraryId")
    suspend fun deleteByLibraryId(libraryId: Long)

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun count(): Int
}

@Dao
interface LibraryDirDao {
    @Query("SELECT * FROM library_dirs ORDER BY name")
    fun observeAll(): Flow<List<LibraryDirEntity>>

    @Query("SELECT * FROM library_dirs ORDER BY name")
    suspend fun getAll(): List<LibraryDirEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(dir: LibraryDirEntity): Long

    @Query("DELETE FROM library_dirs WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY sort_index, name")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun getById(id: Long): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(playlist: PlaylistEntity): Long

    @Update
    suspend fun update(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        """
        SELECT tracks.* FROM tracks
        INNER JOIN playlist_items ON tracks.id = playlist_items.track_id
        WHERE playlist_items.playlist_id = :playlistId
        ORDER BY playlist_items.position ASC
        """,
    )
    fun observePlaylistTracks(playlistId: Long): Flow<List<TrackEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlist_id = :playlistId ORDER BY position ASC")
    suspend fun getItems(playlistId: Long): List<PlaylistItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<PlaylistItemEntity>)

    @Query("DELETE FROM playlist_items WHERE playlist_id = :playlistId")
    suspend fun clearItems(playlistId: Long)
}

@Dao
interface AutoPlaylistDao {
    @Query("SELECT * FROM autoplaylists ORDER BY name")
    fun observeAll(): Flow<List<AutoPlaylistEntity>>

    @Query("SELECT * FROM autoplaylists WHERE playlist_id = :playlistId")
    suspend fun getById(playlistId: Long): AutoPlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(autoPlaylist: AutoPlaylistEntity)

    @Query("DELETE FROM autoplaylists WHERE playlist_id = :playlistId")
    suspend fun delete(playlistId: Long)
}

@Dao
interface PlaybackStatsDao {
    @Query("SELECT * FROM playback_stats WHERE track_key = :trackKey")
    suspend fun getByKey(trackKey: String): PlaybackStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stats: PlaybackStatsEntity)

    @Query("SELECT * FROM playback_stats ORDER BY play_count DESC LIMIT :limit")
    suspend fun getTopPlayed(limit: Int = 50): List<PlaybackStatsEntity>
}

@Dao
interface DspChainDao {
    @Query("SELECT * FROM dsp_chains ORDER BY name")
    fun observeAll(): Flow<List<DspChainEntity>>

    @Query("SELECT * FROM dsp_chains WHERE id = :id")
    suspend fun getById(id: String): DspChainEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(chain: DspChainEntity)

    @Query("DELETE FROM dsp_chains WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface EncoderProfileDao {
    @Query("SELECT * FROM encoder_profiles ORDER BY is_lossless DESC, name ASC")
    fun observeAll(): Flow<List<EncoderProfileEntity>>

    @Query("SELECT * FROM encoder_profiles ORDER BY is_lossless DESC, name ASC")
    suspend fun getAll(): List<EncoderProfileEntity>

    @Query("SELECT * FROM encoder_profiles WHERE id = :id")
    suspend fun getById(id: String): EncoderProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(profiles: List<EncoderProfileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: EncoderProfileEntity)

    @Query("DELETE FROM encoder_profiles WHERE id = :id AND is_built_in = 0")
    suspend fun deleteCustom(id: String)
}

@Dao
interface WaveformCacheDao {
    @Query("SELECT * FROM waveform_cache WHERE track_key = :trackKey")
    suspend fun getByKey(trackKey: String): WaveformCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(waveform: WaveformCacheEntity)

    @Query("DELETE FROM waveform_cache WHERE track_key = :trackKey")
    suspend fun delete(trackKey: String)
}

@Dao
interface LyricsCacheDao {
    @Query("SELECT * FROM lyrics_cache WHERE track_key = :trackKey")
    suspend fun getByKey(trackKey: String): LyricsCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(lyrics: LyricsCacheEntity)

    @Query("DELETE FROM lyrics_cache WHERE track_key = :trackKey")
    suspend fun delete(trackKey: String)
}

@Dao
interface ScrobbleQueueDao {
    @Query("SELECT * FROM scrobble_queue ORDER BY timestamp_seconds ASC")
    suspend fun getPending(): List<ScrobbleQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(entry: ScrobbleQueueEntity): Long

    @Query("UPDATE scrobble_queue SET attempts = attempts + 1, last_error = :error WHERE id = :id")
    suspend fun markFailed(id: Long, error: String)

    @Query("DELETE FROM scrobble_queue WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface RadioFavoriteDao {
    @Query("SELECT * FROM radio_favorites ORDER BY name")
    fun observeAll(): Flow<List<RadioFavoriteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(station: RadioFavoriteEntity)

    @Query("DELETE FROM radio_favorites WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface PluginStateDao {
    @Query("SELECT * FROM plugin_states")
    fun observeAll(): Flow<List<PluginStateEntity>>

    @Query("SELECT * FROM plugin_states WHERE plugin_id = :pluginId")
    suspend fun getById(pluginId: String): PluginStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: PluginStateEntity)
}

@Dao
interface CustomLayoutDao {
    @Query("SELECT * FROM custom_layouts ORDER BY name")
    fun observeAll(): Flow<List<CustomLayoutEntity>>

    @Query("SELECT * FROM custom_layouts WHERE id = :id")
    suspend fun getById(id: String): CustomLayoutEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(layout: CustomLayoutEntity)

    @Query("DELETE FROM custom_layouts WHERE id = :id AND is_built_in = 0")
    suspend fun deleteCustom(id: String)
}

@Dao
interface QuickTagPresetDao {
    @Query("SELECT * FROM quick_tag_presets ORDER BY sort_order, name")
    fun observeAll(): Flow<List<QuickTagPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preset: QuickTagPresetEntity)

    @Query("DELETE FROM quick_tag_presets WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface FileOpPresetDao {
    @Query("SELECT * FROM fileop_presets ORDER BY name")
    fun observeAll(): Flow<List<FileOpPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preset: FileOpPresetEntity)

    @Query("DELETE FROM fileop_presets WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface RunServicePresetDao {
    @Query("SELECT * FROM run_service_presets ORDER BY name")
    fun observeAll(): Flow<List<RunServicePresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preset: RunServicePresetEntity)

    @Query("DELETE FROM run_service_presets WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface AppPreferenceDao {
    @Query("SELECT * FROM app_preferences")
    fun observeAll(): Flow<List<AppPreferenceEntity>>

    @Query("SELECT value FROM app_preferences WHERE `key` = :key")
    suspend fun getValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setValue(pref: AppPreferenceEntity)

    @Query("DELETE FROM app_preferences WHERE `key` = :key")
    suspend fun delete(key: String)
}
