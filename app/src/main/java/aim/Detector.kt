package aim

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Hepsi 172760.jpg (2576x1178) görüntüsünden gözle ölçüldü. KALİBRE EDİLMEDİ.
object DetectConfig {
    const val BALL_R_FRAC = 0.0093f // top yarıçapı / ekran genişliği, ±2 px
    const val STEP = 2
    const val CORE = 3
    const val HUE_TOL = 14f
    const val MIN_SAT = 0.18f
    const val LINE_MIN = 200
    const val LINE_SPREAD = 45
    const val CUE_WHITE = 0.85f
}

data class Region(val x0: Int, val y0: Int, val x1: Int, val y1: Int)

private fun red(c: Int) = (c shr 16) and 255
private fun grn(c: Int) = (c shr 8) and 255
private fun blu(c: Int) = c and 255

fun rgbHue(r: Int, g: Int, b: Int): Float {
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val d = mx - mn
    if (d == 0) return 0f
    val h = when (mx) {
        r -> ((g - b).toFloat() / d) % 6f
        g -> (b - r).toFloat() / d + 2f
        else -> (r - g).toFloat() / d + 4f
    }
    val deg = h * 60f
    return if (deg < 0f) deg + 360f else deg
}

fun rgbSat(r: Int, g: Int, b: Int): Float {
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    return if (mx == 0) 0f else (mx - mn).toFloat() / mx
}

private fun hueDiff(a: Float, b: Float): Float {
    val d = abs(a - b)
    return if (d > 180f) 360f - d else d
}

// Masa kumaşının hue değeri: bölgedeki en yaygın hue. Bulunamazsa null (ör. siyah kare).
fun feltHue(px: IntArray, w: Int, reg: Region): Float? {
    val hist = IntArray(360)
    var n = 0
    var y = reg.y0
    while (y < reg.y1) {
        var x = reg.x0
        while (x < reg.x1) {
            val c = px[y * w + x]
            val r = red(c); val g = grn(c); val b = blu(c)
            if (rgbSat(r, g, b) >= DetectConfig.MIN_SAT) { hist[rgbHue(r, g, b).toInt() % 360]++; n++ }
            x += 4
        }
        y += 4
    }
    if (n < 500) return null
    var best = 0
    for (i in 1 until 360) if (hist[i] > hist[best]) best = i
    return best + 0.5f
}

private fun nearPocket(p: Vec2, reg: Region, r: Float): Boolean {
    val midX = (reg.x0 + reg.x1) / 2f
    val x0 = reg.x0.toFloat(); val x1 = reg.x1.toFloat()
    val y0 = reg.y0.toFloat(); val y1 = reg.y1.toFloat()
    for (q in arrayOf(Vec2(x0, y0), Vec2(x1, y0), Vec2(x0, y1), Vec2(x1, y1)))
        if (hypot(p.x - q.x, p.y - q.y) < 3f * r) return true
    for (q in arrayOf(Vec2(midX, y0), Vec2(midX, y1)))
        if (hypot(p.x - q.x, p.y - q.y) < 2.5f * r) return true
    return false
}

