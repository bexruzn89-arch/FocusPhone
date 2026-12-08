package com.minimal.focusphone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat

class BlockerService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastForegroundPackage: String? = null
    private var lastForegroundClass: String? = null
    private var cachedLaunchers: Set<String> = emptySet()
    private var lastLauncherCheckMs: Long = 0L
    private var lastRedirectTimeMs: Long = 0L
    private val checkIntervalMs = 250L

    private val monitorRunnable = object : Runnable {
        override fun run() {
            if (Prefs.isFocusMode(this@BlockerService)) {
                checkCurrentApp()
                handler.postDelayed(this, checkIntervalMs)
            } else {
                stopSelf()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Prefs.isFocusMode(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(101, createNotification())
        handler.removeCallbacks(monitorRunnable)
        handler.post(monitorRunnable)
        return START_STICKY
    }

    private fun checkCurrentApp() {
        val currentPkg = updateForegroundState() ?: return
        if (currentPkg == packageName || currentPkg == "com.android.systemui") return

        if (Prefs.isRecentsClass(lastForegroundClass)) return

        val blocked = Prefs.getBlockedApps(this)
        if (blocked.contains(currentPkg)) {
            val blockIntent = Intent(this, BlockedActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                putExtra("blocked_pkg", currentPkg)
            }
            startActivity(blockIntent)
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastLauncherCheckMs > 30_000L || cachedLaunchers.isEmpty()) {
            cachedLaunchers = Prefs.getOtherLauncherPackages(this)
            lastLauncherCheckMs = now
        }

        if (cachedLaunchers.contains(currentPkg) && now - lastRedirectTimeMs > 450L) {
            lastRedirectTimeMs = now
            val focusIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            }
            startActivity(focusIntent)
        }
    }

    private fun updateForegroundState(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val endTime = System.currentTimeMillis()
        val startTime = endTime - 10_000L

        val events = usm.queryEvents(startTime, endTime)
        val event = UsageEvents.Event()
        var detectedPkg: String? = null
        var detectedCls: String? = null

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                detectedPkg = event.packageName
                detectedCls = event.className
            }
        }

        if (detectedPkg != null) {
            lastForegroundPackage = detectedPkg
            lastForegroundClass = detectedCls
        }
        return lastForegroundPackage
    }

    private fun createNotification(): Notification {
        val channelId = "focus_mode_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Focus Mode Active",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Focus Mode is ON")
            .setContentText("Distracting apps are blocked.")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(monitorRunnable)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
