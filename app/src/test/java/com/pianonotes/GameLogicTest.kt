package com.pianonotes

import com.pianonotes.game.NoteGenerator
import com.pianonotes.model.Accidental
import com.pianonotes.model.ChristmasRewards
import com.pianonotes.model.Clef
import com.pianonotes.model.DifficultyLevel
import com.pianonotes.model.GameMode
import com.pianonotes.model.NoteCatalog
import com.pianonotes.model.ScoreCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameLogicTest {

    @Test
    fun allFourDifficultyLevelsHaveExpectedClefsAndAccidentals() {
        val l1 = NoteCatalog.notesForLevel(DifficultyLevel.LEVEL_1_TREBLE_NATURAL)
        assertEquals(8, l1.size)
        assertTrue(l1.all { it.clef == Clef.TREBLE && it.accidental == Accidental.NATURAL })

        val l2 = NoteCatalog.notesForLevel(DifficultyLevel.LEVEL_2_TWO_OCTAVES_NATURAL)
        assertTrue(l2.any { it.clef == Clef.BASS } && l2.any { it.clef == Clef.TREBLE })
        assertTrue(l2.all { it.accidental == Accidental.NATURAL })

        val l3 = NoteCatalog.notesForLevel(DifficultyLevel.LEVEL_3_TREBLE_ACCIDENTALS)
        assertTrue(l3.all { it.clef == Clef.TREBLE })
        assertTrue(l3.any { it.accidental == Accidental.SHARP })
        assertTrue(l3.any { it.accidental == Accidental.FLAT })

        val l4 = NoteCatalog.notesForLevel(DifficultyLevel.LEVEL_4_TWO_OCTAVES_ACCIDENTALS)
        assertTrue(l4.any { it.clef == Clef.BASS && it.accidental == Accidental.SHARP })
        assertTrue(l4.any { it.clef == Clef.BASS && it.accidental == Accidental.FLAT })
        assertTrue(l4.any { it.clef == Clef.TREBLE && it.accidental == Accidental.SHARP })
        assertTrue(l4.any { it.clef == Clef.TREBLE && it.accidental == Accidental.FLAT })
    }

    @Test
    fun noteGeneratorAvoidsConsecutiveSameMidiPitchAcrossAllLevels() {
        for (level in DifficultyLevel.entries) {
            val generator = NoteGenerator(Random(level.levelNumber * 17))
            generator.reset(level)
            var previousMidi: Int? = null
            repeat(60) {
                val next = generator.nextNote()
                if (previousMidi != null) {
                    assertNotEquals(
                        "Should not repeat MIDI pitch ${next.midiNumber} twice in a row on $level",
                        previousMidi,
                        next.midiNumber
                    )
                }
                previousMidi = next.midiNumber
            }
        }
    }

    @Test
    fun fastCleanHitAwardsFullBasePlusMaxSpeedBonusAndChristmasStars() {
        val award = ScoreCalculator.calculateAward(
            reactionTimeMs = 750L,
            currentStreak = 0,
            hadWrongAttemptOnCurrentNote = false,
            difficulty = DifficultyLevel.LEVEL_1_TREBLE_NATURAL
        )
        assertEquals(100, award.basePoints)
        assertEquals(100, award.speedBonus)
        assertEquals(1.0f, award.multiplier, 0.001f)
        assertEquals(200, award.totalPoints)
        assertEquals(1, award.newStreak)
        assertEquals(1, award.christmasStarsEarned)
    }

    @Test
    fun harderLevelsAndFiveNoteStreaksAwardExtraChristmasStars() {
        val award = ScoreCalculator.calculateAward(
            reactionTimeMs = 1000L,
            currentStreak = 4,
            hadWrongAttemptOnCurrentNote = false,
            difficulty = DifficultyLevel.LEVEL_4_TWO_OCTAVES_ACCIDENTALS
        )
        assertEquals(5, award.newStreak)
        // 1 base + 1 hard-level bonus + 2 streak-of-5 bonus = 4 stars
        assertEquals(4, award.christmasStarsEarned)
    }

    @Test
    fun christmasRewardsUnlockProgressivelyAndDetectNewUnlocks() {
        assertEquals(0, ChristmasRewards.unlockedOrnaments(0).size)
        assertEquals(1, ChristmasRewards.unlockedOrnaments(3).size)
        assertEquals(ChristmasRewards.ornaments.size, ChristmasRewards.unlockedOrnaments(500).size)

        val newlyUnlocked = ChristmasRewards.newlyUnlockedOrnaments(previousStars = 2, newStars = 9)
        assertEquals(listOf("red_bauble", "candy_cane"), newlyUnlocked.map { it.id })

        assertEquals("Petit Flocon", ChristmasRewards.rankForStars(0).titleFr)
        assertEquals("Virtuose du Père Noël", ChristmasRewards.rankForStars(300).titleFr)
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
