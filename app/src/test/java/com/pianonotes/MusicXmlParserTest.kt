package com.pianonotes

import com.pianonotes.model.Accidental
import com.pianonotes.model.Clef
import com.pianonotes.model.DisplayedAccidental
import com.pianonotes.model.NoteDurationType
import com.pianonotes.model.StaffNoteFactory
import com.pianonotes.score.BuiltInScores
import com.pianonotes.score.MusicXmlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MusicXmlParserTest {

    @Test
    fun builtInScoresAllParseCleanlyWith8MeasuresAndTwoHands() {
        val pieces = BuiltInScores.allPieces
        assertEquals(3, pieces.size)
        for (piece in pieces) {
            assertTrue("Built-in piece should be flagged isBuiltIn", piece.isBuiltIn)
            assertEquals("Expected 8 measures in ${piece.title}", 8, piece.totalMeasures)
            assertTrue("Expected two hands in ${piece.title}", piece.hasTwoHands)
            assertTrue("Expected playable steps in ${piece.title}", piece.totalPlayableSteps >= 20)
            assertTrue("Built-in scores should have zero import warnings", piece.importWarnings.isEmpty())
            // Verify playable indices are strictly sequential 0..N-1
            piece.playableSteps.forEachIndexed { idx, step ->
                assertEquals(idx, step.playableIndex)
            }
        }
    }

    @Test
    fun parsesCompressedMxlArchiveViaContainerXml() {
        val sampleXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <score-partwise version="3.1">
              <work><work-title>Comptine MXL</work-title></work>
              <part-list><score-part id="P1"><part-name>Piano</part-name></score-part></part-list>
              <part id="P1">
                <measure number="1">
                  <attributes>
                    <divisions>1</divisions>
                    <key><fifths>0</fifths></key>
                    <time><beats>4</beats><beat-type>4</beat-type></time>
                    <staves>2</staves>
                  </attributes>
                  <note><pitch><step>C</step><octave>4</octave></pitch><duration>2</duration><type>half</type><staff>1</staff></note>
                  <note><pitch><step>E</step><octave>4</octave></pitch><duration>2</duration><type>half</type><staff>1</staff></note>
                  <backup><duration>4</duration></backup>
                  <note><pitch><step>C</step><octave>3</octave></pitch><duration>4</duration><type>whole</type><staff>2</staff></note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val containerXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <container>
              <rootfiles>
                <rootfile full-path="score.musicxml" media-type="application/vnd.recordare.musicxml+xml"/>
              </rootfiles>
            </container>
        """.trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("META-INF/container.xml"))
            zos.write(containerXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("score.musicxml"))
            zos.write(sampleXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val piece = MusicXmlParser.parse(ByteArrayInputStream(baos.toByteArray()), fallbackTitle = "Fallback")
        assertEquals("Comptine MXL", piece.title)
        assertEquals(1, piece.totalMeasures)
        assertEquals(2, piece.totalPlayableSteps)
        // Step 0: simultaneous C3 + C4
        val step0 = piece.playableSteps[0]
        assertEquals(48, step0.bassAttackNote?.midiNumber)
        assertEquals(60, step0.trebleAttackNote?.midiNumber)
        assertTrue(step0.isTwoHandAttack)
        // Step 1: E4 right hand alone (C3 is held as a whole note)
        val step1 = piece.playableSteps[1]
        assertNull(step1.bassAttackNote)
        assertEquals(64, step1.trebleAttackNote?.midiNumber)
    }

    @Test
    fun handlesKeySignatureAccidentalsRestsTiesAndSameHandChordSimplification() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <score-partwise version="3.1">
              <work><work-title>Test Sol Majeur</work-title></work>
              <part-list><score-part id="P1"><part-name>Piano</part-name></score-part></part-list>
              <part id="P1">
                <measure number="1">
                  <attributes>
                    <divisions>2</divisions>
                    <key><fifths>1</fifths></key>
                    <time><beats>4</beats><beat-type>4</beat-type></time>
                    <staves>2</staves>
                  </attributes>
                  <!-- F#4 is in key signature (G major) -> DisplayedAccidental.NONE, MIDI 66 -->
                  <note><pitch><step>F</step><alter>1</alter><octave>4</octave></pitch><duration>2</duration><type>quarter</type><staff>1</staff></note>
                  <!-- F4 natural overrides key signature -> DisplayedAccidental.NATURAL, MIDI 65 -->
                  <note><pitch><step>F</step><octave>4</octave></pitch><duration>2</duration><type>quarter</type><staff>1</staff><tie type="start"/></note>
                  <!-- Tied continuation -> displayed, NOT playable attack -->
                  <note><pitch><step>F</step><octave>4</octave></pitch><duration>2</duration><type>quarter</type><staff>1</staff><tie type="stop"/></note>
                  <!-- Rest -> displayed, NOT playable attack -->
                  <note><rest/><duration>2</duration><type>quarter</type><staff>1</staff></note>
                  <backup><duration>8</duration></backup>
                  <!-- Same-hand chord in Bass (G3 + B3) -> simplifies to lowest note G3 with warning -->
                  <note><pitch><step>G</step><octave>3</octave></pitch><duration>4</duration><type>half</type><staff>2</staff></note>
                  <note><chord/><pitch><step>B</step><octave>3</octave></pitch><duration>4</duration><type>half</type><staff>2</staff></note>
                  <note><rest/><duration>4</duration><type>half</type><staff>2</staff></note>
                </measure>
              </part>
            </score-partwise>
        """.trimIndent()

        val piece = MusicXmlParser.parseXmlString(xml)
        assertEquals(1, piece.keySignatureFifths)
        assertTrue("Expected chord simplification warning", piece.importWarnings.isNotEmpty())

        val steps = piece.measures.first().steps
        assertEquals(4, steps.size)

        // Tick 0: F#4 (in key signature -> no redundant accidental) + G3 (simplified chord)
        assertEquals(66, steps[0].trebleAttackNote?.midiNumber)
        assertEquals(DisplayedAccidental.NONE, steps[0].treble?.displayedAccidental)
        assertEquals(55, steps[0].bassAttackNote?.midiNumber)

        // Tick 2: F4 natural -> explicit natural sign
        assertEquals(65, steps[1].trebleAttackNote?.midiNumber)
        assertEquals(DisplayedAccidental.NATURAL, steps[1].treble?.displayedAccidental)

        // Tick 4: Tied continuation (not an attack) + Bass rest -> NOT playable!
        assertFalse(steps[2].isPlayable)
        assertNull(steps[2].playableIndex)
        assertTrue(steps[2].treble?.isTiedContinuation == true)
        assertTrue(steps[2].bass?.isRest == true)

        // Tick 6: Treble rest -> NOT playable!
        assertFalse(steps[3].isPlayable)
        assertEquals(2, piece.totalPlayableSteps)
    }

    @Test
    fun staffNoteFactoryMatchesCatalogMidiAndStaffSteps() {
        val c3 = StaffNoteFactory.fromMusicXml("C", 0, 3, Clef.BASS)
        assertEquals(48, c3.midiNumber)
        assertEquals(3, c3.staffStep)

        val f3 = StaffNoteFactory.fromMusicXml("F", 0, 3, Clef.BASS)
        assertEquals(53, f3.midiNumber)
        assertEquals(6, f3.staffStep)

        val c4Bass = StaffNoteFactory.fromMusicXml("C", 0, 4, Clef.BASS)
        assertEquals(60, c4Bass.midiNumber)
        assertEquals(10, c4Bass.staffStep)

        val c4Treble = StaffNoteFactory.fromMusicXml("C", 0, 4, Clef.TREBLE)
        assertEquals(60, c4Treble.midiNumber)
        assertEquals(-2, c4Treble.staffStep)

        val fSharp4 = StaffNoteFactory.fromMusicXml("F", 1, 4, Clef.TREBLE)
        assertEquals(66, fSharp4.midiNumber)
        assertEquals(Accidental.SHARP, fSharp4.accidental)
        assertEquals(1, fSharp4.staffStep)
        assertNotNull(NoteDurationType.fromMusicXmlType("eighth", 1, 2))
    }
}
