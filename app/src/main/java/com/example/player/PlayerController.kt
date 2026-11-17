package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.R
import com.example.domain.model.PlayerState
import com.example.domain.model.Song
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

interface PlayerController {
    val playerState: StateFlow<PlayerState>
    fun connect()
    fun play(song: Song, queue: List<Song>)
    fun playNext(song: Song)
    fun addToQueue(song: Song)
    fun pause()
    fun resume()
    fun togglePlayPause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
    fun stop()
    fun refreshPosition()
    fun clearError()
    fun release()
}

class Media3PlayerController(
    context: Context
) : PlayerController {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = ContextCompat.getMainExecutor(appContext)

    private val _playerState = MutableStateFlow(PlayerState())
    override val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingAction: ((MediaController) -> Unit)? = null
    private var activeQueue: List<Song> = emptyList()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncStateFromController()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncStateFromController()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncStateFromController()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            syncStateFromController()
        }

        override fun onPlayerError(error: PlaybackException) {
            val controller = mediaController
            val currentSong = resolveCurrentSong(controller)
            val failedTitle = currentSong?.title
                ?: controller?.currentMediaItem?.mediaMetadata?.title?.toString()
                ?: "track"
            val hasNext = (controller?.hasNextMediaItem() == true) &&
                ((controller.mediaItemCount) > 1)
            val message = if (hasNext) {
                appContext.getString(R.string.playback_error_skip, failedTitle)
            } else {
                appContext.getString(R.string.playback_error_generic, failedTitle)
            }
            _playerState.update { it.copy(errorMessage = message, isBuffering = false) }
            syncStateFromController()
        }
    }

    override fun connect() {
        runOnMainThread {
            if (mediaController != null || controllerFuture != null) return@runOnMainThread
            val sessionToken = SessionToken(
                appContext,
                ComponentName(appContext, PlaybackService::class.java)
            )
            val future = MediaController.Builder(appContext, sessionToken)
                .setListener(object : MediaController.Listener {
                    override fun onDisconnected(controller: MediaController) {
                        mediaController = null
                        controllerFuture = null
                    }
                })
                .buildAsync()
            controllerFuture = future
            future.addListener(
                {
                    runCatching { future.get() }
                        .onSuccess { controller ->
                            mediaController = controller
                            controller.addListener(playerListener)
                            val action = pendingAction
                            pendingAction = null
                            if (action != null) {
                                action(controller)
                            } else {
                                syncStateFromController()
                            }
                        }
                        .onFailure {
                            controllerFuture = null
                            pendingAction = null
                        }
                },
                mainExecutor
            )
        }
    }

    override fun play(song: Song, queue: List<Song>) {
        val effectiveQueue = if (queue.any { it.id == song.id }) {
            queue
        } else {
            listOf(song) + queue
        }
        val startIndex = effectiveQueue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)

        executeWhenConnected { controller ->
            activeQueue = effectiveQueue
            val mediaItems = effectiveQueue.map { it.toMediaItem() }
            controller.setMediaItems(mediaItems, startIndex, 0L)
            controller.prepare()
            controller.play()

            _playerState.update {
                it.copy(
                    currentSong = song,
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = song.durationMs,
                    isBuffering = true,
                    queue = effectiveQueue,
                    errorMessage = null
                )
            }
        }
    }

    override fun playNext(song: Song) {
        executeWhenConnected { controller ->
            if (controller.mediaItemCount == 0 || activeQueue.isEmpty()) {
                play(song, listOf(song))
                return@executeWhenConnected
            }
            val currentIndex = controller.currentMediaItemIndex
                .coerceIn(0, (controller.mediaItemCount - 1).coerceAtLeast(0))
            val insertIndex = (currentIndex + 1).coerceIn(0, controller.mediaItemCount)
            val updatedQueue = activeQueue.toMutableList().apply {
                add(insertIndex.coerceIn(0, size), song)
            }
            activeQueue = updatedQueue
            controller.addMediaItem(insertIndex, song.toMediaItem())
            _playerState.update { it.copy(queue = updatedQueue) }
        }
    }

    override fun addToQueue(song: Song) {
        executeWhenConnected { controller ->
            if (controller.mediaItemCount == 0 || activeQueue.isEmpty()) {
                play(song, listOf(song))
                return@executeWhenConnected
            }
            val updatedQueue = activeQueue + song
            activeQueue = updatedQueue
            controller.addMediaItem(song.toMediaItem())
            _playerState.update { it.copy(queue = updatedQueue) }
        }
    }

    override fun pause() {
        runOnMainThread {
            mediaController?.pause()
        }
    }

    override fun resume() {
        executeWhenConnected { controller ->
            if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                controller.prepare()
            } else if (controller.playbackState == Player.STATE_ENDED && controller.mediaItemCount > 0) {
                controller.seekTo(0L)
            }
            controller.play()
        }
    }

    override fun togglePlayPause() {
        runOnMainThread {
            val controller = mediaController
            if (controller == null) {
                pendingAction = { readyController ->
                    if (readyController.isPlaying) readyController.pause() else readyController.play()
                }
                connect()
                return@runOnMainThread
            }
            if (controller.isPlaying) {
                controller.pause()
            } else {
                if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                    controller.prepare()
                } else if (controller.playbackState == Player.STATE_ENDED && controller.mediaItemCount > 0) {
                    controller.seekTo(0L)
                }
                controller.play()
            }
        }
    }

    override fun next() {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            if (controller.hasNextMediaItem()) {
                controller.seekToNextMediaItem()
                controller.prepare()
                controller.play()
            }
        }
    }

    override fun previous() {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            controller.seekToPrevious()
        }
    }

    override fun seekTo(positionMs: Long) {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            val clamped = positionMs.coerceAtLeast(0L)
            controller.seekTo(clamped)
            _playerState.update { it.copy(positionMs = clamped) }
        }
    }

    override fun stop() {
        runOnMainThread {
            pendingAction = null
            activeQueue = emptyList()
            mediaController?.let { controller ->
                controller.stop()
                controller.clearMediaItems()
            }
            _playerState.value = PlayerState()
        }
    }

    override fun refreshPosition() {
        runOnMainThread {
            val controller = mediaController ?: return@runOnMainThread
            if (controller.mediaItemCount == 0) return@runOnMainThread
            val currentPos = controller.currentPosition.coerceAtLeast(0L)
            val controllerDuration = controller.duration.takeIf { it > 0L }
            _playerState.update { state ->
                state.copy(
                    positionMs = currentPos,
                    durationMs = controllerDuration ?: state.durationMs
                )
            }
        }
    }

    override fun clearError() {
        _playerState.update { it.copy(errorMessage = null) }
    }

    override fun release() {
        runOnMainThread {
            pendingAction = null
            mediaController?.removeListener(playerListener)
            mediaController = null
            controllerFuture?.let { MediaController.releaseFuture(it) }
            controllerFuture = null
        }
    }

    private fun executeWhenConnected(action: (MediaController) -> Unit) {
        runOnMainThread {
            val controller = mediaController
            if (controller != null) {
                action(controller)
            } else {
                pendingAction = action
                connect()
            }
        }
    }

    private fun syncStateFromController() {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) {
            _playerState.update { state ->
                PlayerState(errorMessage = state.errorMessage)
            }
            return
        }

        val currentSong = resolveCurrentSong(controller)
        val queue = if (activeQueue.isNotEmpty()) {
            activeQueue
        } else {
            buildQueueFromController(controller)
        }
        val controllerDuration = controller.duration.takeIf { it > 0L }
            ?: currentSong?.durationMs
            ?: 0L
        val currentPos = controller.currentPosition.coerceAtLeast(0L)

        _playerState.update { state ->
            state.copy(
                currentSong = currentSong,
                isPlaying = controller.isPlaying,
                positionMs = currentPos,
                durationMs = controllerDuration,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                queue = queue
            )
        }
    }

    private fun resolveCurrentSong(controller: MediaController?): Song? {
        if (controller == null || controller.mediaItemCount == 0) return null
        val index = controller.currentMediaItemIndex
        val mediaId = controller.currentMediaItem?.mediaId?.toLongOrNull()

        if (index in activeQueue.indices) {
            val candidate = activeQueue[index]
            if (mediaId == null || candidate.id == mediaId) {
                return candidate
            }
        }
        if (mediaId != null) {
            activeQueue.firstOrNull { it.id == mediaId }?.let { return it }
        }
        return controller.currentMediaItem?.toSongFallback()
    }

    private fun buildQueueFromController(controller: MediaController): List<Song> {
        val items = mutableListOf<Song>()
        for (i in 0 until controller.mediaItemCount) {
            controller.getMediaItemAt(i).toSongFallback()?.let { items.add(it) }
        }
        return items
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}

private fun Song.toMediaItem(): MediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setIsPlayable(true)
        .setIsBrowsable(false)

    albumArtUri?.let { art ->
        metadataBuilder.setArtworkUri(Uri.parse(art))
    }

    return MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(Uri.parse(contentUri))
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

private fun MediaItem.toSongFallback(): Song? {
    val songId = mediaId.toLongOrNull() ?: return null
    val meta = mediaMetadata
    return Song(
        id = songId,
        title = meta.title?.toString() ?: "Track #$songId",
        artist = meta.artist?.toString() ?: "Unknown Artist",
        album = meta.albumTitle?.toString() ?: "Unknown Album",
        durationMs = 0L,
        albumArtUri = meta.artworkUri?.toString(),
        contentUri = localConfiguration?.uri?.toString().orEmpty()
    )
}
