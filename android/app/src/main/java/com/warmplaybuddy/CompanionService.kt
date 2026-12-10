package com.warmplaybuddy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.res.Configuration
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Bitmap
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.FrameLayout
import android.graphics.drawable.GradientDrawable
import androidx.core.app.NotificationCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.warmplaybuddy.domain.GameResult
import com.warmplaybuddy.domain.LineEvent
import com.warmplaybuddy.domain.LineEventType
import com.warmplaybuddy.domain.LineGenerator
import com.warmplaybuddy.domain.ResultDetector
import com.warmplaybuddy.domain.CompanionProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import java.util.UUID

class CompanionService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val profileLoaded = CompletableDeferred<CompanionProfile>()
    private val detector by lazy { ResultDetector(keywordConfig().rules) }
    private val lineGenerator by lazy { createLineGenerator(this) }
    private var companionProfile = CompanionProfile()
    private val recognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var overlay: FrameLayout? = null
    private var overlaySticker: StickerView? = null
    private var overlayBubble: TextView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var windowManager: WindowManager? = null
    @Volatile
    private var sessionId: String = UUID.randomUUID().toString()
    @Volatile
    private var imageInFlight = false
    @Volatile
    private var destroyed = false
    @Volatile
    private var keywordVerified = false
    private var starting = false
    private var lastOcrAt = 0L
    private var quietMode = false

    private fun keywordConfig() = KeywordConfigRepository(this).snapshot()

    private fun refreshKeywordConfig() {
        val config = keywordConfig()
        detector.replaceRules(config.rules)
        keywordVerified = config.verified
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        serviceScope.launch(Dispatchers.IO) {
            val loaded = runCatching { ProfileRepository(this@CompanionService).readProfile() }
                .getOrDefault(CompanionProfile())
            profileLoaded.complete(loaded)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_HIDE_OVERLAY -> {
                hideOverlay()
                updateRunningNotification()
                return START_NOT_STICKY
            }
            ACTION_SHOW_OVERLAY -> {
                showOverlay()
                updateRunningNotification()
                return START_NOT_STICKY
            }
            ACTION_NEW_ROUND -> {
                beginNewRound()
                return START_NOT_STICKY
            }
            ACTION_KEYWORDS_CHANGED -> {
                refreshKeywordConfig()
                if (projection == null) stopSelf()
                return START_NOT_STICKY
            }
        }
        if (projection != null || starting) return START_NOT_STICKY

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val resultData = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode == 0 || resultData == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()
        starting = true
        serviceScope.launch {
            try {
                companionProfile = profileLoaded.await()
                if (!destroyed) {
                    startProjection(resultCode, resultData)
                    showOverlay()
                    running = true
                }
            } catch (_: Exception) {
                stopSelf()
            } finally {
                starting = false
            }
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "陪玩状态", NotificationManager.IMPORTANCE_LOW)
        )
        val notification = createRunningNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createRunningNotification(): Notification {
        val overlayAction = if (overlay == null) ACTION_SHOW_OVERLAY else ACTION_HIDE_OVERLAY
        val overlayLabel = if (overlay == null) "显示搭子" else "隐藏搭子"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("暖游搭子正在陪伴")
            .setContentText("屏幕文字只在本机识别。识别词需校准后才会自动回应。")
            .setOngoing(true)
            .addAction(0, "停止陪玩", serviceIntent(ACTION_STOP, 1))
            .addAction(0, "新的一局", serviceIntent(ACTION_NEW_ROUND, 4))
            .addAction(0, overlayLabel, serviceIntent(overlayAction, 2))
            .build()
    }

    private fun serviceIntent(action: String, requestCode: Int) = PendingIntent.getService(
        this,
        requestCode,
        Intent(this, CompanionService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun updateRunningNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, createRunningNotification())
    }

    private fun beginNewRound() {
        refreshKeywordConfig()
        sessionId = UUID.randomUUID().toString()
        detector.beginSession(sessionId)
        showBubble("新的一局开始啦，我在旁边陪你。")
    }

    private fun startProjection(resultCode: Int, resultData: Intent) {
        refreshKeywordConfig()
        val manager = getSystemService(MediaProjectionManager::class.java)
        projection = manager.getMediaProjection(resultCode, resultData).also { mediaProjection ->
            projectionCallback = object : MediaProjection.Callback() {
                override fun onStop() {
                    stopSelf()
                }
            }
            mediaProjection.registerCallback(projectionCallback!!, Handler(mainLooper))
        }

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        val scale = minOf(1f, MAX_CAPTURE_LONG_EDGE.toFloat() / maxOf(metrics.widthPixels, metrics.heightPixels))
        val captureWidth = (metrics.widthPixels * scale).toInt().coerceAtLeast(1)
        val captureHeight = (metrics.heightPixels * scale).toInt().coerceAtLeast(1)
        val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        captureThread = HandlerThread("warmplay-screen-reader").also { it.start() }
        captureHandler = Handler(captureThread?.looper!!)
        reader.setOnImageAvailableListener(::onImageAvailable, captureHandler)
        virtualDisplay = projection?.createVirtualDisplay(
            "WarmPlayCapture",
            captureWidth,
            captureHeight,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            captureHandler
        )
    }

    private fun onImageAvailable(reader: ImageReader) {
        val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return
        val now = SystemClock.elapsedRealtime()
        if (imageInFlight || destroyed || now - lastOcrAt < OCR_INTERVAL_MS) {
            image.close()
            return
        }
        imageInFlight = true
        lastOcrAt = now
        recognize(image)
    }

    private fun recognize(image: Image) {
        val frameSessionId = sessionId
        val bitmap = try {
            val plane = image.planes[0]
            val padded = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(plane.buffer)
            val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
            if (cropped !== padded) padded.recycle()
            cropped
        } catch (_: Exception) {
            null
        } finally {
            image.close()
        }
        if (bitmap == null) {
            imageInFlight = false
            return
        }
        val task = runCatching { recognizer.process(InputImage.fromBitmap(bitmap, 0)) }.getOrNull()
        if (task == null) {
            imageInFlight = false
            bitmap.recycle()
            return
        }
        task
            .addOnSuccessListener { result ->
                val fullText = result.text
                val event = if (!destroyed && frameSessionId == sessionId && keywordVerified) {
                    detector.detect(frameSessionId, fullText, isConfident = fullText.isNotBlank())
                } else null
                if (!destroyed && event != null) respond(event.result)
            }
            .addOnFailureListener {
                // Unreadable frames are ignored. The next frame can still produce a result.
            }
            .addOnCompleteListener {
                imageInFlight = false
                bitmap.recycle()
            }
    }

    private fun showOverlay() {
        if (overlay != null) return
        if (!android.provider.Settings.canDrawOverlays(this)) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val sticker = StickerView(this).apply {
            setSelection(companionProfile.sticker)
        }
        val bubble = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.rgb(71, 59, 87))
            setPadding(dp(12), dp(8), dp(12), dp(8))
            maxWidth = dp(220)
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(16).toFloat()
            }
            visibility = View.GONE
        }
        val view = FrameLayout(this).apply {
            isClickable = true
            addView(sticker, FrameLayout.LayoutParams(dp(76), dp(76), Gravity.CENTER))
            addView(bubble, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ))
            val quietButton = TextView(this@CompanionService).apply {
                text = if (quietMode) "恢复" else "安静"
                textSize = 10f
                setTextColor(Color.rgb(71, 59, 87))
                setPadding(dp(6), dp(3), dp(6), dp(3))
                background = GradientDrawable().apply {
                    setColor(Color.WHITE)
                    cornerRadius = dp(8).toFloat()
                }
                setOnClickListener {
                    quietMode = !quietMode
                    text = if (quietMode) "恢复" else "安静"
                    showBubble(if (quietMode) "已切换为安静陪伴。" else "已恢复自动回应。")
                }
            }
            addView(quietButton, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ))
            setOnClickListener { showBubble("我在这里陪着你。") }
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> clampOverlayPosition() }
            setOnTouchListener(::dragOverlay)
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val displayWidth = resources.displayMetrics.widthPixels
            val displayHeight = resources.displayMetrics.heightPixels
            val preferences = getSharedPreferences(POSITION_PREFS, MODE_PRIVATE)
            x = (displayWidth * preferences.getFloat(POSITION_X, 0.03f))
                .toInt().coerceIn(0, (displayWidth - dp(76)).coerceAtLeast(0))
            y = (displayHeight * preferences.getFloat(POSITION_Y, 0.2f))
                .toInt().coerceIn(0, (displayHeight - dp(76)).coerceAtLeast(0))
        }
        runCatching { windowManager?.addView(view, params) }
            .onSuccess {
                overlay = view
                overlaySticker = sticker
                overlayBubble = bubble
                overlayParams = params
                updateRunningNotification()
            }
    }

    private fun hideOverlay() {
        overlay?.let { view -> runCatching { windowManager?.removeView(view) } }
        overlay = null
        overlaySticker = null
        overlayBubble = null
        overlayParams = null
    }

    private var dragStartX = 0f
    private var dragStartY = 0f
    private var windowStartX = 0
    private var windowStartY = 0
    private var dragged = false

    private fun dragOverlay(view: View, event: MotionEvent): Boolean {
        val params = overlayParams ?: return false
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                dragStartX = event.rawX
                dragStartY = event.rawY
                windowStartX = params.x
                windowStartY = params.y
                dragged = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - dragStartX).toInt()
                val dy = (event.rawY - dragStartY).toInt()
                if (!dragged && kotlin.math.abs(dx) + kotlin.math.abs(dy) < dp(8)) return true
                dragged = true
                val rootWidth = overlay?.width ?: view.width
                val rootHeight = overlay?.height ?: view.height
                val position = clampOverlayPosition(windowStartX + dx.toFloat(), windowStartY + dy.toFloat(), rootWidth, rootHeight)
                params.x = position.first
                params.y = position.second
                overlay?.let { root -> runCatching { windowManager?.updateViewLayout(root, params) } }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val width = resources.displayMetrics.widthPixels.coerceAtLeast(1)
                val height = resources.displayMetrics.heightPixels.coerceAtLeast(1)
                getSharedPreferences(POSITION_PREFS, MODE_PRIVATE).edit()
                    .putFloat(POSITION_X, params.x.toFloat() / width)
                    .putFloat(POSITION_Y, params.y.toFloat() / height)
                    .apply()
                if (!dragged) view.performClick()
                dragged = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragged = false
                return true
            }
        }
        return false
    }

    private fun clampOverlayPosition(x: Float, y: Float, width: Int, height: Int): Pair<Int, Int> =
        com.warmplaybuddy.domain.clampOverlayPosition(
            x, y, resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels,
            width.coerceAtLeast(dp(76)), height.coerceAtLeast(dp(76))
        )

    private fun clampOverlayPosition() {
        val view = overlay ?: return
        val params = overlayParams ?: return
        val position = clampOverlayPosition(params.x.toFloat(), params.y.toFloat(), view.width, view.height)
        if (position.first != params.x || position.second != params.y) {
            params.x = position.first
            params.y = position.second
            runCatching { windowManager?.updateViewLayout(view, params) }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        clampOverlayPosition()
    }

    private fun respond(result: GameResult) {
        val expression = if (result == GameResult.WIN) "happy" else "comfort"
        overlaySticker?.setSelection(companionProfile.sticker.copy(expression = expression))
        if (quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET) {
            overlay?.postDelayed({ resetOverlay() }, BUBBLE_DURATION_MS)
            return
        }
        serviceScope.launch {
            val eventType = if (result == GameResult.WIN) LineEventType.WIN else LineEventType.LOSE
            val line = lineGenerator.generate(companionProfile.persona, LineEvent(eventType))
            showBubble(line)
        }
    }

    private fun showBubble(text: String) {
        overlayBubble?.text = text
        overlayBubble?.visibility = View.VISIBLE
        overlay?.removeCallbacks(hideBubbleRunnable)
        overlay?.postDelayed(hideBubbleRunnable, BUBBLE_DURATION_MS)
    }

    private val hideBubbleRunnable = Runnable {
        resetOverlay()
    }

    private fun resetOverlay() {
        overlayBubble?.visibility = View.GONE
        overlaySticker?.setSelection(companionProfile.sticker)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun releaseCapture() {
        if (destroyed) return
        destroyed = true
        projectionCallback?.let { callback -> runCatching { projection?.unregisterCallback(callback) } }
        projectionCallback = null
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { imageReader?.close() }
        runCatching { projection?.stop() }
        runCatching { recognizer.close() }
        runCatching { captureThread?.quitSafely() }
        virtualDisplay = null
        imageReader = null
        projection = null
        captureThread = null
        captureHandler = null
    }

    override fun onDestroy() {
        releaseCapture()
        hideOverlay()
        serviceScope.cancel()
        starting = false
        running = false
        super.onDestroy()
    }

    companion object {
        @Volatile
        var running: Boolean = false
            private set
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"
        const val ACTION_STOP = "com.warmplaybuddy.action.STOP"
        const val ACTION_HIDE_OVERLAY = "com.warmplaybuddy.action.HIDE_OVERLAY"
        const val ACTION_SHOW_OVERLAY = "com.warmplaybuddy.action.SHOW_OVERLAY"
        const val ACTION_NEW_ROUND = "com.warmplaybuddy.action.NEW_ROUND"
        const val ACTION_KEYWORDS_CHANGED = "com.warmplaybuddy.action.KEYWORDS_CHANGED"
        private const val CHANNEL_ID = "warmplay_companion"
        private const val NOTIFICATION_ID = 73
        private const val BUBBLE_DURATION_MS = 5_000L
        private const val OCR_INTERVAL_MS = 2_500L
        private const val MAX_CAPTURE_LONG_EDGE = 1440
        private const val POSITION_PREFS = "wb.v1.overlay"
        private const val POSITION_X = "x"
        private const val POSITION_Y = "y"
    }
}
