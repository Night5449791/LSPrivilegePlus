package com.Night5449791.LSPrivilegePlus.autojail

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.Night5449791.LSPrivilegePlus.shell.ShellRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Starts the automatic exploit once the device has finished booting, provided
 * the user enabled it and Shizuku is already running. Shizuku usually starts
 * after the launcher, so a short retry window is used before giving up; the
 * app also retries when it observes the Shizuku binder later.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            return
        }
        val prefs = context.getSharedPreferences("lspplus_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean(AutoJailbreak.KEY_ENABLED, false)) return
        if (AutoJailbreak.alreadyRanThisBoot(context)) return

        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val runner = ShellRunner(appContext)
                repeat(ATTEMPTS) { attempt ->
                    val outcome = AutoJailbreak.run(
                        appContext,
                        runner,
                        onLog = { line ->
                            // Keep the last lines for the in-app log view.
                            prefs.edit()
                                .putString(AutoJailbreak.PREF_LAST_LOG, line)
                                .apply()
                        },
                    )
                    if (outcome.message != "skipped: shizuku not ready") return@launch
                    kotlinx.coroutines.delay(RETRY_DELAY_MS * (attempt + 1))
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ATTEMPTS = 6
        private const val RETRY_DELAY_MS = 20_000L
    }
}
