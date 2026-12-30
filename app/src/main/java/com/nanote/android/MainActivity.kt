package com.nanote.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nanote.android.ui.AppRoot
import com.nanote.android.ui.AppViewModel
import com.nanote.android.ui.i18n.NanoteLocale
import com.nanote.android.ui.theme.NanoteTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val vm: AppViewModel = viewModel()
            val settings by vm.settings.collectAsState()
            val dark = when (settings.theme) {
                com.nanote.core.model.ThemeMode.LIGHT -> false
                com.nanote.core.model.ThemeMode.DARK -> true
                com.nanote.core.model.ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            // keep the Android per-app locale in sync (system pickers, sharing)
            LaunchedEffect(settings.lang) {
                val tag = if (settings.lang == com.nanote.core.model.Lang.AR) "ar" else "en"
                try {
                    if (android.os.Build.VERSION.SDK_INT >= 33) {
                        getSystemService(android.app.LocaleManager::class.java)
                            ?.applicationLocales = android.os.LocaleList.forLanguageTags(tag)
                    }
                } catch (e: Exception) { /* best-effort */ }
            }
            NanoteTheme(settings.theme) {
                val rtl = settings.lang == com.nanote.core.model.Lang.AR
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    NanoteLocale(settings.lang) {
                        AppRoot(vm)
                    }
                }
            }
        }
    }
}
