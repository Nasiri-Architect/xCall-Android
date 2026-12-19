// app/src/main/java/com/example/core/call/CallAudioManager.kt
package com.example.core.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates Android audio routing, audio focus, speakerphone/earpiece selection,
 * microphone mute state, and incoming call ringtone/vibration feedback.
 */
@Singleton
class CallAudioManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val audioManager: AudioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private var previousAudioMode: Int? = null
    private var previousMicMuted: Boolean? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var activeRingtone: Ringtone? = null
    private var isInCallSession: Boolean = false

    fun enterCallAudioMode(speakerOn: Boolean) {
        stopRinging()
        if (!isInCallSession) {
            previousAudioMode = audioManager.mode
            previousMicMuted = audioManager.isMicrophoneMute
            isInCallSession = true
        }
        requestCallAudioFocus()
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isMicrophoneMute = false
        }
        setSpeakerphone(speakerOn)
    }

    fun setSpeakerphone(enabled: Boolean) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetTypes = if (enabled) {
                    listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
                } else {
                    listOf(
                        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                        AudioDeviceInfo.TYPE_BLE_HEADSET,
                        AudioDeviceInfo.TYPE_WIRED_HEADSET,
                        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                    )
                }
                val available = audioManager.availableCommunicationDevices
                val chosen = targetTypes.firstNotNullOfOrNull { type ->
                    available.firstOrNull { it.type == type }
                }
                if (chosen != null) {
                    audioManager.setCommunicationDevice(chosen)
                } else {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = enabled
            }
        }
    }

    fun setMicrophoneMute(muted: Boolean) {
        runCatching {
            audioManager.isMicrophoneMute = muted
        }
    }

    fun startIncomingRinging() {
        stopRinging()
        runCatching {
            val ringUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val ringtone = RingtoneManager.getRingtone(context, ringUri)
            ringtone?.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone?.isLooping = true
            }
            ringtone?.play()
            activeRingtone = ringtone
        }
        runCatching {
            val pattern = longArrayOf(0L, 900L, 900L)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }

    fun stopRinging() {
        runCatching {
            activeRingtone?.stop()
        }
        activeRingtone = null
        runCatching {
            vibrator?.cancel()
        }
    }

    fun releaseCallAudio() {
        stopRinging()
        if (!isInCallSession) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
            }
            previousMicMuted?.let { audioManager.isMicrophoneMute = it }
            previousAudioMode?.let { audioManager.mode = it }
        }
        abandonCallAudioFocus()
        previousAudioMode = null
        previousMicMuted = null
        isInCallSession = false
    }

    private fun requestCallAudioFocus() {
        if (audioFocusRequest != null) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { }
            .build()
        val granted = runCatching {
            audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }.getOrDefault(false)
        if (granted) {
            audioFocusRequest = request
        }
    }

    private fun abandonCallAudioFocus() {
        val request = audioFocusRequest ?: return
        runCatching {
            audioManager.abandonAudioFocusRequest(request)
        }
        audioFocusRequest = null
    }
}
