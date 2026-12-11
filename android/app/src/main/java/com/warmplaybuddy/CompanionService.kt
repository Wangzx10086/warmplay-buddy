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
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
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
import com.warmplaybuddy.domain.ChatTopic
import com.warmplaybuddy.domain.GameInfoParser
import com.warmplaybuddy.domain.LevelType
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
    private var speechRecognizer: SpeechRecognizer? = null
    private var inGameLevel = false
    private var lastVoiceReplyAt = 0L
    private var lastInGameSignalAt = 0L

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
    private val timerHandler = Handler(Looper.getMainLooper())
    private var companionStartedAt = 0L
    private var lastBreakReminderAt = 0L
    private var lastAdviceAt = 0L
    private var adviceCount = 0
    private var lastTapAt = 0L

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
            stopCompanionTimers()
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
                    companionStartedAt = SystemClock.elapsedRealtime()
                    scheduleCompanionTimers()
                    showStartBriefing()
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
        adviceCount = 0
        lastAdviceAt = 0L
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
                val info = GameInfoParser.parse(fullText)
                if (info.timeLeftSec != null) lastInGameSignalAt = SystemClock.elapsedRealtime()
                val event = if (!destroyed && frameSessionId == sessionId && keywordVerified) {
                    detector.detect(frameSessionId, fullText, isConfident = fullText.isNotBlank())
                } else null
                if (!destroyed && event != null) {
                    updateContinuousListening(false)
                    respond(event.result)
                } else if (!destroyed && fullText.isNotBlank()) {
                    updateContinuousListening(info.timeLeftSec != null)
                    considerItemAdvice(fullText)
                }
                if (info.timeLeftSec == null) {
                    timerHandler.postDelayed({
                        if (SystemClock.elapsedRealtime() - lastInGameSignalAt > GAME_SIGNAL_TIMEOUT_MS) {
                            updateContinuousListening(false)
                        }
                    }, GAME_SIGNAL_TIMEOUT_MS)
                }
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
                    if (quietMode) stopContinuousListening() else updateContinuousListening(inGameLevel)
                    text = if (quietMode) "恢复" else "安静"
                    showBubble(if (quietMode) "已切换为安静陪伴。" else "已恢复自动回应。")
                }
            }
            addView(quietButton, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ))
            setOnClickListener { respondToTap() }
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
        lastAdviceAt = SystemClock.elapsedRealtime()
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

    private fun respondToTap() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastTapAt < TAP_COOLDOWN_MS) return
        lastTapAt = now
        serviceScope.launch {
            val line = lineGenerator.generate(
                companionProfile.persona,
                LineEvent(LineEventType.CHAT, chatTopic = ChatTopic.TAP_COMPANION)
            )
            showBubble(line)
        }
    }

    private fun updateContinuousListening(inGame: Boolean) {
        inGameLevel = inGame
        val enabled = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
            .getBoolean(CONTINUOUS_VOICE_ENABLED, false)
        if (enabled && inGame && !quietMode) startContinuousListening() else stopContinuousListening()
    }

    private fun startContinuousListening() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit().putBoolean(CONTINUOUS_VOICE_ENABLED, false).apply()
            stopContinuousListening()
            return
        }
        if (speechRecognizer != null || !SpeechRecognizer.isRecognitionAvailable(this)) return
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { restartContinuousListening() }
                override fun onError(error: Int) {
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit().putBoolean(CONTINUOUS_VOICE_ENABLED, false).apply()
                        stopContinuousListening()
                    } else restartContinuousListening()
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (text.isNotBlank() && SystemClock.elapsedRealtime() - lastVoiceReplyAt >= VOICE_REPLY_INTERVAL_MS) {
                        lastVoiceReplyAt = SystemClock.elapsedRealtime()
                        serviceScope.launch {
                            val reply = lineGenerator.generate(companionProfile.persona, LineEvent(LineEventType.CHAT, chatTopic = ChatTopic.MOOD_CHECK_IN, structuredContext = "关卡中用户说：$text"))
                            if (!quietMode) showBubble(reply)
                        }
                    }
                    restartContinuousListening()
                }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
        restartContinuousListening()
    }

    private fun restartContinuousListening() {
        val recognizer = speechRecognizer ?: return
        timerHandler.postDelayed({
            if (inGameLevel && !quietMode && !destroyed) {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                }
                runCatching { recognizer.startListening(intent) }
            }
        }, 250L)
    }

    private fun stopContinuousListening() {
        speechRecognizer?.let { recognizer ->
            runCatching { recognizer.stopListening() }
            runCatching { recognizer.cancel() }
            runCatching { recognizer.destroy() }
        }
        speechRecognizer = null
    }

    private fun scheduleCompanionTimers() {
        timerHandler.removeCallbacksAndMessages(TIMER_TOKEN)
        val interval = idleIntervalMs()
        if (interval != Long.MAX_VALUE) {
            timerHandler.postAtTime(idleCompanionRunnable, TIMER_TOKEN, SystemClock.uptimeMillis() + interval)
        }
    }

    private fun stopCompanionTimers() {
        timerHandler.removeCallbacksAndMessages(TIMER_TOKEN)
        companionStartedAt = 0L
        lastBreakReminderAt = 0L
    }

    private val idleCompanionRunnable = object : Runnable {
        override fun run() {
            if (!destroyed && running && !quietMode && companionProfile.persona.companionLevel != com.warmplaybuddy.domain.CompanionLevel.QUIET) {
                serviceScope.launch {
                    showBubble(lineGenerator.generate(companionProfile.persona, LineEvent(LineEventType.CHAT, chatTopic = ChatTopic.START_PLAYING)))
                }
            }
            maybeShowBreakReminder()
            val interval = idleIntervalMs()
            if (!destroyed && running && interval != Long.MAX_VALUE) {
                timerHandler.postAtTime(this, TIMER_TOKEN, SystemClock.uptimeMillis() + interval)
            }
        }
    }

    private fun idleIntervalMs(): Long = when (getSharedPreferences(PREFERENCES, MODE_PRIVATE).getInt(IDLE_INTERVAL_MINUTES, 8)) {
        5 -> 5 * 60_000L
        0 -> Long.MAX_VALUE
        else -> 8 * 60_000L
    }

    private fun maybeShowBreakReminder() {
        val threshold = getSharedPreferences(PREFERENCES, MODE_PRIVATE).getInt(BREAK_THRESHOLD_MINUTES, 0)
        if (threshold <= 0 || companionStartedAt <= 0L || lastBreakReminderAt > 0L) return
        if (SystemClock.elapsedRealtime() - companionStartedAt >= threshold * 60_000L && !quietMode) {
            lastBreakReminderAt = SystemClock.elapsedRealtime()
            serviceScope.launch { showBubble(lineGenerator.generate(companionProfile.persona, LineEvent(LineEventType.BREAK_REMINDER))) }
        }
    }

    private fun showStartBriefing() {
        if (quietMode) return
        val titles = AndroidReminderStore(this).readRules().filter { it.enabled }.map { it.title }
        if (titles.isEmpty()) return
        serviceScope.launch {
            showBubble(lineGenerator.generate(companionProfile.persona, LineEvent(LineEventType.START_BRIEFING, reminderTitle = titles.joinToString("、"))))
        }
    }

    private fun considerItemAdvice(text: String) {
        val prefs = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
        if (!prefs.getBoolean(ITEM_ADVICE_ENABLED, false) || quietMode || adviceCount >= MAX_ADVICE_PER_ROUND) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastAdviceAt < ADVICE_INTERVAL_MS) return
        val info = GameInfoParser.parse(text)
        val advice = when {
            info.levelType == LevelType.SCORE -> "这关时间足，注意别碰到炸弹就好。"
            info.levelType == LevelType.REWARD -> "这关没有输赢，能收多少金币都算赚到啦。"
            info.specialEvent != null -> "${info.specialEvent}来了，看看是不是好东西～"
            info.timeLeftSec != null && info.timeLeftSec <= 150 -> "时间有点紧啦，要不要看看加时或磁铁？由你决定。"
            else -> null
        } ?: return
        adviceCount += 1
        lastAdviceAt = now
        serviceScope.launch {
            showBubble(lineGenerator.generate(companionProfile.persona, LineEvent(LineEventType.ITEM_ADVICE, reminderTitle = advice, structuredContext = info.toString())))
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
        stopContinuousListening()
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
        stopCompanionTimers()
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
        private const val PREFERENCES = "wb.v1.companion"
        private const val IDLE_INTERVAL_MINUTES = "idle_interval_minutes"
        private const val BREAK_THRESHOLD_MINUTES = "break_threshold_minutes"
        private const val ITEM_ADVICE_ENABLED = "item_advice_enabled"
        private const val CONTINUOUS_VOICE_ENABLED = "continuous_voice_enabled"
        private const val MAX_ADVICE_PER_ROUND = 4
        private const val ADVICE_INTERVAL_MS = 45_000L
        private const val TAP_COOLDOWN_MS = 1_000L
        private const val VOICE_REPLY_INTERVAL_MS = 15_000L
        private const val GAME_SIGNAL_TIMEOUT_MS = 8_000L
        private val TIMER_TOKEN = Any()
    }
}
