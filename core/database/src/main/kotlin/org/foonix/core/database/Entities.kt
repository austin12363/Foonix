package org.foonix.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["path", "subsong"], unique = true),
        Index(value = ["library_id"]),
        Index(value = ["album", "album_artist"]),
    ],
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val path: String,
    val subsong: Int = -1,
    val title: String = "",
    val artists: List<String> = emptyList(),
    @ColumnInfo(name = "artist_search") val artistSearch: String = "",
    @ColumnInfo(name = "album_artist") val albumArtist: String = "",
    val album: String = "",
    @ColumnInfo(name = "track_number") val trackNumber: String = "",
    @ColumnInfo(name = "track_total") val trackTotal: String = "",
    @ColumnInfo(name = "disc_number") val discNumber: String = "",
    @ColumnInfo(name = "disc_total") val discTotal: String = "",
    val genres: List<String> = emptyList(),
    @ColumnInfo(name = "genre_search") val genreSearch: String = "",
    val composer: String = "",
    val performer: String = "",
    val comment: String = "",
    val date: String = "",
    val year: Int = 0,
    @ColumnInfo(name = "duration_ms") val durationMs: Long = 0L,
    @ColumnInfo(name = "offset_ms") val offsetMs: Long = 0L,
    @ColumnInfo(name = "file_size") val fileSize: Long = 0L,
    @ColumnInfo(name = "modified_time_ms") val modifiedTimeMs: Long = 0L,
    @ColumnInfo(name = "added_time_ms") val addedTimeMs: Long = 0L,
    val bitrate: Int = 0,
    @ColumnInfo(name = "sample_rate") val sampleRate: Int = 0,
    @ColumnInfo(name = "bit_depth") val bitDepth: Int = 0,
    val channels: Int = 0,
    val codec: String = "",
    @ColumnInfo(name = "codec_profile") val codecProfile: String = "",
    val encoding: String = "",
    @ColumnInfo(name = "mime_type") val mimeType: String = "",
    @ColumnInfo(name = "cue_path") val cuePath: String = "",
    @ColumnInfo(name = "archive_path") val archivePath: String = "",
    @ColumnInfo(name = "archive_entry") val archiveEntry: String = "",
    val rating: Float = 0f,
    @ColumnInfo(name = "play_count") val playCount: Int = 0,
    @ColumnInfo(name = "first_played_ms") val firstPlayedMs: Long = 0L,
    @ColumnInfo(name = "last_played_ms") val lastPlayedMs: Long = 0L,
    @ColumnInfo(name = "rg_track_gain") val replayGainTrackGain: Float? = null,
    @ColumnInfo(name = "rg_track_peak") val replayGainTrackPeak: Float? = null,
    @ColumnInfo(name = "rg_album_gain") val replayGainAlbumGain: Float? = null,
    @ColumnInfo(name = "rg_album_peak") val replayGainAlbumPeak: Float? = null,
    @ColumnInfo(name = "extra_tags") val extraTags: Map<String, List<String>> = emptyMap(),
    @ColumnInfo(name = "library_id") val libraryId: Long = 0L,
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
)

@Fts4(contentEntity = TrackEntity::class)
@Entity(tableName = "tracks_fts")
data class TrackFtsEntity(
    val title: String,
    @ColumnInfo(name = "artist_search") val artistSearch: String,
    @ColumnInfo(name = "album_artist") val albumArtist: String,
    val album: String,
    @ColumnInfo(name = "genre_search") val genreSearch: String,
    val comment: String,
    val path: String,
)

@Entity(tableName = "library_dirs")
data class LibraryDirEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val path: String,
    @ColumnInfo(name = "tree_uri") val treeUri: String? = null,
    @ColumnInfo(name = "is_saf") val isSaf: Boolean = false,
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
    @ColumnInfo(name = "watch_enabled") val watchEnabled: Boolean = true,
    @ColumnInfo(name = "last_scanned_ms") val lastScannedMs: Long = 0L,
    @ColumnInfo(name = "track_count") val trackCount: Int = 0,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "sort_index") val index: Int = 0,
    @ColumnInfo(name = "is_auto") val isAuto: Boolean = false,
    @ColumnInfo(name = "is_locked") val isLocked: Boolean = false,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long = 0L,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long = 0L,
)

@Entity(
    tableName = "playlist_items",
    indices = [
        Index(value = ["playlist_id", "position"]),
        Index(value = ["track_id"]),
    ],
)
data class PlaylistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "playlist_id") val playlistId: Long,
    @ColumnInfo(name = "track_id") val trackId: Long,
    val position: Int,
    @ColumnInfo(name = "added_at_ms") val addedAtMs: Long = 0L,
)

@Entity(tableName = "autoplaylists")
data class AutoPlaylistEntity(
    @PrimaryKey @ColumnInfo(name = "playlist_id") val playlistId: Long,
    val name: String,
    val query: String,
    @ColumnInfo(name = "sort_query") val sortQuery: String = "",
    @ColumnInfo(name = "max_items") val limit: Int? = null,
    @ColumnInfo(name = "force_sorted") val forceSorted: Boolean = true,
    @ColumnInfo(name = "last_evaluated_ms") val lastEvaluatedMs: Long = 0L,
)

@Entity(tableName = "playback_stats")
data class PlaybackStatsEntity(
    @PrimaryKey @ColumnInfo(name = "track_key") val trackKey: String,
    @ColumnInfo(name = "play_count") val playCount: Int = 0,
    val rating: Float = 0f,
    @ColumnInfo(name = "first_played_ms") val firstPlayedMs: Long = 0L,
    @ColumnInfo(name = "last_played_ms") val lastPlayedMs: Long = 0L,
    @ColumnInfo(name = "added_time_ms") val addedTimeMs: Long = 0L,
)

