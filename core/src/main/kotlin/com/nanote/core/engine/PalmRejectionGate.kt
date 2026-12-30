package com.nanote.core.engine

import com.nanote.core.model.C

/**
 * The palm rejection state machine — exact port of the web app's InkSurface gates.
 *
 * Philosophy (unchanged from the web app): pen-first by default — the stylus writes,
 * the finger navigates. Rejection is driven purely by what the engine can actually
 * observe about the stylus: contact, hover, and recency.
 *
 * The caller maps platform input events into this pure gate:
 *  - Android: TOOL_TYPE_STYLUS/ERASER → pen events (ACTION_HOVER_* count as hover),
 *    TOOL_TYPE_FINGER → touch, contactAxis = max(touchMajor, touchMinor).
 */
class PalmRejectionGate(private val clock: () -> Long) {

    /** Last time ANY pen event (contact or hover) was seen; 0 = never. */
    private var penSeenAt = 0L

    /** Pen tip currently in contact. */
    var penDown = false
        private set

    /** Last pen pointer-up time; 0 = never. Palm-rejection linger anchor. */
    private var penLastUpAt = 0L

    /** This stylus reports hover events (move with no contact, pressure == 0). */
    private var penHoverCapable = false

    // user-tunable inputs
    var fingerDrawing: Boolean = false
    var stylusOnly: Boolean = false

    /**
     * Feed every pen event — contact, hover, moves. Called by the input layer for
     * ALL stylus events so hover keeps the pen "in range".
     */
    fun onPenEvent(down: Boolean, pressure: Double, now: Long) {
        penSeenAt = now
        if (!down && pressure <= 0.0) penHoverCapable = true
        penDown = down
    }

    fun onPenUp(now: Long) {
        penDown = false
        penLastUpAt = now
        penSeenAt = now
    }

    /**
     * Gate 1 — should this touch be ignored outright?
     * A rejected pointer is never tracked, so its later up cannot fire gestures.
     */
    fun rejectTouch(contactAxis: Double, now: Long): Boolean {
        // 1. Palm-sized contact — never even navigates.
        if (contactAxis > C.PALM_NAV_PX) return true
        // 2. Pen tip is writing right now.
        if (penDown) return true
        // 3. Hover-capable stylus hovering in range — a palm is likely resting.
        if (penHoverCapable && penSeenAt > 0 && now - penSeenAt < C.PEN_RANGE_MS) return true
        // 4. Pen just lifted — brief linger.
        if (penLastUpAt > 0 && now - penLastUpAt < C.PEN_LINGER_MS) return true
        return false
    }

    /**
     * Gate 2 — may a touch pointer use the active drawing tool?
     * (Pens and mice always draw.)
     */
    fun canDrawWithTouch(contactAxis: Double, now: Long): Boolean {
        if (contactAxis > C.PALM_DRAW_PX) return false
        if (!fingerDrawing) return false
        if (stylusOnly && penSeenAt > 0) return false
        return true
    }

    /** Test-only resets. */
    fun resetForTest() {
        penSeenAt = 0L; penDown = false; penLastUpAt = 0L; penHoverCapable = false
    }
}
