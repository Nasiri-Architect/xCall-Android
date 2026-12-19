// app/src/main/java/com/example/core/audio/OggOpusRecorder.kt
package com.example.core.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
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

data class RecordedVoiceClip(
    val file: File,
    val durationMs: Long,
)

data class RecorderState(
    val isRecording: Boolean = false,
    val isLocked: Boolean = false,
    val durationMs: Long = 0L,
    val amplitude: Float = 0f,
    val error: String? = null,
)

/**
 * Native Android OGG/OPUS voice recorder using MediaRecorder.OutputFormat.OGG
 * and MediaRecorder.AudioEncoder.OPUS (supported natively on API 29+).
 */
@Singleton
class OggOpusRecorder @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(RecorderState())
    val state: StateFlow<RecorderState> = _state.asStateFlow()

    private val recordingDir: File by lazy {
        File(context.cacheDir, "voice_recordings").apply { mkdirs() }
    }

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L
    private var tickerJob: Job? = null

    fun startRecording(locked: Boolean = false): Boolean {
        if (_state.value.isRecording) return true
        releaseRecorder()

        val target = File(recordingDir, "draft_${System.currentTimeMillis()}.ogg")
        return try {
            val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            instance.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.OGG)
                setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
                setAudioSamplingRate(48_000)
                setAudioEncodingBitRate(32_000)
                setAudioChannels(1)
                setOutputFile(target.absolutePath)
                prepare()
                start()
            }
            recorder = instance
            outputFile = target
            startedAtMs = System.currentTimeMillis()
            _state.value = RecorderState(isRecording = true, isLocked = locked, durationMs = 0L, amplitude = 0f)
            startTicker()
            true
        } catch (t: Throwable) {
            target.delete()
            releaseRecorder()
            _state.value = RecorderState(isRecording = false, error = t.message ?: "recorder_start_failed")
            false
        }
    }

    fun lockRecording() {
        if (_state.value.isRecording && !_state.value.isLocked) {
            _state.value = _state.value.copy(isLocked = true)
        }
    }

    fun stopAndKeep(): RecordedVoiceClip? {
        if (!_state.value.isRecording) return null
        val file = outputFile
        val duration = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
        tickerJob?.cancel()
        tickerJob = null

        val stoppedCleanly = try {
            recorder?.stop()
            true
        } catch (_: Throwable) {
            false
        } finally {
            releaseRecorder()
            outputFile = null
            _state.value = RecorderState()
        }

        if (!stoppedCleanly || file == null || !file.exists() || file.length() == 0L || duration < MIN_DURATION_MS) {
            file?.delete()
            return null
        }
        return RecordedVoiceClip(file = file, durationMs = duration)
    }

    fun cancelRecording() {
        tickerJob?.cancel()
        tickerJob = null
        runCatching { recorder?.stop() }
        releaseRecorder()
        outputFile?.delete()
        outputFile = null
        _state.value = RecorderState()
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && _state.value.isRecording) {
                val elapsed = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
                val normalizedAmp = runCatching {
                    ((recorder?.maxAmplitude ?: 0) / 32767f).coerceIn(0f, 1f)
                }.getOrDefault(0f)
                _state.value = _state.value.copy(durationMs = elapsed, amplitude = normalizedAmp)
                if (elapsed >= MAX_DURATION_MS) {
                    break
                }
                delay(100L)
            }
        }
    }

    private fun releaseRecorder() {
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
    }

    companion object {
        const val MIN_DURATION_MS = 350L
        const val MAX_DURATION_MS = 5 * 60 * 1000L
    }
}
