package com.pianonotes.model

import kotlin.math.roundToInt

enum class GameMode(
    val titleFr: String,
    val subtitleFr: String,
    val durationSeconds: Int? = null,
    val targetNoteCount: Int? = null
) {
    FREE_PRACTICE(
        titleFr = "Entraînement libre",
        subtitleFr = "Sans chrono, à ton rythme"
    ),
    TIMED_60S(
        titleFr = "Défi 60 secondes",
        subtitleFr = "Un maximum de cadeaux en 1 minute",
        durationSeconds = 60
    ),
    SPRINT_15_NOTES(
        titleFr = "Sprint 15 notes",
        subtitleFr = "Joue 15 notes le plus vite possible",
        targetNoteCount = 15
    )
}

data class NoteScoreAward(
    val basePoints: Int,
    val speedBonus: Int,
    val multiplier: Float,
    val totalPoints: Int,
    val newStreak: Int,
    val christmasStarsEarned: Int
)

data class SessionSummary(
    val mode: GameMode,
    val difficulty: DifficultyLevel,
    val totalScore: Int,
    val correctCount: Int,
    val wrongAttempts: Int,
    val bestStreak: Int,
    val averageReactionMs: Long,
    val elapsedMs: Long,
    val stars: Int,
    val isNewRecord: Boolean,
    val christmasStarsEarned: Int = 0,
    val newlyUnlockedOrnaments: List<ChristmasOrnament> = emptyList()
) {
    val accuracyPercent: Int
        get() {
            val totalAttempts = correctCount + wrongAttempts
            if (totalAttempts == 0) return 0
            return ((correctCount * 100f) / totalAttempts).roundToInt()
        }
}

object ScoreCalculator {
    const val BASE_POINTS_CLEAN = 100
    const val BASE_POINTS_AFTER_MISTAKE = 50
    const val MAX_SPEED_BONUS = 100
    const val FAST_REACTION_MS = 1000L
    const val SLOW_REACTION_MS = 5000L

    fun streakMultiplier(streak: Int): Float = when {
        streak >= 10 -> 3.0f
        streak >= 6 -> 2.0f
        streak >= 3 -> 1.5f
        else -> 1.0f
    }

    fun calculateAward(
        reactionTimeMs: Long,
        currentStreak: Int,
        hadWrongAttemptOnCurrentNote: Boolean,
        difficulty: DifficultyLevel = DifficultyLevel.LEVEL_1_F3_G4_NATURAL
    ): NoteScoreAward {
        val newStreak = if (hadWrongAttemptOnCurrentNote) 1 else currentStreak + 1
        val base = if (hadWrongAttemptOnCurrentNote) BASE_POINTS_AFTER_MISTAKE else BASE_POINTS_CLEAN
        val speedBonus = if (hadWrongAttemptOnCurrentNote) {
            0
        } else {
            when {
                reactionTimeMs <= FAST_REACTION_MS -> MAX_SPEED_BONUS
                reactionTimeMs >= SLOW_REACTION_MS -> 0
                else -> {
                    val ratio = (SLOW_REACTION_MS - reactionTimeMs).toFloat() /
                        (SLOW_REACTION_MS - FAST_REACTION_MS).toFloat()
                    (ratio * MAX_SPEED_BONUS).roundToInt()
                }
            }
        }
        val multiplier = streakMultiplier(newStreak)
        val total = ((base + speedBonus) * multiplier).roundToInt()

        // Every correct note earns at least 1 Christmas star; streaks & levels with accidentals earn extra!
        val levelStarBonus = if (difficulty.levelNumber >= 2 && !hadWrongAttemptOnCurrentNote) 1 else 0
        val streakStarBonus = if (newStreak > 0 && newStreak % 5 == 0) 2 else 0
        val christmasStars = 1 + levelStarBonus + streakStarBonus

        return NoteScoreAward(
            basePoints = base,
            speedBonus = speedBonus,
            multiplier = multiplier,
            totalPoints = total,
            newStreak = newStreak,
            christmasStarsEarned = christmasStars
        )
    }

    /**
     * Child-friendly 1..3 stars rating at the end of a challenge round.
     */
    fun calculateStars(
        mode: GameMode,
        totalScore: Int,
        correctCount: Int,
        accuracyPercent: Int,
        averageReactionMs: Long
    ): Int = when (mode) {
        GameMode.TIMED_60S -> when {
            correctCount >= 14 && accuracyPercent >= 85 && totalScore >= 2400 -> 3
            correctCount >= 8 && accuracyPercent >= 65 && totalScore >= 1000 -> 2
            else -> 1
        }
        GameMode.SPRINT_15_NOTES -> when {
            accuracyPercent >= 85 && averageReactionMs in 1..2200 -> 3
            accuracyPercent >= 65 && averageReactionMs in 1..4000 -> 2
            else -> 1
        }
        GameMode.FREE_PRACTICE -> when {
            correctCount >= 15 && accuracyPercent >= 85 -> 3
            correctCount >= 8 && accuracyPercent >= 65 -> 2
            else -> 1
        }
    }
}
