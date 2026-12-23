package org.foonix.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        TrackEntity::class,
        TrackFtsEntity::class,
        LibraryDirEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        AutoPlaylistEntity::class,
        PlaybackStatsEntity::class,
        DspChainEntity::class,
        EncoderProfileEntity::class,
        WaveformCacheEntity::class,
        LyricsCacheEntity::class,
        ScrobbleQueueEntity::class,
        RadioFavoriteEntity::class,
        PluginStateEntity::class,
        CustomLayoutEntity::class,
        QuickTagPresetEntity::class,
        FileOpPresetEntity::class,
        RunServicePresetEntity::class,
        AppPreferenceEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(DatabaseConverters::class)
abstract class FoonixDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun libraryDirDao(): LibraryDirDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun autoPlaylistDao(): AutoPlaylistDao
    abstract fun playbackStatsDao(): PlaybackStatsDao
    abstract fun dspChainDao(): DspChainDao
    abstract fun encoderProfileDao(): EncoderProfileDao
    abstract fun waveformCacheDao(): WaveformCacheDao
    abstract fun lyricsCacheDao(): LyricsCacheDao
    abstract fun scrobbleQueueDao(): ScrobbleQueueDao
    abstract fun radioFavoriteDao(): RadioFavoriteDao
    abstract fun pluginStateDao(): PluginStateDao
    abstract fun customLayoutDao(): CustomLayoutDao
    abstract fun quickTagPresetDao(): QuickTagPresetDao
    abstract fun fileOpPresetDao(): FileOpPresetDao
    abstract fun runServicePresetDao(): RunServicePresetDao
    abstract fun appPreferenceDao(): AppPreferenceDao

    suspend fun ensureSeeded() {
        val dao = encoderProfileDao()
        if (dao.getAll().isEmpty()) {
            dao.upsertAll(DefaultSeeds.encoderProfiles)
        }
    }

    companion object {
        const val DB_NAME = "foonix.db"

        fun create(context: Context): FoonixDatabase {
            lateinit var instance: FoonixDatabase
            instance = Room.databaseBuilder(
                context.applicationContext,
                FoonixDatabase::class.java,
                DB_NAME,
            )
                .addCallback(seedCallback { instance })
                .fallbackToDestructiveMigration()
                .build()
            return instance
        }

        fun createInMemory(context: Context): FoonixDatabase {
            lateinit var instance: FoonixDatabase
            instance = Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                FoonixDatabase::class.java,
            )
                .allowMainThreadQueries()
                .addCallback(seedCallback { instance })
                .build()
            return instance
        }

        private fun seedCallback(dbProvider: () -> FoonixDatabase): Callback =
            object : Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    DefaultSeeds.encoderProfiles.forEach { p ->
                        db.execSQL(
                            """
                            INSERT OR IGNORE INTO encoder_profiles
                            (id, name, codec, container, extension, is_lossless, bitrate_kbps,
                             quality_level, sample_rate_hz, bit_depth, channels, vbr, extra_args, is_built_in)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """.trimIndent(),
                            arrayOf<Any>(
                                p.id, p.name, p.codec, p.container, p.extension,
                                if (p.isLossless) 1 else 0, p.bitrateKbps, p.qualityLevel,
                                p.sampleRateHz, p.bitDepth, p.channels,
                                if (p.vbr) 1 else 0, p.extraArgs, if (p.isBuiltIn) 1 else 0,
                            ),
                        )
                    }
                    // Ensure provider reference stays available without blocking onCreate
                    CoroutineScope(Dispatchers.IO).launch { runCatching { dbProvider() } }
                }
            }
    }
}
