package com.pianonotes.game

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pianonotes.audio.FastScoreDetector
import com.pianonotes.audio.FastScoreOutcome
import com.pianonotes.audio.MicrophoneEngine
import com.pianonotes.audio.NoteStabilizer
import com.pianonotes.audio.PolyphonicTargetDetector
import com.pianonotes.audio.ScoreTargetSpec
import com.pianonotes.audio.TwoHandChordDetector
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
import com.pianonotes.model.ScoreLibraryEntry
import com.pianonotes.model.ScorePiece
import com.pianonotes.model.ScorePlayMode
import com.pianonotes.model.ScoreStep
import com.pianonotes.model.SessionSummary
import com.pianonotes.model.StaffNote
import com.pianonotes.score.ScoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AppScreen {
    data object Home : AppScreen
    data object Game : AppScreen
    data class Result(val summary: SessionSummary) : AppScreen
    data object Calibration : AppScreen
    data object Tree : AppScreen
    data object ScoreLibrary : AppScreen
    data object ScorePlay : AppScreen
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

data class GameUiState(
    val mode: GameMode = GameMode.FREE_PRACTICE,
    val difficulty: DifficultyLevel = DifficultyLevel.LEVEL_1_F3_G4_NATURAL,
    val targetNote: StaffNote = NoteCatalog.trebleNaturalNotes.first(),
    val secondaryTargetNote: StaffNote? = null,
    val leftHandMatched: Boolean = false,
    val rightHandMatched: Boolean = false,
    val score: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val correctCount: Int = 0,
    val wrongAttempts: Int = 0,
    val treeDecorations: Int = 0,
    val santaGlowLevel: Int = 0,
    val peakTreeDecorations: Int = 0,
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
    val isInPlayableRange: Boolean = false,
    val audioError: String? = null
)

data class ScoreLibraryUiState(
    val entries: List<ScoreLibraryEntry> = emptyList(),
    val importError: String? = null,
    val importNotice: String? = null,
    val isImporting: Boolean = false
)

sealed interface ScorePlayFeedback {
    data object Listening : ScorePlayFeedback
    data class GentleHint(val playedLabel: String, val hintDirection: HintDirection) : ScorePlayFeedback
}

data class ScorePlayUiState(
    val piece: ScorePiece? = null,
    val currentPlayableIndex: Int = 0,
    val measuresPerPage: Int = 2,
    val playMode: ScorePlayMode = ScorePlayMode.TOLERANT,
    val leftHandMatched: Boolean = false,
    val rightHandMatched: Boolean = false,
    val missedPlayableIndices: Set<Int> = emptySet(),
    val wrongAttempts: Int = 0,
    val completed: Boolean = false,
    val elapsedMs: Long = 0L,
    val feedback: ScorePlayFeedback = ScorePlayFeedback.Listening,
    val audioError: String? = null
) {
    val activeStep: ScoreStep?
        get() = piece?.playableSteps?.getOrNull(currentPlayableIndex)

    val activeMeasureIndex: Int
        get() = activeStep?.measureIndex ?: (piece?.measures?.lastIndex?.coerceAtLeast(0) ?: 0)

    val pageStartMeasureIndex: Int
        get() {
            val mpp = measuresPerPage.coerceIn(2, 4)
            return (activeMeasureIndex / mpp) * mpp
        }
}

class PianoNotesViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesStore = PreferencesStore(application.applicationContext)
    private val scoreRepository = ScoreRepository(application.applicationContext)
    private val microphoneEngine = MicrophoneEngine()
    private val noteGenerator = NoteGenerator()
    private val twoHandGenerator = TwoHandNoteGenerator()
    private val stabilizer = NoteStabilizer()
    private val polyphonicDetector = PolyphonicTargetDetector(refractoryMs = 120L)
    private val twoHandDetector = TwoHandChordDetector()

    // Dedicated ultra-low-latency sheet-music follower (2048-sample Goertzel + 0-YIN + +1 look-ahead)
    private val fastScoreDetector = FastScoreDetector()

    private val _screen = MutableStateFlow<AppScreen>(AppScreen.Home)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _settings = MutableStateFlow(UserSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private val _gameState = MutableStateFlow(GameUiState())
    val gameState: StateFlow<GameUiState> = _gameState.asStateFlow()

    private val _calibrationState = MutableStateFlow(CalibrationUiState())
    val calibrationState: StateFlow<CalibrationUiState> = _calibrationState.asStateFlow()

    private val _scoreLibraryState = MutableStateFlow(ScoreLibraryUiState())
    val scoreLibraryState: StateFlow<ScoreLibraryUiState> = _scoreLibraryState.asStateFlow()

    private val _scorePlayState = MutableStateFlow(ScorePlayUiState())
    val scorePlayState: StateFlow<ScorePlayUiState> = _scorePlayState.asStateFlow()

    // Separate throttled flow for the bottom mic meter so ScoreGrandStaff NEVER redraws on mic level changes
    private val _scoreMicLevel = MutableStateFlow(0f)
    val scoreMicLevel: StateFlow<Float> = _scoreMicLevel.asStateFlow()

    private val _hapticEvents = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)
    val hapticEvents: SharedFlow<Boolean> = _hapticEvents.asSharedFlow()

    private var audioJob: Job? = null
    private var timerJob: Job? = null
    private var transitionJob: Job? = null

    private var sessionStartMs: Long = 0L
    private var noteShownAtMs: Long = 0L
    private var lastScoreTrebleMidi: Int? = null
    private var prevScoreTrebleMidi: Int? = null
    private var lastScoreBassMidi: Int? = null
    private var lastScoreWrongMidi: Int? = null
    private var hadWrongAttemptOnCurrentNote: Boolean = false
    private val reactionTimesMs = mutableListOf<Long>()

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
        twoHandGenerator.reset(difficulty)
        stabilizer.reset()
        polyphonicDetector.reset()
        twoHandDetector.reset()
        reactionTimesMs.clear()
        hadWrongAttemptOnCurrentNote = false

        val now = SystemClock.elapsedRealtime()
        sessionStartMs = now
        noteShownAtMs = now

        val firstTarget: StaffNote
        val firstSecondary: StaffNote?
        if (mode == GameMode.TWO_HANDS) {
            val pair = twoHandGenerator.nextPair()
            firstTarget = pair.trebleNote
            firstSecondary = pair.bassNote
            twoHandDetector.onTargetPairChanged(
                leftMidi = pair.bassNote.midiNumber,
                rightMidi = pair.trebleNote.midiNumber,
                previousLeftMidi = null,
                previousRightMidi = null,
                nowMs = now
            )
        } else {
            firstTarget = noteGenerator.nextNote()
            firstSecondary = null
            polyphonicDetector.onTargetChanged(
                targetMidi = firstTarget.midiNumber,
                previousNoteMidi = null,
                nowMs = now
            )
        }

        // Continue decorating the current tree across sessions unless it was already completed (24/24)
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
            targetNote = firstTarget,
            secondaryTargetNote = firstSecondary,
            leftHandMatched = false,
            rightHandMatched = false,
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
        if (state.correctCount == 0 &&
            (state.mode == GameMode.FREE_PRACTICE || state.mode == GameMode.TWO_HANDS)
        ) {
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
                    _gameState.update { it.copy(micLevel = normalizedLevel) }

                    val currentState = _gameState.value
                    if (currentState.isTransitioning) return@collect

                    val now = SystemClock.elapsedRealtime()
                    val threshold = _settings.value.micSensitivityRms
                    val validRange = validMidiRangeFor(currentState.difficulty)

                    // Two-Hands Simultaneous Mode: dedicated polyphonic FFT + Goertzel chord detector
                    if (currentState.mode == GameMode.TWO_HANDS && currentState.secondaryTargetNote != null) {
                        val buf = analysis.samples4096 ?: return@collect
                        val twoHandResult = twoHandDetector.processBuffer(
                            samples = buf,
                            nowMs = now,
                            rmsThreshold = threshold,
                            validMidiRange = validRange
                        )
                        if (twoHandResult.bothConfirmed) {
                            handleTwoHandSuccess(now)
                            return@collect
                        }
                        if (twoHandResult.leftMatched != currentState.leftHandMatched ||
                            twoHandResult.rightMatched != currentState.rightHandMatched
                        ) {
                            _gameState.update {
                                it.copy(
                                    leftHandMatched = twoHandResult.leftMatched,
                                    rightHandMatched = twoHandResult.rightMatched
                                )
                            }
                        }
                        val wrongNote = twoHandResult.wrongDetectedNote
                        if (wrongNote != null) {
                            handleTwoHandWrong(wrongNote)
                        }
                        return@collect
                    }

                    // Single-Note Modes: Path A (Polyphonic Goertzel legato) + Path B (Monophonic YIN)
                    val polyHit = analysis.samples4096?.let { buf ->
                        polyphonicDetector.processBuffer(
                            samples = buf,
                            nowMs = now,
                            rmsThreshold = threshold
                        )
                    }
                    if (polyHit != null) {
                        handleDetectedNoteInGame(polyHit, now)
                        return@collect
                    }

                    val detected = stabilizer.processFrame(
                        frame = frame,
                        nowMs = now,
                        rmsThreshold = threshold,
                        targetMidi = currentState.targetNote.midiNumber,
                        validMidiRange = validRange
                    ) ?: return@collect

                    handleDetectedNoteInGame(detected, now)
                }
        }
    }

    private fun handleTwoHandSuccess(nowMs: Long) {
        val state = _gameState.value
        val rightTarget = state.targetNote
        val leftTarget = state.secondaryTargetNote ?: return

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
        val progress = ChristmasRewards.advanceScene(
            currentDecorations = state.treeDecorations,
            currentSantaGlowLevel = state.santaGlowLevel,
            isCorrect = true
        )
        val newDecorations = progress.decorations
        val newSantaGlowLevel = progress.santaGlowLevel
        val addedOrnament = progress.addedOrnament
        val newPeakDecorations = maxOf(state.peakTreeDecorations, newDecorations)

        if (_settings.value.hapticFeedbackEnabled) {
            _hapticEvents.tryEmit(true)
        }

        viewModelScope.launch {
            preferencesStore.updateTreeDecorations(
                currentCount = newDecorations,
                incrementTotalNotes = true
            )
        }

        val praise = when {
            addedOrnament?.id == "santa_claus" -> "✨ Le Père Noël s'illumine ! 🎅"
            newSantaGlowLevel > 0 -> "✨ Éclat magique +$newSantaGlowLevel ! 🎅"
            else -> christmasPraises[newCorrectCount % christmasPraises.size]
        }
        val notation = _settings.value.notationSystem
        val hitLabel = "${leftTarget.staffCaptionName(notation)} + ${rightTarget.staffCaptionName(notation)}"

        _gameState.update {
            it.copy(
                score = it.score + award.totalPoints,
                streak = award.newStreak,
                bestStreak = newBestStreak,
                correctCount = newCorrectCount,
                treeDecorations = newDecorations,
                santaGlowLevel = newSantaGlowLevel,
                peakTreeDecorations = newPeakDecorations,
                leftHandMatched = true,
                rightHandMatched = true,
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

        val prevLeftMidi = leftTarget.midiNumber
        val prevRightMidi = rightTarget.midiNumber
        transitionJob?.cancel()
        transitionJob = viewModelScope.launch {
            delay(340L)
            hadWrongAttemptOnCurrentNote = false
            val nextPair = twoHandGenerator.nextPair()
            val nextNow = SystemClock.elapsedRealtime()
            noteShownAtMs = nextNow
            twoHandDetector.onTargetPairChanged(
                leftMidi = nextPair.bassNote.midiNumber,
                rightMidi = nextPair.trebleNote.midiNumber,
                previousLeftMidi = prevLeftMidi,
                previousRightMidi = prevRightMidi,
                nowMs = nextNow
            )
            _gameState.update {
                it.copy(
                    targetNote = nextPair.trebleNote,
                    secondaryTargetNote = nextPair.bassNote,
                    leftHandMatched = false,
                    rightHandMatched = false,
                    isTransitioning = false,
                    showHintName = false
                )
            }
        }
    }

    private fun handleTwoHandWrong(detected: DetectedNote) {
        val state = _gameState.value
        val rightTarget = state.targetNote
        val leftTarget = state.secondaryTargetNote ?: return

        hadWrongAttemptOnCurrentNote = true
        val treeWasReset = state.treeDecorations > 0
        val resetProgress = ChristmasRewards.advanceScene(
            currentDecorations = state.treeDecorations,
            currentSantaGlowLevel = state.santaGlowLevel,
            isCorrect = false
        )
        // Give hint direction relative to the unmatched hand (or closer target)
        val referenceTarget = when {
            state.leftHandMatched && !state.rightHandMatched -> rightTarget
            state.rightHandMatched && !state.leftHandMatched -> leftTarget
            kotlin.math.abs(detected.midiNumber - leftTarget.midiNumber) <=
                kotlin.math.abs(detected.midiNumber - rightTarget.midiNumber) -> leftTarget
            else -> rightTarget
        }
        val direction = if (detected.midiNumber < referenceTarget.midiNumber) {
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
                treeDecorations = resetProgress.decorations,
                santaGlowLevel = resetProgress.santaGlowLevel,
                wrongAttempts = it.wrongAttempts + 1,
                feedback = PlayFeedback.Wrong(
                    playedLabel = detected.fullLabel(_settings.value.notationSystem),
                    hintDirection = direction,
                    treeWasReset = treeWasReset
                )
            )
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

            // Advance the 24-stage Christmas scene; once at 24, every subsequent hit intensifies Santa's glow!
            val progress = ChristmasRewards.advanceScene(
                currentDecorations = state.treeDecorations,
                currentSantaGlowLevel = state.santaGlowLevel,
                isCorrect = true
            )
            val newDecorations = progress.decorations
            val newSantaGlowLevel = progress.santaGlowLevel
            val addedOrnament = progress.addedOrnament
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

            val praise = when {
                addedOrnament?.id == "santa_claus" -> "✨ Le Père Noël s'illumine ! 🎅"
                newSantaGlowLevel > 0 -> "✨ Éclat magique +$newSantaGlowLevel ! 🎅"
                else -> christmasPraises[newCorrectCount % christmasPraises.size]
            }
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
                    santaGlowLevel = newSantaGlowLevel,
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
            // Wrong note: RESET tree decorations and Santa glow back to 0!
            hadWrongAttemptOnCurrentNote = true
            val treeWasReset = state.treeDecorations > 0
            val resetProgress = ChristmasRewards.advanceScene(
                currentDecorations = state.treeDecorations,
                currentSantaGlowLevel = state.santaGlowLevel,
                isCorrect = false
            )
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
                    treeDecorations = resetProgress.decorations,
                    santaGlowLevel = resetProgress.santaGlowLevel,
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
                    val note = if (frame.frequencyHz != null &&
                        frame.confidence >= 0.88f &&
                        frame.rms >= _settings.value.micSensitivityRms
                    ) {
                        DetectedNote.fromFrequency(frame.frequencyHz, frame.confidence)
                    } else {
                        null
                    }
                    _calibrationState.update {
                        it.copy(
                            micLevel = normalized,
                            currentRms = frame.rms,
                            detectedNote = note,
                            isInPlayableRange = note?.calibrationStaffNote != null,
                            audioError = null
                        )
                    }
                }
        }
    }

    // =========================================================================
    // Sheet Music Library & Step-by-Step Score Playback
    // =========================================================================

    fun openScoreLibrary() {
        stopAudioAndTimers()
        _screen.value = AppScreen.ScoreLibrary
        refreshScoreLibrary()
    }

    fun returnToScoreLibrary() {
        stopAudioAndTimers()
        _screen.value = AppScreen.ScoreLibrary
        refreshScoreLibrary()
    }

    private fun refreshScoreLibrary() {
        viewModelScope.launch {
            val entries = withContext(Dispatchers.IO) {
                scoreRepository.loadLibraryEntries()
            }
            _scoreLibraryState.update { it.copy(entries = entries) }
        }
    }

    fun importMusicXml(uri: Uri) {
        _scoreLibraryState.update { it.copy(isImporting = true, importError = null, importNotice = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                scoreRepository.importFromUri(uri)
            }
            val entries = withContext(Dispatchers.IO) {
                scoreRepository.loadLibraryEntries()
            }
            result.fold(
                onSuccess = { piece ->
                    val warningSuffix = piece.importWarnings.firstOrNull()?.let { " ($it)" } ?: ""
                    _scoreLibraryState.update {
                        it.copy(
                            entries = entries,
                            isImporting = false,
                            importError = null,
                            importNotice = "« ${piece.title} » importée (${piece.totalMeasures} mesures)$warningSuffix"
                        )
                    }
                },
                onFailure = { err ->
                    _scoreLibraryState.update {
                        it.copy(
                            entries = entries,
                            isImporting = false,
                            importError = err.message ?: "Impossible d'importer ce fichier MusicXML.",
                            importNotice = null
                        )
                    }
                }
            )
        }
    }

    fun importMusicXmlFromGoogleDrive(rawLink: String) {
        _scoreLibraryState.update { it.copy(isImporting = true, importError = null, importNotice = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                scoreRepository.importFromGoogleDriveLink(rawLink)
            }
            val entries = withContext(Dispatchers.IO) {
                scoreRepository.loadLibraryEntries()
            }
            result.fold(
                onSuccess = { piece ->
                    val warningSuffix = piece.importWarnings.firstOrNull()?.let { " ($it)" } ?: ""
                    _scoreLibraryState.update {
                        it.copy(
                            entries = entries,
                            isImporting = false,
                            importError = null,
                            importNotice = "« ${piece.title} » téléchargée depuis Google Drive (${piece.totalMeasures} mesures)$warningSuffix"
                        )
                    }
                },
                onFailure = { err ->
                    _scoreLibraryState.update {
                        it.copy(
                            entries = entries,
                            isImporting = false,
                            importError = err.message ?: "Impossible de télécharger la partition depuis Google Drive.",
                            importNotice = null
                        )
                    }
                }
            )
        }
    }

    fun deleteImportedScore(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                scoreRepository.deleteImportedScore(id)
            }
            val entries = withContext(Dispatchers.IO) {
                scoreRepository.loadLibraryEntries()
            }
            _scoreLibraryState.update {
                it.copy(entries = entries, importNotice = "Partition supprimée.", importError = null)
            }
        }
    }

    fun dismissScoreLibraryMessages() {
        _scoreLibraryState.update { it.copy(importError = null, importNotice = null) }
    }

    private val scoreDetectorLock = Any()

    fun startScorePiece(
        scoreId: String,
        initialMeasuresPerPage: Int = 2,
        playMode: ScorePlayMode = _scorePlayState.value.playMode
    ) {
        stopAudioAndTimers()
        viewModelScope.launch {
            val piece = withContext(Dispatchers.IO) {
                scoreRepository.getScoreById(scoreId)
            } ?: run {
                _scoreLibraryState.update { it.copy(importError = "Partition introuvable.") }
                return@launch
            }
            if (piece.totalPlayableSteps == 0) {
                _scoreLibraryState.update { it.copy(importError = "Cette partition ne contient aucune note jouable.") }
                return@launch
            }

            val now = SystemClock.elapsedRealtime()
            sessionStartMs = now
            noteShownAtMs = now
            _scoreMicLevel.value = 0f

            synchronized(scoreDetectorLock) {
                fastScoreDetector.reset()
                lastScoreTrebleMidi = null
                prevScoreTrebleMidi = null
                lastScoreBassMidi = null
                lastScoreWrongMidi = null
                armFastScoreDetectorLocked(piece, index = 0, nowMs = now)
            }

            _scorePlayState.value = ScorePlayUiState(
                piece = piece,
                currentPlayableIndex = 0,
                measuresPerPage = initialMeasuresPerPage.coerceIn(2, 4),
                playMode = playMode,
                leftHandMatched = false,
                rightHandMatched = false,
                missedPlayableIndices = emptySet(),
                wrongAttempts = 0,
                completed = false,
                elapsedMs = 0L,
                feedback = ScorePlayFeedback.Listening,
                audioError = null
            )
            _screen.value = AppScreen.ScorePlay
            startScoreAudio()
        }
    }

    fun restartCurrentScore() {
        val current = _scorePlayState.value
        val piece = current.piece ?: return
        startScorePiece(piece.id, current.measuresPerPage, current.playMode)
    }

    fun setScoreMeasuresPerPage(count: Int) {
        val clamped = count.coerceIn(2, 4)
        _scorePlayState.update { it.copy(measuresPerPage = clamped) }
    }

    fun setScorePlayMode(mode: ScorePlayMode) {
        _scorePlayState.update { state ->
            state.copy(
                playMode = mode,
                feedback = if (mode == ScorePlayMode.TOLERANT) ScorePlayFeedback.Listening else state.feedback
            )
        }
    }

    fun jumpToScorePage(deltaPages: Int) {
        val state = _scorePlayState.value
        val piece = state.piece ?: return
        val mpp = state.measuresPerPage.coerceIn(2, 4)
        val totalPages = ((piece.totalMeasures + mpp - 1) / mpp).coerceAtLeast(1)
        val currentPage = state.pageStartMeasureIndex / mpp
        val targetPage = (currentPage + deltaPages).coerceIn(0, totalPages - 1)
        val targetMeasureStart = targetPage * mpp
        val targetStep = piece.playableSteps.firstOrNull { it.measureIndex >= targetMeasureStart }
            ?: piece.playableSteps.lastOrNull()
            ?: return
        val targetIndex = targetStep.playableIndex ?: return

        val now = SystemClock.elapsedRealtime()
        synchronized(scoreDetectorLock) {
            fastScoreDetector.reset()
            lastScoreTrebleMidi = null
            prevScoreTrebleMidi = null
            lastScoreBassMidi = null
            lastScoreWrongMidi = null
            armFastScoreDetectorLocked(piece, index = targetIndex, nowMs = now)
        }

        val wasCompleted = state.completed
        _scorePlayState.update {
            it.copy(
                currentPlayableIndex = targetIndex,
                leftHandMatched = false,
                rightHandMatched = false,
                // Clear missed red marks from the target page onward so the child can replay cleanly
                missedPlayableIndices = it.missedPlayableIndices.filter { idx -> idx < targetIndex }.toSet(),
                completed = false,
                feedback = ScorePlayFeedback.Listening
            )
        }
        if (wasCompleted) {
            startScoreAudio()
        }
    }

    private fun armFastScoreDetectorLocked(piece: ScorePiece, index: Int, nowMs: Long) {
        val steps = piece.playableSteps
        val currentStep = steps.getOrNull(index) ?: return
        val nextStep = steps.getOrNull(index + 1)
        val currentSpec = ScoreTargetSpec(
            leftMidi = currentStep.bassAttackNote?.midiNumber,
            rightMidi = currentStep.trebleAttackNote?.midiNumber
        )
        val nextSpec = nextStep?.let {
            ScoreTargetSpec(
                leftMidi = it.bassAttackNote?.midiNumber,
                rightMidi = it.trebleAttackNote?.midiNumber
            )
        }
        val ringing = buildSet {
            lastScoreTrebleMidi?.let { add(it) }
            prevScoreTrebleMidi?.let { add(it) }
            lastScoreBassMidi?.let { add(it) }
            lastScoreWrongMidi?.let { add(it) }
        }
        fastScoreDetector.armStep(
            current = currentSpec,
            next = nextSpec,
            recentlyRingingMidis = ringing,
            nowMs = nowMs
        )
    }

    private fun recordPlayedStepLocked(step: ScoreStep) {
        step.trebleAttackNote?.let {
            prevScoreTrebleMidi = lastScoreTrebleMidi
            lastScoreTrebleMidi = it.midiNumber
        }
        step.bassAttackNote?.let {
            lastScoreBassMidi = it.midiNumber
        }
        lastScoreWrongMidi = null
    }

    private fun startScoreAudio() {
        audioJob?.cancel()
        audioJob = viewModelScope.launch(Dispatchers.Default) {
            var lastMicUiUpdateMs = 0L
            // Zero-YIN raw PCM stream: frees ~70% audio CPU on tablet so fast eighth notes keep full 86 Hz rate!
            microphoneEngine.rawAudioFrames()
                .buffer(capacity = 2, onBufferOverflow = BufferOverflow.DROP_OLDEST)
                .catch { err ->
                    _scorePlayState.update {
                        it.copy(audioError = err.message ?: "Erreur microphone")
                    }
                }
                .collect { raw ->
                    val now = SystemClock.elapsedRealtime()

                    // Throttle mic meter updates (~13 Hz) in its own StateFlow so ScoreGrandStaff never redraws
                    val normalizedLevel = (raw.rms2048 / 0.15f).coerceIn(0f, 1f)
                    if (now - lastMicUiUpdateMs >= 75L &&
                        kotlin.math.abs(normalizedLevel - _scoreMicLevel.value) >= 0.03f
                    ) {
                        _scoreMicLevel.value = normalizedLevel
                        lastMicUiUpdateMs = now
                    }

                    val currentState = _scorePlayState.value
                    if (currentState.completed) return@collect
                    val piece = currentState.piece ?: return@collect
                    val activeStep = currentState.activeStep ?: return@collect

                    val threshold = _settings.value.micSensitivityRms
                    val result = synchronized(scoreDetectorLock) {
                        fastScoreDetector.processBuffer(
                            samples4096 = raw.samples4096,
                            rms2048 = raw.rms2048,
                            nowMs = now,
                            rmsThreshold = threshold,
                            playMode = currentState.playMode,
                            validMidiRange = piece.midiRange
                        )
                    }

                    when (result.outcome) {
                        FastScoreOutcome.CURRENT_CONFIRMED -> {
                            advanceScoreStep(nowMs = now, stepDelta = 1, markCurrentRed = false, wrongMidi = null)
                        }

                        FastScoreOutcome.LOOKAHEAD_CONFIRMED -> {
                            // Tolerant mode: child played next note cleanly -> mark skipped note RED and advance +2!
                            advanceScoreStep(nowMs = now, stepDelta = 2, markCurrentRed = true, wrongMidi = null)
                        }

                        FastScoreOutcome.WRONG_NOTE_ADVANCE -> {
                            // Tolerant mode: child struck a wrong key -> mark current note RED and advance +1!
                            advanceScoreStep(
                                nowMs = now,
                                stepDelta = 1,
                                markCurrentRed = true,
                                wrongMidi = result.wrongDetectedNote?.midiNumber
                            )
                        }

                        FastScoreOutcome.NONE -> {
                            if (result.leftMatched != currentState.leftHandMatched ||
                                result.rightMatched != currentState.rightHandMatched
                            ) {
                                _scorePlayState.update {
                                    it.copy(
                                        leftHandMatched = result.leftMatched,
                                        rightHandMatched = result.rightMatched
                                    )
                                }
                            }
                            result.wrongDetectedNote?.let { wrong ->
                                val targets = listOfNotNull(activeStep.bassAttackNote, activeStep.trebleAttackNote)
                                handleScoreGentleWrong(wrong, targets)
                            }
                        }
                    }
                }
        }
    }

    private fun advanceScoreStep(
        nowMs: Long,
        stepDelta: Int,
        markCurrentRed: Boolean,
        wrongMidi: Int?
    ) {
        val state = _scorePlayState.value
        val piece = state.piece ?: return
        val currentIdx = state.currentPlayableIndex
        val currentStep = piece.playableSteps.getOrNull(currentIdx) ?: return

        val updatedMissed = if (markCurrentRed) {
            state.missedPlayableIndices + currentIdx
        } else {
            state.missedPlayableIndices
        }
        val updatedWrongAttempts = if (wrongMidi != null) state.wrongAttempts + 1 else state.wrongAttempts
        val nextIndex = currentIdx + stepDelta

        synchronized(scoreDetectorLock) {
            when {
                wrongMidi != null -> {
                    // Add wrong key to ringing set so holding it down never cascades onto the next step!
                    lastScoreWrongMidi = wrongMidi
                }
                stepDelta == 2 -> {
                    piece.playableSteps.getOrNull(currentIdx + 1)?.let { recordPlayedStepLocked(it) }
                }
                else -> {
                    recordPlayedStepLocked(currentStep)
                }
            }
            if (nextIndex < piece.totalPlayableSteps) {
                armFastScoreDetectorLocked(piece, index = nextIndex, nowMs = nowMs)
            }
        }

        if (nextIndex >= piece.totalPlayableSteps) {
            val totalElapsed = (nowMs - sessionStartMs).coerceAtLeast(1000L)
            if (_settings.value.hapticFeedbackEnabled) {
                _hapticEvents.tryEmit(true)
            }
            _scorePlayState.update {
                it.copy(
                    currentPlayableIndex = piece.totalPlayableSteps,
                    leftHandMatched = false,
                    rightHandMatched = false,
                    missedPlayableIndices = updatedMissed,
                    wrongAttempts = updatedWrongAttempts,
                    completed = true,
                    elapsedMs = totalElapsed,
                    feedback = ScorePlayFeedback.Listening
                )
            }
            stopAudioAndTimers()
            return
        }

        _scorePlayState.update {
            it.copy(
                currentPlayableIndex = nextIndex,
                leftHandMatched = false,
                rightHandMatched = false,
                missedPlayableIndices = updatedMissed,
                wrongAttempts = updatedWrongAttempts,
                feedback = ScorePlayFeedback.Listening
            )
        }
    }

    private fun handleScoreGentleWrong(detected: DetectedNote, targets: List<StaffNote>) {
        val nearestTarget = targets.minByOrNull { kotlin.math.abs(it.midiNumber - detected.midiNumber) }
            ?: return
        val direction = if (detected.midiNumber < nearestTarget.midiNumber) {
            HintDirection.HIGHER
        } else {
            HintDirection.LOWER
        }
        val playedLabel = detected.fullLabel(_settings.value.notationSystem)
        _scorePlayState.update { state ->
            state.copy(
                wrongAttempts = state.wrongAttempts + 1,
                missedPlayableIndices = state.missedPlayableIndices + state.currentPlayableIndex,
                feedback = ScorePlayFeedback.GentleHint(
                    playedLabel = playedLabel,
                    hintDirection = direction
                )
            )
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
