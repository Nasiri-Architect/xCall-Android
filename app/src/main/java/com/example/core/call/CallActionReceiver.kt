// app/src/main/java/com/example/core/call/CallActionReceiver.kt
package com.example.core.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.ui.call.CallActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Handles Answer / Decline / Hang up actions from call notifications.
 */
@AndroidEntryPoint
class CallActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var callSessionManager: CallSessionManager

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ANSWER -> {
                val openCall = Intent(context, CallActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_AUTO_ANSWER, true)
                }
                runCatching { context.startActivity(openCall) }
                callSessionManager.answerIncomingCall()
            }
            ACTION_DECLINE -> {
                callSessionManager.declineIncomingCall()
            }
            ACTION_HANGUP -> {
                callSessionManager.hangupOrCancel()
            }
        }
    }

    companion object {
        const val ACTION_ANSWER = "com.example.xcall.ACTION_ANSWER_CALL"
        const val ACTION_DECLINE = "com.example.xcall.ACTION_DECLINE_CALL"
        const val ACTION_HANGUP = "com.example.xcall.ACTION_HANGUP_CALL"
        const val EXTRA_CALL_ID = "extra_call_id"
        const val EXTRA_AUTO_ANSWER = "extra_auto_answer"
    }
}
