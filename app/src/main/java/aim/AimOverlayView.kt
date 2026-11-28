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

    private class Handle(val label: String, var x: Float, var y: Float)
    private var handles: List<Handle> = emptyList()
    private var dragged: Handle? = null

    private val line = Paint().apply { color = Color.WHITE; strokeWidth = 4f; isAntiAlias = true }
    private val box = Paint().apply { color = Color.GREEN; style = Paint.Style.STROKE; strokeWidth = 3f }
    private val dot = Paint().apply { color = Color.YELLOW; isAntiAlias = true }
    private val txt = Paint().apply { color = Color.BLACK; textSize = 28f; textAlign = Paint.Align.CENTER }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (handles.isNotEmpty()) return
        // Oranlar 172200.jpg ekran görüntüsünden gözle ölçüldü (kalibrasyon yine sende).
        handles = listOf(
            Handle("TL", w * 0.194f, h * 0.255f),
            Handle("BR", w * 0.806f, h * 0.896f),
            Handle("C", w * 0.345f, h * 0.575f),
            Handle("A", w * 0.636f, h * 0.575f),
        )
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!editMode) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN ->
                dragged = handles.minByOrNull { hypot(it.x - e.x, it.y - e.y) }
                    ?.takeIf { hypot(it.x - e.x, it.y - e.y) < 90f }
            MotionEvent.ACTION_MOVE -> dragged?.let {
                it.x = e.x.coerceIn(0f, width.toFloat()); it.y = e.y.coerceIn(0f, height.toFloat())
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragged = null
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        if (handles.size < 4) return
        val (tl, br, cue, aim) = handles
        val bounds = TableBounds(minOf(tl.x, br.x), minOf(tl.y, br.y), maxOf(tl.x, br.x), maxOf(tl.y, br.y))
        if (editMode) c.drawRect(bounds.minX, bounds.minY, bounds.maxX, bounds.maxY, box)

        val pts = traceCushions(Vec2(cue.x, cue.y), Vec2(aim.x - cue.x, aim.y - cue.y), bounds, 3)
        for (i in 0 until pts.size - 1)
            c.drawLine(pts[i].x, pts[i].y, pts[i + 1].x, pts[i + 1].y, line)

        if (editMode) handles.forEach {
            c.drawCircle(it.x, it.y, 34f, dot)
            c.drawText(it.label, it.x, it.y + 10f, txt)
        }
    }
}
