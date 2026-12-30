package com.nanote.core.engine

import com.nanote.core.model.PenAction
import com.nanote.core.model.PenShortcutPrefs
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Stylus signal engine — exact port of the web penengine.ts:
 *  - adaptive pressure calibration (percentile envelope over a sample window),
 *  - digitizer presence detection, report rate, tilt & hover detection,
 *  - hardware-button pattern machine (press / double <450ms / long >=650ms)
 *    with "writing" context (pressWriting) support.
 */
class PenEngine(private val clock: () -> Long) {

    companion object {
        const val RATE_SAMPLES = 24
        const val PRESSURE_WINDOW = 96
        const val CONTACT_PRESSURE = 0.015
        const val DBL_MS = 450L
        const val LONG_MS = 650L

        // web button bitmask: 2 = barrel, 4 = barrel2, 32 = eraser end
        const val BTN_BARREL = 0x2
        const val BTN_BARREL2 = 0x4
        const val BTN_ERASER = 0x20
        const val BTN_TIP = 0x1
    }

    // ---- observed stylus state ------------------------------------------
    data class PenInfo(
        val detected: Boolean,
        val pressure: Boolean,
        val maxPressure: Double,
        val floor: Double,
        val ceil: Double,
        val tilt: Boolean,
        val tiltDeg: Double,
        val hover: Boolean,
        val rateHz: Int,
        val lastSeen: Long,
    )

    private val samples = ArrayDeque<Double>(PRESSURE_WINDOW)
    private var realDigitizer = false
    private var sawPressure = false
    private var sawTilt = false
    private var tiltDeg = 0.0
    private var hover = false
    private var maxPressure = 0.0

    private var lastEventAt = 0L
    private val deltas = ArrayDeque<Long>(RATE_SAMPLES)
    private var lastSeen = 0L

    /** Buttons observed so far (bitmask) — for the live status card chips. */
    var seenButtons = 0
        private set

    // ---- pattern machine -------------------------------------------------
    enum class Trigger { BARREL, BARREL2, ERASER }
    enum class Pattern { PRESS, PRESS_WRITING, DOUBLE, LONG }

    private var lastTipDownAt = 0L
    private var tipDown = false

    private inner class TrigState {
        var down = false
        var lastDownAt = 0L
        var downAt = 0L
        var longFired = false
    }

    private val trigs = Trigger.entries.associateWith { TrigState() }

    var shortcuts: PenShortcutPrefs = PenShortcutPrefs()
        private set
    var shortcutsOn: Boolean = true

    fun setShortcuts(prefs: PenShortcutPrefs, on: Boolean) {
        shortcuts = prefs
        shortcutsOn = on
    }

    /** Feed a raw stylus event (any of down/move/up/hover). */
    fun observe(
        pressure: Double,
        buttons: Int,
        tiltX: Double,
        tiltY: Double,
        now: Long,
    ) {
        lastSeen = now
        val contact = pressure > CONTACT_PRESSURE || (buttons and BTN_TIP) != 0
        if (pressure > 0.0) sawPressure = true
        if (pressure > maxPressure) maxPressure = pressure

        if (contact) {
            samples.addLast(pressure.coerceIn(0.0, 1.0))
            if (samples.size > PRESSURE_WINDOW) samples.removeFirst()
            if (samples.size >= 6) {
                val mn = samples.min()
                val mx = samples.max()
                if (mx - mn > 0.06) realDigitizer = true
            }
        }

        if (abs(tiltX) > 2.0 || abs(tiltY) > 2.0) {
            sawTilt = true
            tiltDeg = min(90.0, hypot(tiltX, tiltY) * 0.5)
        }
        if (pressure <= 0.0 && !contact) hover = true
        seenButtons = seenButtons or (buttons and (BTN_BARREL or BTN_BARREL2 or BTN_ERASER))

        if (lastEventAt > 0 && now > lastEventAt) {
            deltas.addLast(now - lastEventAt)
            if (deltas.size > RATE_SAMPLES) deltas.removeFirst()
        }
        lastEventAt = now
    }

