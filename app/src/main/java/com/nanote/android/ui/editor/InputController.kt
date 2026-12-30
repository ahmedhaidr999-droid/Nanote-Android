package com.nanote.android.ui.editor

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import com.nanote.core.model.C
import com.nanote.core.model.EditorTool
import com.nanote.core.model.InkPoint
import com.nanote.core.model.PageRow
import com.nanote.core.model.PenAction
import com.nanote.core.model.StrokeEl
import com.nanote.core.model.ToolId
import com.nanote.core.geometry.Geom
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * The ink input state machine — faithful port of the web InkSurface:
 * pen-first palm rejection, gesture routing (stroke / erase / lasso / shape /
 * laser / pan / pinch), stylus button patterns, finger tap gestures and the
 * 420 ms PDF text long-press.
 */
class InputController(
    private val vm: EditorViewModel,
    private val onTextPick: (page: PageRow, x: Double, y: Double) -> Unit,
    private val onQuickExport: () -> Unit,
    private val onToggleToolbar: () -> Unit,
) {
    enum class Mode { NONE, STROKE, ERASE, LASSO, SHAPE, PAN, PINCH, LASER }
    enum class PType { PEN, ERASER_TOOL, FINGER }

    private class Tracked(var x: Double, var y: Double, val type: PType)

    private var mode = Mode.NONE
    private val pointers = LinkedHashMap<Int, Tracked>()
    private var touchCount = 0

    // pinch
    private var pinchD0 = 0.0
    private var pinchScale0 = 1.0
    private var pinchMid0X = 0.0
    private var pinchMid0Y = 0.0
    private var pinchMoved = false
    private var twoTapT0 = 0L

    // taps
    private var lastTapT = 0L
    private var lastTapX = 0.0
    private var lastTapY = 0.0
    private var downX = 0.0
    private var downY = 0.0
    private var downT = 0L

    // stroke session
    private var pSmooth = 0.5
    private var straight = false
    private var firstPtX = 0.0
    private var firstPtY = 0.0
    private var strokeT0 = 0L
    private var lastMinDist = 0.7
    private var lastX = 0.0
    private var lastY = 0.0

    // eraser
    private val eraseHits = HashSet<String>()
    private var erasePageId: String? = null
    private var eraseWX = 0.0
    private var eraseLocalY = 0.0

    // lasso
    private var lassoPageId: String? = null
    private val lassoPoly = ArrayList<Pair<Double, Double>>()

    // shape
    private var shapePageId: String? = null
    private var shapeAnchorX = 0.0
    private var shapeAnchorY = 0.0
    private var shapeEndX = 0.0
    private var shapeEndY = 0.0

    // pan
    private var panLastX = -1.0
    private var panLastY = -1.0

    // pen double-tap bookkeeping
    private var pendingTapAt = 0L
    private var pendingTapX = 0.0
    private var pendingTapY = 0.0

    // momentary tool (barrel-hold)
    private var momentaryTool: EditorTool? = null

    // text long-press
    private val handler = Handler(Looper.getMainLooper())
    private var textHoldScheduled = false
    private var textHoldPageId: String? = null
    private var textHoldWX = 0.0
    private var textHoldLocalY = 0.0
    private var textHoldLastX = 0.0
    private var textHoldLastY = 0.0
    private val textHoldRunnable = Runnable {
        if (textHoldScheduled) {
            textHoldScheduled = false
            val pid = textHoldPageId
            val page = vm.pages.value.find { it.id == pid }
            if (page != null) onTextPick(page, textHoldWX, textHoldLocalY)
        }
    }

    var viewW = 1.0
    var viewH = 1.0

    /** Physical px → CSS px scale (web thresholds are CSS px); set from the view. */
    var pxToCss = 1.0

    private fun now(): Long = android.os.SystemClock.elapsedRealtime()

    // ------------------------------------------------------------- coordinates
    private fun toWorld(sx: Double, sy: Double): Pair<Double, Double> {
        val v = vm.vp.value
        return (sx - v.tx) / v.scale to (sy - v.ty) / v.scale
    }

    private fun contactAxis(e: MotionEvent, i: Int): Double {
        val maj = e.getTouchMajor(i).toDouble()
        val mnr = e.getTouchMinor(i).toDouble()
        val raw = if (maj > 0 || mnr > 0) max(maj, mnr) else 12.0 / pxToCss
        return raw * pxToCss
    }

    private fun ptype(e: MotionEvent, i: Int): PType = when (e.getToolType(i)) {
        MotionEvent.TOOL_TYPE_STYLUS -> PType.PEN
        MotionEvent.TOOL_TYPE_ERASER -> PType.ERASER_TOOL
        else -> PType.FINGER
    }

    private fun buttons(e: MotionEvent): Int {
        val st = e.buttonState
        var b = 0
        if (st and MotionEvent.BUTTON_STYLUS_PRIMARY != 0) b = b or com.nanote.core.engine.PenEngine.BTN_BARREL
        if (st and MotionEvent.BUTTON_STYLUS_SECONDARY != 0) b = b or com.nanote.core.engine.PenEngine.BTN_BARREL2
        if (e.getToolType(e.actionIndex) == MotionEvent.TOOL_TYPE_ERASER) b = b or com.nanote.core.engine.PenEngine.BTN_ERASER
        return b
    }

    private fun tilt(e: MotionEvent, i: Int): Pair<Double, Double> =
        e.getAxisValue(MotionEvent.AXIS_TILT, i).toDouble() to
            e.getAxisValue(MotionEvent.AXIS_ORIENTATION, i).toDouble()

    // ------------------------------------------------------------- pen buttons
    // Web penengine.ts runs ONE edge-detect + pattern machine over every pen
    // event — hover AND contact — firing press/double patterns immediately and
    // the long pattern after 650 ms. Hover-only edge detection lost two web
    // behaviors: barrel pressed WHILE WRITING (S Pen button mid-stroke, bound
    // to pressWriting) and long-press actions entirely. This is the port.
    private var lastButtons = 0
    private val btnLongTimers = HashMap<com.nanote.core.engine.PenEngine.Trigger, Runnable>()

    private fun scheduleBtnLong(trig: com.nanote.core.engine.PenEngine.Trigger, writing: Boolean) {
        cancelBtnLong(trig)
        val r = Runnable {
            btnLongTimers.remove(trig)
            val act = vm.penEngine.onTriggerLong(trig, now(), writing)
            if (act != PenAction.NONE) runPenAction(act)
        }
        btnLongTimers[trig] = r
        handler.postDelayed(r, com.nanote.core.engine.PenEngine.LONG_MS)
    }

    private fun cancelBtnLong(trig: com.nanote.core.engine.PenEngine.Trigger) {
        btnLongTimers.remove(trig)?.let { handler.removeCallbacks(it) }
    }

    private fun handleButtons(b: Int, t: Long, writing: Boolean) {
        for (trig in com.nanote.core.engine.PenEngine.Trigger.entries) {
            if (trig == com.nanote.core.engine.PenEngine.Trigger.ERASER) continue // TOOL_TYPE_ERASER → momentary eraser (port convention)
            val bit = when (trig) {
                com.nanote.core.engine.PenEngine.Trigger.BARREL -> com.nanote.core.engine.PenEngine.BTN_BARREL
                com.nanote.core.engine.PenEngine.Trigger.BARREL2 -> com.nanote.core.engine.PenEngine.BTN_BARREL2
                else -> continue
            }
            val pressed = (b and bit) != 0
            val was = (lastButtons and bit) != 0
            if (pressed && !was) {
                val act = vm.penEngine.onTriggerDown(trig, t, writing)
                if (act != PenAction.NONE) runPenAction(act)
                scheduleBtnLong(trig, writing)
            } else if (!pressed && was) {
                vm.penEngine.onTriggerUp(trig)
                cancelBtnLong(trig)
            }
        }
        lastButtons = b
    }

    // ------------------------------------------------------------- hover feeds rejection only (no cursor ring)

    fun onHover(e: MotionEvent) {
        val i = e.actionIndex
        val p = e.getPressure(i).toDouble()
        val t = now()
        val b = buttons(e)
        handleButtons(b, t, writing = false)
        vm.penEngine.observe(p, b, tilt(e, i).first, tilt(e, i).second, t)
        vm.palmGate.onPenEvent(down = false, pressure = p, t)
    }

    // ------------------------------------------------------------- dispatch
    fun onTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> onDown(e)
            MotionEvent.ACTION_MOVE -> onMove(e)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> onUp(e)
        }
    }

    private fun onDown(e: MotionEvent) {
        val i = e.actionIndex
        val pid = e.getPointerId(i)
        val x = e.getX(i).toDouble()
        val y = e.getY(i).toDouble()
        val type = ptype(e, i)
        val t = now()

        if (type == PType.PEN || type == PType.ERASER_TOOL) {
            val p = e.getPressure(i).toDouble()
            vm.palmGate.onPenEvent(down = true, pressure = p, t)
            handleButtons(buttons(e), t, writing = true)
            vm.penEngine.observe(p, buttons(e), tilt(e, i).first, tilt(e, i).second, t)
            vm.penEngine.onTipDown(t)
            if (type == PType.ERASER_TOOL) holdMomentaryTool(EditorTool.ERASER)

            // pen-tip double-tap → bound action
            if (t - pendingTapAt < C.DBLTAP_GAP_MS && hypot(x - pendingTapX, y - pendingTapY) * pxToCss < C.DBLTAP_DIST_PX) {
                pendingTapAt = 0
                if (vm.settings.value.penShortcutsOn) runPenAction(vm.settings.value.penShortcuts.doubleTap)
                mode = Mode.NONE
                return
            }
            pendingTapAt = t; pendingTapX = x; pendingTapY = y
        } else {
            // PALM GATE — never track rejected pointers
            if (vm.palmGate.rejectTouch(contactAxis(e, i), t)) return
        }

        pointers[pid] = Tracked(x, y, type)
        if (type == PType.FINGER) {
            touchCount++
            twoTapT0 = if (touchCount == 2) t else 0L
        }

        if (pointers.size == 2) {
            cancelPendingModes()
            val list = pointers.values.toList()
            val (a, b) = list[0] to list[1]
            pinchD0 = hypot(a.x - b.x, a.y - b.y)
            if (pinchD0 * pxToCss > 10) { // web gate is CSS px
                pinchScale0 = vm.vp.value.scale
                pinchMid0X = (a.x + b.x) / 2
                pinchMid0Y = (a.y + b.y) / 2
                mode = Mode.PINCH
            } else {
                mode = Mode.NONE
            }
            return
        }
        if (pointers.size > 2) return

        downX = x; downY = y; downT = t

        val tool = vm.tool.value
        val isPen = type != PType.FINGER

        // fingers that cannot draw navigate (unless lasso/text)
        if (!isPen) {
            val canDraw = vm.palmGate.canDrawWithTouch(contactAxis(e, i), t)
            if (!canDraw && tool != EditorTool.LASSO && tool != EditorTool.TEXT) {
                startPan()
                return
            }
        }
        if (tool == EditorTool.PAN) {
            startPan()
            return
        }

        val (wx, wy) = toWorld(x, y)
        val hit = vm.pageAtWorld(wy) ?: run { startPan(); return }
        val page = hit.first
        val localY = hit.second

        // schedule the 420 ms PDF text long-press (any tool except eraser/laser)
        if (page.backgroundImageId != null && tool != EditorTool.ERASER && tool != EditorTool.LASER) {
            textHoldScheduled = true
            textHoldPageId = page.id
            textHoldWX = wx
            textHoldLocalY = localY
            textHoldLastX = x
            textHoldLastY = y
            handler.postDelayed(textHoldRunnable, C.TEXT_HOLD_MS)
        }

        when (tool) {
            EditorTool.ERASER -> {
                mode = Mode.ERASE
                eraseHits.clear()
                erasePageId = page.id
                eraseWX = wx
                eraseLocalY = localY
                eraseSweep(wx, localY)
            }
            EditorTool.LASSO -> {
                mode = Mode.LASSO
                lassoPageId = page.id
                lassoPoly.clear()
                lassoPoly.add(wx to localY)
            }
            EditorTool.SHAPE -> {
                mode = Mode.SHAPE
                shapePageId = page.id
                shapeAnchorX = wx; shapeAnchorY = localY
                shapeEndX = wx; shapeEndY = localY
            }
            EditorTool.LASER -> {
                mode = Mode.LASER
                appendLaser(wx, localY)
            }
            EditorTool.TEXT -> mode = Mode.NONE
            else -> startStroke(page, wx, localY, e, i)
        }
    }

    private fun onMove(e: MotionEvent) {
        val t = now()
        val hist = e.historySize
        for (i in 0 until e.pointerCount) {
            val pid = e.getPointerId(i)
            val tr = pointers[pid] ?: continue
            val type = tr.type
            // coalesced (batched) samples first — exactly the web getCoalescedEvents()
            for (h in 0 until hist) {
                sample(
                    tr,
                    e.getHistoricalX(i, h).toDouble(), e.getHistoricalY(i, h).toDouble(),
                    e.getHistoricalPressure(i, h).toDouble(), t,
                )
            }
            if (type == PType.PEN) handleButtons(buttons(e), t, writing = true)
            sample(tr, e.getX(i).toDouble(), e.getY(i).toDouble(), e.getPressure(i).toDouble(), t)
            tr.x = e.getX(i).toDouble()
            tr.y = e.getY(i).toDouble()
        }
    }

    private fun sample(tr: Tracked, x: Double, y: Double, pressure: Double, t: Long) {
        if (tr.type == PType.PEN) {
            vm.penEngine.observe(pressure, 0, 0.0, 0.0, t)
            vm.palmGate.onPenEvent(down = true, pressure = pressure, t)
        }
        when (mode) {
            Mode.PINCH -> {
                val list = pointers.values.toList()
                if (list.size == 2) {
                    // this sample moves tr; the other pointer keeps its tracked pos
                    val a = list[0]; val b = list[1]
                    val ax = if (a === tr) x else a.x
                    val ay = if (a === tr) y else a.y
                    val bx = if (b === tr) x else b.x
                    val by = if (b === tr) y else b.y
                    val d = hypot(ax - bx, ay - by)
                    val midX = (ax + bx) / 2
                    val midY = (ay + by) / 2
                    if (d * pxToCss > 10 && pinchD0 * pxToCss > 10) { // web gates are CSS px
                        val v = vm.vp.value
                        val w0x = (pinchMid0X - v.tx) / pinchScale0
                        val w0y = (pinchMid0Y - v.ty) / pinchScale0
                        val scale = vm.clampScale(pinchScale0 * d / pinchD0)
                        vm.setVp(scale, midX - w0x * scale, midY - w0y * scale)
                        if (abs(d - pinchD0) * pxToCss > 6 || hypot(midX - pinchMid0X, midY - pinchMid0Y) * pxToCss > 8) pinchMoved = true
                    }
                }
            }
            Mode.PAN -> {
                if (panLastX >= 0) {
                    val v = vm.vp.value
                    vm.setVp(v.scale, v.tx + (x - panLastX), v.ty + (y - panLastY))
                }
                panLastX = x; panLastY = y
            }
            Mode.STROKE -> appendStrokePoint(x, y, pressure, t)
            Mode.ERASE -> {
                val (wx, wyWorld) = toWorld(x, y)
                val hit = vm.pageAtWorld(wyWorld)
                if (hit != null) eraseSweep(wx, hit.second)
            }
            Mode.LASSO -> {
                val (wx, wyWorld) = toWorld(x, y)
                val hit = vm.pageAtWorld(wyWorld)
                if (hit != null && hit.first.id == lassoPageId) {
                    val p = lassoPoly.lastOrNull()
                    if (p == null || hypot(wx - p.first, hit.second - p.second) > 2.0) {
                        lassoPoly.add(wx to hit.second)
                        val pid = lassoPageId
                        if (pid != null) vm.liveLasso.value = pid to ArrayList(lassoPoly)
                    }
                }
            }
            Mode.SHAPE -> {
                val (wx, wyWorld) = toWorld(x, y)
                val hit = vm.pageAtWorld(wyWorld)
                if (hit != null) {
                    shapeEndX = wx
                    shapeEndY = hit.second
                }
            }
            Mode.LASER -> {
                val (wx, wyWorld) = toWorld(x, y)
                val hit = vm.pageAtWorld(wyWorld)
                if (hit != null) appendLaser(wx, hit.second)
            }
            else -> {}
        }
        if (textHoldScheduled && hypot(x - textHoldLastX, y - textHoldLastY) * pxToCss > C.TEXT_SLOP_TOUCH) {
            cancelTextHold()
        }
    }

    private fun onUp(e: MotionEvent) {
        val i = e.actionIndex
        val pid = e.getPointerId(i)
        val known = pointers.remove(pid) != null
        val type = ptype(e, i)
        val t = now()
        val upX = e.getX(i).toDouble()
        val upY = e.getY(i).toDouble()

        if (type == PType.PEN || type == PType.ERASER_TOOL) {
            val p = e.getPressure(i).toDouble()
            vm.palmGate.onPenUp(t)
            handleButtons(buttons(e), t, writing = false) // release edges; barrel still held keeps its timers
            vm.penEngine.observe(p, buttons(e), tilt(e, i).first, tilt(e, i).second, t)
            vm.penEngine.onTipUp()
            restoreMomentaryTool()
        }
        if (type == PType.FINGER && known) {
            touchCount = (touchCount - 1).coerceAtLeast(0)
            if (touchCount == 0 && twoTapT0 > 0) {
                val t0 = twoTapT0
                twoTapT0 = 0
                if (!pinchMoved && !twoTapFired && t - t0 < C.TWOFINGER_MS) {
                    twoTapFired = true
                    runFingerAction(vm.settings.value.fingerGestures.twoFingerTap)
                }
            } else if (touchCount > 1) twoTapT0 = 0
        }

        when (mode) {
            Mode.STROKE -> commitStroke()
            Mode.ERASE -> commitErase()
            Mode.LASSO -> commitLasso()
            Mode.SHAPE -> commitShape()
            else -> {}
        }
        cancelTextHold()

        val quick = hypot(upX - downX, upY - downY) * pxToCss < C.QUICK_TAP_PX && t - downT < C.QUICK_TAP_MS
        if (quick && type == PType.FINGER) {
            if (t - lastTapT < C.FINGER_DBLTAP_MS && hypot(upX - lastTapX, upY - lastTapY) * pxToCss < C.FINGER_DBLTAP_PX) {
                lastTapT = 0
                runFingerAction(vm.settings.value.fingerGestures.doubleTap)
            } else {
                lastTapT = t; lastTapX = upX; lastTapY = upY
            }
        }

        if (pointers.isEmpty()) {
            mode = Mode.NONE
            pinchMoved = false
            twoTapFired = false
            vm.liveStroke.value = null
        }
    }

    private var twoTapFired = false

    private fun cancelTextHold() {
        textHoldScheduled = false
        handler.removeCallbacks(textHoldRunnable)
    }

    // ------------------------------------------------------------- stroke
    private fun startStroke(page: PageRow, wx: Double, localY: Double, e: MotionEvent, i: Int) {
        val tool = vm.tool.value
        val toolId: ToolId = when (tool) {
            EditorTool.FOUNTAIN -> ToolId.FOUNTAIN
            EditorTool.BALLPOINT -> ToolId.BALLPOINT
            EditorTool.BRUSH -> ToolId.BRUSH
            EditorTool.FINELINER -> ToolId.FINELINER
            EditorTool.HIGHLIGHTER -> ToolId.HIGHLIGHTER
            EditorTool.LASER -> ToolId.LASER
            else -> ToolId.FINELINER
        }
        val ts = vm.toolState(toolId)
        val pressure = pressureOf(e, i, tool)
        pSmooth = pressure
        straight = (tool == EditorTool.HIGHLIGHTER && vm.highlighterStraight.value)
        firstPtX = wx
        firstPtY = localY
        lastX = wx
        lastY = localY
        strokeT0 = now()
        lastMinDist = (0.7 / vm.vp.value.scale).coerceIn(0.25, 2.5)
        mode = Mode.STROKE
        vm.liveStroke.value = EditorViewModel.LiveStroke(
            page.id, tool, ts.color, ts.width,
            ArrayList(listOf(InkPoint(wx, localY, pSmooth, 1))),
        )
    }

    private fun pressureOf(e: MotionEvent, i: Int, tool: EditorTool): Double {
        val raw = e.getPressure(i).toDouble()
        val norm = vm.penEngine.normalizePressure(raw)
        return if (tool == EditorTool.FOUNTAIN || tool == EditorTool.BRUSH) {
            val (tx, ty) = tilt(e, i)
            vm.penEngine.tiltWidened(norm, tx, ty)
        } else norm
    }

    private fun appendStrokePoint(x: Double, y: Double, pressure: Double, t: Long) {
        val ls = vm.liveStroke.value ?: return
        val (wx, wyWorld) = toWorld(x, y)
        val hit = vm.pageAtWorld(wyWorld)
        val localY = hit?.second ?: wyWorld
        val pageW = (hit?.first?.width
            ?: com.nanote.core.model.PageSizes.of(vm.notebook.value?.pageSize ?: com.nanote.core.model.PageSizeId.A4P).w).toDouble()
        val cx = wx.coerceIn(-200.0, pageW + 200.0)
        pSmooth += (pressure - pSmooth) * 0.6
        val elapsed = max(1L, t - strokeT0)
        if (straight) {
            ls.points.clear()
            ls.points.add(InkPoint(firstPtX, firstPtY, pSmooth, 1))
            ls.points.add(InkPoint(cx, localY, pSmooth, elapsed))
            vm.liveStroke.value = ls
            return
        }
        if (hypot(cx - lastX, localY - lastY) < lastMinDist) return
        lastX = cx; lastY = localY
        ls.points.add(InkPoint(cx, localY, pSmooth, elapsed))
        if (ls.points.size >= C.AUTO_CONTINUE_PTS) commitStroke(restart = true)
        vm.liveStroke.value = ls
    }

    private fun commitStroke(restart: Boolean = false) {
        val ls = vm.liveStroke.value ?: return
        if (ls.points.isEmpty()) { vm.liveStroke.value = null; return }
        val toolId: ToolId = when (ls.tool) {
            EditorTool.FOUNTAIN -> ToolId.FOUNTAIN
            EditorTool.BALLPOINT -> ToolId.BALLPOINT
            EditorTool.BRUSH -> ToolId.BRUSH
            EditorTool.FINELINER -> ToolId.FINELINER
            EditorTool.HIGHLIGHTER -> ToolId.HIGHLIGHTER
            else -> ToolId.FINELINER
        }
        val stroke = StrokeEl(
            id = com.nanote.core.util.Uid.uid(),
            tool = toolId,
            color = ls.color,
            width = ls.width,
            points = ls.points,
            z = 0.0,
        )
        val pageId = ls.pageId
        val lastPt = ls.points.last()
        vm.viewModelLaunch {
            vm.ensureDoc(pageId)
            vm.addElements(pageId, listOf(stroke), "draw")
        }
        vm.liveStroke.value = if (restart) {
            EditorViewModel.LiveStroke(pageId, ls.tool, ls.color, ls.width, ArrayList(listOf(lastPt)))
        } else null
    }

    // ------------------------------------------------------------- eraser
    private fun eraseSweep(wx: Double, localY: Double) {
        val pageId = erasePageId ?: return
        val r = vm.eraser.value.second / 2 / vm.vp.value.scale
        val doc = vm.docOf(pageId)
        var changed = false
        fun testAt(x: Double, y: Double) {
            for (el in doc.elements) {
                if (el.id in eraseHits) continue
                // web InkSurface: strokeIntersectsCircle(el, x, y, r) — the disc radius is
                // NOT inflated by the stroke width (geometry.ts distToStroke is the pure
                // centerline distance), so we match that exactly.
                val hitIt = when (el) {
                    is StrokeEl -> Geom.strokeIntersectsCircle(el.points, x, y, r)
                    is com.nanote.core.model.TextEl -> Geom.boxIntersectsCircle(
                        Geom.Box(el.x, el.y, vm.measureTextW(el), vm.measureTextH(el)), x, y, r)
                    is com.nanote.core.model.ShapeEl -> Geom.boxIntersectsCircle(Geom.elementBBox(el), x, y, r)
                    is com.nanote.core.model.ImageEl -> Geom.boxIntersectsCircle(Geom.Box(el.x, el.y, el.w, el.h), x, y, r)
                }
                if (hitIt) {
                    eraseHits.add(el.id)
                    changed = true
                }
            }
        }
        // web samples the segment the disc just travelled in ~r steps (capped at 47)
        // so a fast swipe never skips strokes between two consecutive events.
        val d = hypot(wx - eraseWX, localY - eraseLocalY)
        val steps = 1 + minOf(47, (d / maxOf(r, 0.5)).toInt())
        for (i in 1..steps) {
            val t = i.toDouble() / steps
            testAt(eraseWX + (wx - eraseWX) * t, eraseLocalY + (localY - eraseLocalY) * t)
        }
        eraseWX = wx
        eraseLocalY = localY
        if (changed) vm.setHidden(eraseHits + vm.hiddenIds.value)
    }

    private fun commitErase() {
        val pageId = erasePageId
        vm.setHidden(emptySet())
        if (pageId == null || eraseHits.isEmpty()) return
        val ids = eraseHits.toList()
        eraseHits.clear()
        vm.viewModelLaunch {
            vm.ensureDoc(pageId)
            vm.removeElements(pageId, ids, "erase")
        }
    }

    // ------------------------------------------------------------- lasso
    private fun commitLasso() {
        val pid = lassoPageId
        vm.liveLasso.value = null
        val poly = ArrayList(lassoPoly)
        lassoPoly.clear()
        if (pid == null || poly.size < 6) return
        vm.viewModelLaunch {
            val doc = vm.ensureDoc(pid)
            val selected = doc.elements.filter { el ->
                when (el) {
                    is StrokeEl -> Geom.strokeInLasso(el, poly)
                    is com.nanote.core.model.ImageEl -> Geom.imageInLasso(el, poly)
                    else -> Geom.boxInLasso(Geom.elementBBox(el) { t -> vm.measureTextW(t) to vm.measureTextH(t) }, poly)
                }
            }.map { it.id }
            if (selected.isNotEmpty()) {
                vm.setSelection(EditorViewModel.Selection(pid, selected))
            }
        }
    }

    // ------------------------------------------------------------- shape
    private fun commitShape() {
        val pid = shapePageId ?: return
        val dx = shapeEndX - shapeAnchorX
        val dy = shapeEndY - shapeAnchorY
        val st = vm.shapeState.value
        if (st.type.isLineShape) {
            if (hypot(dx, dy) < 4) return
        } else if (abs(dx) < C.SHAPE_MIN_PX && abs(dy) < C.SHAPE_MIN_PX) return
        val anchorX = shapeAnchorX; val anchorY = shapeAnchorY
        vm.viewModelLaunch {
            vm.ensureDoc(pid)
            val base = com.nanote.core.model.ShapeEl(
                id = com.nanote.core.util.Uid.uid(),
                shape = st.type,
                x = min(anchorX, anchorX + dx),
                y = min(anchorY, anchorY + dy),
                w = abs(dx),
                h = abs(dy),
                stroke = st.color,
                strokeWidth = st.width,
                fill = if (st.filled) (st.fillColor ?: st.color) else null,
                fillOpacity = st.fillOpacity,
                sides = st.sides,
                z = 0.0,
            )
            val el = if (st.type.isLineShape) {
                base.copy(x = anchorX, y = anchorY, w = dx, h = dy)
            } else base
            vm.addElements(pid, listOf(el), "shape")
        }
    }

    // ------------------------------------------------------------- laser
    private fun appendLaser(wx: Double, localY: Double) {
        val trail = vm.laserTrail.value.toMutableList()
        val last = trail.lastOrNull()
        if (last == null || hypot(wx - last.x, localY - last.y) > 2.0) {
            trail.add(EditorViewModel.LaserPoint(wx, localY, now()))
            val cap = if (vm.settings.value.laserMode == com.nanote.core.model.LaserMode.TIMED)
                C.LASER_MAX_TRAIL_TIMED else C.LASER_MAX_TRAIL
            vm.laserTrail.value = if (trail.size > cap) ArrayList(trail.takeLast(cap)) else trail
        }
    }

    // ------------------------------------------------------------- pan
    private fun startPan() {
        mode = Mode.PAN
        panLastX = -1.0
        panLastY = -1.0
    }

    private fun cancelPendingModes() {
        cancelTextHold()
        when (mode) {
            Mode.STROKE -> commitStroke()
            Mode.ERASE -> commitErase()
            Mode.LASSO -> { lassoPoly.clear(); vm.liveLasso.value = null }
            else -> {}
        }
    }

    // ------------------------------------------------------------- pen actions
    fun runPenAction(action: PenAction) {
        when (action) {
            PenAction.NONE -> {}
            PenAction.ERASER_HOLD -> holdMomentaryTool(EditorTool.ERASER)
            PenAction.ERASER_TOGGLE -> vm.setTool(if (vm.tool.value == EditorTool.ERASER) vm.lastPen else EditorTool.ERASER)
            PenAction.PEN -> vm.setTool(vm.lastPen)
            PenAction.HIGHLIGHTER -> vm.setTool(EditorTool.HIGHLIGHTER)
            PenAction.LASER -> vm.setTool(EditorTool.LASER)
            PenAction.LASSO -> vm.setTool(EditorTool.LASSO)
            PenAction.TEXT -> vm.setTool(EditorTool.TEXT)
            PenAction.SHAPE -> vm.setTool(EditorTool.SHAPE)
            PenAction.PAN -> vm.setTool(EditorTool.PAN)
            PenAction.UNDO -> vm.undo()
            PenAction.REDO -> vm.redo()
            PenAction.PAGE_PREV -> vm.activePageId.value?.let { id ->
                val idx = vm.pages.value.indexOfFirst { it.id == id }
                if (idx > 0) vm.setActivePage(vm.pages.value[idx - 1].id)
            }
            PenAction.PAGE_NEXT -> vm.activePageId.value?.let { id ->
                val idx = vm.pages.value.indexOfFirst { it.id == id }
                if (idx in 0 until vm.pages.value.size - 1) vm.setActivePage(vm.pages.value[idx + 1].id)
            }
            PenAction.COLOR_NEXT -> {
                val tk = penToolOf(); val st = vm.toolState(tk)
                val pal = com.nanote.core.model.C.INK_PALETTE
                val idx = pal.indexOf(st.color)
                vm.setToolState(tk, st.copy(color = pal[(idx + 1).mod(pal.size)]))
            }
            PenAction.WIDTH_UP -> { val tk = penToolOf(); val st = vm.toolState(tk); vm.setToolState(tk, st.copy(width = min(30.0, st.width + 0.5))) }
            PenAction.WIDTH_DOWN -> { val tk = penToolOf(); val st = vm.toolState(tk); vm.setToolState(tk, st.copy(width = max(0.8, st.width - 0.5))) }
            PenAction.ZOOM_IN -> zoomBy(1.25)
            PenAction.ZOOM_OUT -> zoomBy(0.8)
            PenAction.TOGGLE_TOOLBAR -> onToggleToolbar()
            PenAction.QUICK_EXPORT -> onQuickExport()
        }
    }

    private fun penToolOf(): ToolId = when (vm.tool.value) {
        EditorTool.FOUNTAIN -> ToolId.FOUNTAIN
        EditorTool.BALLPOINT -> ToolId.BALLPOINT
        EditorTool.BRUSH -> ToolId.BRUSH
        EditorTool.FINELINER -> ToolId.FINELINER
        EditorTool.HIGHLIGHTER -> ToolId.HIGHLIGHTER
        else -> ToolId.FINELINER
    }

    private fun zoomBy(factor: Double) {
        val v = vm.vp.value
        val cx = viewW / 2
        val cy = viewH / 2
        val wx = (cx - v.tx) / v.scale
        val wy = (cy - v.ty) / v.scale
        val scale = vm.clampScale(v.scale * factor)
        vm.setVp(scale, cx - wx * scale, cy - wy * scale)
    }

    private fun runFingerAction(action: com.nanote.core.model.FingerAction) {
        when (action) {
            com.nanote.core.model.FingerAction.NONE -> {}
            com.nanote.core.model.FingerAction.ZOOM -> zoomBy(if (vm.vp.value.scale >= 2.0) 1 / 2.5 else 2.5)
            com.nanote.core.model.FingerAction.UNDO -> vm.undo()
            com.nanote.core.model.FingerAction.REDO -> vm.redo()
            com.nanote.core.model.FingerAction.ERASER_TOGGLE -> runPenAction(PenAction.ERASER_TOGGLE)
            com.nanote.core.model.FingerAction.PEN -> runPenAction(PenAction.PEN)
        }
    }

    fun holdMomentaryTool(t: EditorTool) {
        if (momentaryTool == null) momentaryTool = vm.tool.value
        vm.setTool(t)
    }

    fun restoreMomentaryTool() {
        momentaryTool?.let { vm.setTool(it) }
        momentaryTool = null
    }

    fun onMotionCancel() {
        cancelPendingModes()
        mode = Mode.NONE
        pointers.clear()
        touchCount = 0
        vm.liveStroke.value = null
    }
}
