package aim

data class Bar(val startX: Float, val startY: Float, val endX: Float, val endY: Float)

object ShotConfig {
    // 172200.jpg ekran görüntüsünden gözle ölçüldü (±15 px). Güç çubuğu: soldaki kaydırıcı.
    val LEFT_CUE_SLIDER = Bar(0.089f, 0.323f, 0.089f, 0.828f)

    // null = ayarlanmadı, SHOOT kapalı kalır.
    @Volatile var bar: Bar? = LEFT_CUE_SLIDER

    // Kalibre EDİLMEDİ: sürükleme süresi (ms).
    const val DRAG_MS = 400L
}

fun barStart(bar: Bar, w: Int, h: Int): Vec2? {
    if (w <= 0 || h <= 0) return null
    return Vec2(bar.startX * w, bar.startY * h)
}

fun powerTarget(bar: Bar, power: Float, w: Int, h: Int): Vec2? {
    if (!power.isFinite() || w <= 0 || h <= 0) return null
    val p = power.coerceIn(0f, 1f)
    return Vec2((bar.startX + (bar.endX - bar.startX) * p) * w,
                (bar.startY + (bar.endY - bar.startY) * p) * h)
}
