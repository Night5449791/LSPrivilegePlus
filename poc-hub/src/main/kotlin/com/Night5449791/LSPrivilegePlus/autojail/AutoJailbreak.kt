package com.Night5449791.LSPrivilegePlus.autojail

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.Night5449791.LSPrivilegePlus.data.PoC
import com.Night5449791.LSPrivilegePlus.data.PocCatalog
import com.Night5449791.LSPrivilegePlus.shell.RootProbe
import com.Night5449791.LSPrivilegePlus.shell.ShellRunner
import com.Night5449791.LSPrivilegePlus.shell.ShizukuState

/**
 * Runs the single Exploit + Root preset without the UI. Used by the boot
 * receiver and by the app whenever Shizuku becomes ready.
 *
 * Guards: runs at most once per boot, requires a ready Shizuku with the
 * matching root manager, and persists a status string for the UI.
 */
object AutoJailbreak {
    const val PREF_BOOT_ID = "auto_jailbreak_boot_id"
    const val PREF_STATUS = "auto_jailbreak_status"
    const val PREF_LAST_RUN = "auto_jailbreak_last_run"
    const val PREF_LAST_LOG = "auto_jailbreak_last_log"
    const val KEY_ENABLED = "auto_jailbreak_enabled"

    data class Outcome(val ok: Boolean, val message: String)

    fun bootId(): String = runCatching {
        java.io.File("/proc/sys/kernel/random/boot_id").readText().trim()
    }.getOrDefault("")

    /** True when this boot already attempted the automatic run. */
    fun alreadyRanThisBoot(context: Context): Boolean {
        val prefs = context.getSharedPreferences("lspplus_prefs", Context.MODE_PRIVATE)
        val bootId = bootId()
        return bootId.isNotEmpty() && prefs.getString(PREF_BOOT_ID, "") == bootId
    }

    fun status(context: Context): String =
        context.getSharedPreferences("lspplus_prefs", Context.MODE_PRIVATE)
            .getString(PREF_STATUS, "")
            .orEmpty()

    private fun record(context: Context, status: String) {
        context.getSharedPreferences("lspplus_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString(PREF_BOOT_ID, bootId())
            .putString(PREF_STATUS, status)
            .putLong(PREF_LAST_RUN, System.currentTimeMillis())
            .apply()
    }

    /**
     * @param force ignore the once-per-boot guard (manual trigger from the UI).
     */
    suspend fun run(
        context: Context,
        runner: ShellRunner,
        onLog: (String) -> Unit,
        force: Boolean = false,
    ): Outcome = withContext(Dispatchers.IO) {
        if (!force && alreadyRanThisBoot(context)) {
            return@withContext Outcome(false, "skipped: already ran this boot")
        }
        if (runner.state() != ShizukuState.READY) {
            record(context, "waiting: shizuku not ready")
            return@withContext Outcome(false, "skipped: shizuku not ready")
        }
        val probe = runner.probe(
            context.getSharedPreferences("lspplus_prefs", Context.MODE_PRIVATE)
                .getString("root_manager_package", "").orEmpty().ifBlank { null },
        )
        val manager = probe.selected
        if (manager == null) {
            record(context, "failed: no root manager")
            return@withContext Outcome(false, "failed: no root manager")
        }
        if (!manager.provider.supportsKsudLateLoad) {
            record(context, "failed: ${manager.provider.id} cannot late-load")
            return@withContext Outcome(false, "failed: ${manager.provider.id} unsupported")
        }
        runner.stageManager(manager)

        val poc = PocCatalog.all.firstOrNull() ?: return@withContext Outcome(false, "no PoC")
        val preset = poc.presets.firstOrNull() ?: return@withContext Outcome(false, "no preset")
        runCatching {
            val binaryName = poc.binaryAsset.substringAfterLast('/')
            runner.installAsset(poc.binaryAsset, "${com.Night5449791.LSPrivilegePlus.data.ShellPaths.BIN_DIR}/$binaryName")
            val argv = mutableListOf("${com.Night5449791.LSPrivilegePlus.data.ShellPaths.BIN_DIR}/$binaryName")
            argv += preset.args
            val env = preset.env + mapOf("TMPDIR" to com.Night5449791.LSPrivilegePlus.data.ShellPaths.WORK_DIR)
            val code = runner.run(argv, env, timeoutMs = preset.timeoutMs, onLog = onLog)
            val ok = code == 0
            record(context, if (ok) "ok" else "exit=$code")
            Outcome(ok, if (ok) "ok" else "exit=$code")
        }.getOrElse { error ->
            record(context, "failed: ${error.message}")
            Outcome(false, "failed: ${error.message}")
        }
    }

    /** True when the manager has a daemon and can complete the handoff. */
    fun isUsable(probe: RootProbe?): Boolean =
        probe?.selected?.let { it.daemonPath != null && it.provider.supportsKsudLateLoad } == true
}
