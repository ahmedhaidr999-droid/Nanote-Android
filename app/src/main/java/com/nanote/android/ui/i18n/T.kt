package com.nanote.android.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.nanote.core.model.Lang
import com.nanote.core.model.Settings
import kotlinx.coroutines.runBlocking

/**
 * i18n helper — mirrors the web app's useT(): t(key) + fallback registration +
 * {placeholder} formatting + RTL awareness. Language switch is instant.
 */
object T {
    val lang: androidx.compose.runtime.ProvidableCompositionLocal<Lang> = staticCompositionLocalOf { Lang.EN }
    val live: androidx.compose.runtime.ProvidableCompositionLocal<Live> = compositionLocalOf { Live(Lang.EN) }

    class Live(val lang: Lang) {
        private val extra = HashMap<String, Pair<String, String>>()

        val isRTL: Boolean get() = lang == Lang.AR
        val dir: String get() = if (isRTL) "rtl" else "ltr"

        /** t(key) — dict → extra-registered → key itself. */
        fun t(key: String): String = when (lang) {
            Lang.EN -> Strings.EN[key] ?: Strings.AR[key]?.let { null } ?: extra[key]?.first ?: key
            Lang.AR -> Strings.AR[key] ?: Strings.EN[key] ?: extra[key]?.second ?: key
        }

        /** t(key, enFallback, arFallback) — registers the fallback pair on demand (web behavior). */
        fun t(key: String, enFallback: String, arFallback: String): String {
            if (!Strings.EN.containsKey(key)) extra[key] = enFallback to arFallback
            return when (lang) {
                Lang.EN -> Strings.EN[key] ?: extra[key]?.first ?: key
                Lang.AR -> Strings.AR[key] ?: extra[key]?.second ?: key
            }
        }

        /** {placeholder} substitution (web fmt). */
        fun fmt(template: String, vararg pairs: Pair<String, Any>): String {
            var s = template
            for ((k, v) in pairs) s = s.replace("{$k}", v.toString())
            return s
        }

        fun fmtDate(ts: Long): String =
            java.text.SimpleDateFormat(if (isRTL) "d MMM yyyy" else "MMM d, yyyy", locale()).format(java.util.Date(ts))

        fun fmtTime(ts: Long): String =
            java.text.SimpleDateFormat(if (isRTL) "h:mm a" else "h:mm a", locale()).format(java.util.Date(ts))

        fun fmtDateTime(ts: Long): String =
            java.text.SimpleDateFormat(if (isRTL) "d MMM yyyy، h:mm a" else "MMM d, yyyy, h:mm a", locale()).format(java.util.Date(ts))

        private fun locale() = if (isRTL) java.util.Locale("ar") else java.util.Locale.US
    }
}

/** Provides the live T helper for the composition. */
@Composable
fun NanoteLocale(lang: Lang, content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        T.lang provides lang,
        T.live provides T.Live(lang),
    ) {
        content()
    }
}

/** Access point inside composables: `tr.t("library.title")`. */
val tr: T.Live
    @Composable get() = T.live.current
