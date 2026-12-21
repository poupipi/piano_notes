package com.pianonotes.game

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pianonotes.audio.AudioRejectionReason
import com.pianonotes.audio.AudioSourceVerdict
import com.pianonotes.audio.MicrophoneEngine
import com.pianonotes.audio.NoteStabilizer
import com.pianonotes.audio.PianoTimbreValidator
import com.pianonotes.audio.PolyphonicTargetDetector
import com.pianonotes.audio.TimbreAssessment
import com.pianonotes.data.PreferencesStore
import com.pianonotes.data.UserSettings
import com.pianonotes.model.ChristmasOrnament
import com.pianonotes.model.ChristmasRewards
import com.pianonotes.model.DetectedNote
import com.pianonotes.model.DifficultyLevel
import com.pianonotes.model.GameMode
import com.pianonotes.model.NoteCatalog
import com.pianonotes.model.NoteNotationSystem
import com.pianonotes.model.ScoreCalculator
import com.pianonotes.model.SessionSummary
import com.pianonotes.model.StaffNote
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
    data object Tree : AppScreen
}

sealed interface PlayFeedback {
    data object Idle : PlayFeedback
    data class Correct(
        val noteName: String,
        val pointsEarned: Int,
        val speedBonus: Int,
        val multiplier: Float,
        val reactionTimeMs: Long,
        val addedOrnament: ChristmasOrnament?,
        val praiseFr: String
    ) : PlayFeedback

    data class Wrong(
        val playedLabel: String,
        val hintDirection: HintDirection,
        val treeWasReset: Boolean
    ) : PlayFeedback
}

enum class HintDirection {
    HIGHER,
    LOWER
}

data class DebugAudioStatus(
    val verdict: AudioSourceVerdict = AudioSourceVerdict.SILENCE,
    val reason: AudioRejectionReason = AudioRejectionReason.NONE,
    val onsetSharpness: Float = 0f,
    val harmonicPurity: Float = 0f,
    val timbreStability: Float = 0f,
    val pitchJitterCents: Float = 0f,
    val noiseFloorRms: Float = 0.012f,
    val rawYinHz: Float? = null,
    val rawYinConfidence: Float = 0f,
    val isLegatoHit: Boolean = false
)

data class GameUiState(
    val mode: GameMode = GameMode.FREE_PRACTICE,
    val difficulty: DifficultyLevel = DifficultyLevel.LEVEL_1_F3_G4_NATURAL,
    val targetNote: StaffNote = NoteCatalog.trebleNaturalNotes.first(),
    val score: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val correctCount: Int = 0,
    val wrongAttempts: Int = 0,
    val treeDecorations: Int = 0,
    val peakTreeDecorations: Int = 0,
    val lastReactionMs: Long? = null,
    val remainingSeconds: Int? = null,
    val elapsedMs: Long = 0L,
    val micLevel: Float = 0f,
    val feedback: PlayFeedback = PlayFeedback.Idle,
    val isTransitioning: Boolean = false,
    val showHintName: Boolean = false,
    val audioError: String? = null,
    val debugAudioStatus: DebugAudioStatus = DebugAudioStatus()
)

data class CalibrationUiState(
    val micLevel: Float = 0f,
    val currentRms: Float = 0f,
    val detectedNote: DetectedNote? = null,
    val isInPlayableRange: Boolean = false,
    val audioError: String? = null,
    val debugAudioStatus: DebugAudioStatus = DebugAudioStatus()
)

class PianoNotesViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesStore = PreferencesStore(application.applicationContext)
    private val microphoneEngine = MicrophoneEngine()
    private val noteGenerator = NoteGenerator()
    private val stabilizer = NoteStabilizer()
    private val polyphonicDetector = PolyphonicTargetDetector(refractoryMs = 120L)
    private val timbreValidator = PianoTimbreValidator()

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
    private var debugStatusHoldUntilMs: Long = 0L
    private var debugPianoHoldUntilMs: Long = 0L
    private var lastHeldDebugStatus: DebugAudioStatus = DebugAudioStatus()

    private val christmasPraises = listOf(
        "Ho Ho Ho ! Bravo !",
        "Magie de Noël ! ✨",
        "Super lutin ! 🎄",
        "Joli tintement ! 🔔",
        "Étoile brillante ! ⭐"
    )

    init {
        viewModelScope.launch {
            preferencesStore.settingsFlow.collect { loaded ->
                _settings.value = loaded
            }
        }
    }

    fun selectDifficulty(difficulty: DifficultyLevel) {
        viewModelScope.launch {
            preferencesStore.setSelectedDifficulty(difficulty)
        }
    }

    fun setNotationSystem(notation: NoteNotationSystem) {
        viewModelScope.launch {
            preferencesStore.setNotationSystem(notation)
        }
    }

    fun setShowNoteNameUnderStaff(show: Boolean) {
        viewModelScope.launch {
            preferencesStore.setShowNoteNameUnderStaff(show)
        }
    }

    fun startGame(mode: GameMode, difficulty: DifficultyLevel = _settings.value.selectedDifficulty) {
        stopAudioAndTimers()
        noteGenerator.reset(difficulty)
        stabilizer.reset()
        polyphonicDetector.reset()
        timbreValidator.reset()
        resetDebugAudioStatus()
        reactionTimesMs.clear()
        hadWrongAttemptOnCurrentNote = false

        val firstNote = noteGenerator.nextNote()
        val now = SystemClock.elapsedRealtime()
        sessionStartMs = now
        noteShownAtMs = now
        polyphonicDetector.onTargetChanged(
            targetMidi = firstNote.midiNumber,
            previousNoteMidi = null,
            nowMs = now
        )

        // Continue decorating the current tree across sessions unless it was already completed (12/12)
        val initialDecorations = _settings.value.currentTreeDecorations.let { saved ->
            if (saved >= ChristmasRewards.maxDecorations) 0 else saved
        }
        if (initialDecorations == 0 && _settings.value.currentTreeDecorations >= ChristmasRewards.maxDecorations) {
            viewModelScope.launch {
                preferencesStore.updateTreeDecorations(0, incrementTotalNotes = false)
            }
        }

        _gameState.value = GameUiState(
            mode = mode,
            difficulty = difficulty,
            targetNote = firstNote,
            treeDecorations = initialDecorations,
            peakTreeDecorations = initialDecorations,
            remainingSeconds = mode.durationSeconds,
            feedback = PlayFeedback.Idle
        )
        _screen.value = AppScreen.Game

        startGameAudio()
        startSessionTimer(mode)
    }

    fun openCalibration() {
        stopAudioAndTimers()
        stabilizer.reset()
        timbreValidator.reset()
        resetDebugAudioStatus()
        _calibrationState.value = CalibrationUiState()
        _screen.value = AppScreen.Calibration
        startCalibrationAudio()
    }

    fun openChristmasTree() {
        stopAudioAndTimers()
        _screen.value = AppScreen.Tree
    }

    fun resetTreeManually() {
        viewModelScope.launch {
            preferencesStore.updateTreeDecorations(0, incrementTotalNotes = false)
        }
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
            microphoneEngine.analysisFrames { _settings.value.micSensitivityRms }
                .catch { err ->
                    _gameState.update {
                        it.copy(audioError = err.message ?: "Erreur microphone")
                    }
                }
                .collect { analysis ->
                    val frame = analysis.pitchFrame
                    val normalizedLevel = (frame.rms / 0.15f).coerceIn(0f, 1f)
                    val buf = analysis.samples4096
                    if (buf == null) {
                        _gameState.update { it.copy(micLevel = normalizedLevel) }
                        return@collect
                    }

                    val now = SystemClock.elapsedRealtime()
                    val threshold = _settings.value.micSensitivityRms
                    val currentState = _gameState.value
                    val noiseFloor = stabilizer.currentNoiseFloorRms

                    val assessment = timbreValidator.evaluate(
                        samples = buf,
                        pitchFrame = frame,
                        nowMs = now,
                        rmsThreshold = threshold,
                        noiseFloorRms = noiseFloor,
                        expectedMidi = currentState.targetNote.midiNumber
                    )
                    val isPianoTimbre = assessment.verdict == AudioSourceVerdict.PIANO
                    val debugStatus = resolveHeldDebugStatus(
                        assessment = assessment,
                        noiseFloorRms = noiseFloor,
                        rawYinHz = frame.frequencyHz,
                        rawYinConfidence = frame.confidence,
                        nowMs = now,
                        isLegatoHit = false
                    )
                    _gameState.update {
                        it.copy(
                            micLevel = normalizedLevel,
                            debugAudioStatus = debugStatus
                        )
                    }

                    if (currentState.isTransitioning) return@collect

                    // Path A: Polyphonic Goertzel detector catches the target note during genuine
                    // legato overlap while the previous piano key is still ringing, AND assists on
                    // low acoustic bass/tenor targets (C3..A#3, e.g. Sol3 on tablet mics with low-end
                    // roll-off) ONLY when a clean percussive onset was detected outside speech context.
                    val allowBassAssist = currentState.targetNote.midiNumber <= 58 &&
                        assessment.hasRecentPercussiveOnset &&
                        !assessment.speechContextActive
                    val polyHit = polyphonicDetector.processBuffer(
                        samples = buf,
                        nowMs = now,
                        rmsThreshold = threshold,
                        noiseFloorRms = noiseFloor,
                        requirePreviousNoteOverlap = !allowBassAssist
                    )
                    if (polyHit != null) {
                        val legatoDebug = resolveHeldDebugStatus(
                            assessment = assessment.copy(
                                verdict = AudioSourceVerdict.PIANO,
                                reason = AudioRejectionReason.NONE
                            ),
                            noiseFloorRms = noiseFloor,
                            rawYinHz = frame.frequencyHz,
                            rawYinConfidence = frame.confidence,
                            nowMs = now,
                            isLegatoHit = !allowBassAssist
                        )
                        _gameState.update { it.copy(debugAudioStatus = legatoDebug) }
                        handleDetectedNoteInGame(polyHit, now)
                        return@collect
                    }

                    // Path B: Monophonic YIN + NoteStabilizer (gated by acoustic piano timbre validator)
                    val validRange = validMidiRangeFor(currentState.difficulty)
                    val detected = stabilizer.processFrame(
                        frame = frame,
                        nowMs = now,
                        rmsThreshold = threshold,
                        targetMidi = currentState.targetNote.midiNumber,
                        validMidiRange = validRange,
                        isPianoTimbre = isPianoTimbre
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
                hadWrongAttemptOnCurrentNote = hadWrongAttemptOnCurrentNote,
                difficulty = state.difficulty
            )

            val newCorrectCount = state.correctCount + 1
            val newBestStreak = maxOf(state.bestStreak, award.newStreak)

            // Decorate the tree +1 ornament per consecutive correct note (up to 12)!
            val newDecorations = (state.treeDecorations + 1).coerceAtMost(ChristmasRewards.maxDecorations)
            val addedOrnament = if (newDecorations > state.treeDecorations) {
                ChristmasRewards.ornamentAddedAt(newDecorations)
            } else {
                null
            }
            val newPeakDecorations = maxOf(state.peakTreeDecorations, newDecorations)

            stabilizer.onTargetAdvanced(target.midiNumber, nowMs)

            if (_settings.value.hapticFeedbackEnabled) {
                _hapticEvents.tryEmit(true)
            }

            viewModelScope.launch {
                preferencesStore.updateTreeDecorations(
                    currentCount = newDecorations,
                    incrementTotalNotes = true
                )
            }

            val praise = christmasPraises[newCorrectCount % christmasPraises.size]
            val notation = _settings.value.notationSystem
            val hitLabel = if (notation == NoteNotationSystem.GERMAN) {
                "${target.germanMascot.emoji} ${target.displayName(notation)} (${target.germanMascot.animalName})"
            } else {
                target.displayName(notation)
            }

            _gameState.update {
                it.copy(
                    score = it.score + award.totalPoints,
                    streak = award.newStreak,
                    bestStreak = newBestStreak,
                    correctCount = newCorrectCount,
                    treeDecorations = newDecorations,
                    peakTreeDecorations = newPeakDecorations,
                    lastReactionMs = reactionMs,
                    isTransitioning = true,
                    feedback = PlayFeedback.Correct(
                        noteName = hitLabel,
                        pointsEarned = award.totalPoints,
                        speedBonus = award.speedBonus,
                        multiplier = award.multiplier,
                        reactionTimeMs = reactionMs,
                        addedOrnament = addedOrnament,
                        praiseFr = praise
                    )
                )
            }

            val sprintTarget = state.mode.targetNoteCount
            val previousHitMidi = target.midiNumber
            transitionJob?.cancel()
            transitionJob = viewModelScope.launch {
                delay(280L)
                if (sprintTarget != null && newCorrectCount >= sprintTarget) {
                    concludeSession()
                } else {
                    hadWrongAttemptOnCurrentNote = false
                    val nextTarget = noteGenerator.nextNote()
                    val nextNow = SystemClock.elapsedRealtime()
                    noteShownAtMs = nextNow
                    polyphonicDetector.onTargetChanged(
                        targetMidi = nextTarget.midiNumber,
                        previousNoteMidi = previousHitMidi,
                        nowMs = nextNow
                    )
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
            // Wrong note: RESET tree decorations back to 0!
            hadWrongAttemptOnCurrentNote = true
            val treeWasReset = state.treeDecorations > 0
            val direction = if (detected.midiNumber < target.midiNumber) {
                HintDirection.HIGHER
            } else {
                HintDirection.LOWER
            }
            if (_settings.value.hapticFeedbackEnabled) {
                _hapticEvents.tryEmit(false)
            }
            if (treeWasReset) {
                viewModelScope.launch {
                    preferencesStore.updateTreeDecorations(0, incrementTotalNotes = false)
                }
            }
            _gameState.update {
                it.copy(
                    streak = 0,
                    treeDecorations = 0,
                    wrongAttempts = it.wrongAttempts + 1,
                    feedback = PlayFeedback.Wrong(
                        playedLabel = detected.fullLabel(_settings.value.notationSystem),
                        hintDirection = direction,
                        treeWasReset = treeWasReset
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
                preferencesStore.updateBestScoreIfHigher(state.mode, state.difficulty, state.score)
            } else {
                false
            }
            val summary = SessionSummary(
                mode = state.mode,
                difficulty = state.difficulty,
                totalScore = state.score,
                correctCount = state.correctCount,
                wrongAttempts = state.wrongAttempts,
                bestStreak = state.bestStreak,
                averageReactionMs = avgReaction,
                elapsedMs = elapsed,
                stars = stars,
                isNewRecord = isNewRecord,
                finalTreeDecorations = state.treeDecorations,
                peakTreeDecorations = state.peakTreeDecorations
            )
            _screen.value = AppScreen.Result(summary)
        }
    }

    private fun validMidiRangeFor(difficulty: DifficultyLevel): IntRange = when (difficulty) {
        DifficultyLevel.LEVEL_1_F3_G4_NATURAL,
        DifficultyLevel.LEVEL_2_F3_G4_ACCIDENTALS -> 50..70
        DifficultyLevel.LEVEL_3_C3_C5_ACCIDENTALS -> 45..75
    }

    private fun startCalibrationAudio() {
        audioJob = viewModelScope.launch {
            microphoneEngine.analysisFrames { _settings.value.micSensitivityRms }
                .catch { err ->
                    _calibrationState.update {
                        it.copy(audioError = err.message ?: "Erreur microphone")
                    }
                }
                .collect { analysis ->
                    val frame = analysis.pitchFrame
                    val normalized = (frame.rms / 0.18f).coerceIn(0f, 1f)
                    val buf = analysis.samples4096
                    if (buf == null) {
                        _calibrationState.update {
                            it.copy(micLevel = normalized, currentRms = frame.rms, audioError = null)
                        }
                        return@collect
                    }

                    val now = SystemClock.elapsedRealtime()
                    val threshold = _settings.value.micSensitivityRms
                    val noiseFloor = stabilizer.currentNoiseFloorRms
                    val assessment = timbreValidator.evaluate(
                        samples = buf,
                        pitchFrame = frame,
                        nowMs = now,
                        rmsThreshold = threshold,
                        noiseFloorRms = noiseFloor
                    )
                    val isPianoTimbre = assessment.verdict == AudioSourceVerdict.PIANO

                    // Keep adaptive noise floor updated during calibration just like in-game
                    stabilizer.processFrame(
                        frame = frame,
                        nowMs = now,
                        rmsThreshold = threshold,
                        targetMidi = null,
                        isPianoTimbre = isPianoTimbre
                    )

                    val effectiveGate = maxOf(threshold, stabilizer.currentNoiseFloorRms * 2.0f)
                    val note = if (isPianoTimbre &&
                        frame.frequencyHz != null &&
                        frame.confidence >= 0.86f &&
                        frame.rms >= effectiveGate
                    ) {
                        DetectedNote.fromFrequency(frame.frequencyHz, frame.confidence)
                    } else {
                        null
                    }
                    val debugStatus = resolveHeldDebugStatus(
                        assessment = assessment,
                        noiseFloorRms = stabilizer.currentNoiseFloorRms,
                        rawYinHz = frame.frequencyHz,
                        rawYinConfidence = frame.confidence,
                        nowMs = now,
                        isLegatoHit = false
                    )
                    _calibrationState.update {
                        it.copy(
                            micLevel = normalized,
                            currentRms = frame.rms,
                            detectedNote = note,
                            isInPlayableRange = note?.calibrationStaffNote != null,
                            audioError = null,
                            debugAudioStatus = debugStatus
                        )
                    }
                }
        }
    }

    private fun resetDebugAudioStatus() {
        debugStatusHoldUntilMs = 0L
        debugPianoHoldUntilMs = 0L
        lastHeldDebugStatus = DebugAudioStatus()
    }

    private fun resolveHeldDebugStatus(
        assessment: TimbreAssessment,
        noiseFloorRms: Float,
        rawYinHz: Float?,
        rawYinConfidence: Float,
        nowMs: Long,
        isLegatoHit: Boolean
    ): DebugAudioStatus {
        val current = DebugAudioStatus(
            verdict = assessment.verdict,
            reason = assessment.reason,
            onsetSharpness = assessment.onsetSharpness,
            harmonicPurity = assessment.harmonicPurity,
            timbreStability = assessment.timbreStability,
            pitchJitterCents = assessment.pitchJitterCents,
            noiseFloorRms = noiseFloorRms,
            rawYinHz = rawYinHz,
            rawYinConfidence = rawYinConfidence,
            isLegatoHit = isLegatoHit
        )

        return when (assessment.verdict) {
            AudioSourceVerdict.PIANO -> {
                lastHeldDebugStatus = current
                debugStatusHoldUntilMs = nowMs + 900L
                debugPianoHoldUntilMs = nowMs + 450L
                current
            }
            AudioSourceVerdict.VOICE_OR_NOISE -> {
                if (nowMs < debugPianoHoldUntilMs) {
                    lastHeldDebugStatus.copy(noiseFloorRms = noiseFloorRms)
                } else {
                    lastHeldDebugStatus = current
                    debugStatusHoldUntilMs = nowMs + 900L
                    current
                }
            }
            AudioSourceVerdict.SILENCE -> {
                if (nowMs < debugStatusHoldUntilMs) {
                    lastHeldDebugStatus.copy(noiseFloorRms = noiseFloorRms)
                } else {
                    current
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
