package com.pianonotes.game

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pianonotes.audio.MicrophoneEngine
import com.pianonotes.audio.NoteStabilizer
import com.pianonotes.data.PreferencesStore
import com.pianonotes.data.UserSettings
import com.pianonotes.model.DetectedNote
import com.pianonotes.model.GameMode
import com.pianonotes.model.ScoreCalculator
import com.pianonotes.model.SessionSummary
import com.pianonotes.model.TargetNote
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AppScreen {
    data object Home : AppScreen
    data object Game : AppScreen
    data class Result(val summary: SessionSummary) : AppScreen
    data object Calibration : AppScreen
}

sealed interface PlayFeedback {
    data object Idle : PlayFeedback
    data class Correct(
        val noteName: String,
        val pointsEarned: Int,
        val speedBonus: Int,
        val multiplier: Float,
        val reactionTimeMs: Long
    ) : PlayFeedback

    data class Wrong(
        val playedLabel: String,
        val hintDirection: HintDirection
    ) : PlayFeedback
}

enum class HintDirection {
    HIGHER,
    LOWER
}

data class GameUiState(
    val mode: GameMode = GameMode.FREE_PRACTICE,
    val targetNote: TargetNote = TargetNote.DO_4,
    val score: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val correctCount: Int = 0,
    val wrongAttempts: Int = 0,
    val lastReactionMs: Long? = null,
    val remainingSeconds: Int? = null,
    val elapsedMs: Long = 0L,
    val micLevel: Float = 0f,
    val feedback: PlayFeedback = PlayFeedback.Idle,
    val isTransitioning: Boolean = false,
    val showHintName: Boolean = false,
    val audioError: String? = null
)

data class CalibrationUiState(
    val micLevel: Float = 0f,
    val currentRms: Float = 0f,
    val detectedNote: DetectedNote? = null,
    val isInTargetRange: Boolean = false,
    val audioError: String? = null
)

class PianoNotesViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesStore = PreferencesStore(application.applicationContext)
    private val microphoneEngine = MicrophoneEngine()
    private val noteGenerator = NoteGenerator()
    private val stabilizer = NoteStabilizer()

    private val _screen = MutableStateFlow<AppScreen>(AppScreen.Home)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _settings = MutableStateFlow(UserSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private val _gameState = MutableStateFlow(GameUiState())
    val gameState: StateFlow<GameUiState> = _gameState.asStateFlow()

    private val _calibrationState = MutableStateFlow(CalibrationUiState())
    val calibrationState: StateFlow<CalibrationUiState> = _calibrationState.asStateFlow()

    private val _hapticEvents = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)
    val hapticEvents: SharedFlow<Boolean> = _hapticEvents.asSharedFlow()

    private var audioJob: Job? = null
    private var timerJob: Job? = null
    private var transitionJob: Job? = null

    private var sessionStartMs: Long = 0L
    private var noteShownAtMs: Long = 0L
    private var hadWrongAttemptOnCurrentNote: Boolean = false
    private val reactionTimesMs = mutableListOf<Long>()

    init {
        viewModelScope.launch {
            preferencesStore.settingsFlow.collect { loaded ->
                _settings.value = loaded
            }
        }
    }

    fun startGame(mode: GameMode) {
        stopAudioAndTimers()
        noteGenerator.reset()
        stabilizer.reset()
        reactionTimesMs.clear()
        hadWrongAttemptOnCurrentNote = false

        val firstNote = noteGenerator.nextNote()
        val now = SystemClock.elapsedRealtime()
        sessionStartMs = now
        noteShownAtMs = now

        _gameState.value = GameUiState(
            mode = mode,
            targetNote = firstNote,
            remainingSeconds = mode.durationSeconds,
            feedback = PlayFeedback.Idle
        )
        _screen.value = AppScreen.Game

        startGameAudio()
        startSessionTimer(mode)
    }

    fun openCalibration() {
        stopAudioAndTimers()
        _calibrationState.value = CalibrationUiState()
        _screen.value = AppScreen.Calibration
        startCalibrationAudio()
    }

    fun returnHome() {
        stopAudioAndTimers()
        _screen.value = AppScreen.Home
    }

    fun finishCurrentGame() {
        val state = _gameState.value
        if (state.correctCount == 0 && state.mode == GameMode.FREE_PRACTICE) {
            returnHome()
            return
        }
        concludeSession()
    }

    fun revealHintForCurrentNote() {
        _gameState.update { it.copy(showHintName = true) }
    }

    fun updateMicSensitivity(rmsThreshold: Float) {
        viewModelScope.launch {
            preferencesStore.setMicSensitivityRms(rmsThreshold)
        }
    }

    fun toggleHapticFeedback(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setHapticFeedbackEnabled(enabled)
        }
    }

    private fun startGameAudio() {
        audioJob = viewModelScope.launch {
            microphoneEngine.pitchFrames { _settings.value.micSensitivityRms }
                .catch { err ->
                    _gameState.update {
                        it.copy(audioError = err.message ?: "Erreur microphone")
                    }
                }
                .collect { frame ->
                    val normalizedLevel = (frame.rms / 0.15f).coerceIn(0f, 1f)
                    _gameState.update { it.copy(micLevel = normalizedLevel) }

                    val currentState = _gameState.value
                    if (currentState.isTransitioning) return@collect

                    val now = SystemClock.elapsedRealtime()
                    val detected = stabilizer.processFrame(
                        frame = frame,
                        nowMs = now,
                        rmsThreshold = _settings.value.micSensitivityRms
                    ) ?: return@collect

                    handleDetectedNoteInGame(detected, now)
                }
        }
    }

    private fun handleDetectedNoteInGame(detected: DetectedNote, nowMs: Long) {
        val state = _gameState.value
        val target = state.targetNote

        if (detected.midiNumber == target.midiNumber) {
            val reactionMs = (nowMs - noteShownAtMs).coerceAtLeast(50L)
            reactionTimesMs.add(reactionMs)

            val award = ScoreCalculator.calculateAward(
                reactionTimeMs = reactionMs,
                currentStreak = state.streak,
                hadWrongAttemptOnCurrentNote = hadWrongAttemptOnCurrentNote
            )

            val newCorrectCount = state.correctCount + 1
            val newBestStreak = maxOf(state.bestStreak, award.newStreak)
            stabilizer.onTargetAdvanced(target.midiNumber, nowMs)

            if (_settings.value.hapticFeedbackEnabled) {
                _hapticEvents.tryEmit(true)
            }

            _gameState.update {
                it.copy(
                    score = it.score + award.totalPoints,
                    streak = award.newStreak,
                    bestStreak = newBestStreak,
                    correctCount = newCorrectCount,
                    lastReactionMs = reactionMs,
                    isTransitioning = true,
                    feedback = PlayFeedback.Correct(
                        noteName = target.displayWithOctave,
                        pointsEarned = award.totalPoints,
                        speedBonus = award.speedBonus,
                        multiplier = award.multiplier,
                        reactionTimeMs = reactionMs
                    )
                )
            }

            val sprintTarget = state.mode.targetNoteCount
            transitionJob?.cancel()
            transitionJob = viewModelScope.launch {
                delay(340L)
                if (sprintTarget != null && newCorrectCount >= sprintTarget) {
                    concludeSession()
                } else {
                    hadWrongAttemptOnCurrentNote = false
                    val nextTarget = noteGenerator.nextNote()
                    noteShownAtMs = SystemClock.elapsedRealtime()
                    _gameState.update {
                        it.copy(
                            targetNote = nextTarget,
                            isTransitioning = false,
                            showHintName = false
                        )
                    }
                }
            }
        } else {
            hadWrongAttemptOnCurrentNote = true
            val direction = if (detected.midiNumber < target.midiNumber) {
                HintDirection.HIGHER
            } else {
                HintDirection.LOWER
            }
            if (_settings.value.hapticFeedbackEnabled) {
                _hapticEvents.tryEmit(false)
            }
            _gameState.update {
                it.copy(
                    streak = 0,
                    wrongAttempts = it.wrongAttempts + 1,
                    feedback = PlayFeedback.Wrong(
                        playedLabel = detected.frenchName,
                        hintDirection = direction
                    )
                )
            }
        }
    }

    private fun startSessionTimer(mode: GameMode) {
        timerJob = viewModelScope.launch {
            val totalDurationMs = mode.durationSeconds?.times(1000L)
            while (true) {
                delay(100L)
                val elapsed = SystemClock.elapsedRealtime() - sessionStartMs
                if (totalDurationMs != null) {
                    val remainingMs = (totalDurationMs - elapsed).coerceAtLeast(0L)
                    val remainingSec = ((remainingMs + 999L) / 1000L).toInt()
                    _gameState.update {
                        it.copy(elapsedMs = elapsed, remainingSeconds = remainingSec)
                    }
                    if (remainingMs <= 0L) {
                        concludeSession()
                        break
                    }
                } else {
                    _gameState.update { it.copy(elapsedMs = elapsed) }
                }
            }
        }
    }

    private fun concludeSession() {
        val state = _gameState.value
        val elapsed = (SystemClock.elapsedRealtime() - sessionStartMs).coerceAtLeast(0L)
        stopAudioAndTimers()

        val avgReaction = if (reactionTimesMs.isEmpty()) {
            0L
        } else {
            reactionTimesMs.average().toLong()
        }
        val totalAttempts = state.correctCount + state.wrongAttempts
        val accuracy = if (totalAttempts == 0) 0 else (state.correctCount * 100) / totalAttempts
        val stars = ScoreCalculator.calculateStars(
            mode = state.mode,
            totalScore = state.score,
            correctCount = state.correctCount,
            accuracyPercent = accuracy,
            averageReactionMs = avgReaction
        )

        viewModelScope.launch {
            val isNewRecord = if (state.score > 0) {
                preferencesStore.updateBestScoreIfHigher(state.mode, state.score)
            } else {
                false
            }
            val summary = SessionSummary(
                mode = state.mode,
                totalScore = state.score,
                correctCount = state.correctCount,
                wrongAttempts = state.wrongAttempts,
                bestStreak = state.bestStreak,
                averageReactionMs = avgReaction,
                elapsedMs = elapsed,
                stars = stars,
                isNewRecord = isNewRecord
            )
            _screen.value = AppScreen.Result(summary)
        }
    }

    private fun startCalibrationAudio() {
        audioJob = viewModelScope.launch {
            microphoneEngine.pitchFrames { _settings.value.micSensitivityRms }
                .catch { err ->
                    _calibrationState.update {
                        it.copy(audioError = err.message ?: "Erreur microphone")
                    }
                }
                .collect { frame ->
                    val normalized = (frame.rms / 0.15f).coerceIn(0f, 1f)
                    val note = if (frame.frequencyHz != null && frame.confidence >= 0.78f) {
                        DetectedNote.fromFrequency(frame.frequencyHz, frame.confidence)
                    } else {
                        null
                    }
                    _calibrationState.update {
                        it.copy(
                            micLevel = normalized,
                            currentRms = frame.rms,
                            detectedNote = note,
                            isInTargetRange = note?.matchingTarget != null,
                            audioError = null
                        )
                    }
                }
        }
    }

    fun stopAudioAndTimers() {
        audioJob?.cancel()
        audioJob = null
        timerJob?.cancel()
        timerJob = null
        transitionJob?.cancel()
        transitionJob = null
    }

    override fun onCleared() {
        super.onCleared()
        stopAudioAndTimers()
    }
}
