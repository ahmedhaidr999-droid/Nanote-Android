package com.nanote.core.geometry

import com.nanote.core.model.ImageEl
import com.nanote.core.model.InkPoint
import com.nanote.core.model.PageElement
import com.nanote.core.model.ShapeEl
import com.nanote.core.model.ShapeType
import com.nanote.core.model.StrokeEl
import com.nanote.core.model.TextEl
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Geometry helpers — bboxes, hit tests, lasso membership, snapping, RDP simplify. */
object Geom {

    data class Box(val x: Double, val y: Double, val w: Double, val h: Double) {
        val x2: Double get() = x + w
        val y2: Double get() = y + h
        val cx: Double get() = x + w / 2
        val cy: Double get() = y + h / 2
        fun expanded(dx: Double, dy: Double): Box = Box(x - dx, y - dy, w + 2 * dx, h + 2 * dy)
        fun union(b: Box): Box {
            val nx = min(x, b.x); val ny = min(y, b.y)
            return Box(nx, ny, max(x2, b.x2) - nx, max(y2, b.y2) - ny)
        }
    }

    fun dist(ax: Double, ay: Double, bx: Double, by: Double): Double = hypot(bx - ax, by - ay)

    /** Distance from point to segment AB. */
    fun distToSegment(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
        val dx = bx - ax; val dy = by - ay
        val len2 = dx * dx + dy * dy
        if (len2 < 1e-12) return dist(px, py, ax, ay)
        var t = ((px - ax) * dx + (py - ay) * dy) / len2
        t = t.coerceIn(0.0, 1.0)
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }

    /** Eraser/laser hit: does the stroke path come within r of (cx, cy)? */
    fun strokeIntersectsCircle(pts: List<InkPoint>, cx: Double, cy: Double, r: Double): Boolean {
        if (pts.isEmpty()) return false
        var px = pts[0].x; var py = pts[0].y
        if (hypot(px - cx, py - cy) <= r) return true
        for (i in 1 until pts.size) {
            val q = pts[i]
            if (distToSegment(cx, cy, px, py, q.x, q.y) <= r) return true
            px = q.x; py = q.y
        }
        return false
    }

    fun boxIntersectsCircle(b: Box, cx: Double, cy: Double, r: Double): Boolean {
        val nx = max(b.x, min(cx, b.x2))
        val ny = max(b.y, min(cy, b.y2))
        return hypot(nx - cx, ny - cy) <= r
    }

    /** Element bbox in page coords. textHeightProvider yields the measured (w,h) for a text el. */
    fun elementBBox(e: PageElement, textHeightProvider: (TextEl) -> Pair<Double, Double> = { it.w to 18.0 }): Box = when (e) {
        is StrokeEl -> {
            var x0 = Double.MAX_VALUE; var y0 = Double.MAX_VALUE
            var x1 = -Double.MAX_VALUE; var y1 = -Double.MAX_VALUE
            for (p in e.points) {
                if (p.x < x0) x0 = p.x; if (p.x > x1) x1 = p.x
                if (p.y < y0) y0 = p.y; if (p.y > y1) y1 = p.y
            }
            if (e.points.isEmpty()) Box(0.0, 0.0, 0.0, 0.0)
            else Box(x0, y0, x1 - x0, y1 - y0).expanded(e.width / 2 + 1, e.width / 2 + 1)
        }
        is TextEl -> {
            val (w, h) = textHeightProvider(e)
            Box(e.x, e.y, w, h)
        }
        is ShapeEl -> if (e.shape.isLineShape && e.shape != ShapeType.ARC) {
            // line-family: (x,y) start, (w,h) delta
            Box(min(e.x, e.x + e.w), min(e.y, e.y + e.h), abs(e.w), abs(e.h))
                .expanded(e.strokeWidth / 2 + 1, e.strokeWidth / 2 + 1)
        } else Box(e.x, e.y, e.w, e.h)
        is ImageEl -> Box(e.x, e.y, e.w, e.h)
    }

    fun unionBox(els: List<PageElement>, textHeightProvider: (TextEl) -> Pair<Double, Double>): Box? {
        var b: Box? = null
        for (e in els) {
            val bb = elementBBox(e, textHeightProvider)
            b = b?.union(bb) ?: bb
        }
        return b
    }

