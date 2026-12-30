package com.nanote.android.ui.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.nanote.core.geometry.Geom
import com.nanote.core.ink.Outline
import com.nanote.core.model.C
import com.nanote.core.model.ImageEl
import com.nanote.core.model.InkPoint
import com.nanote.core.model.LaserMode
import com.nanote.core.model.PageDoc
import com.nanote.core.model.PageRow
import com.nanote.core.model.PageSizeId
import com.nanote.core.model.PageSizes
import com.nanote.core.model.Settings
import com.nanote.core.model.ShapeEl
import com.nanote.core.model.ShapeType
import com.nanote.core.model.StrokeEl
import com.nanote.core.model.TemplateId
import com.nanote.core.model.TextEl
import com.nanote.core.model.TextFonts
import com.nanote.core.model.ToolId
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * Page composition renderer — port of the web render.ts:
 * paper → PDF/template background → template pattern → highlighters first
 * (behind ink, no same-color stacking) → elements by z.
 * Draws to an android Canvas so the same code serves the live editor,
 * thumbnails, previews and PNG export.
 */
object PageRenderer {

    private fun parse(hex: String): Int = android.graphics.Color.parseColor(hex)

    fun pageWidth(page: PageRow, notebookPageSize: PageSizeId): Int =
        page.width ?: PageSizes.of(notebookPageSize).w

    fun paperIsDark(page: PageRow): Boolean {
        val c = parse(page.backgroundHex)
        val lum = (0.299 * ((c shr 16) and 0xFF) + 0.587 * ((c shr 8) and 0xFF) + 0.114 * (c and 0xFF)) / 255.0
        return lum < 0.45
    }

