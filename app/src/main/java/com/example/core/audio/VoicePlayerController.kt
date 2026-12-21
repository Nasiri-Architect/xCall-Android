// app/src/main/java/com/example/core/audio/VoicePlayerController.kt
package com.example.core.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class VoicePlaybackState(
    val activeKey: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val error: String? = null,
)

/**
 * Shared MediaPlayer controller supporting playback speed cycling (1x, 1.5x, 2x)
 * and live progress updates for OGG/OPUS voice clips across Chat and Voicemail screens.
 */
@Singleton
class VoicePlayerController @Inject constructor() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(VoicePlaybackState())
    val state: StateFlow<VoicePlaybackState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var progressJob: Job? = null

    fun togglePlay(key: String, file: File) {
        val current = _state.value
        if (current.activeKey == key && player != null) {
            if (current.isPlaying) {
                pause()
            } else {
                resume()
            }
            return
        }
        startNew(key, file, current.speed)
    }

    fun seekTo(key: String, positionMs: Long) {
        if (_state.value.activeKey != key) return
        val mp = player ?: return
        val target = positionMs.coerceIn(0L, _state.value.durationMs).toInt()
        runCatching {
            mp.seekTo(target)
            _state.value = _state.value.copy(positionMs = target.toLong())
        }
    }

    fun cycleSpeed(): Float {
        val next = when (_state.value.speed) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        setSpeed(next)
        return next
    }

    fun setSpeed(speed: Float) {
        _state.value = _state.value.copy(speed = speed)
        val mp = player ?: return
        runCatching {
            if (_state.value.isPlaying) {
                mp.playbackParams = PlaybackParams().setSpeed(speed)
            }
        }
    }

    fun pause() {
        runCatching { player?.pause() }
        progressJob?.cancel()
        _state.value = _state.value.copy(isPlaying = false)
    }

    private fun resume() {
        val mp = player ?: return
        runCatching {
            runCatching { mp.playbackParams = PlaybackParams().setSpeed(_state.value.speed) }
            mp.start()
            _state.value = _state.value.copy(isPlaying = true, error = null)
            startProgressLoop()
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _state.value = VoicePlaybackState(speed = _state.value.speed)
    }

    private fun startNew(key: String, file: File, speed: Float) {
        stop()
        if (!file.exists() || file.length() == 0L) {
            _state.value = _state.value.copy(error = "فایل صوتی یافت نشد")
            return
        }
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        positionMs = 0L,
                    )
                    runCatching { seekTo(0) }
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    _state.value = _state.value.copy(error = "Audio playback error")
                    true
                }
                prepare()
                if (speed != 1.0f) {
                    runCatching { playbackParams = PlaybackParams().setSpeed(speed) }
                }
                start()
            }
            player = mp
            _state.value = VoicePlaybackState(
                activeKey = key,
                isPlaying = true,
                positionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(0L),
                speed = speed,
                error = null,
            )
            startProgressLoop()
        } catch (_: Throwable) {
            stop()
            _state.value = _state.value.copy(error = "قالب فایل صوتی قابل پخش نیست")
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && _state.value.isPlaying) {
                val mp = player ?: break
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                val dur = runCatching { mp.duration.toLong() }.getOrDefault(_state.value.durationMs)
                _state.value = _state.value.copy(
                    positionMs = pos.coerceAtLeast(0L),
                    durationMs = dur.coerceAtLeast(0L),
                )
                delay(100L)
            }
        }
    }
}
