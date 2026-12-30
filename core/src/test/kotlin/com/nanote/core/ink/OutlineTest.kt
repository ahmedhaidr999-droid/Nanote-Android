package com.nanote.core.ink

import com.nanote.core.model.ToolId
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutlineTest {

    @Test
    fun `single point renders a filled circle`() {
        val poly = Outline.computeOutline(
            listOf(Outline.OP(50.0, 60.0, 0.5)),
            ToolId.FINELINER, width = 4.0, gamma = 1.0,
        )
        assertTrue(poly.size >= 10)
        for (pt in poly) {
            assertTrue(hypot(pt.x - 50.0, pt.y - 60.0) <= 2.01) // r = max(0.35, 4/2)*factor
        }
    }

    @Test
    fun `two point stroke produces capped outline`() {
        val poly = Outline.computeOutline(
            listOf(
                Outline.OP(0.0, 0.0, 0.5),
                Outline.OP(100.0, 0.0, 0.5),
            ),
            ToolId.BALLPOINT, width = 4.0, gamma = 1.0,
        )
        // round caps add 16 points + 4 offsets for the 2 samples
        assertTrue("polygon has cap detail: ${poly.size}", poly.size >= 20)
        // everything within half-width + tolerance of the segment
        for (pt in poly) {
            assertTrue(abs(pt.y) <= 2.5)
        }
        // outline reaches past both endpoints (caps extend outward)
        assertEquals(-2.0, poly.minOf { it.x }, 0.5)
        assertEquals(102.0, poly.maxOf { it.x }, 0.5)
    }

    @Test
    fun `highlighter uses square caps and constant width`() {
        val poly = Outline.computeOutline(
            listOf(
                Outline.OP(0.0, 0.0, 0.3),
                Outline.OP(80.0, 0.0, 0.9),
            ),
            ToolId.HIGHLIGHTER, width = 18.0, gamma = 1.0,
        )
        // constant width (r = 9) — no pressure response
        assertEquals(9.0, poly.maxOf { abs(it.y) }, 1e-9)
        assertEquals(-9.0, poly.minOf { it.y }, 1e-9)
        // square cap: first point sits exactly at the extension by r
        assertEquals(-9.0, poly.minOf { it.x }, 1e-9)
        assertEquals(89.0, poly.maxOf { it.x }, 1e-9)
    }

    @Test
    fun `pressure varies width for pens`() {
        fun halfWidthAt(p: Double): Double {
            val poly = Outline.computeOutline(
                listOf(Outline.OP(0.0, 0.0, p), Outline.OP(60.0, 0.0, p)),
                ToolId.FOUNTAIN, width = 10.0, gamma = 1.0,
            )
            return poly.maxOf { abs(it.y) }
        }
        val light = halfWidthAt(0.1)
        val firm = halfWidthAt(1.0)
        assertTrue("more pressure → wider ink ($light vs $firm)", firm > light * 1.5)
    }

    @Test
    fun `brush velocity thins fast strokes`() {
        fun halfWidthAt(v: Double): Double {
            val poly = Outline.computeOutline(
                listOf(Outline.OP(0.0, 0.0, 0.8, v), Outline.OP(60.0, 0.0, 0.8, v), Outline.OP(120.0, 0.0, 0.8, v)),
                ToolId.BRUSH, width = 10.0, gamma = 1.0,
            )
            return poly.maxOf { abs(it.y) }
        }
        val slow = halfWidthAt(0.0)
        val fast = halfWidthAt(5.0)
        assertTrue("fast strokes thin ($slow vs $fast)", slow > fast)
    }
}
