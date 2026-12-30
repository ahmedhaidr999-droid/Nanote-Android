package com.nanote.core.ink

import com.nanote.core.model.ToolId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Variable-width stroke outline engine — port of the web app's outline.ts
 * (perfect-freehand style): quadratic-midpoint centerline spline, per-tool
 * pressure response, brush taper/velocity thinning, round caps (square for
 * highlighter), one closed polygon for a nonzero-winding fill.
 */
object Outline {

    /** Live/committed point fed to the outline builder. v = speed px/ms, optional. */
    data class OP(val x: Double, val y: Double, val p: Double, val v: Double = 0.0)

    data class Pt(val x: Double, val y: Double)

    /** Resampled centerline sample with radius. */
    private data class CS(val x: Double, val y: Double, val r: Double, val v: Double, val arc: Double)

    private fun radiusFactor(tool: ToolId, p: Double, gamma: Double): Double {
        val g = gamma.coerceIn(0.3, 3.0)
        val pc = p.coerceIn(0.0, 1.0)
        return when (tool) {
            ToolId.FINELINER -> 0.86 + 0.14 * pc
            ToolId.BALLPOINT -> 0.52 + 0.48 * pow(pc, g)
            ToolId.FOUNTAIN -> 0.22 + 0.78 * pow(pc, g)
            ToolId.BRUSH -> 0.24 + 0.76 * pow(pc, g)
            else -> 1.0 // highlighter (and laser fallback) — constant width
        }
    }

    private fun pow(b: Double, e: Double): Double = if (b <= 0.0) 0.0 else Math.pow(b, e)

    private fun smoothstep(a: Double, b: Double, x: Double): Double {
        val t = ((x - a) / (b - a)).coerceIn(0.0, 1.0)
        return t * t * (3.0 - 2.0 * t)
    }

