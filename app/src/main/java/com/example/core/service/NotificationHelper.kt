// app/src/main/java/com/example/core/service/NotificationHelper.kt
package com.example.core.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.core.call.CallActionReceiver
import com.example.core.data.prefs.AppLanguage
import com.example.ui.call.CallActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val manager: NotificationManager by lazy {
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    fun ensureChannels() {
        // Remove the legacy IMPORTANCE_LOW channel so existing installs stop showing "Connected" alerts.
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_RELAY_SERVICE) }

        val serviceChannel = NotificationChannel(
            CHANNEL_RELAY_SERVICE,
            "Background sync",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = "Silent background channel for real-time delivery"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }

        val messageSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val messageSoundAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val messagesChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            "Messages",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts with sound and vibration for new messages"
            enableVibration(true)
            setShowBadge(true)
            setSound(messageSoundUri, messageSoundAttrs)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }

        val missedChannel = NotificationChannel(
            CHANNEL_MISSED_CALLS,
            "Missed Calls & Requests",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts for missed calls and contact requests"
            enableVibration(true)
            setShowBadge(true)
        }

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val ringAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val incomingCallChannel = NotificationChannel(
            CHANNEL_INCOMING_CALLS,
            "Incoming Calls",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Full-screen alert for incoming voice calls"
            enableVibration(true)
            setSound(ringtoneUri, ringAttrs)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }

        val activeCallChannel = NotificationChannel(
            CHANNEL_ACTIVE_CALL,
            "Ongoing Calls",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Shows controls while a voice call is active"
            setShowBadge(false)
        }

        manager.createNotificationChannels(
            listOf(serviceChannel, messagesChannel, missedChannel, incomingCallChannel, activeCallChannel),
        )
    }

    fun buildServiceNotification(@Suppress("UNUSED_PARAMETER") state: WsConnectionState): Notification {
        val openIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(context, CHANNEL_RELAY_SERVICE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.app_name))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openIntent)
            .build()
    }

    fun showIncomingMessageNotification(
        peerDisplayName: String,
        peerCode: String,
        preview: String,
        unreadCount: Int = 1,
    ) {
        ensureChannels()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAVIGATE_CHAT_PEER, peerCode)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            peerCode.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(peerDisplayName)
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(preview))
            .setNumber(unreadCount.coerceAtLeast(1))
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
            .setSound(soundUri)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            manager.notify(peerCode.hashCode() + NOTIFICATION_OFFSET_MESSAGES, notification)
        }
    }

    fun cancelMessageNotification(peerCode: String) {
        manager.cancel(peerCode.hashCode() + NOTIFICATION_OFFSET_MESSAGES)
    }

    fun showMissedCallNotification(
        peerDisplayName: String,
        peerCode: String,
        reason: String,
        language: AppLanguage = AppLanguage.EN,
    ) {
        ensureChannels()
        val title = if (language == AppLanguage.FA) {
            "تماس بی‌پاسخ از $peerDisplayName"
        } else {
            "Missed call from $peerDisplayName"
        }
        val body = if (language == AppLanguage.FA) {
            val reasonText = if (reason == "offline") "آفلاین" else "بی‌پاسخ"
            "$reasonText — برای ارسال پیام صوتی لمس کنید"
        } else {
            val reasonText = if (reason == "offline") "While offline" else "No answer"
            "$reasonText — tap to send a voice message"
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAVIGATE_VOICEMAIL, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            peerCode.hashCode() + 17,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_MISSED_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            manager.notify(peerCode.hashCode() + NOTIFICATION_OFFSET_MISSED, notification)
        }
    }

    fun showContactRequestNotification(
        fromCode: String,
        language: AppLanguage = AppLanguage.EN,
    ) {
        ensureChannels()
        val title = if (language == AppLanguage.FA) "درخواست مخاطب جدید" else "New contact request"
        val body = if (language == AppLanguage.FA) {
            "$fromCode درخواست ارتباط ارسال کرده است"
        } else {
            "$fromCode wants to connect on xMessenger"
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            fromCode.hashCode() + 31,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_MISSED_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            manager.notify(fromCode.hashCode() + NOTIFICATION_OFFSET_REQUEST, notification)
        }
    }

    fun buildIncomingCallNotification(
        callId: String,
        callerDisplayName: String,
        callerCode: String,
        isVideo: Boolean = false,
        language: AppLanguage = AppLanguage.EN,
    ): Notification {
        ensureChannels()
        val fullScreenIntent = Intent(context, CallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val fullScreenPi = PendingIntent.getActivity(
            context,
            REQ_CALL_FULLSCREEN,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val answerPi = PendingIntent.getBroadcast(
            context,
            REQ_CALL_ANSWER,
            Intent(context, CallActionReceiver::class.java).apply {
                action = CallActionReceiver.ACTION_ANSWER
                putExtra(CallActionReceiver.EXTRA_CALL_ID, callId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val declinePi = PendingIntent.getBroadcast(
            context,
            REQ_CALL_DECLINE,
            Intent(context, CallActionReceiver::class.java).apply {
                action = CallActionReceiver.ACTION_DECLINE
                putExtra(CallActionReceiver.EXTRA_CALL_ID, callId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = when {
            isVideo && language == AppLanguage.FA -> "تماس تصویری ورودی"
            isVideo -> "Incoming video call"
            language == AppLanguage.FA -> "تماس صوتی ورودی"
            else -> "Incoming voice call"
        }
        val subtitle = if (callerDisplayName != callerCode) "$callerDisplayName ($callerCode)" else callerCode
        val answerLabel = if (language == AppLanguage.FA) "پاسخ" else "Answer"
        val declineLabel = if (language == AppLanguage.FA) "رد" else "Decline"

        return NotificationCompat.Builder(context, CHANNEL_INCOMING_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPi)
            .setFullScreenIntent(fullScreenPi, true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, declineLabel, declinePi)
            .addAction(android.R.drawable.ic_menu_call, answerLabel, answerPi)
            .build()
    }

    fun showIncomingCallNotification(
        callId: String,
        callerDisplayName: String,
        callerCode: String,
        isVideo: Boolean = false,
        language: AppLanguage = AppLanguage.EN,
    ) {
        val notification = buildIncomingCallNotification(callId, callerDisplayName, callerCode, isVideo, language)
        runCatching {
            manager.notify(NOTIFICATION_ID_INCOMING_CALL, notification)
        }
    }

    fun buildActiveCallNotification(
        peerDisplayName: String,
        statusLabel: String,
        language: AppLanguage = AppLanguage.EN,
    ): Notification {
        ensureChannels()
        val openCallPi = PendingIntent.getActivity(
            context,
            REQ_CALL_FULLSCREEN,
            Intent(context, CallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val hangupPi = PendingIntent.getBroadcast(
            context,
            REQ_CALL_HANGUP,
            Intent(context, CallActionReceiver::class.java).apply {
                action = CallActionReceiver.ACTION_HANGUP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val endLabel = if (language == AppLanguage.FA) "پایان تماس" else "Hang up"

        return NotificationCompat.Builder(context, CHANNEL_ACTIVE_CALL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(peerDisplayName)
            .setContentText(statusLabel)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentIntent(openCallPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, endLabel, hangupPi)
            .build()
    }

    fun dismissIncomingCallNotification() {
        manager.cancel(NOTIFICATION_ID_INCOMING_CALL)
    }

    fun dismissActiveCallNotification() {
        manager.cancel(NOTIFICATION_ID_ACTIVE_CALL)
    }

    fun cancelNotification(id: Int) {
        manager.cancel(id)
    }

    companion object {
        private const val LEGACY_CHANNEL_RELAY_SERVICE = "hamava_relay_service"
        const val CHANNEL_RELAY_SERVICE = "xmessenger_bg_silent_v2"
        const val CHANNEL_MESSAGES = "xcall_messages_v2"
        const val CHANNEL_MISSED_CALLS = "hamava_missed_calls"
        const val CHANNEL_INCOMING_CALLS = "xcall_incoming_calls_v2"
        const val CHANNEL_ACTIVE_CALL = "xcall_active_call"

        const val NOTIFICATION_ID_SERVICE = 1001
        const val NOTIFICATION_ID_INCOMING_CALL = 2001
        const val NOTIFICATION_ID_ACTIVE_CALL = 2002

        private const val NOTIFICATION_OFFSET_MESSAGES = 3000
        private const val NOTIFICATION_OFFSET_MISSED = 5000
        private const val NOTIFICATION_OFFSET_REQUEST = 7000
        private const val REQ_OPEN_APP = 100
        private const val REQ_CALL_FULLSCREEN = 201
        private const val REQ_CALL_ANSWER = 202
        private const val REQ_CALL_DECLINE = 203
        private const val REQ_CALL_HANGUP = 204

        const val EXTRA_NAVIGATE_CHAT_PEER = "extra_navigate_chat_peer"
        const val EXTRA_NAVIGATE_VOICEMAIL = "extra_navigate_voicemail"
        const val EXTRA_START_VOICE = "extra_start_voice"
    }
}