    // ---------------------------------------------------------------- template pattern
    fun drawTemplate(c: Canvas, page: PageRow, w: Int, h: Int) {
        val dark = paperIsDark(page)
        val line = if (dark) 0x24FFFFFF.toInt() else 0x4D5A6B85.toInt()
        val accent = if (dark) 0x38FFFFFF.toInt() else 0x4D1E6FF2.toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = line; strokeWidth = 1f; style = Paint.Style.STROKE }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = line; style = Paint.Style.FILL }
        val dashed = Paint(paint).apply {
            pathEffect = DashPathEffect(floatArrayOf(6f, 8f), 0f)
        }

        when (page.template) {
            TemplateId.RULED -> {
                var y = 72f
                while (y < h) { c.drawLine(0f, y, w.toFloat(), y, paint); y += 32f }
            }
            TemplateId.WIDERULED -> {
                var y = 80f
                while (y < h) { c.drawLine(0f, y, w.toFloat(), y, paint); y += 48f }
            }
            TemplateId.GRID -> {
                var x = 0f
                while (x < w) { c.drawLine(x, 0f, x, h.toFloat(), paint); x += C.GRID_PITCH }
                var y = 0f
                while (y < h) { c.drawLine(0f, y, w.toFloat(), y, paint); y += C.GRID_PITCH }
            }
            TemplateId.DOTGRID -> {
                var x = C.GRID_PITCH / 2f
                while (x < w) {
                    var y = C.GRID_PITCH / 2f
                    while (y < h) {
                        c.drawCircle(x, y, 1.7f, dot)
                        y += C.GRID_PITCH
                    }
                    x += C.GRID_PITCH
                }
            }
            TemplateId.HANDWRITING -> {
                var y = 72f
                while (y < h) {
                    c.drawLine(0f, y, w.toFloat(), y, paint)                       // baseline
                    c.drawLine(0f, y - 32f, w.toFloat(), y - 32f, dashed)          // midline
                    c.drawLine(0f, y - 56f, w.toFloat(), y - 56f, paint)           // ascender
                    y += 64f
                }
            }
            TemplateId.MUSIC -> {
                var top = 64f
                while (top < h - 60) {
                    for (i in 0 until 5) c.drawLine(0f, top + i * 14f, w.toFloat(), top + i * 14f, paint)
                    top += 128f
                }
            }
            TemplateId.ISOMETRIC -> {
                val m = w + h
                var k = -m.toFloat()
                while (k < m) {
                    c.drawLine(k, 0f, k + h, h.toFloat(), paint)                    // 90°
                    c.drawLine(0f, k, w.toFloat(), k + w * 0.577f, paint)           // 30°
                    c.drawLine(0f, k, w.toFloat(), k - w * 0.577f, paint)           // 150°
                    k += 30f
                }
            }
            TemplateId.DAILY -> {
                c.drawLine(0f, 64f, w.toFloat(), 64f, paint)
                var y = 110f
                val rowH = 110f
                while (y < h - 20) {
                    paint.color = line
                    c.drawLine(44f, y, w.toFloat() - 24f, y, paint)
                    c.drawLine(24f, y - 8f, 36f, y + 4f, paint)
                    c.drawLine(36f, y + 4f, 56f, y - 16f, paint)
                    y += rowH
                }
            }
            TemplateId.WEEKLY -> {
                val pad = 36f
                val colW = (w - pad) / 7f
                for (i in 0 until 7) {
                    val x = pad / 2f + i * colW
                    c.drawLine(x, 70f, x, h - 20f, paint)
                }
                paint.color = line
                c.drawLine(0f, 70f, w.toFloat(), 70f, paint)
            }
            TemplateId.MONTHLY -> {
                val pad = 24f
                val colW = (w - pad) / 7f
                val topY = 110f
                val rowH = (h - topY - 16f) / 5f
                paint.color = accent
                c.drawLine(0f, 64f, w.toFloat(), 64f, paint)
                for (i in 0..7) {
                    val x = pad / 2f + i * colW
                    c.drawLine(x, topY, x, h - 8f, paint)
                }
                for (r in 0..5) {
                    c.drawLine(pad / 2f, topY + r * rowH, w - pad / 2f, topY + r * rowH, paint)
                }
            }
            else -> {}
        }
    }

    // ---------------------------------------------------------------- full page
    fun drawPage(
        canvas: Canvas,
        page: PageRow,
        doc: PageDoc,
        notebookPageSize: PageSizeId,
        settings: Settings,
        bitmapFor: (String) -> Bitmap?,
        gammaOverride: Double = -1.0,
        hideIds: Set<String> = emptySet(),
    ) {
        val w = pageWidth(page, notebookPageSize).toFloat()
        val h = page.height.toFloat()
        val padX = page.padX ?: 0
        val padY = page.padY ?: 0
        // infinite-paper growth draws into the padded region
        canvas.translate(-padX.toFloat(), -padY.toFloat())
        val effW = w + padX
        val effH = h + padY

        // 1. paper
        canvas.drawRect(0f, 0f, effW, effH, Paint().apply { color = parse(page.backgroundHex) })

        // 2. PDF / image background (cover-fit)
        if (page.backgroundImageId != null) {
            val bmp = bitmapFor(page.backgroundImageId!!)
            if (bmp != null) drawCoverFit(canvas, bmp, 0f, 0f, effW, effH)
        }
        // 3. custom template image
        if (page.customTemplateImageId != null) {
            val bmp = bitmapFor(page.customTemplateImageId!!)
            if (bmp != null) drawCoverFit(canvas, bmp, 0f, 0f, effW, effH)
        }
        // 4. template pattern
        drawTemplate(canvas, page, effW.toInt(), effH.toInt())

        // 5. highlighters first — grouped per color so same-color passes never stack
        val gamma = if (gammaOverride >= 0) gammaOverride else settings.pressureCurve
        val hiAlpha = (settings.highlighterOpacity / 100.0).coerceIn(0.03, 1.0)
        val hiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0
        }
        val hiByColor = doc.elements
            .filter { it is StrokeEl && it.tool == ToolId.HIGHLIGHTER && it.id !in hideIds }
            .groupBy { (it as StrokeEl).color }
        for ((color, strokes) in hiByColor) {
            hiPaint.color = parse(color)
            hiPaint.alpha = (255 * hiAlpha).toInt()
            val p = Path()
            for (el in strokes) {
                val s = el as StrokeEl
                pathOutline(p, s, gamma)
            }
            canvas.drawPath(p, hiPaint)
        }

        // 6. remaining elements by z (highlighters already drawn)
        val elements = doc.elements
            .filter { it.id !in hideIds && !(it is StrokeEl && it.tool == ToolId.HIGHLIGHTER) }
            .sortedBy { it.z }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val shapeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (el in elements) {
            when (el) {
                is StrokeEl -> {
                    strokePaint.color = parse(el.color)
                    val p = Path()
                    pathOutline(p, el, gamma)
                    canvas.drawPath(p, strokePaint)
                }
                is TextEl -> drawTextEl(canvas, el)
                is ShapeEl -> drawShapeEl(canvas, el, linePaint, shapeFill)
                is ImageEl -> drawImageEl(canvas, el, bitmapFor)
            }
        }
        canvas.translate(padX.toFloat(), padY.toFloat())
    }

    private fun drawCoverFit(c: Canvas, bmp: Bitmap, x: Float, y: Float, w: Float, h: Float) {
        val scale = maxOf(w / bmp.width, h / bmp.height)
        val dw = bmp.width * scale
        val dh = bmp.height * scale
        val m = Matrix().apply {
            setScale(scale, scale)
            postTranslate(x + (w - dw) / 2f, y + (h - dh) / 2f)
        }
        c.drawBitmap(bmp, m, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    // ---------------------------------------------------------------- stroke outline path
    fun pathOutline(p: Path, s: StrokeEl, gamma: Double) {
        val pts = s.points
        if (pts.isEmpty()) return
        // velocity for brush thinning
        val ops = ArrayList<Outline.OP>(pts.size)
        var prevX = pts[0].x; var prevY = pts[0].y; var prevT = pts[0].t.toDouble()
        for (i in pts.indices) {
            val q = pts[i]
            val dt = if (q.t > prevT) (q.t - prevT) else 1.0
            val v = if (i == 0) 0.4 else min(5.0, kotlin.math.hypot(q.x - prevX, q.y - prevY) / dt)
            ops.add(Outline.OP(q.x, q.y, q.p, v))
            prevX = q.x; prevY = q.y; prevT = q.t.toDouble()
        }
        val poly = Outline.computeOutline(ops, s.tool, s.width, gamma)
        if (poly.isEmpty()) return
        p.moveTo(poly[0].x.toFloat(), poly[0].y.toFloat())
        for (i in 1 until poly.size) p.lineTo(poly[i].x.toFloat(), poly[i].y.toFloat())
        p.close()
    }

    // ---------------------------------------------------------------- text
    private fun drawTextEl(c: Canvas, el: TextEl) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parse(el.color)
            textSize = el.size.toFloat()
            typeface = Typeface.create(fontFamily(el.fontId), if (el.bold) Typeface.BOLD else Typeface.NORMAL)
            isUnderlineText = el.underline
            textSkewX = if (el.italic) -0.25f else 0f
            textAlign = when (el.align) {
                com.nanote.core.model.TextAlign.CENTER -> Paint.Align.CENTER
                com.nanote.core.model.TextAlign.END -> Paint.Align.RIGHT
                else -> Paint.Align.LEFT
            }
        }
        val lines = el.text.split("\n")
        val lineH = el.size * 1.35
        lines.forEachIndexed { i, line ->
            val bx = when (el.align) {
                com.nanote.core.model.TextAlign.CENTER -> el.x.toFloat() + el.w.toFloat() / 2
                com.nanote.core.model.TextAlign.END -> el.x.toFloat() + el.w.toFloat()
                else -> el.x.toFloat()
            }
            val by = el.y.toFloat() + el.size.toFloat() + i * lineH.toFloat()
            if (paint.isUnderlineText) {
                paint.isUnderlineText = false
                c.drawText(line, bx, by, paint)
                val wpx = paint.measureText(line)
                val ux = when (el.align) {
                    com.nanote.core.model.TextAlign.CENTER -> bx - wpx / 2
                    com.nanote.core.model.TextAlign.END -> bx - wpx
                    else -> bx
                }
                c.drawRect(ux, by + 2, ux + wpx, by + 2 + max(1f, el.size.toFloat() * 0.06f), Paint().apply { color = paint.color })
            } else {
                c.drawText(line, bx, by, paint)
            }
        }
    }

    internal fun fontFamily(id: String): Typeface =
        when (TextFonts.of(id).androidFamily) {
            "serif" -> Typeface.SERIF
            "monospace" -> Typeface.MONOSPACE
            else -> Typeface.SANS_SERIF
        }

    // ---------------------------------------------------------------- shapes
    private fun drawShapeEl(c: Canvas, el: ShapeEl, line: Paint, fill: Paint) {
        val path = shapePath(el)
        val fc = el.fill
        if (fc != null) {
            fill.color = parse(fc)
            fill.alpha = (255 * el.fillOpacity.coerceIn(0.0, 1.0)).toInt()
            c.drawPath(path, fill)
        }
        line.color = parse(el.stroke)
        line.strokeWidth = el.strokeWidth.toFloat().coerceAtLeast(0.5f)
        c.drawPath(path, line)
    }

    fun shapePath(el: ShapeEl): Path {
        val p = Path()
        val x = el.x.toFloat(); val y = el.y.toFloat()
        val w = el.w.toFloat(); val h = el.h.toFloat()
        when (el.shape) {
            ShapeType.LINE -> { p.moveTo(x, y); p.lineTo(x + w, y + h) }
            ShapeType.ARROW -> {
                p.moveTo(x, y); p.lineTo(x + w, y + h)
                // head at the end
                val ang = Math.atan2(el.h, el.w)
                val hl = min(24.0, kotlin.math.hypot(el.w, el.h) * 0.25)
                val ex = (x + w); val ey = (y + h)
                p.moveTo(ex, ey)
                p.lineTo((ex - hl * cos(ang - 0.45)).toFloat(), (ey - hl * sin(ang - 0.45)).toFloat())
                p.moveTo(ex, ey)
                p.lineTo((ex - hl * cos(ang + 0.45)).toFloat(), (ey - hl * sin(ang + 0.45)).toFloat())
            }
            ShapeType.DARROW -> {
                p.moveTo(x, y); p.lineTo(x + w, y + h)
                val ang = Math.atan2(el.h, el.w)
                val hl = min(24.0, kotlin.math.hypot(el.w, el.h) * 0.25)
                for ((px, py, dir) in listOf(
                    Triple(x, y, -1.0), Triple(x + w, y + h, 1.0),
                )) {
                    val ex = px + w * dir; val ey = py + h * dir
                    p.moveTo(px.toFloat(), py.toFloat())
                    p.lineTo(
                        ((px + w * dir) - hl * dir * cos(ang - 0.45) * if (dir > 0) 1 else 1).toFloat(),
                        ((py + h * dir) - hl * dir * sin(ang - 0.45)).toFloat(),
                    )
                }
            }
            ShapeType.ARC -> {
                val rect = RectF(x, y, x + w, y + h)
                val sweep = 180f
                p.arcTo(rect, 180f, sweep)
            }
            ShapeType.RECT -> p.addRect(x, y, x + w, y + h, Path.Direction.CW)
            ShapeType.RRECT -> p.addRoundRect(RectF(x, y, x + w, y + h), min(w, h) / 6f, min(w, h) / 6f, Path.Direction.CW)
            ShapeType.ELLIPSE -> p.addOval(RectF(x, y, x + w, y + h), Path.Direction.CW)
            ShapeType.TRIANGLE -> {
                p.moveTo(x + w / 2, y); p.lineTo(x + w, y + h); p.lineTo(x, y + h); p.close()
            }
            ShapeType.STAR -> {
                val cx = x + w / 2; val cy = y + h / 2
                val rx = w / 2; val ry = h / 2
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) 1.0 else 0.45
                    val a = -Math.PI / 2 + i * Math.PI / 5
                    val px = cx + rx * r * cos(a)
                    val py = cy + ry * r * sin(a)
                    if (i == 0) p.moveTo(px.toFloat(), py.toFloat()) else p.lineTo(px.toFloat(), py.toFloat())
                }
                p.close()
            }
            ShapeType.HEXAGON -> {
                val cx = x + w / 2; val cy = y + h / 2
                for (i in 0 until 6) {
                    val a = Math.PI / 6 + i * Math.PI / 3
                    val px = cx + (w / 2) * cos(a)
                    val py = cy + (h / 2) * sin(a)
                    if (i == 0) p.moveTo(px.toFloat(), py.toFloat()) else p.lineTo(px.toFloat(), py.toFloat())
                }
                p.close()
            }
            ShapeType.POLYGON -> {
                val cx = x + w / 2; val cy = y + h / 2
                val sides = el.sides.coerceIn(3, 12)
                for (i in 0 until sides) {
                    val a = -Math.PI / 2 + i * 2 * Math.PI / sides
                    val px = cx + (w / 2) * cos(a)
                    val py = cy + (h / 2) * sin(a)
                    if (i == 0) p.moveTo(px.toFloat(), py.toFloat()) else p.lineTo(px.toFloat(), py.toFloat())
                }
                p.close()
            }
            ShapeType.FREEFORM -> {
                el.pts?.let { vs ->
                    vs.forEachIndexed { i, v ->
                        val px = x + w * v.x
                        val py = y + h * v.y
                        if (i == 0) p.moveTo(px.toFloat(), py.toFloat()) else p.lineTo(px.toFloat(), py.toFloat())
                    }
                    if (el.closed) p.close()
                }
            }
        }
        if (el.rotation != 0.0) {
            val m = Matrix()
            m.setRotate(Math.toDegrees(el.rotation).toFloat(), x + w / 2, y + h / 2)
            p.transform(m)
        }
        return p
    }

    // ---------------------------------------------------------------- images
    private fun drawImageEl(c: Canvas, el: ImageEl, bitmapFor: (String) -> Bitmap?) {
        val bmp = bitmapFor(el.imageId) ?: return
        val m = Matrix()
        m.setRotate(Math.toDegrees(el.rotation).toFloat(), (el.w / 2).toFloat(), (el.h / 2).toFloat())
        m.postTranslate(el.x.toFloat(), el.y.toFloat())
        val sx = if (el.flipH) -1f else 1f
        val sy = if (el.flipV) -1f else 1f
        val draw = Matrix(m)
        draw.preScale(sx, sy, (el.w / 2).toFloat(), (el.h / 2).toFloat())
        c.save()
        c.rotate(Math.toDegrees(el.rotation).toFloat(), (el.x + el.w / 2).toFloat(), (el.y + el.h / 2).toFloat())
        val src = android.graphics.Rect(0, 0, bmp.width, bmp.height)
        el.crop?.let { cr ->
            src.set(
                (cr.x * bmp.width).toInt(), (cr.y * bmp.height).toInt(),
                ((cr.x + cr.w) * bmp.width).toInt(), ((cr.y + cr.h) * bmp.height).toInt(),
            )
        }
        val dst = RectF(el.x.toFloat(), el.y.toFloat(), (el.x + el.w).toFloat(), (el.y + el.h).toFloat())
        c.drawBitmap(bmp, src, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        c.restore()
    }

    // ---------------------------------------------------------------- live stroke / overlays (for the editor surface)
    fun drawLiveStroke(c: Canvas, pageId: String, ls: EditorViewModel.LiveStroke, gamma: Double, offsetX: Float, offsetY: Float) {
        if (ls.pageId != pageId || ls.points.isEmpty()) return
        val s = StrokeEl(
            id = "live", tool = if (ls.tool == com.nanote.core.model.EditorTool.HIGHLIGHTER) ToolId.HIGHLIGHTER else ToolId.FOUNTAIN,
            color = ls.color, width = ls.width,
            points = ls.points, z = 0.0,
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = parse(ls.color)
        }
        val p = Path()
        pathOutline(p, s, gamma)
        c.save()
        c.translate(offsetX, offsetY)
        c.drawPath(p, paint)
        c.restore()
    }

    /** Laser trail with per-point comet fade (normal) or shared timed fade. */
    fun drawLaser(c: Canvas, trail: List<EditorViewModel.LaserPoint>, settings: Settings, now: Long, worldOffsetX: Float, worldOffsetY: Float) {
        if (trail.isEmpty()) return
        val timed = settings.laserMode == LaserMode.TIMED
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            setShadowLayer(12f, 0f, 0f, android.graphics.Color.argb(140, 255, 80, 80))
        }
        c.save()
        c.translate(worldOffsetX, worldOffsetY)
        if (trail.size == 1) {
            val q = trail[0]
            paint.color = parse("#E5484D")
            paint.alpha = 230
            c.drawCircle(q.x.toFloat(), q.y.toFloat(), 8f, paint)
            c.restore()
            return
        }
        for (i in 1 until trail.size) {
            val a = trail[i - 1]; val b = trail[i]
            val alpha: Double = when {
                timed -> {
                    val fadeStart = 1000L * settings.laserFadeSec
                    val idle = now - trail.maxOf { it.t }
                    if (idle < fadeStart) 0.9 else 0.9 * (1.0 - (idle - fadeStart).coerceAtLeast(0) / C.LASER_TIMED_FADE_MS.toDouble())
                }
                else -> 0.9 * (1.0 - (now - b.t) / C.LASER_MS.toDouble())
            }
            if (alpha <= 0.02) continue
            paint.color = parse("#E5484D")
            paint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
            // smooth quadratic segment
            val mid = Pair((a.x + b.x) / 2, (a.y + b.y) / 2)
            val path = Path()
            path.moveTo(a.x.toFloat(), a.y.toFloat())
            path.quadTo(a.x.toFloat(), a.y.toFloat(), mid.first.toFloat(), mid.second.toFloat())
            path.lineTo(b.x.toFloat(), b.y.toFloat())
            c.drawPath(path, paint)
        }
        c.restore()
    }

    // ---------------------------------------------------------------- bitmap rendering (thumbnails / export / previews)
    fun renderPageBitmap(
        page: PageRow,
        doc: PageDoc,
        notebookPageSize: PageSizeId,
        settings: Settings,
        bitmapFor: (String) -> Bitmap?,
        scale: Float,
    ): Bitmap {
        val w = ((page.width ?: PageSizes.of(notebookPageSize).w) + (page.padX ?: 0)).toFloat()
        val h = (page.height + (page.padY ?: 0)).toFloat()
        val bmp = Bitmap.createBitmap(maxOf(1, (w * scale).toInt()), maxOf(1, (h * scale).toInt()), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.save()
        canvas.scale(scale, scale)
        drawPage(canvas, page, doc, notebookPageSize, settings, bitmapFor)
        canvas.restore()
        return bmp
    }
}
