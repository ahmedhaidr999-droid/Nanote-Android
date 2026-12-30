package com.nanote.android.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nanote.android.ui.i18n.tr
import com.nanote.core.model.C
import com.nanote.core.model.Covers
import com.nanote.core.model.FolderRow
import com.nanote.core.model.NotebookRow
import com.nanote.android.ui.i18n.T
import com.nanote.core.model.Lang

/** App icon — blue gradient rounded square with the white N monogram (web AppIcon). */
@Composable
fun AppIcon(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 28))
            .background(Brush.linearGradient(listOf(Color(0xFF2B7BFF), Color(0xFF1E6FF2), Color(0xFF0D47C4)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "N",
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = 20.sp,
        )
    }
}

private fun parse(hex: String): Color = Color(android.graphics.Color.parseColor(hex))

/** Renders one of the 12 built-in notebook covers (+ custom image). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotebookCover(
    coverId: String,
    title: String?,
    custom: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val def = Covers.of(coverId)
    Box(modifier = modifier.clip(RoundedCornerShape(10.dp))) {
        if (custom != null) {
            androidx.compose.foundation.Image(
                bitmap = custom,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        } else when (def.type) {
            "flat" -> Box(Modifier.fillMaxSize().background(parse(def.colors[0])))
            "pattern" -> Box(Modifier.fillMaxSize().background(Brush.linearGradient(def.colors.map { parse(it) })))
            else -> {
                val c0 = parse(def.colors[0])
                val c1 = parse(def.colors[def.colors.size - 1])
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(c0, c1))))
            }
        }
        // spine on the start edge (7%)
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x22000000))
        )
        // "N" watermark on nanote-blue only
        if (coverId == "nanote-blue" && custom == null) {
            Text(
                "N",
                color = Color(0x33FFFFFF),
                fontWeight = FontWeight.Black,
                fontSize = 64.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        if (title != null) {
            Text(
                title,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
            )
        }
    }
}

/** Grid/preview notebook card with cover, page count, PDF badge, favorite + menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotebookCard(
    nb: NotebookRow,
    pageCount: Int?,
    isPdf: Boolean,
    selected: Boolean,
    selecting: Boolean,
    customCover: ImageBitmap?,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAction: (NotebookAction) -> Unit,
    onLongPress: () -> Unit,
    showDate: Boolean,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(0.75f).padding(6.dp)) {
                NotebookCover(
                    coverId = nb.coverId,
                    title = null,
                    custom = customCover,
                    modifier = Modifier.fillMaxSize(),
                )
                if (pageCount != null) {
                    Surface(
                        color = Color(0x88000000),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.align(Alignment.BottomStart).padding(4.dp),
                    ) {
                        Text(
                            "${pageCount}${' '}${T.live.current.t("library.pages")}",
                            color = Color.White,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (isPdf) {
                    Surface(
                        color = MaterialTheme.colorScheme.error,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                    ) {
                        Text(
                            "PDF",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.align(Alignment.TopEnd).size(32.dp),
                ) {
                    Icon(
                        if (nb.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = null,
                        tint = if (nb.isFavorite) Color(0xFFFF9F1C) else Color(0x99FFFFFF),
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (selecting) {
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color(0x66000000))
                            .border(2.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Row(
                Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        nb.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (showDate) {
                        Text(
                            tr.fmtDate(nb.lastOpenedAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.MoreVert, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    NotebookCardMenu(nb, expanded = menuOpen, onAction = onAction, onDismiss = { menuOpen = false })
                }
            }
        }
    }
}

/** Notebook menu actions dispatched by the screen. */
enum class NotebookAction { OPEN, RENAME, DUPLICATE, MOVE, FAVORITE, TAGS, EXPORT_PDF, TRASH }

/** Context menu of a notebook card (web NotebookMenu). */
@Composable
fun NotebookCardMenu(nb: NotebookRow, expanded: Boolean, onAction: (NotebookAction) -> Unit, onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text(tr.t("common.open")) }, onClick = { onDismiss(); onAction(NotebookAction.OPEN) })
        DropdownMenuItem(text = { Text(tr.t("common.rename")) }, onClick = { onDismiss(); onAction(NotebookAction.RENAME) })
        DropdownMenuItem(text = { Text(tr.t("common.duplicate")) }, onClick = { onDismiss(); onAction(NotebookAction.DUPLICATE) })
        DropdownMenuItem(text = { Text(tr.t("library.moveTo.folder")) }, onClick = { onDismiss(); onAction(NotebookAction.MOVE) })
        DropdownMenuItem(
            text = { Text(tr.t(if (nb.isFavorite) "library.unfavorite" else "library.favorite")) },
            onClick = { onDismiss(); onAction(NotebookAction.FAVORITE) },
        )
        DropdownMenuItem(text = { Text(tr.t("library.tags")) }, onClick = { onDismiss(); onAction(NotebookAction.TAGS) })
        DropdownMenuItem(text = { Text(tr.t("library.context.exportPdf")) }, onClick = { onDismiss(); onAction(NotebookAction.EXPORT_PDF) })
        DropdownMenuItem(text = { Text(tr.t("library.context.delete")) }, onClick = { onDismiss(); onAction(NotebookAction.TRASH) })
    }
}

@Composable
internal fun MenuRow(key: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(tr.t(key)) },
        onClick = onClick,
    )
}

/** Folder card (grid/row/compact variants). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderCard(
    folder: FolderRow,
    notebookCount: Int,
    subfolderCount: Int,
    variant: String,
    selected: Boolean,
    selecting: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    onLongPress: () -> Unit,
) {
    val tint = Color(android.graphics.Color.parseColor(folder.colorHex + "1F"))
    if (variant == "grid" || variant == "preview") {
        Card(
            modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = onLongPress),
            shape = RoundedCornerShape(14.dp),
            elevation = CardDefaults.cardElevation(1.dp),
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(tint),
                    contentAlignment = Alignment.Center,
                ) { Text(folder.emoji, fontSize = 20.sp) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(folder.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            notebookCount == 0 -> tr.t("library.emptyFolderMeta", "Empty", "فارغ")
                            notebookCount == 1 -> tr.t("library.notebookOne", "notebook", "دفتر")
                            else -> tr.fmt(tr.t("library.notebookCountN", "{count} notebooks", "{count} دفاتر"), "count" to notebookCount)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (selecting) {
                    Box(
                        Modifier.size(20.dp).clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color(0x22000000)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Text("✓", color = Color.White, fontSize = 12.sp)
                    }
                }
                IconButton(onClick = onMenu, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.MoreVert, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    } else {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(folder.emoji, fontSize = 20.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(folder.name, fontWeight = FontWeight.Medium)
                Text(
                    "$notebookCount · $subfolderCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onMenu, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Filled.MoreVert, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
