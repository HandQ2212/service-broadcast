package com.app.testservice.lock

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object AppDataManager {
    
    private val _appListFlow = MutableStateFlow<List<AppInfo>>(emptyList())
    val appListFlow: StateFlow<List<AppInfo>> = _appListFlow

    var isLoaded = false
        private set

    private var isInitialized = false
    private var cachedPackageNames = setOf<String>()

    fun initialize(context: Context) {
        if (isInitialized) return
        isInitialized = true

        val appContext = context.applicationContext

        // Bắt đầu quét danh sách lần đầu tiên
        CoroutineScope(Dispatchers.IO).launch {
            loadApps(appContext, forceRefresh = true)
        }

        // Đăng ký BroadcastReceiver để lắng nghe sự kiện cài/xóa App
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")// Quan trọng: phải có dòng này thì receiver mới bắt được package events
        }
        
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent?) {
                CoroutineScope(Dispatchers.IO).launch {
                    checkAndRefreshAppsIfNeeded(appContext)
                }
            }
        }
        appContext.registerReceiver(receiver, filter)
    }

    @SuppressLint("QueryPermissionsNeeded")
    suspend fun loadApps(context: Context, forceRefresh: Boolean = false) = withContext(Dispatchers.IO) {
        if (!forceRefresh && _appListFlow.value.isNotEmpty()) return@withContext

        val pm = context.packageManager
        val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val apps = mutableListOf<AppInfo>()
        val newPackageNames = mutableSetOf<String>()

        for (appInfo in packages) {
            if ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0) continue
            if (appInfo.packageName == context.packageName) continue

            val appName = appInfo.loadLabel(pm).toString()
            val icon = appInfo.loadIcon(pm)
            apps.add(AppInfo(appName, appInfo.packageName, icon))
            newPackageNames.add(appInfo.packageName)
        }
        
        val sortedApps = apps.sortedBy { it.name.lowercase() }
        cachedPackageNames = newPackageNames
        isLoaded = true
        _appListFlow.value = sortedApps // Đẩy dữ liệu mới vào Flow
    }

    suspend fun checkAndRefreshAppsIfNeeded(context: Context) = withContext(Dispatchers.IO) {
        if (_appListFlow.value.isEmpty()) {
            loadApps(context, true)
            return@withContext
        }

        val pm = context.packageManager
        val packages = pm.getInstalledApplications(0)
        val currentPackageNames = mutableSetOf<String>()

        for (appInfo in packages) {
            if ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0) continue
            if (appInfo.packageName == context.packageName) continue
            currentPackageNames.add(appInfo.packageName)
        }

        // Nếu danh sách gói ứng dụng thay đổi, tải lại toàn bộ thông tin
        if (cachedPackageNames != currentPackageNames) {
            loadApps(context, true)
        }
    }
}