@Entity(tableName = "dsp_chains")
data class DspChainEntity(
    @PrimaryKey val id: String,
    val name: String,
    val enabled: Boolean = true,
    @ColumnInfo(name = "nodes_json") val nodesJson: String,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long = 0L,
)

@Entity(tableName = "encoder_profiles")
data class EncoderProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val codec: String,
    val container: String,
    val extension: String,
    @ColumnInfo(name = "is_lossless") val isLossless: Boolean,
    @ColumnInfo(name = "bitrate_kbps") val bitrateKbps: Int = 0,
    @ColumnInfo(name = "quality_level") val qualityLevel: Float = 0f,
    @ColumnInfo(name = "sample_rate_hz") val sampleRateHz: Int = 0,
    @ColumnInfo(name = "bit_depth") val bitDepth: Int = 0,
    val channels: Int = 0,
    val vbr: Boolean = true,
    @ColumnInfo(name = "extra_args") val extraArgs: String = "",
    @ColumnInfo(name = "is_built_in") val isBuiltIn: Boolean = false,
)

@Entity(tableName = "waveform_cache")
data class WaveformCacheEntity(
    @PrimaryKey @ColumnInfo(name = "track_key") val trackKey: String,
    @ColumnInfo(name = "sample_count") val sampleCount: Int,
    @ColumnInfo(name = "min_peaks") val minPeaks: List<Float>,
    @ColumnInfo(name = "max_peaks") val maxPeaks: List<Float>,
    @ColumnInfo(name = "rms_peaks") val rmsPeaks: List<Float> = emptyList(),
    @ColumnInfo(name = "duration_ms") val durationMs: Long = 0L,
    @ColumnInfo(name = "generated_at_ms") val generatedAtMs: Long = 0L,
)

@Entity(tableName = "lyrics_cache")
data class LyricsCacheEntity(
    @PrimaryKey @ColumnInfo(name = "track_key") val trackKey: String,
    val title: String = "",
    val artist: String = "",
    val source: String = "",
    @ColumnInfo(name = "is_synced") val isSynced: Boolean = false,
    @ColumnInfo(name = "offset_ms") val offsetMs: Long = 0L,
    @ColumnInfo(name = "raw_text") val rawText: String = "",
    @ColumnInfo(name = "lines_json") val linesJson: String = "[]",
    @ColumnInfo(name = "fetched_at_ms") val fetchedAtMs: Long = 0L,
)

@Entity(tableName = "scrobble_queue")
data class ScrobbleQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val service: String,
    val artist: String,
    val title: String,
    val album: String = "",
    @ColumnInfo(name = "album_artist") val albumArtist: String = "",
    @ColumnInfo(name = "track_number") val trackNumber: Int = 0,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Int = 0,
    @ColumnInfo(name = "timestamp_seconds") val timestampSeconds: Long,
    val attempts: Int = 0,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
)

@Entity(tableName = "radio_favorites")
data class RadioFavoriteEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "stream_url") val streamUrl: String,
    @ColumnInfo(name = "homepage_url") val homepageUrl: String = "",
    @ColumnInfo(name = "favicon_url") val faviconUrl: String = "",
    val country: String = "",
    val language: String = "",
    val tags: List<String> = emptyList(),
    val codec: String = "",
    @ColumnInfo(name = "bitrate_kbps") val bitrateKbps: Int = 0,
    @ColumnInfo(name = "last_played_ms") val lastPlayedMs: Long = 0L,
)

@Entity(tableName = "plugin_states")
data class PluginStateEntity(
    @PrimaryKey @ColumnInfo(name = "plugin_id") val pluginId: String,
    val enabled: Boolean = true,
    @ColumnInfo(name = "settings_json") val settingsJson: String = "{}",
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long = 0L,
)

@Entity(tableName = "custom_layouts")
data class CustomLayoutEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    @ColumnInfo(name = "is_built_in") val isBuiltIn: Boolean = false,
    @ColumnInfo(name = "root_json") val rootJson: String,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long = 0L,
)

@Entity(tableName = "quick_tag_presets")
data class QuickTagPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "tag_field") val tagField: String,
    val values: List<String> = emptyList(),
    @ColumnInfo(name = "append_mode") val appendMode: Boolean = false,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
)

@Entity(tableName = "fileop_presets")
data class FileOpPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mode: String,
    @ColumnInfo(name = "destination_dir") val destinationDir: String = "",
    @ColumnInfo(name = "filename_pattern") val filenamePattern: String = "",
    @ColumnInfo(name = "move_entire_folder") val moveEntireFolder: Boolean = false,
    @ColumnInfo(name = "remove_empty_folders") val removeEmptyFolders: Boolean = true,
    @ColumnInfo(name = "replace_illegal_chars") val replaceIllegalChars: Boolean = true,
)

@Entity(tableName = "run_service_presets")
data class RunServicePresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "action_type") val actionType: String = "share",
    @ColumnInfo(name = "target_template") val targetTemplate: String = "",
    val description: String = "",
    @ColumnInfo(name = "use_per_track") val usePerTrack: Boolean = true,
)

@Entity(tableName = "app_preferences")
data class AppPreferenceEntity(
    @PrimaryKey val key: String,
    val value: String,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long = 0L,
)
