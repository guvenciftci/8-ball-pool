package aim

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Toast

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var overlay: AimOverlayView? = null
    private var panel: LinearLayout? = null
    private var grabber: ScreenGrabber? = null
    private var auto: AutoAim? = null
    private var power = 0.5f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val view = AimOverlayView(this)
        overlay = view
        wm.addView(view, overlayParams(touchable = false))

        val edit = Button(this).apply { text = "EDIT"; textSize = 11f; minWidth = 0 }
        edit.setOnClickListener {
            val editing = !view.editMode
            view.editMode = editing
            edit.text = if (editing) "PLAY" else "EDIT"
            wm.updateViewLayout(view, overlayParams(touchable = editing))
        }
        val seek = SeekBar(this).apply {
            max = 100; progress = 50
            layoutParams = LinearLayout.LayoutParams(150, LinearLayout.LayoutParams.WRAP_CONTENT)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { power = p / 100f }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        val shoot = Button(this).apply { text = "SHOOT"; textSize = 11f; minWidth = 0 }
        shoot.setOnClickListener {
            if (view.editMode) { toast("Önce PLAY moduna geç"); return@setOnClickListener }
            val svc = ShotAccessibilityService.instance
            if (svc == null) { toast("Erişilebilirlik servisi kapalı"); return@setOnClickListener }
            svc.shoot(ShotConfig.bar, power, view.width, view.height)?.let { toast(it) }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(edit); addView(seek); addView(shoot)
        }
        panel = row
        wm.addView(row, WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.BOTTOM or Gravity.START })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>("data")
        val code = intent?.getIntExtra("code", 0) ?: 0
        if (data != null && auto == null) startCapture(code, data)
        return START_NOT_STICKY
    }

    private fun startCapture(code: Int, data: Intent) {
        val mpm = getSystemService(MediaProjectionManager::class.java)
        val proj = mpm.getMediaProjection(code, data)
        val size = realSize()
        // Oyun yatay: her zaman uzun kenar genişlik.
        val g = ScreenGrabber(proj, maxOf(size.first, size.second), minOf(size.first, size.second),
            resources.displayMetrics.densityDpi)
        grabber = g
        val ai = AutoAim(g) { scene -> overlay?.post { overlay?.scene = scene } }
        auto = ai
        overlay?.onBoundsChanged = { ai.boundsFrac = it }
        ai.boundsFrac = overlay?.boundsFrac()
        ai.start()
    }

    @Suppress("DEPRECATION")
    private fun realSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.maximumWindowMetrics.bounds
            return Pair(b.width(), b.height())
        }
        val dm = DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(dm)
        return Pair(dm.widthPixels, dm.heightPixels)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun overlayParams(touchable: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT
        )
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("aim", "AimLine", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "aim")
            .setContentTitle("AimLine running")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(1, n)
    }

    override fun onDestroy() {
        auto?.stop()
        grabber?.close()
        overlay?.let { wm.removeView(it) }
        panel?.let { wm.removeView(it) }
        super.onDestroy()
    }
}
