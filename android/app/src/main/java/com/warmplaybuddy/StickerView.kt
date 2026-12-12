package com.warmplaybuddy

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.animation.LinearInterpolator
import com.caverock.androidsvg.SVG
import com.warmplaybuddy.domain.MascotState
import com.warmplaybuddy.domain.StickerCatalog
import com.warmplaybuddy.domain.StickerSelection
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class StickerView(context: Context) : View(context) {
    private enum class IdleGesture { BREATH, LEFT_TILT, RIGHT_TILT, SOFT_STRETCH }

    private var selection = StickerSelection()
    private var motionState: MascotState? = null
    private var overrideExpression = false
    private var quietMode = false
    private var phase = 0f
    private var blinkVisible = false
    private var idleGesture = IdleGesture.BREATH
    private val handler = Handler(Looper.getMainLooper())
    private val limbFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val limbOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(71, 59, 87)
        style = Paint.Style.STROKE
        strokeWidth = 2.8f
    }
    private val footFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 249, 239) }

    private val motionAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        interpolator = LinearInterpolator()
        addUpdateListener { animation ->
            phase = animation.animatedValue as Float
            invalidate()
        }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                phase = 0f
                invalidate()
            }
        })
    }

    private val blinkRunnable = object : Runnable {
        override fun run() {
            if (motionState != MascotState.IDLE) return
            blinkVisible = true
            invalidate()
            handler.postDelayed({
                blinkVisible = false
                invalidate()
                scheduleBlink()
            }, BLINK_DURATION_MS)
        }
    }

    private val idleGestureRunnable = object : Runnable {
        override fun run() {
            if (motionState != MascotState.IDLE || quietMode || !animationsEnabled()) return
            idleGesture = IdleGesture.entries.filterNot { it == idleGesture }.randomOrNull() ?: IdleGesture.BREATH
            invalidate()
            scheduleIdleGesture()
        }
    }

    fun setSelection(value: StickerSelection) {
        if (selection == value) return
        selection = value
        invalidate()
    }

    fun play(state: MascotState, quiet: Boolean = quietMode, useStateExpression: Boolean = true) {
        val nextState = if (quiet) MascotState.IDLE else state
        if (motionState == nextState && quietMode == quiet && overrideExpression == useStateExpression && motionAnimator.isRunning) return
        quietMode = quiet
        motionState = nextState
        overrideExpression = useStateExpression
        if (quietMode) idleGesture = IdleGesture.BREATH
        blinkVisible = false
        handler.removeCallbacks(blinkRunnable)
        handler.removeCallbacks(idleGestureRunnable)
        motionAnimator.cancel()

        val shouldAnimate = animationsEnabled()
        if (shouldAnimate) {
            motionAnimator.duration = if (motionState == MascotState.IDLE) IDLE_CYCLE_MS else REACTION_DURATION_MS
            motionAnimator.repeatCount = if (motionState == MascotState.IDLE) ValueAnimator.INFINITE else 0
            motionAnimator.start()
        } else {
            phase = 0f
            invalidate()
        }

        if (motionState == MascotState.IDLE) {
            scheduleBlink()
            scheduleIdleGesture()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        motionState?.let { play(it, quietMode, overrideExpression) }
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        motionAnimator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val saveCount = canvas.save()
        val scale = minOf(width / VIEW_SIZE, height / VIEW_SIZE)
        val left = (width - VIEW_SIZE * scale) / 2f
        val top = (height - VIEW_SIZE * scale) / 2f
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        applyMotion(canvas)

        listOf(
            StickerCatalog.bodyAssetPath(selection),
        ).forEach { path -> runCatching { loadSvg(path).renderToCanvas(canvas, VIEWPORT) } }
        drawLimbs(canvas)
        runCatching { loadSvg(StickerCatalog.outfitAssetPath(selection)).renderToCanvas(canvas, VIEWPORT) }
        drawFeet(canvas)
        runCatching { loadSvg(StickerCatalog.expressionAssetPath(selection.copy(expression = currentExpression()))).renderToCanvas(canvas, VIEWPORT) }
        runCatching { loadSvg(StickerCatalog.accessoryAssetPath(selection)).renderToCanvas(canvas, VIEWPORT) }

        canvas.restoreToCount(saveCount)
    }

    private fun currentExpression(): String {
        if (blinkVisible && motionState == MascotState.IDLE) return "blink"
        return if (overrideExpression) motionState?.expressionId ?: selection.expression else selection.expression
    }

    private fun drawLimbs(canvas: Canvas) {
        val state = motionState ?: return
        limbFillPaint.color = bodyColor(selection.color)
        val wave = sin(phase * 2f * PI.toFloat())
        val gesture = when (state) {
            MascotState.HAPPY, MascotState.CHEER -> wave * 18f
            MascotState.THINKING -> -8f + wave * 3f
            MascotState.LISTENING -> -18f + wave * 4f
            MascotState.SPEAKING -> wave * 9f
            MascotState.COMFORT -> 7f + wave * 3f
            MascotState.SLEEPY -> 3f
            MascotState.IDLE -> if (idleGesture == IdleGesture.LEFT_TILT) wave * 4f else 0f
        } * if (quietMode) 0.35f else 1f
        val leftAngle = when (state) {
            MascotState.HAPPY, MascotState.CHEER -> -24f - gesture
            else -> -12f - gesture
        }
        val rightAngle = when (state) {
            MascotState.HAPPY, MascotState.CHEER -> 24f + gesture
            MascotState.LISTENING -> -30f + gesture
            else -> 12f + gesture
        }
        drawArm(canvas, 31f, 76f, leftAngle)
        drawArm(canvas, 89f, 76f, rightAngle)
    }

    private fun drawFeet(canvas: Canvas) {
        canvas.drawRoundRect(38f, 108f, 54f, 118f, 5f, 5f, footFillPaint)
        canvas.drawRoundRect(38f, 108f, 54f, 118f, 5f, 5f, limbOutlinePaint)
        canvas.drawRoundRect(66f, 108f, 82f, 118f, 5f, 5f, footFillPaint)
        canvas.drawRoundRect(66f, 108f, 82f, 118f, 5f, 5f, limbOutlinePaint)
    }

    private fun drawArm(canvas: Canvas, shoulderX: Float, shoulderY: Float, angle: Float) {
        val saveCount = canvas.save()
        canvas.rotate(angle, shoulderX, shoulderY)
        canvas.drawRoundRect(shoulderX - 4f, shoulderY, shoulderX + 4f, shoulderY + 16f, 4f, 4f, limbFillPaint)
        canvas.drawCircle(shoulderX, shoulderY + 16f, 4f, limbFillPaint)
        canvas.drawRoundRect(shoulderX - 4f, shoulderY, shoulderX + 4f, shoulderY + 16f, 4f, 4f, limbOutlinePaint)
        canvas.drawCircle(shoulderX, shoulderY + 16f, 4f, limbOutlinePaint)
        canvas.restoreToCount(saveCount)
    }

    private fun bodyColor(colorId: String): Int = when (colorId) {
        "cream" -> Color.rgb(244, 232, 201)
        "mint" -> Color.rgb(140, 207, 183)
        "peach" -> Color.rgb(243, 169, 149)
        "lemon" -> Color.rgb(233, 207, 103)
        else -> Color.rgb(183, 164, 232)
    }

    private fun applyMotion(canvas: Canvas) {
        val state = motionState ?: return
        val wave = sin(phase * 2f * PI.toFloat())
        val quietScale = if (quietMode) 0.35f else 1f
        val verticalOffset = when (state) {
            MascotState.IDLE -> -wave * 1.8f * quietScale
            MascotState.HAPPY, MascotState.CHEER -> -abs(wave) * 6f * quietScale
            MascotState.COMFORT -> wave * 1.4f * quietScale
            MascotState.THINKING, MascotState.SLEEPY -> wave * 1.2f * quietScale
            MascotState.LISTENING -> -abs(wave) * 1.4f * quietScale
            MascotState.SPEAKING -> -abs(wave) * 2.2f * quietScale
        }
        val rotation = when (state) {
            MascotState.IDLE -> when (idleGesture) {
                IdleGesture.LEFT_TILT -> -wave * 2.4f * quietScale
                IdleGesture.RIGHT_TILT -> wave * 2.4f * quietScale
                else -> 0f
            }
            MascotState.THINKING -> wave * 3f * quietScale
            MascotState.COMFORT -> wave * 1.2f * quietScale
            MascotState.SLEEPY -> wave * 2f * quietScale
            else -> 0f
        }
        val bounce = if (state == MascotState.HAPPY || state == MascotState.CHEER) abs(wave) * 0.025f * quietScale else 0f
        val breath = if (state == MascotState.IDLE) wave * 0.014f * quietScale else 0f
        val stretch = if (state == MascotState.IDLE && idleGesture == IdleGesture.SOFT_STRETCH) {
            abs(wave) * 0.012f * quietScale
        } else 0f

        canvas.translate(VIEW_SIZE / 2f, VIEW_SIZE / 2f + verticalOffset)
        canvas.rotate(rotation)
        canvas.scale(1f - bounce + stretch * 0.4f, 1f + bounce + breath + stretch)
        canvas.translate(-VIEW_SIZE / 2f, -VIEW_SIZE / 2f)
    }

    private fun scheduleBlink() {
        if (motionState != MascotState.IDLE || !animationsEnabled()) return
        handler.postDelayed(blinkRunnable, Random.nextLong(BLINK_MIN_INTERVAL_MS, BLINK_MAX_INTERVAL_MS))
    }

    private fun scheduleIdleGesture() {
        if (motionState != MascotState.IDLE || quietMode || !animationsEnabled()) return
        handler.postDelayed(idleGestureRunnable, Random.nextLong(IDLE_GESTURE_MIN_MS, IDLE_GESTURE_MAX_MS))
    }

    private fun animationsEnabled(): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }.getOrDefault(true)

    private fun loadSvg(path: String): SVG = svgCache.getOrPut(path) {
        SVG.getFromAsset(context.assets, path)
    }

    companion object {
        private const val VIEW_SIZE = 120f
        private const val IDLE_CYCLE_MS = 2_600L
        private const val REACTION_DURATION_MS = 560L
        private const val BLINK_DURATION_MS = 110L
        private const val BLINK_MIN_INTERVAL_MS = 3_000L
        private const val BLINK_MAX_INTERVAL_MS = 6_000L
        private const val IDLE_GESTURE_MIN_MS = 3_000L
        private const val IDLE_GESTURE_MAX_MS = 8_000L
        private val VIEWPORT = RectF(0f, 0f, VIEW_SIZE, VIEW_SIZE)
        private val svgCache = ConcurrentHashMap<String, SVG>()
    }
}
