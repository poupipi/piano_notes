package com.pianonotes

import com.pianonotes.game.NoteGenerator
import com.pianonotes.model.GameMode
import com.pianonotes.model.ScoreCalculator
import com.pianonotes.model.TargetNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameLogicTest {

    @Test
    fun noteGeneratorCoversAllEightNotesWithoutConsecutiveDuplicates() {
        val generator = NoteGenerator(Random(7))
        val seen = mutableSetOf<TargetNote>()
        var previous: TargetNote? = null

        repeat(40) {
            val next = generator.nextNote()
            if (previous != null) {
                assertNotEquals("Should not repeat same note twice in a row", previous, next)
            }
            seen.add(next)
            previous = next
        }

        assertEquals(TargetNote.entries.toSet(), seen)
    }

    @Test
    fun fastCleanHitAwardsFullBasePlusMaxSpeedBonus() {
        val award = ScoreCalculator.calculateAward(
            reactionTimeMs = 750L,
            currentStreak = 0,
            hadWrongAttemptOnCurrentNote = false
        )
        assertEquals(100, award.basePoints)
        assertEquals(100, award.speedBonus)
        assertEquals(1.0f, award.multiplier, 0.001f)
        assertEquals(200, award.totalPoints)
        assertEquals(1, award.newStreak)
    }

    @Test
    fun streakMultiplierScalesScoreProperly() {
        val streak3 = ScoreCalculator.calculateAward(
            reactionTimeMs = 1000L,
            currentStreak = 2,
            hadWrongAttemptOnCurrentNote = false
        )
        assertEquals(1.5f, streak3.multiplier, 0.001f)
        assertEquals(300, streak3.totalPoints)

        val streak10 = ScoreCalculator.calculateAward(
            reactionTimeMs = 1000L,
            currentStreak = 9,
            hadWrongAttemptOnCurrentNote = false
        )
        assertEquals(3.0f, streak10.multiplier, 0.001f)
        assertEquals(600, streak10.totalPoints)
    }

    @Test
    fun wrongAttemptKeepsPositiveEncouragingPointsAndResetsStreak() {
        val award = ScoreCalculator.calculateAward(
            reactionTimeMs = 1200L,
            currentStreak = 8,
            hadWrongAttemptOnCurrentNote = true
        )
        assertEquals(50, award.basePoints)
        assertEquals(0, award.speedBonus)
        assertEquals(50, award.totalPoints)
        assertEquals(1, award.newStreak)
    }

    @Test
    fun starsCalculationRewardsGoodPerformanceAndAlwaysGivesAtLeastOneStar() {
        assertEquals(
            3,
            ScoreCalculator.calculateStars(
                mode = GameMode.SPRINT_15_NOTES,
                totalScore = 3200,
                correctCount = 15,
                accuracyPercent = 93,
                averageReactionMs = 1500L
            )
        )
        assertEquals(
            2,
            ScoreCalculator.calculateStars(
                mode = GameMode.SPRINT_15_NOTES,
                totalScore = 1800,
                correctCount = 15,
                accuracyPercent = 75,
                averageReactionMs = 3100L
            )
        )
        assertTrue(
            ScoreCalculator.calculateStars(
                mode = GameMode.TIMED_60S,
                totalScore = 200,
                correctCount = 2,
                accuracyPercent = 40,
                averageReactionMs = 6000L
            ) >= 1
        )
    }
}
