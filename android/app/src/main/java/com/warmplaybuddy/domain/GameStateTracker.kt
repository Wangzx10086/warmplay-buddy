package com.warmplaybuddy.domain

data class GameStateSnapshot(
    val current: GameScreenState,
    val changed: Boolean,
    val candidate: GameScreenState
)

/** Requires stable evidence before changing the active game screen state. */
class GameStateTracker(
    private val confirmationFrames: Int = 2,
    private val unknownFramesToReset: Int = 3,
    private val minimumStateConfidence: Float = 0.55f
) {
    var currentState: GameScreenState = GameScreenState.UNKNOWN
        private set

    private var candidateState = GameScreenState.UNKNOWN
    private var candidateCount = 0
    private var unknownCount = 0

    fun update(observation: GameInfo): GameStateSnapshot {
        val observedState = observation.screenState.takeIf {
            it == GameScreenState.UNKNOWN || observation.confidenceFor("screenState") >= minimumStateConfidence
        } ?: GameScreenState.UNKNOWN
        if (observedState == GameScreenState.UNKNOWN) {
            unknownCount += 1
            val changed = if (unknownCount >= unknownFramesToReset && currentState != GameScreenState.UNKNOWN) {
                currentState = GameScreenState.UNKNOWN
                candidateState = GameScreenState.UNKNOWN
                candidateCount = 0
                true
            } else false
            return GameStateSnapshot(currentState, changed, candidateState)
        }

        unknownCount = 0
        if (observedState == currentState) {
            candidateState = observedState
            candidateCount = 0
            return GameStateSnapshot(currentState, false, candidateState)
        }

        if (candidateState == observedState) candidateCount += 1
        else {
            candidateState = observedState
            candidateCount = 1
        }

        val requiredFrames = if (observedState == GameScreenState.PRE_START || observedState == GameScreenState.ROUND_BRIEFING) {
            1
        } else confirmationFrames
        val changed = candidateCount >= requiredFrames
        if (changed) {
            currentState = observedState
            candidateCount = 0
        }
        return GameStateSnapshot(currentState, changed, candidateState)
    }

    fun reset() {
        currentState = GameScreenState.UNKNOWN
        candidateState = GameScreenState.UNKNOWN
        candidateCount = 0
        unknownCount = 0
    }
}
