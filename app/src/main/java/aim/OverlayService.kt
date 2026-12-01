package aim

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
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
            val dm = resources.displayMetrics
            svc.shoot(ShotConfig.bar, power, dm.widthPixels, dm.heightPixels)?.let { toast(it) }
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
