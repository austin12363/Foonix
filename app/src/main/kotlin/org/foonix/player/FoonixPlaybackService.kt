package org.foonix.player

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.foonix.core.engine.PlaybackController
import org.foonix.core.model.PlaybackMode
import org.foonix.core.model.PlaybackStatus
import org.foonix.core.model.Track

/**
 * Media3 [MediaLibraryService] wrapping our native C++ Oboe/DSP [PlaybackController]
 * via a [SimpleBasePlayer] subclass so lockscreen, Bluetooth/AVRCP, Android Auto,
 * Wear OS, and media notifications work natively without ExoPlayer owning audio output.
 */
@OptIn(UnstableApi::class)
class FoonixPlaybackService : MediaLibraryService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var player: FoonixSimpleBasePlayer? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var resumeAfterTransientFocusLoss = false
    private var cachedLibraryTracks: List<Track> = emptyList()
    private val artworkUriCache = java.util.concurrent.ConcurrentHashMap<String, Uri>()

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                container.playbackController.pause()
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        val controller = container.playbackController
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeAfterTransientFocusLoss = false
                controller.pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                resumeAfterTransientFocusLoss = (controller.state.value.status == PlaybackStatus.PLAYING)
                controller.pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                controller.setVolume(controller.state.value.volume * 0.35f)
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (resumeAfterTransientFocusLoss) {
                    resumeAfterTransientFocusLoss = false
                    controller.play()
                }
            }
        }
    }

    private val container: FoonixAppContainer
        get() = (application as FoonixApplication).container

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        val controller = container.playbackController
        val basePlayer = FoonixSimpleBasePlayer(controller) { track -> artworkUriCache[track.uniqueKey] }
        player = basePlayer

        container.audioFocusHandler = { wantFocus ->
            if (wantFocus) requestPlatformAudioFocus() else {
                abandonPlatformAudioFocus()
                true
            }
        }

        ContextCompat.registerReceiver(
            this,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        mediaLibrarySession = MediaLibrarySession.Builder(this, basePlayer, FoonixLibraryCallback())
            .setSessionActivity(sessionActivity)
            .build()

        // Push state updates & keep library snapshot + artwork cache fresh for Android Auto / lockscreen
        serviceScope.launch {
            controller.state.collect { st ->
                val tr = st.currentTrack
                if (tr != null && !artworkUriCache.containsKey(tr.uniqueKey)) {
                    serviceScope.launch(Dispatchers.IO) {
                        container.coverArtRepository.getCoverArtFile(tr)?.let { file ->
                            artworkUriCache[tr.uniqueKey] = Uri.fromFile(file)
                            basePlayer.notifyStateChanged()
                        }
                    }
                }
                basePlayer.notifyStateChanged()
            }
        }
        serviceScope.launch {
            controller.playlist.collect { basePlayer.notifyStateChanged() }
        }
        serviceScope.launch(Dispatchers.IO) {
            container.trackRepository.observeAllTracks().collect { list ->
                cachedLibraryTracks = list
            }
        }
    }

    private fun requestPlatformAudioFocus(): Boolean {
        val am = audioManager ?: return true
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                PlatformAudioAttributes.Builder()
                    .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
                    .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build()
        focusRequest = req
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonPlatformAudioFocus() {
        val am = audioManager ?: return
        focusRequest?.let { am.abandonAudioFocusRequest(it) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val status = container.playbackController.state.value.status
        if (status != PlaybackStatus.PLAYING) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(noisyReceiver) }
        abandonPlatformAudioFocus()
        container.audioFocusHandler = null
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        player?.release()
        player = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private inner class FoonixLibraryCallback : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = MediaItem.Builder()
                .setMediaId(ROOT_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(getString(R.string.app_name))
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build(),
                )
                .build()
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val items = when (parentId) {
                ROOT_ID -> listOf(
                    folderItem(NODE_TRACKS, getString(R.string.nav_library)),
                    folderItem(NODE_QUEUE, getString(R.string.nav_queue)),
                )
                NODE_TRACKS -> {
                    val from = (page * pageSize).coerceAtLeast(0)
                    val to = (from + pageSize).coerceAtMost(cachedLibraryTracks.size)
                    if (from < to) cachedLibraryTracks.subList(from, to).map { trackToMediaItem(it, artworkUriCache[it.uniqueKey]) }
                    else emptyList()
                }
                NODE_QUEUE -> container.playbackController.playlist.value.map { trackToMediaItem(it, artworkUriCache[it.uniqueKey]) }
                else -> emptyList()
            }
            return Futures.immediateFuture(
                LibraryResult.ofItemList(ImmutableList.copyOf(items), params),
            )
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val match = container.playbackController.playlist.value.firstOrNull { it.uniqueKey == mediaId }
                ?: cachedLibraryTracks.firstOrNull { it.uniqueKey == mediaId }
                ?: return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
            return Futures.immediateFuture(LibraryResult.ofItem(trackToMediaItem(match, artworkUriCache[match.uniqueKey]), null))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            return Futures.immediateFuture(mediaItems)
        }

        private fun folderItem(id: String, title: String): MediaItem =
            MediaItem.Builder()
                .setMediaId(id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build(),
                )
                .build()
    }

    private class FoonixSimpleBasePlayer(
        private val controller: PlaybackController,
        private val artworkProvider: (Track) -> Uri? = { null },
    ) : SimpleBasePlayer(Looper.getMainLooper()) {

        private val mainHandler = Handler(Looper.getMainLooper())

        fun notifyStateChanged() {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                invalidateState()
            } else {
                mainHandler.post { invalidateState() }
            }
        }

        override fun getState(): State {
            val pb = controller.state.value
            val tracks = controller.playlist.value
            val hasTrack = pb.currentTrack != null || tracks.isNotEmpty()
            val isPlaying = pb.status == PlaybackStatus.PLAYING

            val mediaItemDataList = if (tracks.isNotEmpty()) {
                tracks.map { track -> trackToMediaItemData(track) }
            } else {
                pb.currentTrack?.let { listOf(trackToMediaItemData(it)) }.orEmpty()
            }

            val currentIndex = when {
                mediaItemDataList.isEmpty() -> C.INDEX_UNSET
                pb.playlistIndex in mediaItemDataList.indices -> pb.playlistIndex
                else -> 0
            }

            val playerState = when (pb.status) {
                PlaybackStatus.BUFFERING -> Player.STATE_BUFFERING
                PlaybackStatus.PLAYING, PlaybackStatus.PAUSED -> Player.STATE_READY
                PlaybackStatus.STOPPED, PlaybackStatus.ERROR ->
                    if (hasTrack) Player.STATE_READY else Player.STATE_IDLE
            }

            val commands = Player.Commands.Builder()
                .addAll(
                    Player.COMMAND_PLAY_PAUSE,
                    Player.COMMAND_STOP,
                    Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                    Player.COMMAND_SET_REPEAT_MODE,
                    Player.COMMAND_SET_SHUFFLE_MODE,
                    Player.COMMAND_SET_VOLUME,
                    Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_GET_TIMELINE,
                    Player.COMMAND_GET_METADATA,
                )
                .build()

            val repeatMode = when (pb.playbackMode) {
                PlaybackMode.REPEAT_TRACK -> Player.REPEAT_MODE_ONE
                PlaybackMode.REPEAT_PLAYLIST, PlaybackMode.REPEAT_ALBUM -> Player.REPEAT_MODE_ALL
                else -> Player.REPEAT_MODE_OFF
            }
            val shuffleEnabled = pb.playbackMode == PlaybackMode.SHUFFLE_TRACKS ||
                pb.playbackMode == PlaybackMode.SHUFFLE_ALBUMS ||
                pb.playbackMode == PlaybackMode.RANDOM

            return State.Builder()
                .setAvailableCommands(commands)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setPlayWhenReady(isPlaying, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                .setPlaybackState(playerState)
                .setVolume(if (pb.isMuted) 0f else pb.volume)
                .setRepeatMode(repeatMode)
                .setShuffleModeEnabled(shuffleEnabled)
                .setPlaylist(mediaItemDataList)
                .setCurrentMediaItemIndex(currentIndex)
                .setContentPositionMs { controller.state.value.positionMs.coerceAtLeast(0L) }
                .build()
        }

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            if (playWhenReady) controller.play() else controller.pause()
            notifyStateChanged()
            return Futures.immediateVoidFuture()
        }

        override fun handleStop(): ListenableFuture<*> {
            controller.stop()
            notifyStateChanged()
            return Futures.immediateVoidFuture()
        }

        override fun handleSeek(
            mediaItemIndex: Int,
            positionMs: Long,
            seekCommand: Int,
        ): ListenableFuture<*> {
            when (seekCommand) {
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                -> controller.next()
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                -> controller.previous()
                Player.COMMAND_SEEK_TO_MEDIA_ITEM -> {
                    if (mediaItemIndex in controller.playlist.value.indices) {
                        controller.playTrackAt(mediaItemIndex, autoPlay = true)
                    }
                    if (positionMs != C.TIME_UNSET && positionMs > 0L) {
                        controller.seekTo(positionMs)
                    }
                }
                else -> {
                    val target = if (positionMs == C.TIME_UNSET) 0L else positionMs
                    controller.seekTo(target)
                }
            }
            notifyStateChanged()
            return Futures.immediateVoidFuture()
        }

        override fun handleSetVolume(volume: Float): ListenableFuture<*> {
            controller.setVolume(volume)
            notifyStateChanged()
            return Futures.immediateVoidFuture()
        }

        override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
            val mode = when (repeatMode) {
                Player.REPEAT_MODE_ONE -> PlaybackMode.REPEAT_TRACK
                Player.REPEAT_MODE_ALL -> PlaybackMode.REPEAT_PLAYLIST
                else -> PlaybackMode.DEFAULT
            }
            controller.setPlaybackMode(mode)
            notifyStateChanged()
            return Futures.immediateVoidFuture()
        }

        override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> {
            val next = if (shuffleModeEnabled) PlaybackMode.SHUFFLE_TRACKS else PlaybackMode.DEFAULT
            controller.setPlaybackMode(next)
            notifyStateChanged()
            return Futures.immediateVoidFuture()
        }

        private fun trackToMediaItemData(track: Track): MediaItemData {
            val durUs = if (track.durationMs > 0L) track.durationMs * 1000L else C.TIME_UNSET
            return MediaItemData.Builder(track.uniqueKey)
                .setMediaItem(trackToMediaItem(track, artworkProvider(track)))
                .setDurationUs(durUs)
                .setIsSeekable(true)
                .build()
        }
    }

    companion object {
        const val ROOT_ID = "foonix_root"
        const val NODE_TRACKS = "foonix_tracks"
        const val NODE_QUEUE = "foonix_queue"

        fun trackToMediaItem(track: Track, artworkUri: Uri? = null): MediaItem {
            val meta = MediaMetadata.Builder()
                .setTitle(track.title.ifBlank { track.fileName })
                .setArtist(track.artistDisplay)
                .setAlbumTitle(track.album)
                .setAlbumArtist(track.effectiveAlbumArtist)
                .setTrackNumber(track.trackNumber.toIntOrNull())
                .setDiscNumber(track.discNumber.toIntOrNull())
                .setReleaseYear(track.year.takeIf { it > 0 })
                .setArtworkUri(artworkUri)
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .build()
            val uri = if (track.path.contains("://")) Uri.parse(track.path) else Uri.parse("file://${track.path}")
            return MediaItem.Builder()
                .setMediaId(track.uniqueKey)
                .setUri(uri)
                .setMediaMetadata(meta)
                .build()
        }
    }
}
