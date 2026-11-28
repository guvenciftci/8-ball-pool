package aim

import kotlin.math.hypot

data class Vec2(val x: Float, val y: Float)

data class TableBounds(val minX: Float, val minY: Float, val maxX: Float, val maxY: Float) {
    fun isValid() = listOf(minX, minY, maxX, maxY).all { it.isFinite() } && maxX > minX && maxY > minY
    fun contains(p: Vec2) = p.x in minX..maxX && p.y in minY..maxY
}

fun traceCushions(origin: Vec2, dirIn: Vec2, t: TableBounds, maxBounces: Int): List<Vec2> {
    if (!t.isValid() || !origin.x.isFinite() || !origin.y.isFinite()) return emptyList()
    if (!dirIn.x.isFinite() || !dirIn.y.isFinite() || !t.contains(origin)) return emptyList()
    val len = hypot(dirIn.x, dirIn.y)
    if (len < 1e-6f) return emptyList()
    var dx = dirIn.x / len
    var dy = dirIn.y / len
    val pts = mutableListOf(origin)
    var px = origin.x
    var py = origin.y
    repeat(maxBounces.coerceIn(0, 16) + 1) {
        val tx = when { dx > 0 -> (t.maxX - px) / dx; dx < 0 -> (t.minX - px) / dx; else -> Float.POSITIVE_INFINITY }
        val ty = when { dy > 0 -> (t.maxY - py) / dy; dy < 0 -> (t.minY - py) / dy; else -> Float.POSITIVE_INFINITY }
        val d = minOf(tx, ty).coerceAtLeast(0f)
        if (!d.isFinite()) return pts
        px += dx * d
        py += dy * d
        pts += Vec2(px, py)
        if (tx <= ty) dx = -dx
        if (ty <= tx) dy = -dy
    }
    return pts
}
