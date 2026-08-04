package com.app.testservice.service

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.app.testservice.R
import com.app.testservice.shimeji.SpriteView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random
import androidx.core.graphics.createBitmap

class ShimejiService : Service() {

    companion object {
        var isRunning = false
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "shimeji_service_channel"
    }

    enum class State { IDLE, WALKING, FALLING, CLIMBING_LEFT, CLIMBING_RIGHT, WALKING_CEILING, DRAGGED }
    enum class Actions { START, SPAWN_PET, CLEAR_ALL, STOP }

    private lateinit var windowManager: WindowManager
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val petList = mutableListOf<ShimejiPet>()

    private var screenWidth = 1080
    private var screenHeight = 1920
    private var isGameLoopRunning = false
    private var isInitialized = false

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> pauseGameLoop()
                Intent.ACTION_SCREEN_ON -> startGameLoop()
            }
        }
    }

    private val configReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "com.app.testservice.UPDATE_SHIMEJI_CONFIG") {
                val newSize = intent.getFloatExtra("EXTRA_SIZE_SCALE", 1.0f)
                val newSpeed = intent.getFloatExtra("EXTRA_SPEED_SCALE", 1.0f)
                petList.toList().forEach { pet ->
                    pet.updateConfig(newSize, newSpeed)
                }
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        updateScreenSize()
        createNotificationChannel()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenStateReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(screenStateReceiver, filter)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(configReceiver, IntentFilter("com.app.testservice.UPDATE_SHIMEJI_CONFIG"), Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(configReceiver, IntentFilter("com.app.testservice.UPDATE_SHIMEJI_CONFIG"))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        if (action == Actions.START.toString() || intent == null) {
            isRunning = true
            startForegroundServiceInternal()
            if (petList.isEmpty()) {
                Log.d("ShimejiService", "onStartCommand: petList is empty, restoring state")
                restorePetsState()
            } else {
                Log.d("ShimejiService", "onStartCommand: petList size = ${petList.size}")
            }
            isInitialized = true
            startGameLoop()
        } else {
            when (action) {
                Actions.SPAWN_PET.toString() -> {
                    if (isInitialized) {
                        val resId = intent.getIntExtra("EXTRA_RES_ID", R.drawable.pet_sprite)
                        val sizeScale = intent.getFloatExtra("EXTRA_SIZE_SCALE", 1.0f)
                        val speedScale = intent.getFloatExtra("EXTRA_SPEED_SCALE", 1.0f)
                        spawnPet(resId, sizeScale, speedScale)
                    }
                }

                Actions.CLEAR_ALL.toString() -> {
                    clearAllPets()
                }

                Actions.STOP.toString() -> {
                    clearAllPets()
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    private fun restorePetsState() {
        val prefs = getSharedPreferences("ShimejiPrefs", MODE_PRIVATE)
        val savedState = prefs.getString("PET_STATE", "")
        if (!savedState.isNullOrEmpty()) {
            val petStrings = savedState.split("|").filter { it.isNotEmpty() }
            petStrings.forEach { petString ->
                try {
                    val parts = petString.split(",")
                    if (parts.size >= 6) {
                        val resId = parts[0].toInt()
                        val x = parts[1].toInt()
                        val y = parts[2].toInt()
                        val state = State.valueOf(parts[3])
                        val vx = parts[4].toInt()
                        val vy = parts[5].toInt()
                        val sizeScale = if (parts.size >= 7) parts[6].toFloat() else 1.0f
                        val speedScale = if (parts.size >= 8) parts[7].toFloat() else 1.0f
                        val pet = ShimejiPet(this, windowManager, resId, x, y, sizeScale, speedScale, state, vx, vy)
                        petList.add(pet)
                        Log.d("ShimejiService", "restorePetsState: restored pet, current size=${petList.size}")
                    }
                } catch (e: Exception) {
                    Log.e("ShimejiService", "restorePetsState: failed to restore a pet", e)
                    e.printStackTrace()
                }
            }
        }
        if (petList.isEmpty()) {
            Log.d("ShimejiService", "restorePetsState: no pets restored, spawning defaults")
//            spawnPet(R.drawable.pet_sprite, 1.0f, 1.0f)
//            spawnPet(R.drawable.pet_sprite, 1.0f, 1.0f)
        } else {
            Log.d("ShimejiService", "restorePetsState: successfully restored ${petList.size} pets")
        }
    }

    private fun savePetsState(sync: Boolean = true) {
        if (!isInitialized) {
            Log.d("ShimejiService", "savePetsState: aborting because isInitialized=false")
            return // Không lưu đè nếu service chưa khởi tạo xong
        }
        
        val prefs = getSharedPreferences("ShimejiPrefs", Context.MODE_PRIVATE)
        if (petList.isEmpty()) {
            Log.d("ShimejiService", "savePetsState: list is empty, removing PET_STATE")
            if (sync) prefs.edit().remove("PET_STATE").commit() else prefs.edit().remove("PET_STATE").apply()
            return
        }
        val sb = StringBuilder()
        petList.forEach { pet ->
            sb.append("${pet.imageResId},${pet.x},${pet.y},${pet.state.name},${pet.vx},${pet.vy},${pet.sizeScale},${pet.speedScale}|")
        }
        if (sync) prefs.edit().putString("PET_STATE", sb.toString()).commit() else prefs.edit().putString("PET_STATE", sb.toString()).apply()
        // Log.d("ShimejiService", "savePetsState: saved state to SharedPreferences")
    }

    private fun startForegroundServiceInternal() {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_background)
            .setContentTitle("Shimeji Active")
            .setContentText("Pets are walking on your screen...")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun spawnPet(imageResId: Int, sizeScale: Float, speedScale: Float) {
        if (petList.size >= 8) {
            Log.d("ShimejiService", "spawnPet: limit reached (8), aborting")
            return
        }
        Log.d("Check bitmap", "${imageResId}")
        val pet = ShimejiPet(this, windowManager, imageResId, Random.nextInt(100, screenWidth - 200), 200, sizeScale, speedScale)
        petList.add(pet)
        Log.d("ShimejiService", "spawnPet: added new pet, new size=${petList.size}")
    }

    private fun clearAllPets() {
        Log.d("ShimejiService", "clearAllPets: removing ${petList.size} pets")
        petList.forEach { it.remove() }
        petList.clear()
        Log.d("ShimejiService", "clearAllPets: petList is now empty")
    }

    private fun startGameLoop() {
        if (isGameLoopRunning) return
        isGameLoopRunning = true
        Log.d("ShimejiService", "startGameLoop: loop started with ${petList.size} pets")

        serviceScope.launch(Dispatchers.Default) {
            while (isActive && isGameLoopRunning) {
                val currentPets = petList.toList()
                currentPets.forEach { pet ->
                    pet.calculatePhysics(screenWidth, screenHeight)
                }
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    currentPets.forEach { pet ->
                        pet.updateUI()
                    }
                }
                delay(33) // ~30 FPS
            }
        }
        serviceScope.launch {
            while (isActive && isGameLoopRunning) {
                delay(2000) // Lưu lại mỗi 2 giây
                if (isInitialized) {
                    savePetsState(sync = false)
                }
            }
        }
    }

    private fun pauseGameLoop() {
        isGameLoopRunning = false
    }

    private fun updateScreenSize() {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getMetrics(metrics)
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
    }

    override fun onDestroy() {
        savePetsState()
        super.onDestroy()
        isRunning = false
        try {
            unregisterReceiver(configReceiver)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        pauseGameLoop()
        unregisterReceiver(screenStateReceiver)
//        clearAllPets()
        serviceScope.coroutineContext.cancelChildren()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        savePetsState()
        super.onTaskRemoved(rootIntent)

        val restartServiceIntent = Intent(applicationContext, ShimejiService::class.java).apply {
            action = Actions.START.toString()
        }

        val restartServicePendingIntent = PendingIntent.getService(
            applicationContext,
            1,
            restartServiceIntent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmService = getSystemService(ALARM_SERVICE) as AlarmManager
        alarmService.set(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + 100,
            restartServicePendingIntent
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Shimeji Service Channel",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    inner class ShimejiPet(
        private val context: Context,
        private val windowManager: WindowManager,
        val imageResId: Int,
        initialX: Int,
        initialY: Int,
        var sizeScale: Float = 1.0f,
        var speedScale: Float = 1.0f,
        initialState: State = State.FALLING,
        initialVx: Int = 0,
        initialVy: Int = 0
    ) {
        var view: SpriteView? = null
        val params: WindowManager.LayoutParams

        var state = initialState
            set(value) {
                if (field != value) {
                    field = value
                    updateAnimationRow()
                }
            }

        // Tọa độ và vận tốc
        var x = initialX
        var y = initialY
        var vx = initialVx
        var vy = initialVy


        private val basePetSize = (80 * context.resources.displayMetrics.density).toInt()
        var petSize = (basePetSize * sizeScale).toInt()

        fun updateConfig(newSizeScale: Float, newSpeedScale: Float) {
            this.sizeScale = newSizeScale
            this.speedScale = newSpeedScale
            this.petSize = (basePetSize * sizeScale).toInt()
        }

        private var frameCounter = 0

        init {
            Log.d(
                "ShimejiService",
                "Initializing ShimejiPet at $initialX, $initialY, resId=$imageResId"
            )
            view = SpriteView(context).apply {
                var bmp: Bitmap? = null
                try {
                    val drawable = ContextCompat.getDrawable(context, imageResId)
                    if (drawable != null) {
                        if (drawable is BitmapDrawable) {
                            bmp = drawable.bitmap
                        } else {
                            bmp = createBitmap(
                                if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 100,
                                if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 100
                            )
                            val canvas = Canvas(bmp)
                            drawable.setBounds(0, 0, canvas.width, canvas.height)
                            drawable.draw(canvas)
                        }
                    } else {
                        Log.e("ShimejiService", "getDrawable returned null for resId $imageResId")
                    }
                } catch (e: Exception) {
                    Log.e("ShimejiService", "Error loading drawable", e)
                }

                if (bmp == null) {
                    Log.e("ShimejiService", "Failed to load bitmap for resId $imageResId")
                } else {
                    Log.d("ShimejiService", "Loaded bitmap size: ${bmp.width}x${bmp.height}")
                }
                this.bitmap = bmp
                this.columns = 12
                this.rows = 7
            }
            updateAnimationRow()

            params = WindowManager.LayoutParams(
                petSize,
                petSize,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                this.x = initialX
                this.y = initialY
            }

            setupTouchListener()

            try {
                windowManager.addView(view, params)
                Log.d("ShimejiService", "Successfully added view to WindowManager")
            } catch (e: Exception) {
                Log.e("ShimejiService", "Failed to add view to WindowManager", e)
                e.printStackTrace()
            }
        }

        private fun updateAnimationRow() {
            // Map state to row and frame count based on a 12x7 sprite sheet
            when (state) {
                State.IDLE -> {
                    view?.currentRow = 5
                    view?.frameCount = 12
                }

                State.WALKING, State.WALKING_CEILING -> {
                    view?.currentRow = 6
                    view?.frameCount = 12
                }

                State.FALLING, State.DRAGGED -> {
                    view?.currentRow = 1
                    view?.frameCount = 12
                }

                State.CLIMBING_LEFT, State.CLIMBING_RIGHT -> {
                    view?.currentRow = 2
                    view?.frameCount = 12
                }
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        private fun setupTouchListener() {
            var initialTouchX = 0f
            var initialTouchY = 0f
            var initialX = 0
            var initialY = 0

            view?.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        state = State.DRAGGED
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        x = initialX + (event.rawX - initialTouchX).toInt()
                        y = initialY + (event.rawY - initialTouchY).toInt()
                        updateViewLayout()
                        true
                    }

                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val deltaX = abs(event.rawX - initialTouchX)
                        val deltaY = abs(event.rawY - initialTouchY)
                        val rightEdge = screenWidth - petSize
                        val ceilingThreshold = 100 // Vùng sát trần nhà (100px)
                        val wallThreshold = 60      // Vùng sát tường (60px)

                        if (deltaX < 10 && deltaY < 10) {
                            state = State.FALLING
                            vy = -10
                            if (vx == 0) vx = if (Random.nextBoolean()) 5 else -5
                        } else {
                            if (vx == 0) vx = if (Random.nextBoolean()) 5 else -5

                            when {
                                // 1. Thả gần TRẦN NHÀ -> Bám trần bò tiếp
                                y <= ceilingThreshold -> {
                                    y = 0
                                    state = State.WALKING_CEILING
                                    vy = 0
                                }

                                // 2. Thả gần TƯỜNG TRÁI -> Bám tường trái bò lên
                                x <= wallThreshold -> {
                                    x = 0
                                    state = State.CLIMBING_LEFT
                                    vy = -5
                                }

                                // 3. Thả gần TƯỜNG PHẢI -> Bám tường phải bò lên
                                x >= rightEdge - wallThreshold -> {
                                    x = rightEdge
                                    state = State.CLIMBING_RIGHT
                                    vy = -5
                                }

                                // 4. Thả LƠ LỬNG ở giữa màn hình -> Rơi xuống đất
                                else -> {
                                    state = State.FALLING
                                    vy = 4
                                }
                            }
                        }
                        true
                    }

                    else -> false
                }
            }
        }

        fun calculatePhysics(screenWidth: Int, screenHeight: Int) {
            if (state == State.DRAGGED) return

            val groundLevel = screenHeight - petSize - 50
            val rightEdge = screenWidth - petSize
            val speed = (5 * speedScale).toInt()

            when (state) {
                // -------------------------------------------------------------
                // 1. RƠI TỰ DO BẰNG TỐC ĐỘ VĂNG (VX)
                // -------------------------------------------------------------
                State.FALLING -> {
                    vy += 2 // Trọng lực kéo xuống
                    y += vy
                    x += vx // Rơi xiên theo hướng thả

                    // Chạm tường trái/phải khi đang rơi -> Chuyển sang bám tường leo xuống
                    if (x <= 0) {
                        x = 0
                        state = State.CLIMBING_LEFT
                        vy = speed // Bò tiếp xuống đất
                    } else if (x >= rightEdge) {
                        x = rightEdge
                        state = State.CLIMBING_RIGHT
                        vy = speed // Bò tiếp xuống đất
                    }

                    // Chạm đất -> Đi tiếp theo hướng văng
                    if (y >= groundLevel) {
                        y = groundLevel
                        vy = 0
                        state = State.WALKING
                        if (vx == 0) vx = speed
                    }
                }

                // -------------------------------------------------------------
                // 2. ĐI BỘ TRÊN MẶT ĐẤT
                // -------------------------------------------------------------
                State.WALKING -> {
                    y = groundLevel
                    x += if (vx > 0) speed else -speed

                    if (x >= rightEdge) {
                        x = rightEdge
                        state = State.CLIMBING_RIGHT
                        vy = -speed // Bò lên trên
                    } else if (x <= 0) {
                        x = 0
                        state = State.CLIMBING_LEFT
                        vy = -speed // Bò lên trên
                    }
                }

                // -------------------------------------------------------------
                // 3. LEO TƯỜNG BÊN TRÁI
                // -------------------------------------------------------------
                State.CLIMBING_LEFT -> {
                    x = 0
                    y += vy // vy < 0 leo lên, vy > 0 leo xuống

                    if (y <= 0) { // Đụng trần nhà -> Bò sang phải
                        y = 0
                        state = State.WALKING_CEILING
                        vx = speed
                    } else if (y >= groundLevel) { // Leo xuống tới đất -> Đi tiếp sang phải
                        y = groundLevel
                        state = State.WALKING
                        vx = speed
                    }
                }

                // -------------------------------------------------------------
                // 4. LEO TƯỜNG BÊN PHẢI
                // -------------------------------------------------------------
                State.CLIMBING_RIGHT -> {
                    x = rightEdge
                    y += vy

                    if (y <= 0) { // Đụng trần nhà -> Bò sang trái
                        y = 0
                        state = State.WALKING_CEILING
                        vx = -speed
                    } else if (y >= groundLevel) { // Leo xuống tới đất -> Đi tiếp sang trái
                        y = groundLevel
                        state = State.WALKING
                        vx = -speed
                    }
                }

                // -------------------------------------------------------------
                // 5. BÒ TRÊN TRẦN NHÀ
                // -------------------------------------------------------------
                State.WALKING_CEILING -> {
                    y = 0
                    x += if (vx > 0) speed else -speed

                    if (x <= 0) { // Đi hết trần bên trái -> Leo xuống tường trái
                        x = 0
                        state = State.CLIMBING_LEFT
                        vy = speed
                    } else if (x >= rightEdge) { // Đi hết trần bên phải -> Leo xuống tường phải
                        x = rightEdge
                        state = State.CLIMBING_RIGHT
                        vy = speed
                    }
                }

                State.IDLE, State.DRAGGED -> { /* Do nothing */
                }
            }

        }

        fun updateUI() {
            if (state == State.DRAGGED) return
            updateAnimation()
            updateViewLayout()
        }

        private fun updateAnimation() {
            frameCounter++

            // Bắt buộc phải gọi nextFrame để SpriteView chuyển ảnh
            if (frameCounter % 3 == 0) {
                view?.nextFrame()
            }

            when (state) {
                State.WALKING -> {
                    view?.spriteRotation = 0f
                    view?.spriteScaleX = if (vx < 0) -1f else 1f
                    view?.spriteScaleY = 1f
                }

                State.CLIMBING_LEFT -> {
                    view?.spriteRotation = 0f
                    view?.spriteScaleX = 1f
                    view?.spriteScaleY = 1f
                }

                State.CLIMBING_RIGHT -> {
                    view?.spriteRotation = 0f
                    view?.spriteScaleX = -1f
                    view?.spriteScaleY = 1f
                }

                State.WALKING_CEILING -> {
                    view?.spriteRotation = 0f
                    view?.spriteScaleX = if (vx < 0) -1f else 1f
                    view?.spriteScaleY = -1f
                }

                State.FALLING -> {
                    view?.spriteRotation = 0f
                    view?.spriteScaleX = 1f
                    view?.spriteScaleY = 1f
                }

                State.DRAGGED -> {
                    view?.spriteRotation = 0f
                    view?.spriteScaleX = 1.2f
                    view?.spriteScaleY = 1.2f
                }

                else -> {
                    view?.spriteRotation = 0f
                    view?.spriteScaleX = 1f
                    view?.spriteScaleY = 1f
                }
            }
        }

        private fun updateViewLayout() {
            val currentView = view ?: return
            params.x = x
            params.y = y
            params.width = petSize
            params.height = petSize
            try {
                windowManager.updateViewLayout(currentView, params)
            } catch (e: IllegalArgumentException) {
                // Hệ điều hành trên một số máy (như Xiaomi, Oppo) tự động gỡ toàn bộ View của app khi vuốt tắt đa nhiệm
                // Dù service (tiến trình :shimeji) vẫn đang chạy. Ta cần add lại view.
                Log.e("ShimejiService", "View bị detach, đang thử add lại...", e)
                try {
                    windowManager.addView(currentView, params)
                } catch (addException: Exception) {
                    Log.e("ShimejiService", "Không thể add lại view", addException)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        fun remove() {
            if (view != null) {
                try {
                    windowManager.removeView(view)
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    view = null
                }
            }
        }
    }
}