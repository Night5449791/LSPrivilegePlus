package com.Night5449791.LSPrivilegePlus

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Night5449791.LSPrivilegePlus.shell.ShizukuState
import com.Night5449791.LSPrivilegePlus.ui.PocHubApp
import com.Night5449791.LSPrivilegePlus.ui.PocHubViewModel
import com.Night5449791.LSPrivilegePlus.ui.theme.PocHubTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val vm: PocHubViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        val tag = newBase.getSharedPreferences("lspplus_prefs", MODE_PRIVATE)
            .getString(KEY_LOCALE, "").orEmpty()
        val context = if (tag.isEmpty()) {
            newBase
        } else {
            val config = Configuration(newBase.resources.configuration)
            config.setLocale(Locale.forLanguageTag(tag))
            newBase.createConfigurationContext(config)
        }
        super.attachBaseContext(context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = prefs()
        setContent {
            val uiState by vm.state.collectAsStateWithLifecycle()
            var languageTag by remember { mutableStateOf(prefs.getString(KEY_LOCALE, "").orEmpty()) }
            PocHubTheme {
                PocHubApp(
                    state = uiState,
                    onRefresh = vm::refresh,
                    onRequestPermission = {
                        if (uiState.shizuku == ShizukuState.NOT_RUNNING) {
                            packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                                ?.let { startActivity(it) }
                        } else {
                            vm.requestPermission()
                        }
                    },
                    onRun = { poc, preset -> vm.run(poc, preset) },
                    onCopyLogs = { text ->
                        getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("pochub-log", text))
                    },
                    onSelectManager = vm::selectManager,
                    onCheckUpdate = { vm.checkForUpdate(manual = true) },
                    onOpenUpdate = vm::openUpdate,
                    onAutoJailChanged = vm::setAutoJailEnabled,
                    languageTag = languageTag,
                    onLanguageSelected = { tag ->
                        prefs.edit().putString(KEY_LOCALE, tag).apply()
                        languageTag = tag
                        recreate()
                    },
                )
            }
        }
        setupSystemBars()
    }

    override fun onResume() {
        super.onResume()
        vm.refresh()
    }

    private fun prefs(): SharedPreferences = getSharedPreferences("lspplus_prefs", MODE_PRIVATE)

    /** Identical to app/ui/MainActivity.kt setupSystemBars(). */
    private fun setupSystemBars() {
        val controller = window.decorView.windowInsetsController ?: return
        val light = if (resources.getBoolean(R.bool.window_light_status_bar)) {
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
        } else {
            0
        }
        val navigation = if (resources.getBoolean(R.bool.window_light_navigation_bar)) {
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        } else {
            0
        }
        controller.setSystemBarsAppearance(
            light or navigation,
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
        )
    }

    companion object {
        private const val KEY_LOCALE = "locale"
    }
}
