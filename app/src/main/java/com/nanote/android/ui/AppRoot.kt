package com.nanote.android.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanote.android.ui.editor.EditorScreen
import com.nanote.android.ui.i18n.tr
import com.nanote.android.ui.library.AppIcon
import com.nanote.android.ui.library.LibraryScreen
import com.nanote.android.ui.settings.SettingsScreen
import kotlinx.coroutines.delay

/** App root — the web Router: one of Boot/Onboarding/Library/CreateNotebook/Editor/Settings. */
@Composable
fun AppRoot(vm: AppViewModel) {
    val view by vm.view.collectAsState()

    LaunchedEffect(Unit) { vm.boot() }

    // Android system back: go back through the view stack (web goBack)
    androidx.activity.compose.BackHandler {
        when (view) {
            is UiView.Editor -> vm.exitEditor()
            UiView.Library, UiView.Boot, UiView.Onboarding -> {}
            else -> vm.goBack()
        }
    }

    when (val v = view) {
        UiView.Boot -> BootSplash()
        UiView.Onboarding -> OnboardingView(vm)
        UiView.Library -> LibraryScreen(vm)
        is UiView.CreateNotebook -> com.nanote.android.ui.create.CreateNotebookScreen(vm, v.folderId, v.tabId)
        is UiView.Editor -> EditorScreen(vm, v.notebookId)
        UiView.Settings -> SettingsScreen(vm)
    }
}

@Composable
internal fun BootSplash() {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppIcon(Modifier.size(96.dp))
        Spacer(Modifier.height(16.dp))
        Text(tr.t("app.name"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(tr.t("app.tagline"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** First-launch onboarding — 3 slides + Skip + dots + swipe. */
@Composable
internal fun OnboardingView(vm: AppViewModel) {
    var page by remember { mutableStateOf(0) }
    val total = 3

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.completeOnboarding() }) { Text(tr.t("common.skip")) }
        }
        Column(
            Modifier.weight(1f).fillMaxSize().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            OnboardingArt(page)
            Spacer(Modifier.height(28.dp))
            Text(tr.t("onb.${page + 1}.title"), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(tr.t("onb.${page + 1}.body"), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        Row(
            Modifier.fillMaxWidth().padding(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { if (page > 0) page-- }, enabled = page > 0) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                repeat(total) { i ->
                    Box(
                        Modifier
                            .padding(horizontal = 4.dp)
                            .size(if (i == page) 10.dp else 8.dp)
                            .clip(CircleShape)
                            .background(if (i == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    )
                }
            }
            TextButton(onClick = { if (page < total - 1) page++ else vm.completeOnboarding() }) {
                Text(
                    if (page < total - 1) tr.t("common.next") else tr.t("onb.start"),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun OnboardingArt(page: Int) {
    val fade by animateFloatAsState(targetValue = 1f, animationSpec = tween(400), label = "art")
    val ink = Color(0xFF16233A)
    val blue = Color(0xFF1E6FF2)
    val yellow = Color(0xFFFFD84D)
    Box(
        Modifier
            .size(200.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFFF4F7FC)),
        contentAlignment = Alignment.Center,
    ) {
        when (page) {
            0 -> {
                // pen + ink stroke on ruled paper
                Column {
                    repeat(5) { i ->
                        Box(
                            Modifier
                                .width(150.dp)
                                .height(2.dp)
                                .background(Color(0x1F5A6B85))
                                .padding(top = 26.dp * i),
                        )
                    }
                }
                androidx.compose.foundation.Canvas(Modifier.size(200.dp)) {
                    val w = size.width
                    val h = size.height
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(w * 0.18f, h * 0.68f)
                        cubicTo(w * 0.32f, h * 0.42f, w * 0.52f, h * 0.62f, w * 0.72f, h * 0.34f)
                    }
                    drawPath(path, blue, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 6f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    drawRect(yellow.copy(alpha = 0.5f), topLeft = androidx.compose.ui.geometry.Offset(w * 0.18f, h * 0.44f), size = androidx.compose.ui.geometry.Size(w * 0.34f, h * 0.09f))
                }
            }
            1 -> {
                // notebook covers over a folder
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row {
                        Box(Modifier.size(54.dp).clip(RoundedCornerShape(8.dp)).background(blue))
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(54.dp).clip(RoundedCornerShape(8.dp)).background(yellow))
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(54.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF9333EA)))
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("📁", fontSize = 56.sp)
                }
            }
            else -> {
                // document flowing into an export badge
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(width = 90.dp, height = 110.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White)
                            .padding(12.dp),
                    ) {
                        Column {
                            Box(Modifier.size(60.dp, 6.dp).background(ink.copy(alpha = 0.2f)))
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.size(60.dp, 6.dp).background(ink.copy(alpha = 0.2f)))
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.size(40.dp, 6.dp).background(blue.copy(alpha = 0.4f)))
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.size(60.dp, 6.dp).background(ink.copy(alpha = 0.2f)))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.size(44.dp).clip(CircleShape).background(blue), contentAlignment = Alignment.Center) {
                        Text("PDF", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
