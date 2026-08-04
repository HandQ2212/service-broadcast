package com.app.testservice.lock

import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.app.testservice.databinding.ActivityAppSelectionBinding
import com.app.testservice.service.LockService
import kotlinx.coroutines.launch
import androidx.core.content.edit

class AppSelectionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAppSelectionBinding
    private lateinit var appAdapter: AppAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAppSelectionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.recyclerViewApps.layoutManager = LinearLayoutManager(this)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        loadAppsData()
    }

    private fun loadAppsData() {
        if (!AppDataManager.isLoaded) {
            binding.progressBar.visibility = View.VISIBLE
        }

        // 1. Luôn lắng nghe dữ liệu từ Flow (đường ống)
        lifecycleScope.launch {
            AppDataManager.appListFlow.collect { apps ->
                if (apps.isNotEmpty()) {
                    val lockedApps = getLockedApps()
                    appAdapter = AppAdapter(apps, lockedApps) { pkg, isLocked ->
                        updateLockedApp(pkg, isLocked)
                    }
                    binding.recyclerViewApps.adapter = appAdapter
                    binding.progressBar.visibility = View.INVISIBLE
                }
            }
        }

        // 2. Chủ động kích hoạt kiểm tra thay đổi ngay khi mở màn hình
        // Giúp đảm bảo dữ liệu luôn tươi mới nếu có trục trặc ở Background
        lifecycleScope.launch {
            AppDataManager.checkAndRefreshAppsIfNeeded(applicationContext)
        }
    }

    private fun getLockedApps(): MutableSet<String> {
        val prefs = getSharedPreferences("LockPrefs", MODE_PRIVATE)
        return prefs.getStringSet("LOCKED_APPS", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
    }

    private fun updateLockedApp(pkg: String, isLocked: Boolean) {
        val prefs = getSharedPreferences("LockPrefs", MODE_PRIVATE)
        val lockedApps =
            prefs.getStringSet("LOCKED_APPS", mutableSetOf())?.toMutableSet() ?: mutableSetOf()

        if (isLocked) {
            lockedApps.add(pkg)
        } else {
            lockedApps.remove(pkg)
        }

        prefs.edit { putStringSet("LOCKED_APPS", lockedApps) }

        LockService.lockedApps.clear()
        LockService.lockedApps.addAll(lockedApps)
    }
}