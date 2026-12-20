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
    fun allThreeDifficultyLevelsHaveExactRangesClefsAndAccidentals() {
        // Level 1: F3 (53) to G4 (67), natural notes only, Bass (F3..C4) + Treble (C4..G4)
        val l1 = NoteCatalog.notesForLevel(DifficultyLevel.LEVEL_1_F3_G4_NATURAL)
        assertEquals(53, l1.minOf { it.midiNumber })
        assertEquals(67, l1.maxOf { it.midiNumber })
        assertTrue(l1.any { it.clef == Clef.BASS } && l1.any { it.clef == Clef.TREBLE })
        assertTrue(l1.all { it.accidental == Accidental.NATURAL })
        assertEquals(setOf(53, 55, 57, 59, 60, 62, 64, 65, 67), l1.map { it.midiNumber }.toSet())

        // Level 2: F3 (53) to G4 (67), mixing sharps (#) and flats (b)
        val l2 = NoteCatalog.notesForLevel(DifficultyLevel.LEVEL_2_F3_G4_ACCIDENTALS)
        assertEquals(53, l2.minOf { it.midiNumber })
        assertEquals(67, l2.maxOf { it.midiNumber })
        assertTrue(l2.any { it.clef == Clef.BASS && it.accidental == Accidental.SHARP })
        assertTrue(l2.any { it.clef == Clef.BASS && it.accidental == Accidental.FLAT })
        assertTrue(l2.any { it.clef == Clef.TREBLE && it.accidental == Accidental.SHARP })
        assertTrue(l2.any { it.clef == Clef.TREBLE && it.accidental == Accidental.FLAT })
        assertEquals((53..67).toSet(), l2.map { it.midiNumber }.toSet())

        // Level 3: C3 (48) to C5 (72), 2 full octaves mixing sharps (#) and flats (b)
        val l3 = NoteCatalog.notesForLevel(DifficultyLevel.LEVEL_3_C3_C5_ACCIDENTALS)
        assertEquals(48, l3.minOf { it.midiNumber })
        assertEquals(72, l3.maxOf { it.midiNumber })
        assertEquals((48..72).toSet(), l3.map { it.midiNumber }.toSet())
        assertTrue(l3.any { it.clef == Clef.BASS && it.accidental == Accidental.SHARP })
        assertTrue(l3.any { it.clef == Clef.BASS && it.accidental == Accidental.FLAT })
        assertTrue(l3.any { it.clef == Clef.TREBLE && it.accidental == Accidental.SHARP })
        assertTrue(l3.any { it.clef == Clef.TREBLE && it.accidental == Accidental.FLAT })

        // Verify clef assignment rules across all 3 levels:
        // - Notes below C4 (< 60) are strictly in Bass Clef
        // - Notes above C4 (> 60) are strictly in Treble Clef
        // - Middle C (C4, MIDI 60) is present in BOTH Bass Clef and Treble Clef!
        for (level in DifficultyLevel.entries) {
            val pool = NoteCatalog.notesForLevel(level)
            assertTrue(pool.filter { it.midiNumber < 60 }.all { it.clef == Clef.BASS })
            assertTrue(pool.filter { it.midiNumber > 60 }.all { it.clef == Clef.TREBLE })
            assertTrue(pool.any { it.midiNumber == 60 && it.clef == Clef.BASS })
            assertTrue(pool.any { it.midiNumber == 60 && it.clef == Clef.TREBLE })
        }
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
            difficulty = DifficultyLevel.LEVEL_1_F3_G4_NATURAL
        )
        assertEquals(100, award.basePoints)
        assertEquals(100, award.speedBonus)
        assertEquals(1.0f, award.multiplier, 0.001f)
        assertEquals(200, award.totalPoints)
        assertEquals(1, award.newStreak)
        assertEquals(1, award.christmasStarsEarned)
    }

    @Test
    fun accidentalLevelsAndFiveNoteStreaksAwardExtraChristmasStars() {
        val award = ScoreCalculator.calculateAward(
            reactionTimeMs = 1000L,
            currentStreak = 4,
            hadWrongAttemptOnCurrentNote = false,
            difficulty = DifficultyLevel.LEVEL_3_C3_C5_ACCIDENTALS
        )
        assertEquals(5, award.newStreak)
        // 1 base + 1 accidental-level bonus + 2 streak-of-5 bonus = 4 stars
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
