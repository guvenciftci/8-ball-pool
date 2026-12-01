package aim

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

class AimOverlayView(context: Context) : View(context) {
    var editMode = false
        set(v) { field = v; invalidate() }
    var scene: Scene? = null
        set(v) { field = v; invalidate() }
    var onBoundsChanged: ((TableBounds) -> Unit)? = null

    private class Handle(val label: String, var fx: Float, var fy: Float)

    // Ekranın oranı olarak, 172760.jpg'den gözle ölçüldü. EDIT modunda kontrol et.
    private val tl = Handle("TL", 0.194f, 0.255f)
    private val br = Handle("BR", 0.806f, 0.896f)
    private var dragged: Handle? = null

    private fun stroke(argb: Long, w: Float) = Paint().apply {
        color = argb.toInt(); strokeWidth = w; style = Paint.Style.STROKE; isAntiAlias = true
    }
    private val cyan = stroke(0xFF00E5FF, 4f)
    private val cyanThin = stroke(0xFF00E5FF, 2.5f)
    private val pink = stroke(0xFFFF40FF, 4f)
    private val ring = stroke(0xFF00FF66, 2f)
    private val box = stroke(0xFF00FF00, 3f)
    private val dot = Paint().apply { color = Color.YELLOW; isAntiAlias = true }
    private val txt = Paint().apply { color = Color.BLACK; textSize = 28f; textAlign = Paint.Align.CENTER }
    private val info = Paint().apply { color = Color.YELLOW; textSize = 30f; isAntiAlias = true }

    fun boundsFrac() = TableBounds(
        minOf(tl.fx, br.fx), minOf(tl.fy, br.fy), maxOf(tl.fx, br.fx), maxOf(tl.fy, br.fy))

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!editMode) return false
        val w = width.toFloat()
        val h = height.toFloat()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> dragged = listOf(tl, br)
                .minByOrNull { hypot(it.fx * w - e.x, it.fy * h - e.y) }
                ?.takeIf { hypot(it.fx * w - e.x, it.fy * h - e.y) < 90f }
            MotionEvent.ACTION_MOVE -> dragged?.let {
                it.fx = (e.x / w).coerceIn(0f, 1f)
                it.fy = (e.y / h).coerceIn(0f, 1f)
                onBoundsChanged?.invoke(boundsFrac())
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragged = null
        }
        return true
    }

    private fun poly(c: Canvas, pts: List<Vec2>, sx: Float, sy: Float, p: Paint) {
        for (i in 0 until pts.size - 1)
            c.drawLine(pts[i].x * sx, pts[i].y * sy, pts[i + 1].x * sx, pts[i + 1].y * sy, p)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (editMode) {
            val b = boundsFrac()
            c.drawRect(b.minX * w, b.minY * h, b.maxX * w, b.maxY * h, box)
            for (hd in listOf(tl, br)) {
                c.drawCircle(hd.fx * w, hd.fy * h, 34f, dot)
                c.drawText(hd.label, hd.fx * w, hd.fy * h + 10f, txt)
            }
            return
        }
        val s = scene ?: return
        val sx = w / s.fw
        val sy = h / s.fh
        c.drawText(s.info, 40f, 50f, info)
        for (p in s.balls) c.drawCircle(p.x * sx, p.y * sy, s.r * sx, ring)
        s.cue?.let { c.drawCircle(it.x * sx, it.y * sy, s.r * sx, cyanThin) }
        s.pred?.let { p ->
            poly(c, p.cuePath, sx, sy, cyan)
            p.ghost?.let { c.drawCircle(it.x * sx, it.y * sy, s.r * sx, cyanThin) }
            poly(c, p.objectPath, sx, sy, pink)
            poly(c, p.cueAfter, sx, sy, cyanThin)
        }
    }
}
