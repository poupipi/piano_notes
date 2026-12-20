package com.pianonotes.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pianonotes.model.GameMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "piano_notes_prefs")

data class UserSettings(
    val bestScoreTimed60s: Int = 0,
    val bestScoreSprint15: Int = 0,
    val bestScoreFreePractice: Int = 0,
    val micSensitivityRms: Float = 0.018f,
    val hapticFeedbackEnabled: Boolean = true
) {
    fun bestScoreFor(mode: GameMode): Int = when (mode) {
        GameMode.FREE_PRACTICE -> bestScoreFreePractice
        GameMode.TIMED_60S -> bestScoreTimed60s
        GameMode.SPRINT_15_NOTES -> bestScoreSprint15
    }
}

class PreferencesStore(private val context: Context) {

    private object Keys {
        val BEST_TIMED_60S = intPreferencesKey("best_timed_60s")
        val BEST_SPRINT_15 = intPreferencesKey("best_sprint_15")
        val BEST_FREE = intPreferencesKey("best_free")
        val MIC_RMS_THRESHOLD = floatPreferencesKey("mic_rms_threshold")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            bestScoreTimed60s = prefs[Keys.BEST_TIMED_60S] ?: 0,
            bestScoreSprint15 = prefs[Keys.BEST_SPRINT_15] ?: 0,
            bestScoreFreePractice = prefs[Keys.BEST_FREE] ?: 0,
            micSensitivityRms = prefs[Keys.MIC_RMS_THRESHOLD] ?: 0.018f,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true
        )
    }

    suspend fun updateBestScoreIfHigher(mode: GameMode, score: Int): Boolean {
        var isNewRecord = false
        val key = when (mode) {
            GameMode.FREE_PRACTICE -> Keys.BEST_FREE
            GameMode.TIMED_60S -> Keys.BEST_TIMED_60S
            GameMode.SPRINT_15_NOTES -> Keys.BEST_SPRINT_15
        }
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
            prefs[Keys.MIC_RMS_THRESHOLD] = rmsThreshold.coerceIn(0.005f, 0.08f)
        }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HAPTIC_ENABLED] = enabled
        }
    }
}
