package com.nanote.core.model

import kotlinx.serialization.Serializable

import kotlinx.serialization.SerialName

/** App languages. */
enum class Lang { EN, AR }

/** Theme modes. */
enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** Ink-capable tools. Serialized names match the web app strings exactly (JSON compatibility). */
enum class ToolId {
    @SerialName("fountain") FOUNTAIN,
    @SerialName("ballpoint") BALLPOINT,
    @SerialName("brush") BRUSH,
    @SerialName("fineliner") FINELINER,
    @SerialName("highlighter") HIGHLIGHTER,
    @SerialName("laser") LASER;

    companion object {
        /** The five persistent tools of the NINK binary codec, in exact web order. */
        val NINK_ORDER = listOf(FOUNTAIN, BALLPOINT, BRUSH, FINELINER, HIGHLIGHTER)

        /** Web decode fallback for unknown indices. */
        fun fromNinkIndex(i: Int): ToolId = NINK_ORDER.getOrNull(i) ?: FINELINER

        /** Web encode: `Math.max(0, TOOL_IDS.indexOf(s.tool))` — unknown/laser → 0 (fountain). */
        fun toNinkIndex(t: ToolId): Int = NINK_ORDER.indexOf(t).coerceAtLeast(0)
    }
}

/** Full editor tool set. */
enum class EditorTool {
    FOUNTAIN, BALLPOINT, BRUSH, FINELINER, HIGHLIGHTER, LASER,
    ERASER, LASSO, TEXT, SHAPE, IMAGE, STICKER, PAN, TEXTSELECT;

    val isPen: Boolean
        get() = this in listOf(FOUNTAIN, BALLPOINT, BRUSH, FINELINER)
}

enum class EraserMode { @SerialName("stroke") STROKE, @SerialName("area") AREA }

enum class ShapeType {
    @SerialName("line") LINE,
    @SerialName("arrow") ARROW,
    @SerialName("darrow") DARROW,
    @SerialName("arc") ARC,
    @SerialName("rect") RECT,
    @SerialName("rrect") RRECT,
    @SerialName("ellipse") ELLIPSE,
    @SerialName("triangle") TRIANGLE,
    @SerialName("star") STAR,
    @SerialName("hexagon") HEXAGON,
    @SerialName("polygon") POLYGON,
    @SerialName("freeform") FREEFORM;

    val isBoxShape: Boolean get() = this in setOf(RECT, RRECT, ELLIPSE, TRIANGLE, STAR, HEXAGON, POLYGON, FREEFORM, ARC)
    val isLineShape: Boolean get() = this in setOf(LINE, ARROW, DARROW)
}

enum class TemplateId {
    @SerialName("blank") BLANK,
    @SerialName("ruled") RULED,
    @SerialName("wideruled") WIDERULED,
    @SerialName("grid") GRID,
    @SerialName("dotgrid") DOTGRID,
    @SerialName("handwriting") HANDWRITING,
    @SerialName("music") MUSIC,
    @SerialName("isometric") ISOMETRIC,
    @SerialName("daily") DAILY,
    @SerialName("weekly") WEEKLY,
    @SerialName("monthly") MONTHLY,
    @SerialName("custom") CUSTOM
}

enum class PageSizeId {
    @SerialName("a4p") A4P,
    @SerialName("a4l") A4L,
    @SerialName("letter") LETTER,
    @SerialName("infinite") INFINITE
}

enum class TranslateEngine { @SerialName("nanote") NANOTE, @SerialName("google") GOOGLE }

enum class LaserMode { @SerialName("normal") NORMAL, @SerialName("timed") TIMED }

enum class LibraryViewMode { GRID, LIST, COMPACT, PREVIEW }

enum class LibrarySortKey { OPENED, MODIFIED, CREATED, TITLE, TYPE, PAGES }

enum class LibrarySortDir { ASC, DESC }

enum class LibraryTypeFilter { ALL, NOTES, PDF, FAVORITES, RECENT, STALE }

enum class TextFontId { SANS, ARABIC, SERIF, MONO, ROUNDED, TYPEWRITER }

enum class TextAlign {
    @SerialName("start") START,
    @SerialName("center") CENTER,
    @SerialName("end") END
}

/** Hardware pen shortcut actions (21). */
enum class PenAction {
    NONE, ERASER_HOLD, ERASER_TOGGLE, PEN, HIGHLIGHTER, LASER,
    LASSO, TEXT, SHAPE, PAN, UNDO, REDO, PAGE_PREV, PAGE_NEXT,
    COLOR_NEXT, WIDTH_UP, WIDTH_DOWN, ZOOM_IN, ZOOM_OUT,
    TOGGLE_TOOLBAR, QUICK_EXPORT
}

/** Finger tap gesture actions. */
enum class FingerAction { NONE, ZOOM, UNDO, REDO, ERASER_TOGGLE, PEN }

/** Per-tool color + width state. */
@Serializable
data class ToolState(
    val color: String,
    val width: Double,
)

object ToolDefaults {
    val DEFAULT_TOOL_STATES: Map<ToolId, ToolState> = mapOf(
        ToolId.FOUNTAIN to ToolState("#1E6FF2", 5.0),
        ToolId.BALLPOINT to ToolState("#16233A", 2.4),
        ToolId.BRUSH to ToolState("#16233A", 9.0),
        ToolId.FINELINER to ToolState("#16233A", 1.8),
        ToolId.HIGHLIGHTER to ToolState("#FFD84D", 18.0),
        ToolId.LASER to ToolState("#E5484D", 6.0),
    )
    val ERASER_DEFAULT_MODE = EraserMode.STROKE
    const val ERASER_DEFAULT_SIZE = 24.0
}