// Kumaş olmayan yuvarlak lekeleri bulur (aşındırma + bağlı bileşenler). Merkezler piksel cinsinden.
fun findBalls(px: IntArray, w: Int, reg: Region, felt: Float, r: Float): List<Vec2> {
    val s = DetectConfig.STEP
    val k = DetectConfig.CORE
    val gw = (reg.x1 - reg.x0) / s
    val gh = (reg.y1 - reg.y0) / s
    if (gw < 4 * k || gh < 4 * k) return emptyList()
    val mask = BooleanArray(gw * gh)
    for (gy in 0 until gh) {
        val rowBase = (reg.y0 + gy * s) * w + reg.x0
        for (gx in 0 until gw) {
            val c = px[rowBase + gx * s]
            val rr = red(c); val gg = grn(c); val bb = blu(c)
            val isFelt = rgbSat(rr, gg, bb) >= DetectConfig.MIN_SAT &&
                hueDiff(rgbHue(rr, gg, bb), felt) <= DetectConfig.HUE_TOL
            mask[gy * gw + gx] = !isFelt
        }
    }
    val iw = gw + 1
    val ii = IntArray(iw * (gh + 1))
    for (gy in 0 until gh) {
        var row = 0
        for (gx in 0 until gw) {
            if (mask[gy * gw + gx]) row++
            ii[(gy + 1) * iw + gx + 1] = ii[gy * iw + gx + 1] + row
        }
    }
    val win = 2 * k + 1
    val core = BooleanArray(gw * gh)
    for (gy in k until gh - k) for (gx in k until gw - k) {
        val xa = gx - k; val ya = gy - k; val xb = gx + k + 1; val yb = gy + k + 1
        val sum = ii[yb * iw + xb] - ii[ya * iw + xb] - ii[yb * iw + xa] + ii[ya * iw + xa]
        core[gy * gw + gx] = sum == win * win
    }
    val coreR = (r / s - k).coerceAtLeast(2f)
    val nominal = 3.1416f * coreR * coreR
    val out = ArrayList<Vec2>()
    val stack = IntArray(gw * gh)
    for (start in 0 until gw * gh) {
        if (!core[start]) continue
        var sp = 0
        stack[sp++] = start
        core[start] = false
        var area = 0
        var sx = 0L
        var sy = 0L
        while (sp > 0) {
            val cur = stack[--sp]
            val cx = cur % gw
            val cy = cur / gw
            area++; sx += cx; sy += cy
            if (cx > 0 && core[cur - 1]) { core[cur - 1] = false; stack[sp++] = cur - 1 }
            if (cx < gw - 1 && core[cur + 1]) { core[cur + 1] = false; stack[sp++] = cur + 1 }
            if (cy > 0 && core[cur - gw]) { core[cur - gw] = false; stack[sp++] = cur - gw }
            if (cy < gh - 1 && core[cur + gw]) { core[cur + gw] = false; stack[sp++] = cur + gw }
        }
        if (area < 0.4f * nominal || area > 1.8f * nominal) continue
        val p = Vec2(reg.x0 + (sx.toFloat() / area) * s + s / 2f, reg.y0 + (sy.toFloat() / area) * s + s / 2f)
        if (!nearPocket(p, reg, r)) out += p
    }
    return out
}

// Topun yüzündeki beyaz oranı. Vuruş topu 1'e yakın, çizgili toplar daha düşük.
fun cueScore(px: IntArray, w: Int, h: Int, c: Vec2, r: Float): Float {
    val rr = (r * 0.7f).toInt()
    var white = 0
    var tot = 0
    var dy = -rr
    while (dy <= rr) {
        var dx = -rr
        while (dx <= rr) {
            if (dx * dx + dy * dy <= rr * rr) {
                val x = c.x.toInt() + dx
                val y = c.y.toInt() + dy
                if (x in 0 until w && y in 0 until h) {
                    val p = px[y * w + x]
                    val mx = max(red(p), max(grn(p), blu(p)))
                    val mn = min(red(p), min(grn(p), blu(p)))
                    tot++
                    if (mx >= 200 && mx - mn <= 40) white++
                }
            }
            dx += 2
        }
        dy += 2
    }
    return if (tot == 0) 0f else white.toFloat() / tot
}

// Oyunun beyaz nişan çizgisinin yönü: vuruş topundan 0.25° aralıkla ışın at, en uzun beyaz diziyi seç.
fun findAimDir(px: IntArray, w: Int, h: Int, cue: Vec2, r: Float): Vec2? {
    val n = 1440
    val runs = IntArray(n)
    var bestRun = 0
    for (i in 0 until n) {
        val a = i * (2.0 * Math.PI / n)
        val dx = cos(a).toFloat()
        val dy = sin(a).toFloat()
        var d = r * 1.3f
        var run = 0
        var gap = 0
        while (d < 1200f) {
            val x = (cue.x + dx * d).toInt()
            val y = (cue.y + dy * d).toInt()
            if (x < 0 || y < 0 || x >= w || y >= h) break
            val p = px[y * w + x]
            val mx = max(red(p), max(grn(p), blu(p)))
            val mn = min(red(p), min(grn(p), blu(p)))
            if (mx >= DetectConfig.LINE_MIN && mx - mn <= DetectConfig.LINE_SPREAD) { run++; gap = 0 }
            else { gap++; if (gap > 2) break }
            d += 3f
        }
        runs[i] = run
        if (run > bestRun) bestRun = run
    }
    if (bestRun < 25) return null
    var sx = 0.0
    var sy = 0.0
    for (i in 0 until n) if (runs[i] >= bestRun * 0.9) {
        val a = i * (2.0 * Math.PI / n)
        sx += cos(a); sy += sin(a)
    }
    val l = hypot(sx, sy)
    if (l < 1e-6) return null
    return Vec2((sx / l).toFloat(), (sy / l).toFloat())
}