    /** Median report rate over the last <=24 inter-event deltas (clamped <=480 Hz). */
    fun rateHz(): Int {
        if (deltas.size < 3) return 0
        val sorted = deltas.sorted()
        val med = sorted[sorted.size / 2]
        return if (med > 0) min(480, (1000.0 / med).toInt()) else 0
    }

    /**
     * Adaptive pressure normalization — web normalizePenPressure:
     * skip when the envelope is narrow (< 0.12); hi = max(ceil, 0.75);
     * clamp((r-lo)/(hi-lo), 0.04, 1).
     */
    fun normalizePressure(raw: Double): Double {
        if (!realDigitizer || samples.size < 8) return raw.coerceIn(0.04, 1.0)
        val lo = percentile(0.05) + 0.001
        var ceil = percentile(0.97)
        if (ceil - lo < 0.12) return raw.coerceIn(0.04, 1.0)
        val hi = max(ceil, 0.75)
        return ((raw - lo) / (hi - lo)).coerceIn(0.04, 1.0)
    }

    private fun percentile(q: Double): Double {
        val s = samples.sorted()
        val idx = ((s.size - 1) * q).toInt()
        return s[idx]
    }

    fun info(): PenInfo = PenInfo(
        detected = lastSeen > 0,
        pressure = sawPressure && realDigitizer,
        maxPressure = maxPressure,
        floor = if (samples.size >= 8) percentile(0.05) else 0.0,
        ceil = if (samples.size >= 8) percentile(0.97) else 0.0,
        tilt = sawTilt,
        tiltDeg = tiltDeg,
        hover = hover,
        rateHz = rateHz(),
        lastSeen = lastSeen,
    )

    /**
     * Tilt widening factor for fountain/brush pens (web InkSurface):
     * p *= (1 + 0.5 * tiltSin), clamp 0.04..1, where
     * tiltSin = sqrt(tan²x + tan²y) / sqrt(1 + tan²x + tan²y).
     */
    fun tiltWidened(pressure: Double, tiltX: Double, tiltY: Double): Double {
        val t2 = tiltX * tiltX + tiltY * tiltY
        val sin = sqrt(t2) / sqrt(1.0 + t2)
        return (pressure * (1.0 + 0.5 * sin)).coerceIn(0.04, 1.0)
    }

    /**
     * Hardware trigger transition — call on button down/up.
     * Returns the action to run (or NONE).
     */
    fun onTriggerDown(trigger: Trigger, now: Long, writing: Boolean): PenAction {
        val st = trigs.getValue(trigger)
        st.down = true
        st.downAt = now
        st.longFired = false
        val isDouble = now - st.lastDownAt < DBL_MS
        st.lastDownAt = now
        if (!shortcutsOn) return PenAction.NONE
        val b = when (trigger) {
            Trigger.BARREL -> shortcuts.barrel
            Trigger.BARREL2 -> shortcuts.barrel2
            Trigger.ERASER -> shortcuts.eraser
        }
        return if (isDouble) b.double
        else if (writing) (if (b.pressWriting != PenAction.NONE) b.pressWriting else b.press)
        else b.press
    }

    /** Returns LONG action if the button has been held >= 650 ms. */
    fun onTriggerLong(trigger: Trigger, now: Long, writing: Boolean): PenAction {
        val st = trigs.getValue(trigger)
        if (!st.down || st.longFired) return PenAction.NONE
        if (now - st.downAt < LONG_MS) return PenAction.NONE
        st.longFired = true
        if (!shortcutsOn) return PenAction.NONE
        val b = when (trigger) {
            Trigger.BARREL -> shortcuts.barrel
            Trigger.BARREL2 -> shortcuts.barrel2
            Trigger.ERASER -> shortcuts.eraser
        }
        return b.long
    }

    fun onTriggerUp(trigger: Trigger) {
        trigs.getValue(trigger).down = false
    }

    /** Tip contact bookkeeping for the "writing" context. */
    fun onTipDown(now: Long) {
        tipDown = true
        lastTipDownAt = now
    }

    fun onTipUp() {
        tipDown = false
    }

    val isWriting: Boolean get() = tipDown
}
