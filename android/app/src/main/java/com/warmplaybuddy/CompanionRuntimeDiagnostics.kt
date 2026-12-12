package com.warmplaybuddy

import com.warmplaybuddy.domain.GameInfo
import com.warmplaybuddy.domain.GameScreenState
import com.warmplaybuddy.domain.LevelType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CompanionRuntimeState(
    val screenState: GameScreenState = GameScreenState.UNKNOWN,
    val levelType: LevelType = LevelType.UNKNOWN,
    val stateConfidence: Float = 0f,
    val ocrLatencyMs: Long? = null,
    val visionRequestsThisRound: Int = 0,
    val lastTrigger: String = "等待画面",
    val lastFallback: String = ""
)

/** In-memory status only. No OCR text, screenshots, target counts, or history are retained. */
object CompanionRuntimeDiagnostics {
    private val mutableState = MutableStateFlow(CompanionRuntimeState())
    val state = mutableState.asStateFlow()

    fun observe(info: GameInfo, ocrLatencyMs: Long) {
        mutableState.value = mutableState.value.copy(
            screenState = info.screenState,
            levelType = info.levelType,
            stateConfidence = info.confidenceFor("screenState"),
            ocrLatencyMs = ocrLatencyMs,
            lastFallback = if (info.screenState == GameScreenState.UNKNOWN) "画面信息不足，继续等待本机识别" else ""
        )
    }

    fun markTrigger(label: String) {
        mutableState.value = mutableState.value.copy(lastTrigger = label)
    }

    fun setVisionRequestsThisRound(count: Int) {
        mutableState.value = mutableState.value.copy(visionRequestsThisRound = count.coerceIn(0, 5))
    }

    fun markFallback(label: String) {
        mutableState.value = mutableState.value.copy(lastFallback = label)
    }

    fun reset() {
        mutableState.value = CompanionRuntimeState()
    }
}