    /** Point in polygon (lasso). */
    fun pointInPolygon(px: Double, py: Double, poly: List<Pair<Double, Double>>): Boolean {
        var inside = false
        var j = poly.size - 1
        var i = 0
        while (i < poly.size) {
            val (xi, yi) = poly[i]; val (xj, yj) = poly[j]
            if ((yi > py) != (yj > py) && px < (xj - xi) * (py - yi) / (yj - yi) + xi) inside = !inside
            j = i++
        }
        return inside
    }

    /** Lasso membership for a stroke: sample every 12 units; >=60% inside. */
    fun strokeInLasso(s: StrokeEl, poly: List<Pair<Double, Double>>): Boolean {
        if (s.points.isEmpty() || poly.size < 3) return false
        var inside = 0; var total = 0
        var d = 0.0
        var px = s.points[0].x; var py = s.points[0].y
        var i = 0
        while (i < s.points.size) {
            if (i == 0 || d >= 12.0) {
                if (pointInPolygon(px, py, poly)) inside++
                total++
                d = 0.0
            }
            if (i + 1 < s.points.size) {
                px = s.points[i + 1].x; py = s.points[i + 1].y
                d += hypot(px - s.points[i].x, py - s.points[i].y)
            }
            i++
        }
        if (total == 0) return false
        return inside.toDouble() / total >= 0.6
    }

    /** Lasso membership: box-family elements — center + 4 corners, >=60%. */
    fun boxInLasso(b: Box, poly: List<Pair<Double, Double>>): Boolean {
        val pts = listOf(
            b.cx to b.cy, b.x to b.y, b.x2 to b.y, b.x to b.y2, b.x2 to b.y2,
        )
        var inside = 0
        for (p in pts) if (pointInPolygon(p.first, p.second, poly)) inside++
        return inside >= 3
    }

    /** Image lasso: 4x4 grid area sampling, >50% covered. */
    fun imageInLasso(e: ImageEl, poly: List<Pair<Double, Double>>): Boolean {
        var inside = 0
        val total = 16
        for (i in 0 until 4) for (j in 0 until 4) {
            val px = e.x + e.w * (i + 0.5) / 4
            val py = e.y + e.h * (j + 0.5) / 4
            if (pointInPolygon(px, py, poly)) inside++
        }
        return inside > total / 2
    }

    /** RDP simplification (freeform shapes). */
    fun rdp(pts: List<Pair<Double, Double>>, eps: Double): List<Pair<Double, Double>> {
        if (pts.size < 3) return pts
        val keep = BooleanArray(pts.size) { false }
        keep[0] = true; keep[pts.size - 1] = true
        rdpRec(pts, eps, 0, pts.size - 1, keep)
        return pts.filterIndexed { i, p -> keep[i] }
    }

    private fun rdpRec(pts: List<Pair<Double, Double>>, eps: Double, a: Int, b: Int, keep: BooleanArray) {
        if (b <= a + 1) return
        val (ax, ay) = pts[a]; val (bx, by) = pts[b]
        var maxD = -1.0; var maxI = -1
        for (i in a + 1 until b) {
            val d = distToSegment(pts[i].first, pts[i].second, ax, ay, bx, by)
            if (d > maxD) { maxD = d; maxI = i }
        }
        if (maxD > eps && maxI > 0) {
            keep[maxI] = true
            rdpRec(pts, eps, a, maxI, keep)
            rdpRec(pts, eps, maxI, b, keep)
        }
    }

    /** Line-family angle snapping at a 5-degree threshold (web snapAngle). */
    fun snapAngle(dx: Double, dy: Double): Pair<Double, Double> {
        val len = hypot(dx, dy)
        if (len < 1e-9) return dx to dy
        var a = kotlin.math.atan2(dy, dx)
        val step = Math.toRadians(5.0)
        val snapped = kotlin.math.round(a / step) * step
        if (abs(a - snapped) < Math.toRadians(5.0)) a = snapped
        return cos(a) * len to sin(a) * len
    }

    /** Snap to the closest grid point (GRID_PITCH). */
    fun snapToGrid(v: Double, pitch: Int): Double = kotlin.math.round(v / pitch) * pitch
}
