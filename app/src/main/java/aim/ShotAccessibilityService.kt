package aim

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

class ShotAccessibilityService : AccessibilityService() {
    companion object { @Volatile var instance: ShotAccessibilityService? = null }

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    // Başarıyla gönderilirse null, aksi halde hata metni döner.
    fun shoot(bar: Bar?, power: Float, w: Int, h: Int): String? {
        if (bar == null) return "Güç çubuğu ayarlı değil"
        val from = barStart(bar, w, h) ?: return "Ekran boyutu geçersiz"
        val to = powerTarget(bar, power, w, h) ?: return "Güç değeri geçersiz"
        val path = Path().apply { moveTo(from.x, from.y); lineTo(to.x, to.y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, ShotConfig.DRAG_MS))
            .build()
        return if (dispatchGesture(gesture, null, null)) null else "Hareket gönderilemedi"
    }
}