    /**
     * Compute the closed outline polygon of a stroke.
     * points are in page coordinates; width in page units.
     */
    fun computeOutline(points: List<OP>, tool: ToolId, width: Double, gamma: Double): List<Pt> {
        if (points.isEmpty()) return emptyList()
        val base = max(0.35, width / 2.0)

        // ---- resample centerline through quadratic-midpoint spline ----
        val cs = ArrayList<CS>()
        var arc = 0.0
        if (points.size == 1) {
            val q = points[0]
            val r = base * radiusFactor(tool, q.p, gamma)
            return circle(q.x, q.y, max(0.4, r))
        }

        fun addSample(x: Double, y: Double, p: Double, v: Double) {
            val r = base * radiusFactor(tool, p, gamma)
            val last = cs.lastOrNull()
            if (last != null) arc += hypot(x - last.x, y - last.y)
            cs.add(CS(x, y, max(0.4, r), v, arc))
        }

        // start point (before the first midpoint, for the start cap)
        addSample(points[0].x, points[0].y, points[0].p, points[0].v)

        val isBrush = tool == ToolId.BRUSH
        val totalLenGuess = run {
            var l = 0.0
            for (i in 1 until points.size) l += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
            l
        }
        val taperLen = if (isBrush) min(totalLenGuess * 0.22, 70.0) else 0.0

        for (i in 1 until points.size - 1) {
            val p0 = points[i - 1]
            val p1 = points[i]
            val p2 = points[i + 1]
            val mx0 = (p0.x + p1.x) / 2; val my0 = (p0.y + p1.y) / 2
            val mx1 = (p1.x + p2.x) / 2; val my1 = (p1.y + p2.y) / 2
            val segLen = hypot(mx1 - mx0, my1 - my0)
            val steps = (ceil(segLen / 7.0).toInt()).coerceIn(2, 8)
            val m0p = (p0.p + p1.p) / 2
            val m1p = (p1.p + p2.p) / 2
            val v = p1.v
            for (s in 1..steps) {
                val t = s.toDouble() / steps
                // quadratic bezier: P = (1-t)²·A + 2(1-t)t·C + t²·B, A=mid0, C=p1, B=mid1
                val u = 1.0 - t
                val x = u * u * mx0 + 2 * u * t * p1.x + t * t * mx1
                val y = u * u * my0 + 2 * u * t * p1.y + t * t * my1
                val pr = u * u * m0p + 2 * u * t * p1.p + t * t * m1p
                addSample(x, y, pr, v)
            }
        }
        // last raw point
        val lastP = points.last()
        addSample(lastP.x, lastP.y, lastP.p, lastP.v)

        if (cs.size == 1) return circle(cs[0].x, cs[0].y, cs[0].r)

        // ---- brush extras: end taper (arc-length smoothstep) + velocity thinning ----
        if (isBrush) {
            val totalArc = cs.last().arc
            for (i in cs.indices) {
                val s = cs[i]
                val dFromEnd = totalArc - s.arc
                val endTaper = if (taperLen > 0) smoothstep(0.0, taperLen, dFromEnd) else 1.0
                val vFactor = (1.18 - s.v * 0.22).coerceIn(0.55, 1.18)
                s.let { cs[i] = it.copy(r = max(0.4, it.r * (0.35 + 0.65 * endTaper * vFactor))) }
            }
        }

        // ---- build the closed polygon: left offsets forward, cap, right offsets back, cap ----
        val n = cs.size
        // central-difference direction at each resampled sample (smooth, no corner bumps)
        fun dirAt(i: Int): Pair<Double, Double> {
            val a = cs[max(0, i - 1)]; val b = cs[min(n - 1, i + 1)]
            val dx = b.x - a.x; val dy = b.y - a.y
            val l = hypot(dx, dy)
            return if (l < 1e-9) 1.0 to 0.0 else (dx / l) to (dy / l)
        }

        val poly = ArrayList<Pt>(n * 2 + 16)
        // left offsets (forward): left normal of travel (dx,dy) is (-dy,dx)
        for (i in 0 until n) {
            val (dx, dy) = dirAt(i)
            poly.add(Pt(cs[i].x - dy * cs[i].r, cs[i].y + dx * cs[i].r))
        }
        // end cap around last sample
        val e = cs.last()
        val endDirOut = run {
            val (dx, dy) = dirAt(n - 1)
            Pair(dx, dy) // travel direction at the end — cap extends outward
        }
        if (tool == ToolId.HIGHLIGHTER) {
            poly.add(Pt(e.x + endDirOut.first * e.r, e.y + endDirOut.second * e.r))
        } else {
            val startA = atan2(endDirOut.second, endDirOut.first)
            for (s in 0..7) {
                val a = startA + PI * s / 7.0
                poly.add(Pt(e.x + cos(a) * e.r, e.y + sin(a) * e.r))
            }
        }
        // right offsets (backward): right normal is (dy,-dx)
        for (i in n - 1 downTo 0) {
            val (dx, dy) = dirAt(i)
            poly.add(Pt(cs[i].x + dy * cs[i].r, cs[i].y - dx * cs[i].r))
        }
        // start cap around first sample
        val s0 = cs.first()
        val startDirBack = run {
            val (dx, dy) = dirAt(0)
            Pair(-dx, -dy)
        }
        if (tool == ToolId.HIGHLIGHTER) {
            poly.add(Pt(s0.x + startDirBack.first * s0.r, s0.y + startDirBack.second * s0.r))
        } else {
            val startA = atan2(startDirBack.second, startDirBack.first)
            for (s in 0..7) {
                val a = startA + PI * s / 7.0
                poly.add(Pt(s0.x + cos(a) * s0.r, s0.y + sin(a) * s0.r))
            }
        }
        return poly
    }

    private fun atan2(y: Double, x: Double) = kotlin.math.atan2(y, x)

    /** Filled circle for single-point dots. */
    fun circle(cx: Double, cy: Double, r: Double): List<Pt> {
        val steps = max(10, ceil(r * 2).toInt())
        val out = ArrayList<Pt>(steps + 1)
        for (i in 0..steps) {
            val a = 2 * PI * i / steps
            out.add(Pt(cx + cos(a) * r, cy + sin(a) * r))
        }
        return out
    }
}
