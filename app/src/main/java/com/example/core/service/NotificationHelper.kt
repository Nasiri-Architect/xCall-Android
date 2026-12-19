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
        val serviceChannel = NotificationChannel(
            CHANNEL_RELAY_SERVICE,
            "xCall Background Connection",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps xCall ready to receive private calls and messages"
            setShowBadge(false)
        }

        val messagesChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            "Messages",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts for new private messages and voice notes"
            enableVibration(true)
        }

        val missedChannel = NotificationChannel(
            CHANNEL_MISSED_CALLS,
            "Missed Calls & Requests",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Alerts for missed calls and contact requests"
            enableVibration(true)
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
        }

        manager.createNotificationChannels(
            listOf(serviceChannel, messagesChannel, missedChannel, incomingCallChannel),
        )
    }

    fun buildServiceNotification(state: WsConnectionState): Notification {
        val statusText = when (state) {
            WsConnectionState.Connected -> "Connected"
            WsConnectionState.Connecting -> "Connecting..."
            is WsConnectionState.Reconnecting -> "Reconnecting (${state.attempt})"
            WsConnectionState.Disconnected -> "Offline"
        }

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
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openIntent)
            .build()
    }

    fun updateServiceNotification(state: WsConnectionState) {
        manager.notify(NOTIFICATION_ID_SERVICE, buildServiceNotification(state))
    }

    fun showIncomingMessageNotification(peerDisplayName: String, peerCode: String, preview: String) {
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

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(peerDisplayName)
            .setContentText(preview)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            manager.notify(peerCode.hashCode() + NOTIFICATION_OFFSET_MESSAGES, notification)
        }
    }

    fun showMissedCallNotification(peerDisplayName: String, peerCode: String, reason: String) {
        val reasonText = if (reason == "offline") "While offline" else "No answer"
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
            .setContentTitle("Missed call from $peerDisplayName")
            .setContentText("$reasonText — tap to send a voice message")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            manager.notify(peerCode.hashCode() + NOTIFICATION_OFFSET_MISSED, notification)
        }
    }

    fun showContactRequestNotification(fromCode: String) {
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
            .setContentTitle("New contact request")
            .setContentText("$fromCode wants to connect on xCall")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            manager.notify(fromCode.hashCode() + NOTIFICATION_OFFSET_REQUEST, notification)
        }
    }

    fun cancelNotification(id: Int) {
        manager.cancel(id)
    }

    companion object {
        const val CHANNEL_RELAY_SERVICE = "hamava_relay_service"
        const val CHANNEL_MESSAGES = "hamava_messages"
        const val CHANNEL_MISSED_CALLS = "hamava_missed_calls"
        const val CHANNEL_INCOMING_CALLS = "hamava_incoming_calls"

        const val NOTIFICATION_ID_SERVICE = 1001
        const val NOTIFICATION_ID_INCOMING_CALL = 2001
        const val NOTIFICATION_ID_ACTIVE_CALL = 2002

        private const val NOTIFICATION_OFFSET_MESSAGES = 3000
        private const val NOTIFICATION_OFFSET_MISSED = 5000
        private const val NOTIFICATION_OFFSET_REQUEST = 7000
        private const val REQ_OPEN_APP = 100

        const val EXTRA_NAVIGATE_CHAT_PEER = "extra_navigate_chat_peer"
        const val EXTRA_NAVIGATE_VOICEMAIL = "extra_navigate_voicemail"
    }
}
