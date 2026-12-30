package com.nanote.core.model

/** Page sizes in page-units (CSS px at 96dpi), identical to the web app. */
object PageSizes {
    data class Size(val id: PageSizeId, val w: Int, val h: Int)

    val A4P = Size(PageSizeId.A4P, 794, 1123)
    val A4L = Size(PageSizeId.A4L, 1123, 794)
    val LETTER = Size(PageSizeId.LETTER, 816, 1054)
    val INFINITE = Size(PageSizeId.INFINITE, 794, 1123)

    val ALL = listOf(A4P, A4L, LETTER, INFINITE)
    fun of(id: PageSizeId): Size = when (id) {
        PageSizeId.A4P -> A4P
        PageSizeId.A4L -> A4L
        PageSizeId.LETTER -> LETTER
        PageSizeId.INFINITE -> INFINITE
    }
}

/** Global constants — exact ports from the web app. */
object C {
    const val TRASH_RETENTION_MS = 30L * 24 * 60 * 60 * 1000

    // zoom
    const val MIN_ZOOM = 0.5
    const val MAX_ZOOM = 8.0
    const val INFINITE_MIN_ZOOM = 0.08
    const val INFINITE_MAX_ZOOM = 24.0

    // infinity paper growth
    const val INFINITE_GROW_STEP = 512
    const val INFINITE_GROW_MARGIN = 140

    const val UNDO_LIMIT = 200
    const val GRID_PITCH = 24

    /** World-layout gap between stacked pages. */
    const val PAGE_GAP = 28

    // palettes
    val INK_PALETTE = listOf(
        "#16233A", "#1E6FF2", "#0A3A8F", "#5A6B85", "#22A06B", "#0E7A5F",
        "#E5484D", "#C2410C", "#FF9F1C", "#CA8A04", "#9333EA", "#DB2777",
        "#FFFFFF", "#94A3B8", "#6FE38B", "#7CC4FF",
    )
    val HIGHLIGHTER_PALETTE = listOf("#FFD84D", "#6FE38B", "#FF7EB6", "#7CC4FF", "#C9A6FF")
    val PAPER_COLORS = listOf(
        "#FFFFFF", "#FFFDF5", "#F7F4EC", "#F4F7FC", "#FBF7F2", "#1A1F2E", "#232936", "#2B2440",
    )

    // library pickers
    val FOLDER_EMOJIS = listOf(
        "📚", "📁", "🏷️", "✏️", "🎨", "🧠", "💡", "🎯", "📌", "🗂️", "🧪", "🎵",
        "💼", "🏡", "🌱", "☕", "🚀", "⭐", "🔖", "📎", "🧭", "🗓️", "💬", "🎓",
    )
    val FOLDER_COLORS = listOf(
        "#1E6FF2", "#22A06B", "#FF9F1C", "#E5484D", "#9333EA", "#DB2777",
        "#0E7A5F", "#5A6B85", "#CA8A04", "#16233A",
    )
    val TAG_COLORS = listOf(
        "#1E6FF2", "#22A06B", "#FF9F1C", "#E5484D", "#9333EA", "#DB2777", "#0E7A5F", "#5A6B85",
    )

    // editor gesture timing
    const val AUTO_CONTINUE_PTS = 2400
    const val PALM_DRAW_PX = 50.0
    const val PALM_NAV_PX = 75.0
    const val PEN_RANGE_MS = 450L
    const val PEN_LINGER_MS = 150L
    const val DBLTAP_GAP_MS = 450L
    const val DBLTAP_DIST_PX = 16.0
    const val TWOFINGER_MS = 330L
    const val TAIL_PTS = 26
    const val HEAD_REBUILD = 18
    const val IMG_HOLD_MS = 330L
    const val IMG_SLOP_PX = 8.0
    const val TEXT_HOLD_MS = 420L
    const val TEXT_SLOP_TOUCH = 16.0
    const val TEXT_SLOP_MOUSE = 10.0
    const val SHAPE_DWELL_MS = 600L
    const val SHAPE_UNLOCK_PX = 18.0
    const val SHAPE_MIN_PX = 6.0
    const val QUICK_TAP_PX = 7.0
    const val QUICK_TAP_MS = 420L
    const val FINGER_DBLTAP_MS = 320L
    const val FINGER_DBLTAP_PX = 28.0

    // pan physics
    const val PAN_OVERSHOOT = 110.0
    const val PAN_RESIST = 0.32
    const val MOMENTUM_TAU = 240.0
    const val FLICK_MAX_V = 3.0
    const val SAMPLE_WINDOW = 90.0
    const val HOLD_STILL_MS = 120L
    const val VIEWPORT_PAD = 56.0
    const val FIT_SLACK = 24.0

