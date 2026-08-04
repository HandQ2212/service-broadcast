package com.app.testservice.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.app.testservice.databinding.ActivityLockBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LockService : Service() {

    companion object {
        var isRunning = false
        private const val NOTIFICATION_ID = 1
        private const val CHANNEL_ID = "lock_service_v2"

        val lockedApps = mutableSetOf<String>()
        private var lastUnlockedApp: String? = null
    }

    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var lockView: android.view.View? = null
    private var windowManager: WindowManager? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onBind(p0: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            Actions.START.toString() -> {
                start()
                startAppMonitoring()
            }

            Actions.STOP.toString() -> {
                stopMonitoring()
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun start() {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("AppLock Active")
            .setContentText("Monitoring protected apps...")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()


        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private var monitoringJob: kotlinx.coroutines.Job? = null

    private fun startAppMonitoring() {
        if (monitoringJob?.isActive == true) return
        isRunning = true

        monitoringJob = serviceScope.launch {
            while (isActive) {
                checkForegroundApp()
                delay(500)
            }
        }
    }

    private fun checkForegroundApp() {
        val usageStatsManager = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        val time = System.currentTimeMillis()

        val events = usageStatsManager.queryEvents(time - 1000 * 10, time)
        val event = UsageEvents.Event()

        var currentForegroundApp: String? = null

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                currentForegroundApp = event.packageName
            } else if (event.eventType == UsageEvents.Event.ACTIVITY_PAUSED) {
                if (currentForegroundApp == event.packageName) {
                    currentForegroundApp = null
                }
            }
        }

        if (currentForegroundApp != null) {
            if (currentForegroundApp == packageName) return

            if (lockedApps.contains(currentForegroundApp)) {
                if (lastUnlockedApp != currentForegroundApp) {
                    showLockScreen()
                    lastUnlockedApp = currentForegroundApp
                }
            } else {
                lastUnlockedApp = null
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private fun showLockScreen() {
        serviceScope.launch(Dispatchers.Main) {
            if (lockView != null) return@launch

            windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
            val inflater = getSystemService(LAYOUT_INFLATER_SERVICE) as android.view.LayoutInflater
            val binding = ActivityLockBinding.inflate(inflater)
            lockView = binding.root

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                        WindowManager.LayoutParams.FLAG_FULLSCREEN,
                PixelFormat.TRANSLUCENT
            )

            // Bắt buộc để tràn viền qua notch/tai thỏ
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }

            // Bật cờ tràn viền cho view
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lockView?.windowInsetsController?.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                @Suppress("DEPRECATION")
                lockView?.systemUiVisibility = (
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        )
            }

            // Lấy mật khẩu đã lưu
            val prefs = getSharedPreferences("LockPrefs", MODE_PRIVATE)
            val savedPattern = prefs.getString("PATTERN_PASSWORD", "")

            val patternLockView = binding.patternLockViewOverlay
            patternLockView.onPatternComplete = { pattern ->
                if (pattern == savedPattern) {
                    hideLockScreen()
                } else {
                    binding.tvLockMessage.text = "Mật khẩu sai!"
                    patternLockView.setErrorState()
                    Handler(Looper.getMainLooper()).postDelayed({
                        patternLockView.resetPattern()
                        binding.tvLockMessage.text = "🔒 Ứng dụng đã bị khóa"
                    }, 1000)
                }
            }

            try {
                windowManager?.addView(lockView, params)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun hideLockScreen() {
        if (lockView != null) {
            try {
                windowManager?.removeView(lockView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            lockView = null
        }
    }

    private fun stopMonitoring() {
        isRunning = false
        serviceScope.coroutineContext.cancelChildren()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopMonitoring()
        hideLockScreen()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Lock Service Channel",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Channel used for AppLock background service"
            }

            val notificationManager =
                getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    enum class Actions {
        START, STOP
    }
}