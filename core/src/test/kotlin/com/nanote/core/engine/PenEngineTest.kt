package com.nanote.core.engine

import com.nanote.core.model.PenAction
import com.nanote.core.model.PenShortcutPrefs
import com.nanote.core.model.PenTriggerBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PenEngineTest {

    private var now = 0L
    private val engine = PenEngine { now }

    @Test
    fun `digitizer detection and adaptive pressure normalization`() {
        // feed exactly PRESSURE_WINDOW samples spread 0.20..0.80 → real digitizer
        for (i in 0 until 96) {
            now += 5
            engine.observe(pressure = 0.2 + 0.6 * i / 95.0, buttons = 0, tiltX = 0.0, tiltY = 0.0, now = now)
        }
        assertTrue(engine.info().pressure)
        val lo = engine.info().floor
        val hi = engine.info().ceil
        assertTrue("floor ~5th percentile: $lo", lo in 0.20..0.26)
        assertTrue("ceil ~97th percentile: $hi", hi in 0.73..0.80)
        val n = engine.normalizePressure(0.2)
        assertEquals("floor clamps to 0.04", 0.04, n, 1e-9)
        assertEquals("near ceiling maps to ~1", 1.0, engine.normalizePressure(0.8), 0.05)
    }

    @Test
    fun `flat pressures never become a fake digitizer`() {
        for (i in 0..40) {
            now += 10
            engine.observe(pressure = 1.0, buttons = 0, tiltX = 0.0, tiltY = 0.0, now = now)
        }
        assertFalse(engine.info().pressure)
        assertEquals(1.0, engine.normalizePressure(1.0), 1e-9)
    }

    @Test
    fun `button patterns press double long`() {
        engine.setShortcuts(
            PenShortcutPrefs(
                barrel = PenTriggerBinding(press = PenAction.ERASER_HOLD, double = PenAction.ERASER_TOGGLE, long = PenAction.NONE),
                barrel2 = PenTriggerBinding(press = PenAction.UNDO, double = PenAction.REDO, long = PenAction.NONE),
            ),
            on = true,
        )
        now = 1000
        assertEquals(PenAction.ERASER_HOLD, engine.onTriggerDown(PenEngine.Trigger.BARREL, now, writing = false))
        engine.onTriggerUp(PenEngine.Trigger.BARREL)
        now += 300 // second press within 450 ms → double
        assertEquals(PenAction.ERASER_TOGGLE, engine.onTriggerDown(PenEngine.Trigger.BARREL, now, writing = false))
        engine.onTriggerUp(PenEngine.Trigger.BARREL)

        // long press: hold >= 650ms
        now += 1000
        assertEquals(PenAction.UNDO, engine.onTriggerDown(PenEngine.Trigger.BARREL2, now, writing = false))
        assertEquals(PenAction.NONE, engine.onTriggerLong(PenEngine.Trigger.BARREL2, now + 400, writing = false))
        assertEquals(PenAction.NONE, engine.onTriggerLong(PenEngine.Trigger.BARREL2, now + 649, writing = false))
        engine.onTriggerUp(PenEngine.Trigger.BARREL2)
    }

    @Test
    fun `shortcuts off disables actions`() {
        engine.setShortcuts(PenShortcutPrefs(), on = false)
        now = 2000
        assertEquals(PenAction.NONE, engine.onTriggerDown(PenEngine.Trigger.BARREL, now, writing = false))
    }

    @Test
    fun `tilt widening`() {
        val p = engine.tiltWidened(0.5, 0.0, 0.0)
        assertEquals(0.5, p, 1e-9)
        val wide = engine.tiltWidened(0.5, 57.0, 0.0)
        assertTrue("tilt widens pressure", wide > 0.5 && wide <= 1.0)
    }

    @Test
    fun `report rate from inter-event deltas`() {
        for (i in 0..30) {
            now += 4 // 250 Hz
            engine.observe(pressure = 0.5, buttons = 0, tiltX = 0.0, tiltY = 0.0, now = now)
        }
        assertEquals(250, engine.rateHz())
    }
}
