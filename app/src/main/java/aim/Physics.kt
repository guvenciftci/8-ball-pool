package aim

import kotlin.math.hypot
import kotlin.math.sqrt

class Prediction(
    val cuePath: List<Vec2>,
    val ghost: Vec2?,
    val objectPath: List<Vec2>,
    val cueAfter: List<Vec2>,
)

private fun unit(x: Float, y: Float): Vec2? {
    val l = hypot(x, y)
    return if (l < 1e-6f || !l.isFinite()) null else Vec2(x / l, y / l)
}

private fun clampInto(t: TableBounds, p: Vec2) =
    Vec2(p.x.coerceIn(t.minX, t.maxX), p.y.coerceIn(t.minY, t.maxY))

// Sürtünmesiz, spinsiz, eşit kütleli toplar. Zincirleme çarpışma ve cep yok.
fun predictShot(cue: Vec2, dir: Vec2, balls: List<Vec2>, r: Float, t: TableBounds, bounces: Int = 2): Prediction? {
    if (!t.isValid()) return null
    val pts = traceCushions(clampInto(t, cue), dir, t, bounces)
    if (pts.size < 2) return null
    for (i in 0 until pts.size - 1) {
        val a = pts[i]
        val b = pts[i + 1]
        val segLen = hypot(b.x - a.x, b.y - a.y)
        val d = unit(b.x - a.x, b.y - a.y) ?: continue
        var bestT = Float.MAX_VALUE
        var bestJ = -1
        for ((j, o) in balls.withIndex()) {
            val fx = a.x - o.x
            val fy = a.y - o.y
            val bq = d.x * fx + d.y * fy
            val disc = bq * bq - (fx * fx + fy * fy - 4f * r * r)
            if (disc < 0f) continue
            val tt = -bq - sqrt(disc)
            if (tt >= 0f && tt <= segLen && tt < bestT) { bestT = tt; bestJ = j }
        }
        if (bestJ < 0) continue
        val g = Vec2(a.x + d.x * bestT, a.y + d.y * bestT)
        val o = balls[bestJ]
        val head = pts.subList(0, i + 1) + g
        val n = unit(o.x - g.x, o.y - g.y) ?: return Prediction(head, g, emptyList(), emptyList())
        val objPath = traceCushions(clampInto(t, o), n, t, 1)
        val dot = d.x * n.x + d.y * n.y
        val tx = d.x - dot * n.x
        val ty = d.y - dot * n.y
        val tan = if (hypot(tx, ty) < 0.05f) null else unit(tx, ty)
        val after = if (tan == null) emptyList() else traceCushions(clampInto(t, g), tan, t, 1)
        return Prediction(head, g, objPath, after)
    }
    return Prediction(pts, null, emptyList(), emptyList())
}
