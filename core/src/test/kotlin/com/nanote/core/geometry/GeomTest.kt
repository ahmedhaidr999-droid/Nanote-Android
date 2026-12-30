package com.nanote.core.geometry

import com.nanote.core.model.InkPoint
import com.nanote.core.model.StrokeEl
import com.nanote.core.model.ToolId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeomTest {

    @Test
    fun `distance to segment`() {
        assertEquals(0.0, Geom.distToSegment(5.0, 0.0, 0.0, 0.0, 10.0, 0.0), 1e-9)
        assertEquals(5.0, Geom.distToSegment(0.0, 5.0, 0.0, 0.0, 10.0, 0.0), 1e-9)
        assertEquals(5.0, Geom.distToSegment(-5.0, 0.0, 0.0, 0.0, 10.0, 0.0), 1e-9) // beyond A
    }

    @Test
    fun `point in polygon`() {
        val square = listOf(0.0 to 0.0, 10.0 to 0.0, 10.0 to 10.0, 0.0 to 10.0)
        assertTrue(Geom.pointInPolygon(5.0, 5.0, square))
        assertFalse(Geom.pointInPolygon(15.0, 5.0, square))
    }

    @Test
    fun `stroke intersects circle (eraser hit)`() {
        val stroke = StrokeEl(
            id = "s", tool = ToolId.BALLPOINT, color = "#000000", width = 2.0, z = 1.0,
            points = listOf(InkPoint(0.0, 0.0, 0.5, 0), InkPoint(100.0, 0.0, 0.5, 10)),
        )
        assertTrue(Geom.strokeIntersectsCircle(stroke.points, 50.0, 3.0, 5.0))
        assertFalse(Geom.strokeIntersectsCircle(stroke.points, 50.0, 30.0, 5.0))
    }

    @Test
    fun `stroke lasso membership`() {
        val inside = StrokeEl(
            id = "a", tool = ToolId.BALLPOINT, color = "#000000", width = 2.0, z = 1.0,
            points = (0..40).map { InkPoint(20.0 + it * 1.5, 20.0, 0.5, it.toLong()) },
        )
        val outside = StrokeEl(
            id = "b", tool = ToolId.BALLPOINT, color = "#000000", width = 2.0, z = 1.0,
            points = (0..40).map { InkPoint(120.0 + it * 1.5, 120.0, 0.5, it.toLong()) },
        )
        val lasso = listOf(
            0.0 to 0.0, 100.0 to 0.0, 100.0 to 100.0, 0.0 to 100.0,
        )
        assertTrue(Geom.strokeInLasso(inside, lasso))
        assertFalse(Geom.strokeInLasso(outside, lasso))
    }

    @Test
    fun `rdp simplifies straight lines to two points`() {
        val pts = (0..100).map { it.toDouble() to (it.toDouble() * 0.0) }
        val out = Geom.rdp(pts, eps = 0.5)
        assertEquals(2, out.size)
    }

    @Test
    fun `snap angle`() {
        // ~44.6° snaps to 45°
        val (dx, dy) = Geom.snapAngle(100.0, 99.0)
        assertEquals(1.0, dy / dx, 1e-6)
        // 30° stays 30° (already a multiple of 5)
        val (dx2, dy2) = Geom.snapAngle(100.0, 57.735026918962575)
        assertEquals(0.57735, dy2 / dx2, 1e-3)
    }

    @Test
    fun `boxes union and circle hit`() {
        val b = Geom.Box(0.0, 0.0, 10.0, 10.0)
        val u = b.union(Geom.Box(10.0, 5.0, 10.0, 10.0))
        assertEquals(0.0, u.x, 1e-9)
        assertEquals(20.0, u.w, 1e-9)
        assertEquals(15.0, u.h, 1e-9)
        assertTrue(Geom.boxIntersectsCircle(b, 12.0, 5.0, 3.0))
        assertFalse(Geom.boxIntersectsCircle(b, 20.0, 5.0, 3.0))
    }
}
