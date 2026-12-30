package com.nanote.core.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Palm rejection gate — exact behavioral port of the web InkSurface gates. */
class PalmRejectionGateTest {

    private var now = 0L
    private val gate = PalmRejectionGate { now }

    @Test
    fun `palm-sized contact is always rejected`() {
        gate.resetForTest()
        assertTrue(gate.rejectTouch(contactAxis = 76.0, now = 0))   // > PALM_NAV_PX 75
        assertTrue(gate.rejectTouch(contactAxis = 200.0, now = 0))
        assertFalse(gate.rejectTouch(contactAxis = 74.0, now = 0))
    }

    @Test
    fun `touch rejected while pen is down`() {
        gate.resetForTest()
        gate.onPenEvent(down = true, pressure = 0.5, now = 100)
        assertTrue(gate.penDown)
        assertTrue(gate.rejectTouch(contactAxis = 20.0, now = 120))
    }

    @Test
    fun `hover-capable pen in range rejects touches`() {
        gate.resetForTest()
        // a hover move: not down, pressure 0 → marks hover-capable
        gate.onPenEvent(down = false, pressure = 0.0, now = 1000)
        assertTrue(gate.rejectTouch(contactAxis = 20.0, now = 1200))   // 200ms < PEN_RANGE_MS 450
        assertFalse(gate.rejectTouch(contactAxis = 20.0, now = 1600)) // 600ms > 450
    }

    @Test
    fun `pen linger rejects touches briefly after pen up`() {
        gate.resetForTest()
        gate.onPenEvent(down = true, pressure = 0.5, now = 1000)
        gate.onPenUp(now = 2000)
        assertTrue(gate.rejectTouch(contactAxis = 20.0, now = 2100))   // 100ms < PEN_LINGER_MS 150
        assertFalse(gate.rejectTouch(contactAxis = 20.0, now = 2300)) // 300ms > 150
    }

    @Test
    fun `non-hover pen does not keep rejecting`() {
        gate.resetForTest()
        // down + up, but never a hover move (pressure > 0 while not down → not hover-capable)
        gate.onPenEvent(down = true, pressure = 0.5, now = 100)
        gate.onPenUp(now = 200)
        // after linger window: no hover capability → touch accepted
        assertFalse(gate.rejectTouch(contactAxis = 20.0, now = 5000))
    }

    @Test
    fun `finger cannot draw by default`() {
        gate.resetForTest()
        assertFalse(gate.canDrawWithTouch(contactAxis = 20.0, now = 0)) // fingerDrawing default false
        gate.fingerDrawing = true
        assertTrue(gate.canDrawWithTouch(contactAxis = 20.0, now = 0))
        assertTrue(gate.canDrawWithTouch(contactAxis = 49.0, now = 0))   // <= PALM_DRAW_PX 50
        assertFalse(gate.canDrawWithTouch(contactAxis = 51.0, now = 0)) // palm-ish contact
    }

    @Test
    fun `stylus-only blocks finger drawing once a pen was seen`() {
        gate.resetForTest()
        gate.fingerDrawing = true
        gate.onPenEvent(down = true, pressure = 0.5, now = 100)
        gate.onPenUp(now = 200)
        gate.stylusOnly = true
        assertFalse(gate.canDrawWithTouch(contactAxis = 20.0, now = 5000))
        gate.stylusOnly = false
        assertTrue(gate.canDrawWithTouch(contactAxis = 20.0, now = 5000))
    }
}
