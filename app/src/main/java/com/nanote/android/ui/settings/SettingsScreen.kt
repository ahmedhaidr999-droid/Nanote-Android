package com.nanote.android.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanote.android.ui.AppViewModel
import com.nanote.android.ui.i18n.tr
import com.nanote.core.BuildInfo
import com.nanote.core.model.C
import com.nanote.core.model.Lang
import com.nanote.core.model.LaserMode
import com.nanote.core.model.Settings
import com.nanote.core.model.ThemeMode
import com.nanote.core.model.TranslateEngine
import kotlinx.coroutines.launch

/** All settings sections — port of SettingsView (web). */
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val live = tr
    val settings by vm.settings.collectAsState()

    var confirmRestore by remember { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }

    fun patch(block: (Settings) -> Settings) {
        vm.setSettings(block)
    }

    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) confirmRestore = uri
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.goBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
            Text(tr.t("settings.title"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            // ---------------------------------------------------- appearance
            Section(tr.t("settings.appearance"))
            Text(tr.t("settings.theme"), fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                listOf(
                    ThemeMode.LIGHT to tr.t("settings.theme.light"),
                    ThemeMode.DARK to tr.t("settings.theme.dark"),
                    ThemeMode.SYSTEM to tr.t("settings.theme.system"),
                ).forEach { (m, label) ->
                    SegChip(label, settings.theme == m) { patch { it.copy(theme = m) } }
                }
            }
            Text(tr.t("settings.language"), fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                listOf(Lang.EN to tr.t("settings.lang.en"), Lang.AR to tr.t("settings.lang.ar")).forEach { (l, label) ->
                    SegChip(label, settings.lang == l) { patch { it.copy(lang = l) } }
                }
            }
            Text(tr.t("settings.defaultView"), fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                listOf("grid" to tr.t("library.view.grid"), "list" to tr.t("library.view.list")).forEach { (v, label) ->
                    SegChip(label, settings.defaultView == v) { patch { it.copy(defaultView = v) } }
                }
            }

            // ---------------------------------------------------- writing
            Section(tr.t("settings.writing"))
            Text(tr.t("settings.pressure"), fontSize = 13.sp)
            var pc by remember(settings.pressureCurve) { mutableStateOf(settings.pressureCurve.toFloat()) }
            Slider(value = pc, onValueChange = { pc = it }, onValueChangeFinished = {
                val v = pc
                patch { it.copy(pressureCurve = v.toDouble()) }
            }, valueRange = 0.4f..2.5f)
            Row {
                Text(tr.t("settings.pressure.firm"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(tr.t("settings.pressure.soft"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ToggleRow(tr.t("settings.fingerDrawing"), tr.t("settings.fingerDrawing.hint"), settings.fingerDrawing) {
                patch { it.copy(fingerDrawing = it.fingerDrawing) }
            }
            ToggleRow(tr.t("settings.stylusOnly"), tr.t("settings.stylusOnly.hint"), settings.stylusOnly) {
                patch { it.copy(stylusOnly = !it.stylusOnly) }
            }
            ToggleRow(tr.t("settings.leftHanded"), tr.t("settings.leftHanded.hint", "Moves tools to the right side.", "ينقل الأدوات إلى اليمين."), settings.leftHanded) {
                patch { it.copy(leftHanded = !it.leftHanded) }
            }
            Text(tr.t("settings.toolPosition"), fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                listOf("top", "bottom", "left", "right").forEach { p ->
                    val label = tr.t("settings.toolPosition." + p, p, when (p) { "top" -> "أعلى"; "bottom" -> "أسفل"; "left" -> "يسار"; else -> "يمين" })
                    SegChip(label, settings.toolRailPosition == p) { patch { it.copy(toolRailPosition = p) } }
                }
            }
            Text(
                tr.t("pens.hint", "Shortcuts are configured inside the editor: Pen & input sheet.", "تُضبط الاختصارات داخل المحرر: ورقة القلم والإدخال."),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp),
            )

            // ---------------------------------------------------- translation
            Section(tr.t("settings.translate"))
            Text(tr.t("settings.translate.engine"), fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                listOf(TranslateEngine.NANOTE to "Nanote", TranslateEngine.GOOGLE to "Google").forEach { (e, label) ->
                    SegChip(label, settings.translateEngine == e) { patch { it.copy(translateEngine = e) } }
                }
            }
            Text(tr.t("settings.translate.target"), fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                val targets = listOf("auto" to tr.t("settings.translate.auto", "Auto (app language)", "تلقائي (لغة التطبيق)")) +
                    com.nanote.core.model.TranslateLangs.ALL.map { it.code to it.nativeName }
                targets.forEach { (code, label) ->
                    SegChip(label, settings.translateTarget == code) { patch { it.copy(translateTarget = code) } }
                }
            }
            Text(tr.t("settings.askAi", "Ask AI", "اسأل AI"), fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                listOf("chatgpt" to "ChatGPT", "gemini" to "Gemini", "claude" to "Claude").forEach { (k, label) ->
                    SegChip(label, settings.aiService == k) { patch { it.copy(aiService = k) } }
                }
            }

            // ---------------------------------------------------- data
            Section(tr.t("settings.data"))
            Text(tr.t("settings.autosave"), fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                listOf(0L to tr.t("settings.autosave.now", "Immediately", "فورًا"), 1000L to tr.t("settings.autosave.1s", "After 1 second", "بعد ثانية"), 5000L to tr.t("settings.autosave.5s", "After 5 seconds", "بعد ٥ ثوانٍ")).forEach { (ms, label) ->
                    SegChip(label, settings.autosaveMs == ms) { patch { it.copy(autosaveMs = ms) } }
                }
            }
            val stats by produceState("", vm) {
                val notebooks = vm.db.notebookDao().count()
                val recordings = vm.db.recordingDao().count()
                val images = vm.blobs.imageCount()
                val pages = vm.db.pageDao().all().size
                value = live.fmt(
                    live.t("settings.storageSummary", "Notebooks: {nb} · Pages: {pg} · Images: {img} · Recordings: {rec}",
                           "الدفاتر: {nb} · الصفحات: {pg} · الصور: {img} · التسجيلات: {rec}"),
                    "nb" to notebooks, "pg" to pages, "img" to images, "rec" to recordings,
                )
            }
            Text(stats, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = {
                scope.launch {
                    vm.notebooksRepo.clearThumbs()
                    toast = live.t("settings.cache.cleared", "Cache cleared", "تم مسح الذاكرة المؤقتة")
                }
            }) { Text(tr.t("settings.clearThumbs", "Clear thumbnails cache", "مسح ذاكرة المصغرات")) }
            TextButton(onClick = {
                scope.launch {
                    vm.notebooksRepo.clearRasters()
                    toast = live.t("settings.cache.cleared", "Cache cleared", "تم مسح الذاكرة المؤقتة")
                }
            }) { Text(tr.t("settings.cache.clear", "Clear cached page renders", "مسح معاينات الصفحات")) }
            ToggleRow(tr.t("settings.backup.includeAudio"), tr.t("settings.backup.includeAudio.hint", "Embeds voice recordings in the backup file.", "يضمّن التسجيلات الصوتية في ملف النسخة."), settings.includeAudioInBackup) {
                patch { it.copy(includeAudioInBackup = !it.includeAudioInBackup) }
            }
            Button(onClick = {
                busy = live.t("export.backup.building", "Building backup…", "جارٍ إنشاء النسخة…")
                scope.launch {
                    try {
                        val backup = vm.backupRepo.build(settings.includeAudioInBackup).copy(
                            settings = com.nanote.core.backup.BackupCodec.settingsSnippet(settings),
                        )
                        val text = com.nanote.core.backup.BackupCodec.encode(backup)
                        val out = java.io.File(ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS), vm.backupRepo.fileName())
                        out.parentFile?.mkdirs()
                        out.writeText(text)
                        toast = live.t("settings.backup.saved", "Saved to Documents:", "حُفظت في المستندات:") + " " + out.name
                    } catch (e: Exception) {
                        toast = live.t("error.generic", "Something went wrong", "حدث خطأ")
                    } finally { busy = null }
                }
            }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Text(tr.t("settings.backup.create")) }
            Button(onClick = { restorePicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text(tr.t("settings.backup.restore"))
            }

            // ---------------------------------------------------- about
            Section(tr.t("settings.about"))
            Text(BuildInfo.APP_NAME + " " + BuildInfo.APP_VERSION, fontWeight = FontWeight.Bold)
            Text(tr.t("app.tagline"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                tr.t("settings.about.body", "100% free. No ads, no accounts, no analytics. Everything stays on your device.", "مجاني ١٠٠٪. بلا إعلانات أو حسابات أو تتبع. كل شيء يبقى على جهازك."),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            Text(
                live.t("settings.about.migrated", "Native Android port of Nanote Web ${BuildInfo.WEB_BASE_VERSION}.", "نسخة أندرويد أصلية من Nanote Web ${BuildInfo.WEB_BASE_VERSION}."),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildInfo.RELEASES_URL)))
            }) { Text(tr.t("settings.about.updates", "Check for updates", "التحقق من التحديثات")) }
            Spacer(Modifier.height(32.dp))
        }
    }

    // restore confirm
    confirmRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text(tr.t("common.confirm")) },
            text = { Text(tr.t("settings.backup.restore.confirm", "Restoring replaces your current library. Continue?", "الاستبدال سيحذف مكتبتك الحالية. هل تريد المتابعة؟")) },
            confirmButton = {
                TextButton(onClick = {
                    val u = uri
                    confirmRestore = null
                    scope.launch {
                        try {
                            val text = ctx.contentResolver.openInputStream(u)?.bufferedReader()?.readText()
                            if (text != null) {
                                val payload = com.nanote.core.backup.BackupCodec.decode(text)
                                vm.backupRepo.restore(payload)
                                toast = live.t("settings.backup.restored", "Backup restored", "تمت استعادة النسخة")
                            }
                        } catch (e: Exception) {
                            toast = live.t("settings.backup.invalid", "Invalid backup file", "ملف نسخة غير صالح")
                        }
                    }
                }) { Text(tr.t("common.yes")) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text(tr.t("common.no")) } },
        )
    }

    busy?.let { b ->
        AlertDialog(onDismissRequest = {}, title = { Text(b) }, confirmButton = {})
    }
    toast?.let { t ->
        LaunchedEffectToast(t) { toast = null }
        Surface(
            color = Color(0xE616233A),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Text(t, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
        }
    }
}

@Composable
private fun LaunchedEffectToast(msg: String, onExpire: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(msg) {
        kotlinx.coroutines.delay(2600)
        onExpire()
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 22.dp, bottom = 6.dp),
    )
}

@Composable
private fun SegChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            label, fontSize = 12.sp,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ToggleRow(label: String, hint: String, checked: Boolean, onChange: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 13.sp)
            Text(hint, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = { onChange() })
    }
}
