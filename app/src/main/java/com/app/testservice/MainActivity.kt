package com.app.testservice

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.app.testservice.databinding.ActivityMainBinding
import com.app.testservice.lock.AppDataManager
import com.app.testservice.lock.AppSelectionActivity
import com.app.testservice.lock.SetupPatternActivity
import com.app.testservice.service.LockService
import com.app.testservice.service.ShimejiService
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onResume() {
        super.onResume()
        updateUIState()
    }

    private fun updateUIState() {
        val isLockRunning = LockService.isRunning
        val isShimejiRunning = ShimejiService.isRunning

        binding.dotAppLock.visibility = if (isLockRunning) android.view.View.VISIBLE else android.view.View.GONE
        binding.btnStopLockService.isEnabled = isLockRunning
        binding.btnStartLockService.isEnabled = !isLockRunning

        binding.btnStartLockService.backgroundTintList = ColorStateList.valueOf(if (isLockRunning) Color.GRAY else Color.parseColor("#4CAF50"))
        binding.btnStopLockService.backgroundTintList = ColorStateList.valueOf(if (isLockRunning) Color.parseColor("#F44336") else Color.GRAY)
        binding.btnStartLockService.setTextColor(Color.WHITE)
        binding.btnStopLockService.setTextColor(Color.WHITE)

        binding.dotShimeji.visibility = if (isShimejiRunning) android.view.View.VISIBLE else android.view.View.GONE
        binding.btnStopShimejiService.isEnabled = isShimejiRunning
        binding.btnStartShimejiService.isEnabled = !isShimejiRunning
        
        binding.btnStartShimejiService.backgroundTintList = ColorStateList.valueOf(if (isShimejiRunning) Color.GRAY else Color.parseColor("#4CAF50"))
        binding.btnStopShimejiService.backgroundTintList = ColorStateList.valueOf(if (isShimejiRunning) Color.parseColor("#F44336") else Color.GRAY)
        binding.btnStartShimejiService.setTextColor(Color.WHITE)
        binding.btnStopShimejiService.setTextColor(Color.WHITE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Pre-load apps in background and register BroadcastReceiver
        AppDataManager.initialize(applicationContext)

        // Lock Service buttons
        binding.btnSetupPattern.setOnClickListener {
            startActivity(Intent(this, SetupPatternActivity::class.java))
        }

        binding.btnSelectApps.setOnClickListener {
            startActivity(Intent(this, AppSelectionActivity::class.java))
        }

        binding.btnStartLockService.setOnClickListener {
            startLockService()
        }

        binding.btnStopLockService.setOnClickListener {
            val intent = Intent(this, LockService::class.java).apply {
                action = LockService.Actions.STOP.toString()
            }
            startService(intent)
            LockService.isRunning = false // Optimistic update
            updateUIState()
            Toast.makeText(this, "Đã tắt Lock Service", Toast.LENGTH_SHORT).show()
        }

        binding.btnStartShimejiService.setOnClickListener {
            if (checkOverlayPermission()) {
                val intent = Intent(this, ShimejiService::class.java).apply {
                    action = ShimejiService.Actions.START.toString()
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
                ShimejiService.isRunning = true // Optimistic update
                updateUIState()
                Toast.makeText(this, "Đã bật Shimeji Service", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnStopShimejiService.setOnClickListener {
            val intent = Intent(this, ShimejiService::class.java).apply {
                action = ShimejiService.Actions.STOP.toString()
            }
            startService(intent)
            ShimejiService.isRunning = false // Optimistic update
            updateUIState()
            Toast.makeText(this, "Đã tắt Shimeji Service", Toast.LENGTH_SHORT).show()
        }

        binding.btnSpawnPet.setOnClickListener {
            val intent = Intent(this, ShimejiService::class.java).apply {
                action = ShimejiService.Actions.SPAWN_PET.toString()
                putExtra("EXTRA_RES_ID", R.drawable.pet_sprite) // Dùng ảnh mèo đen
            }
            startService(intent)
        }

        binding.btnClearPets.setOnClickListener {
            val intent = Intent(this, ShimejiService::class.java).apply {
                action = ShimejiService.Actions.CLEAR_ALL.toString()
            }
            startService(intent)
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private fun checkOverlayPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            return false
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Hãy cấp quyền Hiển thị trên ứng dụng khác", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")))
            return false
        }
        return true
    }

    private fun startLockService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            return
        }

        if (!checkOverlayPermission()) return

        if (!hasUsageStatsPermission()) {
            Toast.makeText(this, "Hãy cấp quyền Usage Access để dịch vụ hoạt động", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        } else {
            // Load saved locked apps before starting service
            val prefs = getSharedPreferences("LockPrefs", Context.MODE_PRIVATE)
            val savedApps = prefs.getStringSet("LOCKED_APPS", mutableSetOf()) ?: mutableSetOf()
            LockService.lockedApps.clear()
            LockService.lockedApps.addAll(savedApps)

            val intent = Intent(this, LockService::class.java).apply {
                action = LockService.Actions.START.toString()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            LockService.isRunning = true // Optimistic update
            updateUIState()
            Toast.makeText(this, "Đã bật Lock Service", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
}