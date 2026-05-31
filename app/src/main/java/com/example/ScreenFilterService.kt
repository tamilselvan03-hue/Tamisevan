package com.example

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat

class ScreenFilterService : Service() {

    companion object {
        const val ACTION_UPDATE = "com.example.action.UPDATE_FILTER"
        const val ACTION_STOP = "com.example.action.STOP_FILTER"
        const val EXTRA_WARMTH = "extra_warmth"
        const val EXTRA_DIM = "extra_dim"
        const val EXTRA_ACTIVE = "extra_active"
        
        const val CHANNEL_ID = "OledFilterChannel"
        const val NOTIFICATION_ID = 4096
    }

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var isOverlayAttached = false

    private var warmthValue = 0f // 0 to 1
    private var dimValue = 0f    // 0 to 0.9

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) return START_STICKY

        when (intent.action) {
            ACTION_STOP -> {
                removeOverlay()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val active = intent.getBooleanExtra(EXTRA_ACTIVE, true)
                warmthValue = intent.getFloatExtra(EXTRA_WARMTH, warmthValue)
                dimValue = intent.getFloatExtra(EXTRA_DIM, dimValue)

                if (active) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        try {
                            startForeground(
                                NOTIFICATION_ID,
                                buildNotification(),
                                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                            )
                        } catch (e: Exception) {
                            e.printStackTrace()
                            try {
                                startForeground(NOTIFICATION_ID, buildNotification())
                            } catch (fallbackEx: Exception) {
                                fallbackEx.printStackTrace()
                            }
                        }
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        try {
                            startForeground(NOTIFICATION_ID, buildNotification())
                        } catch (e: Exception) {
                            // Standard fallback
                            e.printStackTrace()
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        startForeground(NOTIFICATION_ID, buildNotification())
                    }
                    updateOverlay()
                } else {
                    removeOverlay()
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    private fun updateOverlay() {
        if (overlayView == null) {
            overlayView = View(this)
        }

        // Color computation:
        // We simulate warmth by combining red/green component based on alpha.
        // Extra dim blends real physical black overlay of selectable opacity.
        val alphaAmber = warmthValue * 0.22f
        val alphaDim = dimValue * 0.85f
        val combinedAlpha = (alphaAmber + alphaDim).coerceIn(0f, 0.95f)
        
        val r = if (combinedAlpha > 0f) ((alphaAmber * 255f) / combinedAlpha).toInt().coerceIn(0, 255) else 0
        val g = if (combinedAlpha > 0f) ((alphaAmber * 135f) / combinedAlpha).toInt().coerceIn(0, 255) else 0
        val b = 0
        val a = (combinedAlpha * 255f).toInt().coerceIn(0, 255)
        
        val tintColor = Color.argb(a, r, g, b)
        overlayView?.setBackgroundColor(tintColor)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )

        try {
            if (!isOverlayAttached) {
                windowManager?.addView(overlayView, params)
                isOverlayAttached = true
            } else {
                windowManager?.updateViewLayout(overlayView, params)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun removeOverlay() {
        if (isOverlayAttached && overlayView != null) {
            try {
                windowManager?.removeView(overlayView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            isOverlayAttached = false
            overlayView = null
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, ScreenFilterService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = android.app.PendingIntent.getService(
            this, 0, stopIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val openPendingIntent = android.app.PendingIntent.getActivity(
            this, 1, openIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("OLED Active Screen Filter")
            .setContentText("Warmth: ${(warmthValue * 100).toInt()}% | Dimming: ${(dimValue * 100).toInt()}%")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setContentIntent(openPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Turn Off", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "OLED Filter Service"
            val descriptionText = "Manages the background physical OLED Screen Filter overlay"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }
}
