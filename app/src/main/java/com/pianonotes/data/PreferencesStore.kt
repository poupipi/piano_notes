package com.pianonotes.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pianonotes.model.ChristmasRewards
import com.pianonotes.model.DifficultyLevel
import com.pianonotes.model.GameMode
import com.pianonotes.model.NoteNotationSystem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "piano_notes_prefs")

data class UserSettings(
    val selectedDifficulty: DifficultyLevel = DifficultyLevel.LEVEL_1_F3_G4_NATURAL,
    val notationSystem: NoteNotationSystem = NoteNotationSystem.FRENCH,
    val showNoteNameUnderStaff: Boolean = true,
    val currentTreeDecorations: Int = 0,
    val bestTreeDecorations: Int = 0,
    val totalNotesPlayed: Int = 0,
    val bestScores: Map<String, Int> = emptyMap(),
    val micSensitivityRms: Float = 0.042f,
    val hapticFeedbackEnabled: Boolean = true
) {
    fun bestScoreFor(mode: GameMode, difficulty: DifficultyLevel = selectedDifficulty): Int =
        bestScores[scoreKeyName(mode, difficulty)] ?: 0

    companion object {
        fun scoreKeyName(mode: GameMode, difficulty: DifficultyLevel): String =
            "best_${mode.name}_${difficulty.name}"
    }
}

class PreferencesStore(private val context: Context) {

    private object Keys {
        val SELECTED_DIFFICULTY = intPreferencesKey("selected_difficulty")
        val NOTATION_SYSTEM = stringPreferencesKey("notation_system")
        val SHOW_NOTE_NAME_UNDER_STAFF = booleanPreferencesKey("show_note_name_under_staff")
        val CURRENT_TREE_DECORATIONS = intPreferencesKey("current_tree_decorations")
        val BEST_TREE_DECORATIONS = intPreferencesKey("best_tree_decorations")
        val TOTAL_NOTES_PLAYED = intPreferencesKey("total_notes_played")
        val MIC_RMS_THRESHOLD = floatPreferencesKey("mic_rms_threshold_v2")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val bestScoresMap = buildMap {
            for (mode in GameMode.entries) {
                for (level in DifficultyLevel.entries) {
                    val keyName = UserSettings.scoreKeyName(mode, level)
                    val score = prefs[intPreferencesKey(keyName)] ?: 0
                    if (score > 0) {
                        put(keyName, score)
                    }
                }
            }
        }
        val notationName = prefs[Keys.NOTATION_SYSTEM]
        val notation = NoteNotationSystem.entries.firstOrNull { it.name == notationName }
            ?: NoteNotationSystem.FRENCH

        UserSettings(
            selectedDifficulty = DifficultyLevel.fromNumber(prefs[Keys.SELECTED_DIFFICULTY] ?: 1),
            notationSystem = notation,
            showNoteNameUnderStaff = prefs[Keys.SHOW_NOTE_NAME_UNDER_STAFF] ?: true,
            currentTreeDecorations = (prefs[Keys.CURRENT_TREE_DECORATIONS] ?: 0)
                .coerceIn(0, ChristmasRewards.maxDecorations),
            bestTreeDecorations = (prefs[Keys.BEST_TREE_DECORATIONS] ?: 0)
                .coerceIn(0, ChristmasRewards.maxDecorations),
            totalNotesPlayed = prefs[Keys.TOTAL_NOTES_PLAYED] ?: 0,
            bestScores = bestScoresMap,
            micSensitivityRms = prefs[Keys.MIC_RMS_THRESHOLD] ?: 0.042f,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true
        )
    }

    suspend fun setSelectedDifficulty(difficulty: DifficultyLevel) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SELECTED_DIFFICULTY] = difficulty.levelNumber
        }
    }

    suspend fun setNotationSystem(notation: NoteNotationSystem) {
        context.dataStore.edit { prefs ->
            prefs[Keys.NOTATION_SYSTEM] = notation.name
        }
    }

    suspend fun setShowNoteNameUnderStaff(show: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SHOW_NOTE_NAME_UNDER_STAFF] = show
        }
    }

    suspend fun updateTreeDecorations(currentCount: Int, incrementTotalNotes: Boolean = false) {
        val clamped = currentCount.coerceIn(0, ChristmasRewards.maxDecorations)
        context.dataStore.edit { prefs ->
            prefs[Keys.CURRENT_TREE_DECORATIONS] = clamped
            val best = prefs[Keys.BEST_TREE_DECORATIONS] ?: 0
            if (clamped > best) {
                prefs[Keys.BEST_TREE_DECORATIONS] = clamped
            }
            if (incrementTotalNotes) {
                prefs[Keys.TOTAL_NOTES_PLAYED] = (prefs[Keys.TOTAL_NOTES_PLAYED] ?: 0) + 1
            }
        }
    }

    suspend fun updateBestScoreIfHigher(
        mode: GameMode,
        difficulty: DifficultyLevel,
        score: Int
    ): Boolean {
        var isNewRecord = false
        val key = intPreferencesKey(UserSettings.scoreKeyName(mode, difficulty))
        context.dataStore.edit { prefs ->
            val current = prefs[key] ?: 0
            if (score > current) {
                prefs[key] = score
                isNewRecord = true
            }
        }
        return isNewRecord
    }

    suspend fun setMicSensitivityRms(rmsThreshold: Float) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MIC_RMS_THRESHOLD] = rmsThreshold.coerceIn(0.015f, 0.120f)
        }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HAPTIC_ENABLED] = enabled
        }
    }
}
