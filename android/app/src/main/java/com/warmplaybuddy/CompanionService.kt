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
import android.os.Bundle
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
import com.warmplaybuddy.domain.GameInfo
import com.warmplaybuddy.domain.GameScreenState
import com.warmplaybuddy.domain.OcrLine
import com.warmplaybuddy.domain.GameFieldEvidence
import com.warmplaybuddy.domain.GameInfoSource
import com.warmplaybuddy.domain.GameStateTracker
import com.warmplaybuddy.domain.CompanionEventKind
import com.warmplaybuddy.domain.CompanionEventScheduler
import com.warmplaybuddy.domain.MascotState
import com.warmplaybuddy.domain.LevelType
import com.warmplaybuddy.domain.KeywordRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import java.util.UUID

class CompanionService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val profileLoaded = CompletableDeferred<CompanionProfile>()
    private val detector by lazy { ResultDetector(keywordConfig().rules) }
    private val lineGenerator by lazy { createLineGenerator(this) }
    private val gameStateTracker = GameStateTracker()
    private val eventScheduler = CompanionEventScheduler()
    private var companionProfile = CompanionProfile()
    private var activeKeywordRules = KeywordRules()
    private var stableGameInfo = GameInfo()
    private var visionRequestsThisRound = 0
    private var lastVisionRequestAt = 0L
    private var activeVisionReader: HttpVisionSceneReader? = null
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
    private var microphoneForegroundMode = false
    private val timerHandler = Handler(Looper.getMainLooper())
    private var companionStartedAt = 0L
    private var lastUserInteractionAt = 0L
    private var sleepyStateShown = false
    private var lastTapAt = 0L

    private fun keywordConfig() = KeywordConfigRepository(this).snapshot()

    private fun refreshKeywordConfig() {
        val config = keywordConfig()
        detector.replaceRules(config.rules)
        activeKeywordRules = config.rules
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
            ACTION_SETTINGS_CHANGED -> {
                if (!getSharedPreferences(PREFERENCES, MODE_PRIVATE).getBoolean(VISION_RECOGNITION_ENABLED, false)) {
                    activeVisionReader?.cancel()
                }
                if (projection != null) {
                    updateContinuousListening(inGameLevel)
                    scheduleCompanionTimers()
                }
                return START_NOT_STICKY
            }
        }
        if (projection != null || starting) return START_NOT_STICKY

        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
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

        microphoneForegroundMode = intent.getBooleanExtra(EXTRA_MICROPHONE_MODE, false) &&
            checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        microphoneModeActive = microphoneForegroundMode
        if (!microphoneForegroundMode &&
            getSharedPreferences(PREFERENCES, MODE_PRIVATE).getBoolean(CONTINUOUS_VOICE_ENABLED, false)
        ) {
            getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit().putBoolean(CONTINUOUS_VOICE_ENABLED, false).apply()
            CompanionRuntimeDiagnostics.markFallback("麦克风权限不可用，持续收音已关闭")
        }
        startAsForeground(microphoneForegroundMode)
        starting = true
        serviceScope.launch {
            try {
                companionProfile = profileLoaded.await()
                if (!destroyed) {
                    startProjection(resultCode, resultData)
                    showOverlay()
                    running = true
                    gameStateTracker.reset()
                    eventScheduler.beginSession()
                    CompanionRuntimeDiagnostics.reset()
                    companionStartedAt = SystemClock.elapsedRealtime()
                    resetUserInactivity()
                    scheduleCompanionTimers()
                    scheduleSleepCheck()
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

    private fun startAsForeground(includeMicrophone: Boolean) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "陪玩状态", NotificationManager.IMPORTANCE_LOW)
        )
        val notification = createRunningNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            val serviceTypes = if (Build.VERSION.SDK_INT >= 30 && includeMicrophone) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            startForeground(NOTIFICATION_ID, notification, serviceTypes)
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
        activeVisionReader?.cancel()
        sessionId = UUID.randomUUID().toString()
        detector.beginSession(sessionId)
        gameStateTracker.reset()
        stableGameInfo = GameInfo()
        visionRequestsThisRound = 0
        lastVisionRequestAt = 0L
        CompanionRuntimeDiagnostics.setVisionRequestsThisRound(0)
        updateContinuousListening(false)
        resetUserInactivity()
        eventScheduler.beginRound()
        if (!quietMode && companionProfile.persona.companionLevel != com.warmplaybuddy.domain.CompanionLevel.QUIET) {
            showBubble("新的一局开始啦，我在旁边陪你。", MascotState.SPEAKING)
        }
    }

    private fun startProjection(resultCode: Int, resultData: Intent) {
        refreshKeywordConfig()
        val manager = getSystemService(MediaProjectionManager::class.java)
        projection = checkNotNull(manager.getMediaProjection(resultCode, resultData)).also { mediaProjection ->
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
        if (imageInFlight || destroyed || now - lastOcrAt < ocrIntervalForState()) {
            image.close()
            return
        }
        imageInFlight = true
        lastOcrAt = now
        recognize(image)
    }

    private fun recognize(image: Image) {
        val ocrStartedAt = SystemClock.elapsedRealtime()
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
                val observedAt = SystemClock.elapsedRealtime()
                val frameLines = result.textBlocks.flatMap { block ->
                    block.lines.map { line ->
                        val bounds = line.boundingBox
                        if (bounds == null || bitmap.width <= 0 || bitmap.height <= 0) {
                            OcrLine(line.text, top = 0.1f, bottom = 0.2f, confidence = line.confidence)
                        } else {
                            OcrLine(
                                text = line.text,
                                left = bounds.left.toFloat() / bitmap.width,
                                top = bounds.top.toFloat() / bitmap.height,
                                right = bounds.right.toFloat() / bitmap.width,
                                bottom = bounds.bottom.toFloat() / bitmap.height,
                                confidence = line.confidence
                            )
                        }
                    }
                }
                avoidImportantText(frameLines)
                val parsedInfo = GameInfoParser.parse(frameLines, observedAt)
                val hasConfiguredResult = containsConfiguredResult(fullText)
                val resultLineConfidence = frameLines
                    .filter { containsConfiguredResult(it.text) }
                    .map { it.confidence ?: 0.65f }
                    .maxOrNull() ?: 0f
                val resultConfidence = resultLineConfidence >= MIN_OCR_CONFIDENCE
                val observedInfo = if (hasConfiguredResult) {
                    parsedInfo.copy(
                        screenState = GameScreenState.RESULT,
                        fieldEvidence = if (resultLineConfidence > 0f) {
                            parsedInfo.fieldEvidence + ("screenState" to GameFieldEvidence(
                                resultLineConfidence,
                                GameInfoSource.LOCAL_OCR,
                                observedAt
                            ))
                        } else parsedInfo.fieldEvidence
                    )
                } else parsedInfo
                val stateUpdate = gameStateTracker.update(observedInfo)
                stableGameInfo = observedInfo.copy(screenState = stateUpdate.current)
                CompanionRuntimeDiagnostics.observe(stableGameInfo, SystemClock.elapsedRealtime() - ocrStartedAt)
                val inGame = stateUpdate.current == GameScreenState.IN_GAME
                if (inGame && stableGameInfo.timeLeftSec != null) lastInGameSignalAt = observedAt
                updateContinuousListening(inGame)

                val event = if (!destroyed && frameSessionId == sessionId && keywordVerified &&
                    stateUpdate.current == GameScreenState.RESULT
                ) {
                    detector.detect(frameSessionId, fullText, isConfident = resultConfidence)
                } else null
                if (!destroyed && event != null) {
                    respond(event.result)
                } else if (!destroyed && inGame) {
                    considerItemAdvice(stableGameInfo)
                    requestVisionRead(bitmap, frameSessionId)
                }
                if (!inGame || stableGameInfo.timeLeftSec == null) {
                    timerHandler.postDelayed({
                        if (SystemClock.elapsedRealtime() - lastInGameSignalAt > GAME_SIGNAL_TIMEOUT_MS) {
                            updateContinuousListening(false)
                        }
                    }, GAME_SIGNAL_TIMEOUT_MS)
                }
            }
            .addOnFailureListener {
                CompanionRuntimeDiagnostics.markFallback("本机 OCR 暂时无法读取，等待下一帧")
            }
            .addOnCompleteListener {
                imageInFlight = false
                bitmap.recycle()
            }
    }

    private fun containsConfiguredResult(text: String): Boolean {
        val compact = text.filterNot(Char::isWhitespace).lowercase()
        return (activeKeywordRules.win + activeKeywordRules.lose)
            .any { keyword -> compact.contains(keyword.filterNot(Char::isWhitespace).lowercase()) }
    }

    private fun avoidImportantText(lines: List<OcrLine>) {
        val view = overlay ?: return
        val params = overlayParams ?: return
        if (dragged || view.width <= 0 || view.height <= 0) return

        val displayWidth = resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val displayHeight = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        val overlayWidth = view.width.coerceAtLeast(dp(64))
        val overlayHeight = view.height.coerceAtLeast(dp(76))
        val criticalLines = lines.filter { line ->
            val hasKeyText = listOf("目标", "关卡", "第", "等级", "祝福天使", "炸弹", "闯关成功", "闯关失败").any(line.text::contains)
            val hasEdgeCounter = line.text.any(Char::isDigit) && (line.centerY <= 0.35f || line.centerY >= 0.82f)
            val lineWidth = line.right - line.left
            val lineHeight = line.bottom - line.top
            (hasKeyText || hasEdgeCounter) && lineWidth in 0.01f..0.98f && lineHeight in 0.002f..0.25f
        }
        if (criticalLines.isEmpty()) return

        val horizontalInset = dp(8)
        val positions = listOf(
            0 to (displayHeight * 0.14f).toInt(),
            (displayWidth - overlayWidth) to (displayHeight * 0.14f).toInt(),
            0 to (displayHeight * 0.70f).toInt(),
            (displayWidth - overlayWidth) to (displayHeight * 0.70f).toInt()
        ).map { (x, y) ->
            clampOverlayPosition(
                (if (x == 0) horizontalInset else x - horizontalInset).toFloat(),
                y.toFloat(),
                overlayWidth,
                overlayHeight
            )
        }.distinct()

        fun overlapScore(x: Int, y: Int): Float = criticalLines.sumOf { line ->
            val left = (line.left * displayWidth).coerceIn(0f, displayWidth.toFloat())
            val top = (line.top * displayHeight).coerceIn(0f, displayHeight.toFloat())
            val right = (line.right * displayWidth).coerceIn(left, displayWidth.toFloat())
            val bottom = (line.bottom * displayHeight).coerceIn(top, displayHeight.toFloat())
            val intersectionWidth = (
                minOf((x + overlayWidth).toFloat(), right) - maxOf(x.toFloat(), left)
            ).coerceAtLeast(0f)
            val intersectionHeight = (
                minOf((y + overlayHeight).toFloat(), bottom) - maxOf(y.toFloat(), top)
            ).coerceAtLeast(0f)
            val lineArea = ((right - left) * (bottom - top)).coerceAtLeast(1f)
            (intersectionWidth * intersectionHeight / lineArea).toDouble()
        }.toFloat()

        val currentScore = overlapScore(params.x, params.y)
        val bestPosition = positions.minByOrNull { position -> overlapScore(position.first, position.second) } ?: return
        val bestScore = overlapScore(bestPosition.first, bestPosition.second)
        if (currentScore <= 0.02f || bestScore + 0.15f >= currentScore) return

        params.x = bestPosition.first
        params.y = bestPosition.second
        runCatching { windowManager?.updateViewLayout(view, params) }
        getSharedPreferences(POSITION_PREFS, MODE_PRIVATE).edit()
            .putFloat(POSITION_X, params.x.toFloat() / displayWidth)
            .putFloat(POSITION_Y, params.y.toFloat() / displayHeight)
            .apply()
    }

    private fun ocrIntervalForState(): Long = when (gameStateTracker.currentState) {
        GameScreenState.IN_GAME -> GAME_OCR_INTERVAL_MS
        GameScreenState.RESULT -> RESULT_OCR_INTERVAL_MS
        GameScreenState.PRE_START, GameScreenState.ROUND_BRIEFING -> MENU_OCR_INTERVAL_MS
        GameScreenState.UNKNOWN -> UNKNOWN_OCR_INTERVAL_MS
    }

    private fun requestVisionRead(bitmap: Bitmap, frameSessionId: String) {
        val preferences = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
        val quiet = quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET
        if (!preferences.getBoolean(VISION_RECOGNITION_ENABLED, false) || quiet || visionRequestsThisRound >= MAX_VISION_REQUESTS_PER_ROUND) return

        val now = SystemClock.elapsedRealtime()
        val firstRequest = visionRequestsThisRound == 0
        val intervalElapsed = lastVisionRequestAt == 0L || now - lastVisionRequestAt >= VISION_REQUEST_INTERVAL_MS
        if (!firstRequest && !intervalElapsed) return

        val modelPreferences = getSharedPreferences(MODEL_SETTINGS_PREFS, MODE_PRIVATE)
        val endpoint = modelPreferences.getString(VISION_ENDPOINT, "").orEmpty().trim()
        val model = modelPreferences.getString(VISION_MODEL, "").orEmpty().trim()
        if (!endpoint.startsWith("https://", ignoreCase = true) || model.isBlank()) return

        val frameCopy = runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return
        visionRequestsThisRound += 1
        CompanionRuntimeDiagnostics.setVisionRequestsThisRound(visionRequestsThisRound)
        lastVisionRequestAt = now

        serviceScope.launch {
            val reader = HttpVisionSceneReader(
                endpoint = endpoint,
                model = model,
                readApiKey = { AndroidKeystoreSecretStore(this@CompanionService).readModelApiKey() }
            )
            activeVisionReader = reader
            val visionInfo = try {
                withTimeout(VISION_REQUEST_TIMEOUT_MS) { reader.read(frameCopy) }
            } catch (_: TimeoutCancellationException) {
                null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } finally {
                frameCopy.recycle()
                if (activeVisionReader === reader) activeVisionReader = null
            }

            if (destroyed || frameSessionId != sessionId ||
                !getSharedPreferences(PREFERENCES, MODE_PRIVATE).getBoolean(VISION_RECOGNITION_ENABLED, false) ||
                quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET
            ) return@launch
            if (visionInfo == null) {
                CompanionRuntimeDiagnostics.markFallback("视觉识别暂不可用，继续使用本机 OCR")
                return@launch
            }
            if (visionInfo.screenState != GameScreenState.IN_GAME) {
                CompanionRuntimeDiagnostics.markFallback("视觉识别未确认局内状态，继续使用本机 OCR")
                return@launch
            }
            val merged = mergeVisionInfo(stableGameInfo, visionInfo)
            stableGameInfo = merged
            CompanionRuntimeDiagnostics.observe(merged, CompanionRuntimeDiagnostics.state.value.ocrLatencyMs ?: 0L)
            CompanionRuntimeDiagnostics.markTrigger("视觉模型识别")
            considerItemAdvice(merged)
        }
    }

    private fun mergeVisionInfo(local: GameInfo, visual: GameInfo): GameInfo {
        fun visualIsConfident(field: String): Boolean = visual.confidenceFor(field) >= VISION_MIN_CONFIDENCE
        val evidence = local.fieldEvidence + visual.fieldEvidence.filterValues { it.confidence >= VISION_MIN_CONFIDENCE }
        return local.copy(
            levelType = visual.levelType.takeIf { it != LevelType.UNKNOWN && visualIsConfident("levelType") } ?: local.levelType,
            levelNo = visual.levelNo.takeIf { visualIsConfident("levelNo") } ?: local.levelNo,
            timeLeftSec = visual.timeLeftSec.takeIf { visualIsConfident("timeLeftSec") } ?: local.timeLeftSec,
            targets = visual.targets.takeIf { it.isNotEmpty() && visualIsConfident("targets") } ?: local.targets,
            itemsInGame = visual.itemsInGame.takeIf { it.isNotEmpty() && visualIsConfident("itemsInGame") } ?: local.itemsInGame,
            specialEvent = visual.specialEvent.takeIf { visualIsConfident("specialEvent") } ?: local.specialEvent,
            fieldEvidence = evidence
        )
    }

    private fun showOverlay() {
        if (overlay != null) return
        if (!android.provider.Settings.canDrawOverlays(this)) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val sticker = StickerView(this).apply {
            setSelection(companionProfile.sticker)
            play(MascotState.IDLE, quiet = quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET)
            contentDescription = "${companionProfile.persona.name}，拖动可移动，轻点可回应"
        }
        val bubble = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.rgb(71, 59, 87))
            setPadding(dp(12), dp(8), dp(12), dp(8))
            maxWidth = dp(212)
            maxLines = 3
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.rgb(255, 253, 249))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.rgb(224, 216, 237))
            }
            elevation = dp(5).toFloat()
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
                    setColor(Color.rgb(255, 253, 249))
                    cornerRadius = dp(8).toFloat()
                    setStroke(dp(1), Color.rgb(224, 216, 237))
                }
                setOnClickListener {
                    resetUserInactivity()
                    quietMode = !quietMode
                    if (quietMode) {
                        stopContinuousListening()
                        activeVisionReader?.cancel()
                        overlayBubble?.visibility = View.GONE
                        overlaySticker?.play(MascotState.IDLE, quiet = true)
                    } else {
                        updateContinuousListening(inGameLevel)
                        if (companionProfile.persona.companionLevel != com.warmplaybuddy.domain.CompanionLevel.QUIET) {
                            showBubble("已恢复自动回应。", MascotState.SPEAKING)
                        }
                    }
                    text = if (quietMode) "恢复" else "安静"
                    scheduleCompanionTimers()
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
                if (dragged) {
                    val displayWidth = resources.displayMetrics.widthPixels
                    val rootWidth = (overlay?.width ?: view.width).coerceAtLeast(dp(60))
                    params.x = if (params.x + rootWidth / 2 < displayWidth / 2) {
                        0
                    } else {
                        (displayWidth - rootWidth).coerceAtLeast(0)
                    }
                    overlay?.let { root -> runCatching { windowManager?.updateViewLayout(root, params) } }
                }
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
        val now = SystemClock.elapsedRealtime()
        val mascotState = if (result == GameResult.WIN) MascotState.HAPPY else MascotState.COMFORT
        val muted = quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET
        overlaySticker?.play(mascotState, quiet = muted)
        if (!eventScheduler.canDispatch(CompanionEventKind.RESULT, now, muted)) {
            overlay?.postDelayed({ resetOverlay() }, BUBBLE_DURATION_MS)
            return
        }
        eventScheduler.markDispatched(CompanionEventKind.RESULT, now)
        CompanionRuntimeDiagnostics.markTrigger(if (result == GameResult.WIN) "结算回应：通关" else "结算回应：未通关")
        if (muted) {
            overlay?.postDelayed({ resetOverlay() }, BUBBLE_DURATION_MS)
            return
        }
        serviceScope.launch {
            val eventType = if (result == GameResult.WIN) LineEventType.WIN else LineEventType.LOSE
            val line = lineGenerator.generate(companionProfile.persona, LineEvent(eventType))
            showBubble(line, mascotState)
        }
    }

    private fun respondToTap() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastTapAt < TAP_COOLDOWN_MS) return
        lastTapAt = now
        resetUserInactivity()
        if (quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET) {
            overlaySticker?.play(MascotState.LISTENING, quiet = true)
            overlay?.removeCallbacks(quietTapResetRunnable)
            overlay?.postDelayed(quietTapResetRunnable, QUIET_TAP_FEEDBACK_MS)
            return
        }
        serviceScope.launch {
            val line = lineGenerator.generate(
                companionProfile.persona,
                LineEvent(LineEventType.CHAT, chatTopic = ChatTopic.TAP_COMPANION)
            )
            showBubble(line, MascotState.HAPPY)
        }
    }

    private fun updateContinuousListening(inGame: Boolean) {
        inGameLevel = inGame
        val enabled = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
            .getBoolean(CONTINUOUS_VOICE_ENABLED, false)
        val quiet = quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET
        if (enabled && inGame && !quiet && microphoneForegroundMode) {
            startContinuousListening()
            if (!sleepyStateShown) overlaySticker?.play(MascotState.LISTENING)
        } else {
            stopContinuousListening()
            if (!sleepyStateShown) overlaySticker?.play(MascotState.IDLE, quiet = quiet)
        }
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
                        resetUserInactivity()
                        serviceScope.launch {
                            val reply = lineGenerator.generate(companionProfile.persona, LineEvent(LineEventType.CHAT, chatTopic = ChatTopic.MOOD_CHECK_IN, structuredContext = "关卡中用户说：$text"))
                            if (!quietMode && inGameLevel && gameStateTracker.currentState == GameScreenState.IN_GAME &&
                                companionProfile.persona.companionLevel != com.warmplaybuddy.domain.CompanionLevel.QUIET
                            ) {
                                showBubble(reply, MascotState.SPEAKING)
                            }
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
            if (inGameLevel && !quietMode && companionProfile.persona.companionLevel != com.warmplaybuddy.domain.CompanionLevel.QUIET && !destroyed) {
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
        val idleDelay = idleIntervalMs()
        val breakDelay = remainingBreakDelayMs()
        val nextDelay = minOf(idleDelay, breakDelay)
        if (nextDelay != Long.MAX_VALUE) timerHandler.postAtTime(idleCompanionRunnable, TIMER_TOKEN, SystemClock.uptimeMillis() + nextDelay)
    }

    private fun resetUserInactivity() {
        lastUserInteractionAt = SystemClock.elapsedRealtime()
        if (sleepyStateShown) {
            sleepyStateShown = false
            overlaySticker?.play(MascotState.IDLE, quiet = quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET)
        }
        scheduleSleepCheck()
    }

    private fun scheduleSleepCheck() {
        timerHandler.removeCallbacks(sleepCheckRunnable)
        if (destroyed || !running) return
        timerHandler.postAtTime(sleepCheckRunnable, SystemClock.uptimeMillis() + SLEEP_CHECK_INTERVAL_MS)
    }

    private val sleepCheckRunnable = Runnable {
        val quiet = quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET
        val inactiveFor = SystemClock.elapsedRealtime() - lastUserInteractionAt
        if (inactiveFor >= SLEEPY_AFTER_MS) {
            sleepyStateShown = true
            overlayBubble?.visibility = View.GONE
            overlaySticker?.play(MascotState.SLEEPY, quiet = quiet)
        } else {
            scheduleSleepCheck()
        }
    }

    private fun stopCompanionTimers() {
        timerHandler.removeCallbacksAndMessages(TIMER_TOKEN)
        timerHandler.removeCallbacks(sleepCheckRunnable)
        companionStartedAt = 0L
    }

    private val idleCompanionRunnable = object : Runnable {
        override fun run() {
            val breakShown = maybeShowBreakReminder()
            val now = SystemClock.elapsedRealtime()
            if (!breakShown && !destroyed && running &&
                companionProfile.persona.companionLevel != com.warmplaybuddy.domain.CompanionLevel.QUIET &&
                eventScheduler.canDispatch(CompanionEventKind.IDLE_COMPANIONSHIP, now, quietMode, inGame = inGameLevel)
            ) {
                eventScheduler.markDispatched(CompanionEventKind.IDLE_COMPANIONSHIP, now)
                serviceScope.launch {
                    val line = lineGenerator.generate(companionProfile.persona, LineEvent(LineEventType.CHAT, chatTopic = ChatTopic.IDLE_COMPANIONSHIP))
                    if (!quietMode && gameStateTracker.currentState != GameScreenState.RESULT) showBubble(line, MascotState.SPEAKING)
                }
            }
            if (!destroyed && running) scheduleCompanionTimers()
        }
    }

    private fun idleIntervalMs(): Long = when (getSharedPreferences(PREFERENCES, MODE_PRIVATE).getInt(IDLE_INTERVAL_MINUTES, 8)) {
        5 -> 5 * 60_000L
        0 -> Long.MAX_VALUE
        else -> 8 * 60_000L
    }

    private fun remainingBreakDelayMs(): Long {
        val threshold = getSharedPreferences(PREFERENCES, MODE_PRIVATE).getInt(BREAK_THRESHOLD_MINUTES, 0)
        if (threshold <= 0 || companionStartedAt <= 0L || quietMode ||
            companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET ||
            eventScheduler.countFor(CompanionEventKind.BREAK_REMINDER) > 0
        ) return Long.MAX_VALUE
        return (threshold * 60_000L - (SystemClock.elapsedRealtime() - companionStartedAt)).coerceAtLeast(1L)
    }

    private fun maybeShowBreakReminder(): Boolean {
        val threshold = getSharedPreferences(PREFERENCES, MODE_PRIVATE).getInt(BREAK_THRESHOLD_MINUTES, 0)
        if (threshold <= 0 || companionStartedAt <= 0L || quietMode ||
            companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET
        ) return false
        if (SystemClock.elapsedRealtime() - companionStartedAt < threshold * 60_000L) return false
        val now = SystemClock.elapsedRealtime()
        if (!eventScheduler.canDispatch(CompanionEventKind.BREAK_REMINDER, now, quietMode)) return false
        eventScheduler.markDispatched(CompanionEventKind.BREAK_REMINDER, now)
        serviceScope.launch {
            val line = lineGenerator.generate(companionProfile.persona, LineEvent(LineEventType.BREAK_REMINDER))
            if (!quietMode && gameStateTracker.currentState != GameScreenState.RESULT) showBubble(line, MascotState.COMFORT)
        }
        return true
    }

    private fun showStartBriefing() {
        if (quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET) return
        val now = SystemClock.elapsedRealtime()
        if (!eventScheduler.canDispatch(CompanionEventKind.START_BRIEFING, now, quietMode)) return
        val titles = AndroidReminderStore(this).readRules().filter { it.enabled }.map { it.title }
        if (titles.isEmpty()) return
        eventScheduler.markDispatched(CompanionEventKind.START_BRIEFING, now)
        serviceScope.launch {
            val line = lineGenerator.generate(companionProfile.persona, LineEvent(LineEventType.START_BRIEFING, reminderTitle = titles.joinToString("、")))
            if (!quietMode) showBubble(line, MascotState.SPEAKING)
        }
    }

    private fun considerItemAdvice(info: GameInfo) {
        val prefs = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
        val quiet = quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET
        if (!prefs.getBoolean(ITEM_ADVICE_ENABLED, true) || quiet || info.screenState != GameScreenState.IN_GAME) return
        if (info.confidenceFor("screenState") < MIN_OCR_CONFIDENCE) return
        val now = SystemClock.elapsedRealtime()
        if (!eventScheduler.canDispatch(CompanionEventKind.ITEM_ADVICE, now, quiet, inGame = true)) return
        val advice = when {
            info.specialEvent != null && info.confidenceFor("specialEvent") >= MIN_OCR_CONFIDENCE -> "${info.specialEvent}出现啦，看看局面再决定要不要行动。"
            info.levelType == LevelType.NORMAL && info.confidenceFor("levelType") >= MIN_OCR_CONFIDENCE -> "这关没有难度，轻轻松松。"
            info.levelType == LevelType.HARD && info.confidenceFor("levelType") >= MIN_OCR_CONFIDENCE -> "这关时间会有点紧张，要小心了。"
            info.levelType == LevelType.VERY_HARD && info.confidenceFor("levelType") >= MIN_OCR_CONFIDENCE -> "警惕！这关好像特别难，可以先试试，不要给自己太大压力。"
            info.levelType == LevelType.SCORE && info.confidenceFor("levelType") >= MIN_OCR_CONFIDENCE -> "这关时间很充裕，但是要小心炸弹啊。"
            info.levelType == LevelType.RACE && info.confidenceFor("levelType") >= MIN_OCR_CONFIDENCE -> "这关还有一个黑洞哦，可以和他比较一下谁吃得又快又多。"
            info.levelType == LevelType.REWARD && info.confidenceFor("levelType") >= MIN_OCR_CONFIDENCE -> "这关没有输赢，尽量多收金币就好啦。"
            info.timeLeftSec != null && info.timeLeftSec <= 150 && info.confidenceFor("timeLeftSec") >= MIN_OCR_CONFIDENCE ->
                timeAdvice(info)
            else -> null
        } ?: return
        eventScheduler.markDispatched(CompanionEventKind.ITEM_ADVICE, now)
        CompanionRuntimeDiagnostics.markTrigger("关卡场景建议")
        val mascotState = if (info.levelType == LevelType.RACE) MascotState.CHEER else MascotState.THINKING
        overlaySticker?.play(mascotState)
        serviceScope.launch {
            val line = lineGenerator.generate(
                companionProfile.persona,
                LineEvent(LineEventType.ITEM_ADVICE, reminderTitle = advice, structuredContext = info.toStructuredContext())
            )
            if (!quietMode && gameStateTracker.currentState == GameScreenState.IN_GAME &&
                companionProfile.persona.companionLevel != com.warmplaybuddy.domain.CompanionLevel.QUIET
            ) {
                showBubble(line, mascotState)
            }
        }
    }

    private fun timeAdvice(info: GameInfo): String {
        val addTimeItem = info.itemsInGame.firstOrNull { it.name in setOf("加时类", "加时间", "时钟") }
        return when {
            addTimeItem?.count == 0 -> "时间有点紧，看看局面再决定要不要继续。"
            addTimeItem?.count != null -> "时间有点紧，如果你还想继续，可以考虑加时道具。"
            else -> "时间有点紧，如果还有加时道具，可以考虑使用；由你决定。"
        }
    }

    private fun showBubble(text: String, state: MascotState = MascotState.SPEAKING) {
        overlaySticker?.play(
            state,
            quiet = quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET
        )
        overlayBubble?.text = text
        overlayBubble?.visibility = View.VISIBLE
        overlay?.removeCallbacks(hideBubbleRunnable)
        overlay?.postDelayed(hideBubbleRunnable, BUBBLE_DURATION_MS)
    }

    private val hideBubbleRunnable = Runnable {
        resetOverlay()
    }

    private val quietTapResetRunnable = Runnable {
        overlaySticker?.play(MascotState.IDLE, quiet = true)
    }

    private fun resetOverlay() {
        overlayBubble?.visibility = View.GONE
        overlaySticker?.setSelection(companionProfile.sticker)
        overlaySticker?.play(
            if (sleepyStateShown) MascotState.SLEEPY else MascotState.IDLE,
            quiet = quietMode || companionProfile.persona.companionLevel == com.warmplaybuddy.domain.CompanionLevel.QUIET
        )
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun releaseCapture() {
        if (destroyed) return
        destroyed = true
        activeVisionReader?.cancel()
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
        microphoneModeActive = false
        CompanionRuntimeDiagnostics.markFallback("陪玩已停止")
        super.onDestroy()
    }

    companion object {
        @Volatile
        var running: Boolean = false
            private set
        @Volatile
        var microphoneModeActive: Boolean = false
            private set
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"
        const val EXTRA_MICROPHONE_MODE = "microphone_mode_enabled"
        const val ACTION_STOP = "com.warmplaybuddy.action.STOP"
        const val ACTION_HIDE_OVERLAY = "com.warmplaybuddy.action.HIDE_OVERLAY"
        const val ACTION_SHOW_OVERLAY = "com.warmplaybuddy.action.SHOW_OVERLAY"
        const val ACTION_NEW_ROUND = "com.warmplaybuddy.action.NEW_ROUND"
        const val ACTION_KEYWORDS_CHANGED = "com.warmplaybuddy.action.KEYWORDS_CHANGED"
        const val ACTION_SETTINGS_CHANGED = "com.warmplaybuddy.action.SETTINGS_CHANGED"
        private const val CHANNEL_ID = "warmplay_companion"
        private const val NOTIFICATION_ID = 73
        private const val BUBBLE_DURATION_MS = 5_000L
        private const val GAME_OCR_INTERVAL_MS = 2_500L
        private const val RESULT_OCR_INTERVAL_MS = 1_000L
        private const val MENU_OCR_INTERVAL_MS = 3_500L
        private const val UNKNOWN_OCR_INTERVAL_MS = 2_500L
        private const val MAX_CAPTURE_LONG_EDGE = 1440
        private const val POSITION_PREFS = "wb.v1.overlay"
        private const val POSITION_X = "x"
        private const val POSITION_Y = "y"
        private const val PREFERENCES = "wb.v1.companion"
        private const val IDLE_INTERVAL_MINUTES = "idle_interval_minutes"
        private const val BREAK_THRESHOLD_MINUTES = "break_threshold_minutes"
        private const val ITEM_ADVICE_ENABLED = "item_advice_enabled"
        private const val CONTINUOUS_VOICE_ENABLED = "continuous_voice_enabled"
        private const val VISION_RECOGNITION_ENABLED = "vision_recognition_enabled"
        private const val MODEL_SETTINGS_PREFS = "wb.v1.model"
        private const val VISION_ENDPOINT = "vision_endpoint"
        private const val VISION_MODEL = "vision_model"
        private const val MAX_VISION_REQUESTS_PER_ROUND = 5
        private const val VISION_REQUEST_INTERVAL_MS = 45_000L
        private const val VISION_REQUEST_TIMEOUT_MS = 5_000L
        private const val MIN_OCR_CONFIDENCE = 0.55f
        private const val VISION_MIN_CONFIDENCE = 0.65f
        private const val TAP_COOLDOWN_MS = 1_000L
        private const val QUIET_TAP_FEEDBACK_MS = 500L
        private const val VOICE_REPLY_INTERVAL_MS = 15_000L
        private const val SLEEPY_AFTER_MS = 10 * 60_000L
        private const val SLEEP_CHECK_INTERVAL_MS = 60_000L
        private const val GAME_SIGNAL_TIMEOUT_MS = 8_000L
        private val TIMER_TOKEN = Any()
    }
}
