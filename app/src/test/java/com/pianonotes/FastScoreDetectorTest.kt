package com.pianonotes

import com.pianonotes.audio.FastScoreDetector
import com.pianonotes.audio.FastScoreOutcome
import com.pianonotes.audio.ScoreTargetSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class FastScoreDetectorTest {

    private val sampleRate = 44100
    private val bufSize = 4096

    @Test
    fun tracksBriskFrereJacquesEighthNoteRunOverHeldBassNote() {
        val detector = FastScoreDetector(sampleRate = sampleRate)
        var nowMs = 1000L

        // Measure 5 of Frère Jacques:
        // Step 0: Sol3 (55) + Sol4 (67)
        // Step 1: La4 (69)  (while Sol3 + Sol4 still ring!)
        // Step 2: Sol4 (67) (while Sol3 + La4 still ring!)
        // Step 3: Fa4 (65)  (while Sol3 + Sol4 still ring!)

        // Step 0: Sol3 + Sol4
        detector.armStep(
            current = ScoreTargetSpec(leftMidi = 55, rightMidi = 67),
            next = ScoreTargetSpec(rightMidi = 69),
            recentlyRingingMidis = emptySet(),
            nowMs = nowMs
        )
        val step0Buf = synthesizeChord(listOf(55 to 0.22f, 67 to 0.24f))
        var outcome = FastScoreOutcome.NONE
        for (i in 0 until 4) {
            nowMs += 12L
            outcome = detector.processBuffer(step0Buf, rms2048(step0Buf), nowMs, rmsThreshold = 0.025f).outcome
            if (outcome != FastScoreOutcome.NONE) break
        }
        assertEquals("Step 0 (Sol3+Sol4) should confirm briskly", FastScoreOutcome.CURRENT_CONFIRMED, outcome)

        // Step 1: La4 (69) while Sol3 (55) & Sol4 (67) are still ringing legato!
        detector.armStep(
            current = ScoreTargetSpec(rightMidi = 69),
            next = ScoreTargetSpec(rightMidi = 67),
            recentlyRingingMidis = setOf(55, 67),
            nowMs = nowMs
        )
        val step1Buf = synthesizeChord(listOf(55 to 0.12f, 67 to 0.10f, 69 to 0.25f))
        val step1Start = nowMs
        outcome = FastScoreOutcome.NONE
        for (i in 0 until 4) {
            nowMs += 12L
            outcome = detector.processBuffer(step1Buf, rms2048(step1Buf), nowMs, rmsThreshold = 0.025f).outcome
            if (outcome != FastScoreOutcome.NONE) break
        }
        assertEquals("Step 1 (La4 eighth note) should confirm immediately over legato Sol3+Sol4", FastScoreOutcome.CURRENT_CONFIRMED, outcome)
        assertTrue("Expected latency <= 30 ms on new eighth note, was ${nowMs - step1Start} ms", (nowMs - step1Start) <= 30L)

        // Step 2: returning Sol4 (67) while Sol3 (55) & La4 (69) still ring!
        detector.armStep(
            current = ScoreTargetSpec(rightMidi = 67),
            next = ScoreTargetSpec(rightMidi = 65),
            recentlyRingingMidis = setOf(55, 69, 67),
            nowMs = nowMs
        )
        // Brief 70 ms window while previous La4 + faint Sol4 decay before fresh Sol4 strike
        val beforeReturnSol4 = synthesizeChord(listOf(55 to 0.10f, 69 to 0.16f, 67 to 0.05f))
        repeat(7) {
            nowMs += 12L
            val r = detector.processBuffer(beforeReturnSol4, rms2048(beforeReturnSol4), nowMs, rmsThreshold = 0.025f)
            assertEquals("Lingering audio must not prematurely confirm returning Sol4", FastScoreOutcome.NONE, r.outcome)
        }
        // Now fresh Sol4 hammer strike!
        val returnSol4Buf = synthesizeChord(listOf(55 to 0.08f, 69 to 0.08f, 67 to 0.25f))
        outcome = FastScoreOutcome.NONE
        for (i in 0 until 4) {
            nowMs += 12L
            outcome = detector.processBuffer(returnSol4Buf, rms2048(returnSol4Buf), nowMs, rmsThreshold = 0.025f).outcome
            if (outcome != FastScoreOutcome.NONE) break
        }
        assertEquals("Step 2 (returning Sol4 eighth note) should confirm cleanly", FastScoreOutcome.CURRENT_CONFIRMED, outcome)

        // Step 3: Fa4 (65) right after Sol4 (67)
        detector.armStep(
            current = ScoreTargetSpec(rightMidi = 65),
            next = ScoreTargetSpec(rightMidi = 64),
            recentlyRingingMidis = setOf(55, 67, 69),
            nowMs = nowMs
        )
        val step3Buf = synthesizeChord(listOf(55 to 0.08f, 67 to 0.10f, 65 to 0.25f))
        outcome = FastScoreOutcome.NONE
        for (i in 0 until 4) {
            nowMs += 12L
            outcome = detector.processBuffer(step3Buf, rms2048(step3Buf), nowMs, rmsThreshold = 0.025f).outcome
            if (outcome != FastScoreOutcome.NONE) break
        }
        assertEquals("Step 3 (Fa4 eighth note) should confirm immediately", FastScoreOutcome.CURRENT_CONFIRMED, outcome)
    }

    @Test
    fun lookaheadRecoversWhenChildSkipsANoteWithoutFalseSkipOnLingeringSustain() {
        val detector = FastScoreDetector(sampleRate = sampleRate)
        var nowMs = 2000L

        // Previous note was Sol4 (67); current is La4 (69); next (+1) is Fa4 (65)
        detector.armStep(
            current = ScoreTargetSpec(rightMidi = 69),
            next = ScoreTargetSpec(rightMidi = 65),
            recentlyRingingMidis = setOf(67),
            nowMs = nowMs
        )

        // 1. Lingering Sol4 for 120 ms must NEVER trigger either CURRENT or LOOKAHEAD
        val lingeringSol4 = synthesizeChord(listOf(67 to 0.15f))
        repeat(10) {
            nowMs += 12L
            val r = detector.processBuffer(lingeringSol4, rms2048(lingeringSol4), nowMs, rmsThreshold = 0.025f)
            assertEquals(FastScoreOutcome.NONE, r.outcome)
        }

        // 2. Child skips La4 and cleanly plays the next step Fa4 (65) -> triggers LOOKAHEAD_CONFIRMED!
        val fa4Buf = synthesizeChord(listOf(65 to 0.25f))
        var outcome = FastScoreOutcome.NONE
        repeat(5) {
            nowMs += 12L
            outcome = detector.processBuffer(fa4Buf, rms2048(fa4Buf), nowMs, rmsThreshold = 0.025f).outcome
            if (outcome != FastScoreOutcome.NONE) return@repeat
        }
        assertEquals("Playing next note cleanly should recover via LOOKAHEAD_CONFIRMED", FastScoreOutcome.LOOKAHEAD_CONFIRMED, outcome)
    }

    @Test
    fun lazyWrongNoteHintStaysSilentDuringFastPlayingAndTriggersWhenStuck() {
        val detector = FastScoreDetector(sampleRate = sampleRate)
        var nowMs = 3000L

        detector.armStep(
            current = ScoreTargetSpec(rightMidi = 64), // Mi4
            next = ScoreTargetSpec(rightMidi = 67),    // Sol4
            recentlyRingingMidis = emptySet(),
            nowMs = nowMs
        )

        // Play wrong note Si4 (71) briefly (< 650 ms) -> no wrong note yet
        val wrongSi4 = synthesizeChord(listOf(71 to 0.26f))
        repeat(20) {
            nowMs += 15L
            val r = detector.processBuffer(wrongSi4, rms2048(wrongSi4), nowMs, rmsThreshold = 0.025f)
            assertEquals(FastScoreOutcome.NONE, r.outcome)
            assertNull("Wrong hint should stay dormant before 650 ms", r.wrongDetectedNote)
        }

        // Keep playing wrong note Si4 past 650 ms -> gentle hint triggers with Si4 (71)
        var wrongMidi: Int? = null
        repeat(40) {
            nowMs += 15L
            val r = detector.processBuffer(wrongSi4, rms2048(wrongSi4), nowMs, rmsThreshold = 0.025f)
            if (r.wrongDetectedNote != null) {
                wrongMidi = r.wrongDetectedNote.midiNumber
            }
        }
        assertNotNull("Expected gentle wrong-note hint after being stuck > 650 ms", wrongMidi)
        assertEquals(71, wrongMidi)
    }

    private fun synthesizeChord(notes: List<Pair<Int, Float>>): FloatArray {
        val out = FloatArray(bufSize)
        for ((midi, amp) in notes) {
            val f0 = midiToFreq(midi).toDouble()
            val weights = if (f0 < 210.0) {
                doubleArrayOf(0.55, 1.00, 0.72, 0.38)
            } else {
                doubleArrayOf(1.00, 0.52, 0.28, 0.14)
            }
            for (i in 0 until bufSize) {
                val t = i.toDouble() / sampleRate
                var s = 0.0
                for (h in weights.indices) {
                    s += weights[h] * sin(2.0 * PI * f0 * (h + 1) * t)
                }
                out[i] += (s * amp).toFloat()
            }
        }
        return out
    }

    private fun rms2048(buf: FloatArray): Float {
        val start = buf.size - 2048
        var sum = 0.0
        for (i in start until buf.size) {
            sum += buf[i] * buf[i]
        }
        return sqrt(sum / 2048.0).toFloat()
    }

    private fun midiToFreq(midi: Int): Float =
        (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()
}
