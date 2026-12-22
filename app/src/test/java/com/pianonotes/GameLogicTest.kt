package com.pianonotes

import com.pianonotes.game.NoteGenerator
import com.pianonotes.model.Accidental
import com.pianonotes.model.ChristmasRewards
import com.pianonotes.model.Clef
import com.pianonotes.model.DifficultyLevel
import com.pianonotes.model.GameMode
import com.pianonotes.model.NoteCatalog
import com.pianonotes.model.NoteNotationSystem
import com.pianonotes.model.ScoreCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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
    fun fastCleanHitAwardsFullBasePlusMaxSpeedBonus() {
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
    }

    @Test
    fun christmasTreeHas24ProgressiveStagesEndingWithSantaAndResetsAtZero() {
        assertEquals(24, ChristmasRewards.maxDecorations)
        assertEquals(0, ChristmasRewards.activeOrnaments(0).size)
        assertEquals(1, ChristmasRewards.activeOrnaments(1).size)
        assertEquals("red_bauble", ChristmasRewards.ornamentAddedAt(1)?.id)
        assertEquals("top_star", ChristmasRewards.ornamentAddedAt(12)?.id)
        assertEquals("gift_left", ChristmasRewards.ornamentAddedAt(13)?.id)
        assertEquals("santa_sleigh", ChristmasRewards.ornamentAddedAt(18)?.id)
        assertEquals("reindeer_rudolph", ChristmasRewards.ornamentAddedAt(22)?.id)
        assertEquals("santa_claus", ChristmasRewards.ornamentAddedAt(24)?.id)
        assertEquals(24, ChristmasRewards.activeOrnaments(24).size)
        assertEquals(24, ChristmasRewards.activeOrnaments(40).size)
        assertNull(ChristmasRewards.nextOrnament(24))

        assertEquals("Petit Flocon", ChristmasRewards.rankForBestDecorations(0).titleFr)
        assertEquals("Décorateur du Sapin", ChristmasRewards.rankForBestDecorations(12).titleFr)
        assertEquals("Virtuose du Père Noël", ChristmasRewards.rankForBestDecorations(24).titleFr)
    }

    @Test
    fun sceneProgressionIlluminatesSantaAt24IntensifiesGlowAfterwardsAndResetsOnMistake() {
        var decorations = 0
        var glowLevel = 0

        // Notes 1..23 advance decorations with santaGlowLevel = 0
        for (expected in 1..23) {
            val next = ChristmasRewards.advanceScene(decorations, glowLevel, isCorrect = true)
            assertEquals(expected, next.decorations)
            assertEquals(0, next.santaGlowLevel)
            assertEquals(ChristmasRewards.ornamentAddedAt(expected)?.id, next.addedOrnament?.id)
            decorations = next.decorations
            glowLevel = next.santaGlowLevel
        }

        // Note 24 unlocks Santa Claus illuminated (glowLevel = 0)
        val at24 = ChristmasRewards.advanceScene(decorations, glowLevel, isCorrect = true)
        assertEquals(24, at24.decorations)
        assertEquals(0, at24.santaGlowLevel)
        assertEquals("santa_claus", at24.addedOrnament?.id)
        decorations = at24.decorations
        glowLevel = at24.santaGlowLevel

        // Subsequent notes 25, 26, 27 keep decorations at 24 and intensify santaGlowLevel (1, 2, 3)
        for (expectedGlow in 1..3) {
            val extra = ChristmasRewards.advanceScene(decorations, glowLevel, isCorrect = true)
            assertEquals(24, extra.decorations)
            assertEquals(expectedGlow, extra.santaGlowLevel)
            assertNull(extra.addedOrnament)
            decorations = extra.decorations
            glowLevel = extra.santaGlowLevel
        }

        // Any wrong note resets both decorations and santaGlowLevel back to 0
        val reset = ChristmasRewards.advanceScene(decorations, glowLevel, isCorrect = false)
        assertEquals(0, reset.decorations)
        assertEquals(0, reset.santaGlowLevel)
        assertNull(reset.addedOrnament)
    }

    @Test
    fun germanNotationMapsNotesToCDEFGAHWithAnimalMascots() {
        val notes = NoteCatalog.trebleNaturalNotes
        val do4 = notes.first { it.id == "T_DO4" }
        val re4 = notes.first { it.id == "T_RE4" }
        val mi4 = notes.first { it.id == "T_MI4" }
        val fa4 = notes.first { it.id == "T_FA4" }
        val sol4 = notes.first { it.id == "T_SOL4" }
        val la4 = notes.first { it.id == "T_LA4" }
        val si4 = notes.first { it.id == "T_SI4" }

        assertEquals("C", do4.staffCaptionName(NoteNotationSystem.GERMAN))
        assertEquals("Clown", do4.germanMascot.animalName)
        assertEquals("D", re4.staffCaptionName(NoteNotationSystem.GERMAN))
        assertEquals("Dino", re4.germanMascot.animalName)
        assertEquals("E", mi4.staffCaptionName(NoteNotationSystem.GERMAN))
        assertEquals("Elefant", mi4.germanMascot.animalName)
        assertEquals("F", fa4.staffCaptionName(NoteNotationSystem.GERMAN))
        assertEquals("Frosch", fa4.germanMascot.animalName)
        assertEquals("G", sol4.staffCaptionName(NoteNotationSystem.GERMAN))
        assertEquals("Giraffe", sol4.germanMascot.animalName)
        assertEquals("A", la4.staffCaptionName(NoteNotationSystem.GERMAN))
        assertEquals("Affe", la4.germanMascot.animalName)
        assertEquals("H", si4.staffCaptionName(NoteNotationSystem.GERMAN))
        assertEquals("Hund", si4.germanMascot.animalName)

        assertEquals("Do", do4.staffCaptionName(NoteNotationSystem.FRENCH))
        assertEquals("Si", si4.staffCaptionName(NoteNotationSystem.FRENCH))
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

    @Test
    fun twoHandNoteGeneratorEnforcesHarmoniousIntervalsCleanSpellingAndCoverage() {
        val allowedSemitones = setOf(3, 4, 5, 7, 8, 9, 15, 16, 17, 20, 21)
        for (level in DifficultyLevel.entries) {
            val allPairs = com.pianonotes.game.TwoHandNoteGenerator.pairsForLevel(level)
            assertTrue("Level $level should produce valid harmonious pairs", allPairs.size >= 12)
            for (pair in allPairs) {
                assertEquals(Clef.BASS, pair.bassNote.clef)
                assertTrue("Bass note must be below C4", pair.bassNote.midiNumber < 60)
                assertEquals(Clef.TREBLE, pair.trebleNote.clef)
                assertTrue("Treble note must be >= C4", pair.trebleNote.midiNumber >= 60)

                val interval = pair.trebleNote.midiNumber - pair.bassNote.midiNumber
                assertTrue(
                    "Interval $interval (${pair.bassNote.id} + ${pair.trebleNote.id}) must be consonant",
                    interval in allowedSemitones
                )
                assertTrue(
                    "Must never mix sharp and flat across hands (${pair.bassNote.id} + ${pair.trebleNote.id})",
                    !(pair.bassNote.accidental == Accidental.SHARP && pair.trebleNote.accidental == Accidental.FLAT) &&
                        !(pair.bassNote.accidental == Accidental.FLAT && pair.trebleNote.accidental == Accidental.SHARP)
                )
            }

            // Every MIDI pitch in Bass (< C4) and Treble (>= C4) for this level must appear in at least one pair
            val levelNotes = NoteCatalog.notesForLevel(level)
            val expectedBassMidis = levelNotes.filter { it.clef == Clef.BASS && it.midiNumber < 60 }.map { it.midiNumber }.toSet()
            val expectedTrebleMidis = levelNotes.filter { it.clef == Clef.TREBLE && it.midiNumber >= 60 }.map { it.midiNumber }.toSet()
            assertEquals(expectedBassMidis, allPairs.map { it.bassNote.midiNumber }.toSet())
            assertEquals(expectedTrebleMidis, allPairs.map { it.trebleNote.midiNumber }.toSet())

            val generator = com.pianonotes.game.TwoHandNoteGenerator(Random(level.levelNumber * 31))
            generator.reset(level)
            var prevLeft: Int? = null
            var prevRight: Int? = null
            repeat(40) {
                val next = generator.nextPair()
                if (prevLeft != null && prevRight != null) {
                    assertTrue(
                        "Should not repeat identical pair twice in a row on $level",
                        next.bassNote.midiNumber != prevLeft || next.trebleNote.midiNumber != prevRight
                    )
                }
                prevLeft = next.bassNote.midiNumber
                prevRight = next.trebleNote.midiNumber
            }
        }

        // Level 1 must contain exactly the 12 classical consonant pairs (no tritone Si3+Fa4 or 7ths)
        val level1Pairs = com.pianonotes.game.TwoHandNoteGenerator.pairsForLevel(DifficultyLevel.LEVEL_1_F3_G4_NATURAL)
        assertEquals(12, level1Pairs.size)
        assertTrue(level1Pairs.none { it.bassNote.id == "B_SI3" && it.trebleNote.id == "T_FA4" })
        assertTrue(level1Pairs.none { it.bassNote.id == "B_FA3" && it.trebleNote.id == "T_MI4" })

        // Level 2 must reject visually awkward enharmonic intervals (e.g. Fa#3 + Reb4, Lab3 + Mi4, Sol#3 + Fa4)
        // while keeping orthographically clean ones (e.g. Fa#3 + Do#4, Solb3 + Reb4, Sol#3 + Mi4)
        val level2Pairs = com.pianonotes.game.TwoHandNoteGenerator.pairsForLevel(DifficultyLevel.LEVEL_2_F3_G4_ACCIDENTALS)
        assertTrue(level2Pairs.none { it.bassNote.id == "B_FA3_SHARP" && it.trebleNote.id == "T_RE4_FLAT" })
        assertTrue(level2Pairs.none { it.bassNote.id == "B_LA3_FLAT" && it.trebleNote.id == "T_MI4" })
        assertTrue(level2Pairs.none { it.bassNote.id == "B_SOL3_SHARP" && it.trebleNote.id == "T_FA4" })
        assertTrue(level2Pairs.any { it.bassNote.id == "B_FA3_SHARP" && it.trebleNote.id == "T_DO4_SHARP" })
        assertTrue(level2Pairs.any { it.bassNote.id == "B_SOL3_FLAT" && it.trebleNote.id == "T_RE4_FLAT" })
        assertTrue(level2Pairs.any { it.bassNote.id == "B_SOL3_SHARP" && it.trebleNote.id == "T_MI4" })
    }

    @Test
    fun starsCalculationSupportsTwoHandsMode() {
        assertEquals(
            3,
            ScoreCalculator.calculateStars(
                mode = GameMode.TWO_HANDS,
                totalScore = 2400,
                correctCount = 12,
                accuracyPercent = 88,
                averageReactionMs = 2400L
            )
        )
        assertEquals(
            2,
            ScoreCalculator.calculateStars(
                mode = GameMode.TWO_HANDS,
                totalScore = 900,
                correctCount = 6,
                accuracyPercent = 70,
                averageReactionMs = 3500L
            )
        )
        assertEquals(
            1,
            ScoreCalculator.calculateStars(
                mode = GameMode.TWO_HANDS,
                totalScore = 200,
                correctCount = 1,
                accuracyPercent = 50,
                averageReactionMs = 5000L
            )
        )
    }

    @Test
    fun formatsInstalledAppVersionWithAndWithoutCommitSha() {
        assertEquals(
            "Version 0.3.1 (7) • d7a56b0",
            com.pianonotes.ui.components.formatInstalledVersion("0.3.1", 7L, "d7a56b0")
        )
        assertEquals(
            "Version 0.3.1 (7)",
            com.pianonotes.ui.components.formatInstalledVersion("0.3.1", 7L, "")
        )
        assertEquals(
            "Version ?",
            com.pianonotes.ui.components.formatInstalledVersion(null, null, "")
        )
    }
}
