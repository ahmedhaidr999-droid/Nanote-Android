package com.nanote.core.model

import kotlinx.serialization.Serializable

/** Stylus hardware trigger bindings (per-pattern). */
@Serializable
data class PenTriggerBinding(
    val press: PenAction = PenAction.NONE,
    val pressWriting: PenAction = PenAction.NONE,
    val double: PenAction = PenAction.NONE,
    val long: PenAction = PenAction.NONE,
)

@Serializable
data class PenShortcutPrefs(
    val barrel: PenTriggerBinding = PenTriggerBinding(
        press = PenAction.ERASER_HOLD, double = PenAction.ERASER_TOGGLE, long = PenAction.NONE),
    val barrel2: PenTriggerBinding = PenTriggerBinding(
        press = PenAction.UNDO, double = PenAction.REDO, long = PenAction.NONE),
    val doubleTap: PenAction = PenAction.ERASER_TOGGLE,
    val eraser: PenTriggerBinding = PenTriggerBinding(
        press = PenAction.ERASER_HOLD, double = PenAction.NONE, long = PenAction.NONE),
)

@Serializable
data class FingerGesturePrefs(
    val doubleTap: FingerAction = FingerAction.ZOOM,
    val twoFingerTap: FingerAction = FingerAction.UNDO,
)

/** Global app settings — port of the web app's Settings interface, defaults identical. */
@Serializable
data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val lang: Lang = Lang.EN,
    val defaultView: String = "grid",            // 'grid' | 'list'
    val pressureCurve: Double = 1.0,             // gamma: 0.4 firm .. 1 linear .. 2.5 soft
    val fingerDrawing: Boolean = false,
    val stylusOnly: Boolean = false,
    val leftHanded: Boolean = false,
    val toolRailPosition: String = "left",       // top | bottom | left | right
    val customColors: List<String> = emptyList(),
    val autosaveMs: Long = 1000,                 // 0 immediate, 1000, 5000
    val onboarded: Boolean = false,
    val favoriteColors: List<String> = listOf("#1E6FF2", "#16233A", "#E5484D", "#22A06B", "#FF9F1C"),
    val includeAudioInBackup: Boolean = true,
    val highlighterOpacity: Double = 40.0,       // 0..100 %
    val shapeDetection: Boolean = true,
    val shapeRecogMode: String = "hold",         // hold | penlift
    val translateEngine: TranslateEngine = TranslateEngine.NANOTE,
    val translateTarget: String = "auto",        // 'auto' | ISO code
    val aiService: String = "chatgpt",           // chatgpt | gemini | claude
    val laserMode: LaserMode = LaserMode.NORMAL,
    val laserFadeSec: Int = 3,                   // 1..10 (timed mode)
    val penShortcuts: PenShortcutPrefs = PenShortcutPrefs(),
    val penShortcutsOn: Boolean = true,
    val fingerGestures: FingerGesturePrefs = FingerGesturePrefs(),
    val minimap: Boolean = true,
    val penProfileId: String = "auto",
) {
    companion object {
        fun default() = Settings()
    }
}

/** Library browsing prefs (persisted separately). */
@Serializable
data class LibraryPrefs(
    val view: LibraryViewMode = LibraryViewMode.GRID,
    val sortKey: LibrarySortKey = LibrarySortKey.OPENED,
    val sortDir: LibrarySortDir = LibrarySortDir.DESC,
    val filter: LibraryTypeFilter = LibraryTypeFilter.ALL,
    val cardSize: Int = 200,
    val autoColumns: Boolean = true,
    val columns: Int = 5,
    val showDates: Boolean = true,
    val showInfo: Boolean = true,
    val showPreviewInGrid: Boolean = false,
    val density: String = "cozy",                // compact | cozy | roomy
) {
    companion object {
        fun default() = LibraryPrefs()
    }
}
