package aim

import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread

class Scene(
    val fw: Int, val fh: Int, val r: Float,
    val balls: List<Vec2>, val cue: Vec2?, val pred: Prediction?, val info: String,
)

class ScreenGrabber(private val projection: MediaProjection, val w: Int, val h: Int, dpi: Int) {
    private val thread = HandlerThread("aim-grab").apply { start() }
    val handler = Handler(thread.looper)
    private val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
    private val display: VirtualDisplay
    private val buf = IntArray(w * h)
    private val row = ByteArray(w * 4)
    private var hasFrame = false

    init {
        projection.registerCallback(object : MediaProjection.Callback() {}, handler)
        display = projection.createVirtualDisplay(
            "aimline", w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface, null, handler)
    }

    // Yeni kare yoksa son kareyi verir. Hiç kare yoksa null.
    fun grab(): IntArray? {
        val img = reader.acquireLatestImage() ?: return if (hasFrame) buf else null
        try {
            val plane = img.planes[0]
            val bb = plane.buffer
            for (y in 0 until h) {
                bb.position(y * plane.rowStride)
                bb.get(row, 0, w * 4)
                val base = y * w
                var o = 0
                for (x in 0 until w) {
                    buf[base + x] = (255 shl 24) or ((row[o].toInt() and 255) shl 16) or
                        ((row[o + 1].toInt() and 255) shl 8) or (row[o + 2].toInt() and 255)
                    o += 4
                }
            }
            hasFrame = true
        } finally {
            img.close()
        }
        return buf
    }

    fun close() {
        display.release()
        reader.close()
        try { projection.stop() } catch (e: Exception) { }
        thread.quitSafely()
    }
}

class AutoAim(private val grabber: ScreenGrabber, private val publish: (Scene) -> Unit) {
    @Volatile var boundsFrac: TableBounds? = null
    @Volatile private var running = false

    private val loop = object : Runnable {
        override fun run() {
            if (!running) return
            try { publish(step()) } catch (e: Exception) { }
            grabber.handler.postDelayed(this, 100)
        }
    }

    fun start() { running = true; grabber.handler.post(loop) }
    fun stop() { running = false; grabber.handler.removeCallbacks(loop) }

    private fun step(): Scene {
        val w = grabber.w
        val h = grabber.h
        val r = DetectConfig.BALL_R_FRAC * w
        val bf = boundsFrac
        val px = grabber.grab()
        if (bf == null || px == null) return Scene(w, h, r, emptyList(), null, null, "kare/sınır yok")
        val b = TableBounds(bf.minX * w, bf.minY * h, bf.maxX * w, bf.maxY * h)
        val reg = Region(
            (b.minX - r).toInt().coerceIn(0, w - 1), (b.minY - r).toInt().coerceIn(0, h - 1),
            (b.maxX + r).toInt().coerceIn(1, w), (b.maxY + r).toInt().coerceIn(1, h))
        val felt = feltHue(px, w, reg)
            ?: return Scene(w, h, r, emptyList(), null, null, "felt hue: none (siyah kare?)")
        val balls = findBalls(px, w, reg, felt, r)
        var cueIdx = -1
        var bestScore = DetectConfig.CUE_WHITE
        for ((i, p) in balls.withIndex()) {
            val sc = cueScore(px, w, h, p, r)
            if (sc >= bestScore) { bestScore = sc; cueIdx = i }
        }
        val cue = if (cueIdx >= 0) balls[cueIdx] else null
        val others = balls.filterIndexed { i, _ -> i != cueIdx }
        val dir = cue?.let { findAimDir(px, w, h, it, r) }
        val pred = if (cue != null && dir != null) predictShot(cue, dir, others, r, b) else null
        val info = "hue ${felt.toInt()} top ${balls.size} beyaz ${if (cue != null) "var" else "yok"} " +
            "çizgi ${if (dir != null) "var" else "yok"}"
        return Scene(w, h, r, others, cue, pred, info)
    }
}
