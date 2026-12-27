package com.smokeoverlay.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat

class OverlayService : Service() {

    companion object {
        const val ACTION_START = "com.smokeoverlay.app.START"
        const val ACTION_STOP = "com.smokeoverlay.app.STOP"
        const val ACTION_UPDATE = "com.smokeoverlay.app.UPDATE"

        const val EXTRA_DENSITY = "density"
        const val EXTRA_HEIGHT = "height"
        const val EXTRA_COLOR = "color"
        const val EXTRA_COLOR_DENSITY = "color_density"
        const val EXTRA_CONFETTI = "confetti"

        private const val CHANNEL_ID = "smoke_overlay_channel"
        private const val NOTIF_ID = 1001
        var isRunning = false
    }

    private var windowManager: WindowManager? = null
    private var overlayView: OverlayView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopOverlay()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                applyExtras(intent)
                return START_STICKY
            }
            else -> {
                startForeground(NOTIF_ID, buildNotification())
                ensureOverlay()
                applyExtras(intent)
                isRunning = true
                return START_STICKY
            }
        }
    }

    private fun applyExtras(intent: Intent?) {
        val v = overlayView ?: return
        val prefs = getSharedPreferences("smoke_overlay_prefs", Context.MODE_PRIVATE)
        v.smokeDensity = intent?.getIntExtra(EXTRA_DENSITY, prefs.getInt("density", 82)) ?: prefs.getInt("density", 82)
        v.smokeHeight = intent?.getIntExtra(EXTRA_HEIGHT, prefs.getInt("height", 52)) ?: prefs.getInt("height", 52)
        v.colorHex = intent?.getStringExtra(EXTRA_COLOR) ?: prefs.getString("color", "#a8d4ff") ?: "#a8d4ff"
        v.colorDensity = intent?.getIntExtra(EXTRA_COLOR_DENSITY, prefs.getInt("color_density", 58)) ?: prefs.getInt("color_density", 58)
        v.confettiEnabled = intent?.getBooleanExtra(EXTRA_CONFETTI, prefs.getBoolean("confetti", true)) ?: prefs.getBoolean("confetti", true)
    }

    private fun ensureOverlay() {
        if (overlayView != null) return
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START

        val view = OverlayView(this)
        wm.addView(view, params)
        view.startAnimation()
        overlayView = view
    }

    private fun stopOverlay() {
        isRunning = false
        overlayView?.let { v ->
            v.stopAnimation()
            try {
                windowManager?.removeView(v)
            } catch (_: Exception) {}
        }
        overlayView = null
    }

    override fun onDestroy() {
        stopOverlay()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Smoke Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            ch.description = "Shows when Smoke & Confetti overlay is active"
            nm?.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, OverlayService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Smoke Overlay ON")
            .setContentText("Smoke + Confetti is running over other apps")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "STOP", stopPending)
            .build()
    }
}
