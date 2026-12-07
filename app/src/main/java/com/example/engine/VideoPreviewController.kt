package com.example.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.CompositionPlayer
import com.example.domain.engine.TimelineEngine
import com.example.domain.model.PreviewQuality
import com.example.domain.model.Project
import com.example.media.MediaInspector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@UnstableApi
class VideoPreviewController(
    private val context: Context,
    private val mediaInspector: MediaInspector
) {
    private var compositionPlayer: CompositionPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _playerFlow = MutableStateFlow<Player?>(null)
    val playerFlow: StateFlow<Player?> = _playerFlow.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _totalDurationMs = MutableStateFlow(0L)
    val totalDurationMs: StateFlow<Long> = _totalDurationMs.asStateFlow()

    private val _previewError = MutableStateFlow<String?>(null)
    val previewError: StateFlow<String?> = _previewError.asStateFlow()

    private var currentFps: Int = 30
    private var suppressSeekCallback = false

    private val positionTicker = object : Runnable {
        override fun run() {
            val player = compositionPlayer
            if (player != null && player.isPlaying) {
                _currentPositionMs.value = player.currentPosition.coerceAtLeast(0L)
                mainHandler.postDelayed(this, 33L)
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
            mainHandler.removeCallbacks(positionTicker)
            if (isPlaying) {
                mainHandler.post(positionTicker)
            } else {
                compositionPlayer?.let {
                    _currentPositionMs.value = it.currentPosition.coerceAtLeast(0L)
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                _isPlaying.value = false
                mainHandler.removeCallbacks(positionTicker)
                compositionPlayer?.let {
                    _currentPositionMs.value = _totalDurationMs.value
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _previewError.value = error.localizedMessage ?: "Preview playback error"
            _isPlaying.value = false
        }
    }

    fun updateComposition(project: Project, previewQuality: PreviewQuality) {
        currentFps = project.frameRate.coerceIn(1, 120)
        _totalDurationMs.value = TimelineEngine.totalDurationMs(project)
        _previewError.value = null

        val result = CompositionBuilder.buildForPreview(
            context = context,
            project = project,
            previewMaxShortSide = previewQuality.maxHeightPx,
            mediaInspector = mediaInspector
        )

        val comp = result.composition
        if (comp == null) {
            releasePlayerOnly()
            if (result.missingMediaCount > 0) {
                _previewError.value = "Missing or moved source media (${result.missingMediaCount} clip(s))"
            }
            return
        }

        val resumePos = _currentPositionMs.value.coerceIn(0L, _totalDurationMs.value)
        val wasPlaying = _isPlaying.value

        // Rebuild CompositionPlayer cleanly when composition graph changes
        releasePlayerOnly()
        val player = CompositionPlayer.Builder(context.applicationContext)
            .build()
        player.addListener(playerListener)
        player.setComposition(comp)
        player.prepare()
        if (resumePos > 0L) {
            player.seekTo(resumePos)
        }
        player.playWhenReady = wasPlaying
        compositionPlayer = player
        _playerFlow.value = player
    }

    fun play() {
        val player = compositionPlayer ?: return
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0L)
        }
        player.play()
    }

    fun pause() {
        compositionPlayer?.pause()
    }

    fun togglePlayPause() {
        val player = compositionPlayer ?: return
        if (player.isPlaying) pause() else play()
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _totalDurationMs.value.coerceAtLeast(0L))
        _currentPositionMs.value = clamped
        val player = compositionPlayer ?: return
        if (!suppressSeekCallback) {
            suppressSeekCallback = true
            player.seekTo(clamped)
            suppressSeekCallback = false
        }
    }

    fun stepForwardFrame() {
        pause()
        val frameMs = (1000L / currentFps.coerceAtLeast(1)).coerceAtLeast(16L)
        seekTo(_currentPositionMs.value + frameMs)
    }

    fun stepBackwardFrame() {
        pause()
        val frameMs = (1000L / currentFps.coerceAtLeast(1)).coerceAtLeast(16L)
        seekTo(_currentPositionMs.value - frameMs)
    }

    private fun releasePlayerOnly() {
        mainHandler.removeCallbacks(positionTicker)
        compositionPlayer?.let { p ->
            p.removeListener(playerListener)
            p.release()
        }
        compositionPlayer = null
        _playerFlow.value = null
    }

    fun release() {
        releasePlayerOnly()
        _isPlaying.value = false
    }
}