    // laser
    const val LASER_MS = 1100L
    const val LASER_TIMED_FADE_MS = 450L
    const val LASER_MAX_TRAIL = 12
    const val LASER_MAX_TRAIL_TIMED = 250

    // text
    const val MAX_SPANS_PER_PAGE = 1200

    // highlighter straight-line / stroke defaults
    const val RULER_LEN = 420.0
    const val RULER_SNAP_PX = 18.0
}

/** Translation target language catalog (labels resolved in the app layer i18n). */
object TranslateLangs {
    data class LangDef(val code: String, val nativeName: String, val rtl: Boolean = false)

    val ALL = listOf(
        LangDef("ar", "العربية", rtl = true),
        LangDef("en", "English"),
        LangDef("fr", "Français"),
        LangDef("de", "Deutsch"),
        LangDef("es", "Español"),
        LangDef("tr", "Türkçe"),
        LangDef("ru", "Русский"),
        LangDef("fa", "فارسی", rtl = true),
        LangDef("ur", "اردو", rtl = true),
        LangDef("hi", "हिन्दी"),
        LangDef("zh", "中文"),
    )

    /** The offline language-pack library (packs pivot through English). */
    val PACK_LIBRARY = listOf(
        LangDef("fr", "French", ), LangDef("de", "German"), LangDef("es", "Spanish"),
        LangDef("tr", "Turkish"), LangDef("ru", "Russian"),
        LangDef("fa", "Persian", rtl = true), LangDef("ur", "Urdu", rtl = true),
    )

    fun nameOf(code: String): String = ALL.find { it.code == code }?.nativeName ?: code
}

/** Built-in notebook covers — colors only; labels come from app i18n. */
object Covers {
    data class CoverDef(val id: String, val type: String, val colors: List<String>, val accent: String = "#FFFFFF")

    val DEFAULT = "nanote-blue"
    val ALL = listOf(
        CoverDef("nanote-blue", "gradient", listOf("#2B7BFF", "#1E6FF2", "#0D47C4")),
        CoverDef("midnight", "gradient", listOf("#2B3A55", "#16233A")),
        CoverDef("sunset", "gradient", listOf("#FF9F1C", "#E5484D")),
        CoverDef("meadow", "gradient", listOf("#34C98B", "#0E7A5F")),
        CoverDef("orchid", "gradient", listOf("#C9A6FF", "#9333EA")),
        CoverDef("rosewater", "gradient", listOf("#FF7EB6", "#DB2777")),
        CoverDef("paper-white", "flat", listOf("#F7F9FC"), accent = "#5A6B85"),
        CoverDef("kraft", "flat", listOf("#E8D5B5"), accent = "#7A5C3E"),
        CoverDef("ink-black", "flat", listOf("#16202E")),
        CoverDef("forest", "flat", listOf("#1F4E3D")),
        CoverDef("dots", "pattern", listOf("#2B7BFF", "#1E6FF2", "#0D47C4")),
        CoverDef("lines", "pattern", listOf("#2B3A55", "#16233A")),
    )

    fun of(id: String): CoverDef = ALL.find { it.id == id } ?: ALL.first()
}

/** Text fonts — css stacks map to Android fonts in the app layer. */
object TextFonts {
    data class FontDef(val id: String, val androidFamily: String, val labelKey: String, val arabicOk: Boolean = true)

    val ALL = listOf(
        FontDef("sans", "sans-serif", "tool.text.font.sans"),
        FontDef("arabic", "sans-serif", "tool.text.font.arabic"),
        FontDef("serif", "serif", "tool.text.font.serif"),
        FontDef("mono", "monospace", "tool.text.font.mono"),
        FontDef("rounded", "sans-serif", "tool.text.font.rounded"),
        FontDef("typewriter", "monospace", "tool.text.font.typewriter"),
    )

    fun of(id: String): FontDef = ALL.find { it.id == id } ?: ALL.first()
}

/** Default shape tool state. */
data class ShapeToolState(
    val type: ShapeType = ShapeType.RECT,
    val filled: Boolean = false,
    val color: String = "#16233A",
    val width: Double = 3.0,
    val fillColor: String? = null,
    val fillOpacity: Double = 1.0,
    val sides: Int = 5,
    val lockAspect: Boolean = false,
    val gridSnap: Boolean = false,
    val smartSnap: Boolean = true,
) {
    companion object {
        fun default() = ShapeToolState()
    }
}

/** Text tool defaults. */
data class TextDefaults(
    val fontId: String = "sans",
    val size: Double = 18.0,
    val color: String = "#16233A",
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val align: TextAlign = TextAlign.START,
)
