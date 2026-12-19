// app/src/main/java/com/example/core/service/BootReceiver.kt
package com.example.core.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.core.crypto.SecureIdentityStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Restarts RelayConnectionService automatically after device reboot or app update
 * when an identity has already been registered on this device.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject
    lateinit var identityStore: SecureIdentityStore

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (identityStore.isRegistered()) {
                RelayConnectionService.start(context.applicationContext)
            }
        }
    }
}
