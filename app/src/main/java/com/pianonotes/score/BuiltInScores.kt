package com.pianonotes.score

import com.pianonotes.model.ScorePiece

/**
 * Three child-friendly built-in pieces encoded as authentic MusicXML and parsed through
 * [MusicXmlParser] so the child can test the Sheet Music mode immediately without importing a file.
 */
object BuiltInScores {

    val allPieces: List<ScorePiece> by lazy {
        listOf(
            MusicXmlParser.parseXmlString(
                xml = AU_CLAIR_DE_LA_LUNE_XML,
                fallbackTitle = "Au clair de la lune",
                subtitle = "Très facile • 8 mesures (Do majeur)",
                id = "builtin_au_clair_de_la_lune",
                isBuiltIn = true
            ),
            MusicXmlParser.parseXmlString(
                xml = FRERE_JACQUES_XML,
                fallbackTitle = "Frère Jacques",
                subtitle = "Facile • 8 mesures (avec croches)",
                id = "builtin_frere_jacques",
                isBuiltIn = true
            ),
            MusicXmlParser.parseXmlString(
                xml = VIVE_LE_VENT_XML,
                fallbackTitle = "Vive le vent (Jingle Bells)",
                subtitle = "Noël • 8 mesures (2 mains)",
                id = "builtin_vive_le_vent",
                isBuiltIn = true
            )
        )
    }

    // Helper for generating concise, valid MusicXML measures (divisions = 2 -> quarter=2, half=4, whole=8, eighth=1)
    private fun wrapPianoScore(title: String, composer: String, measuresXml: String): String = """
        |<?xml version="1.0" encoding="UTF-8"?>
        |<score-partwise version="3.1">
        |  <work><work-title>$title</work-title></work>
        |  <identification><creator type="composer">$composer</creator></identification>
        |  <part-list>
        |    <score-part id="P1"><part-name>Piano</part-name></score-part>
        |  </part-list>
        |  <part id="P1">
        |$measuresXml
        |  </part>
        |</score-partwise>
    """.trimMargin()

    private fun n(
        step: String,
        octave: Int,
        duration: Int,
        type: String,
        staff: Int,
        dotted: Boolean = false
    ): String {
        val dotTag = if (dotted) "<dot/>" else ""
        return "<note><pitch><step>$step</step><octave>$octave</octave></pitch><duration>$duration</duration><type>$type</type>$dotTag<staff>$staff</staff></note>"
    }

    private fun r(duration: Int, type: String, staff: Int): String =
        "<note><rest/><duration>$duration</duration><type>$type</type><staff>$staff</staff></note>"

    private val FIRST_MEASURE_ATTRS = """
        <attributes>
          <divisions>2</divisions>
          <key><fifths>0</fifths></key>
          <time><beats>4</beats><beat-type>4</beat-type></time>
          <staves>2</staves>
          <clef number="1"><sign>G</sign><line>2</line></clef>
          <clef number="2"><sign>F</sign><line>4</line></clef>
        </attributes>
    """.trimIndent()

    private fun measure(num: Int, treble: String, bass: String): String = """
        <measure number="$num">
          ${if (num == 1) FIRST_MEASURE_ATTRS else ""}
          $treble
          <backup><duration>8</duration></backup>
          $bass
        </measure>
    """.trimIndent()

    /**
     * Au clair de la lune (8 mesures, 4/4, Do majeur):
     * Gentle left-hand whole/half accompaniment under the classic melody.
     */
    private val AU_CLAIR_DE_LA_LUNE_XML: String = wrapPianoScore(
        title = "Au clair de la lune",
        composer = "Comptine traditionnelle",
        measuresXml = listOf(
            measure(
                1,
                n("C", 4, 2, "quarter", 1) + n("C", 4, 2, "quarter", 1) + n("C", 4, 2, "quarter", 1) + n("D", 4, 2, "quarter", 1),
                n("E", 3, 8, "whole", 2)
            ),
            measure(
                2,
                n("E", 4, 4, "half", 1) + n("D", 4, 4, "half", 1),
                n("G", 3, 4, "half", 2) + n("G", 3, 4, "half", 2)
            ),
            measure(
                3,
                n("C", 4, 2, "quarter", 1) + n("E", 4, 2, "quarter", 1) + n("D", 4, 2, "quarter", 1) + n("D", 4, 2, "quarter", 1),
                n("E", 3, 4, "half", 2) + n("G", 3, 4, "half", 2)
            ),
            measure(
                4,
                n("C", 4, 8, "whole", 1),
                n("E", 3, 8, "whole", 2)
            ),
            measure(
                5,
                n("C", 4, 2, "quarter", 1) + n("C", 4, 2, "quarter", 1) + n("C", 4, 2, "quarter", 1) + n("D", 4, 2, "quarter", 1),
                n("C", 3, 8, "whole", 2)
            ),
            measure(
                6,
                n("E", 4, 4, "half", 1) + n("D", 4, 4, "half", 1),
                n("G", 3, 8, "whole", 2)
            ),
            measure(
                7,
                n("C", 4, 2, "quarter", 1) + n("E", 4, 2, "quarter", 1) + n("D", 4, 2, "quarter", 1) + n("D", 4, 2, "quarter", 1),
                n("E", 3, 4, "half", 2) + n("G", 3, 4, "half", 2)
            ),
            measure(
                8,
                n("C", 4, 8, "whole", 1),
                n("C", 3, 8, "whole", 2)
            )
        ).joinToString("\n")
    )

    /**
     * Frère Jacques (8 mesures, 4/4, Do majeur):
     * Mixes quarters, halves, eighths, and hand-to-hand alternation at the finale ("Ding Dang Dong").
     */
    private val FRERE_JACQUES_XML: String = wrapPianoScore(
        title = "Frère Jacques",
        composer = "Comptine traditionnelle",
        measuresXml = listOf(
            measure(
                1,
                n("C", 4, 2, "quarter", 1) + n("D", 4, 2, "quarter", 1) + n("E", 4, 2, "quarter", 1) + n("C", 4, 2, "quarter", 1),
                n("E", 3, 4, "half", 2) + n("G", 3, 4, "half", 2)
            ),
            measure(
                2,
                n("C", 4, 2, "quarter", 1) + n("D", 4, 2, "quarter", 1) + n("E", 4, 2, "quarter", 1) + n("C", 4, 2, "quarter", 1),
                n("E", 3, 4, "half", 2) + n("G", 3, 4, "half", 2)
            ),
            measure(
                3,
                n("E", 4, 2, "quarter", 1) + n("F", 4, 2, "quarter", 1) + n("G", 4, 4, "half", 1),
                n("C", 3, 4, "half", 2) + n("E", 3, 4, "half", 2)
            ),
            measure(
                4,
                n("E", 4, 2, "quarter", 1) + n("F", 4, 2, "quarter", 1) + n("G", 4, 4, "half", 1),
                n("C", 3, 4, "half", 2) + n("E", 3, 4, "half", 2)
            ),
            measure(
                5,
                n("G", 4, 1, "eighth", 1) + n("A", 4, 1, "eighth", 1) + n("G", 4, 1, "eighth", 1) + n("F", 4, 1, "eighth", 1) +
                    n("E", 4, 2, "quarter", 1) + n("C", 4, 2, "quarter", 1),
                n("G", 3, 4, "half", 2) + n("E", 3, 4, "half", 2)
            ),
            measure(
                6,
                n("G", 4, 1, "eighth", 1) + n("A", 4, 1, "eighth", 1) + n("G", 4, 1, "eighth", 1) + n("F", 4, 1, "eighth", 1) +
                    n("E", 4, 2, "quarter", 1) + n("C", 4, 2, "quarter", 1),
                n("G", 3, 4, "half", 2) + n("E", 3, 4, "half", 2)
            ),
            measure(
                7,
                n("C", 4, 2, "quarter", 1) + r(2, "quarter", 1) + n("C", 4, 4, "half", 1),
                r(2, "quarter", 2) + n("G", 3, 2, "quarter", 2) + n("E", 3, 4, "half", 2)
            ),
            measure(
                8,
                n("C", 4, 2, "quarter", 1) + r(2, "quarter", 1) + n("C", 4, 4, "half", 1),
                r(2, "quarter", 2) + n("G", 3, 2, "quarter", 2) + n("C", 3, 4, "half", 2)
            )
        ).joinToString("\n")
    )

    /**
     * Vive le vent / Jingle Bells (8-measure chorus, 4/4, C major):
     * Festive two-hand arrangement with dotted quarters and clean harmonies.
     */
    private val VIVE_LE_VENT_XML: String = wrapPianoScore(
        title = "Vive le vent (Jingle Bells)",
        composer = "James Lord Pierpont",
        measuresXml = listOf(
            measure(
                1,
                n("E", 4, 2, "quarter", 1) + n("E", 4, 2, "quarter", 1) + n("E", 4, 4, "half", 1),
                n("C", 3, 8, "whole", 2)
            ),
            measure(
                2,
                n("E", 4, 2, "quarter", 1) + n("E", 4, 2, "quarter", 1) + n("E", 4, 4, "half", 1),
                n("G", 3, 8, "whole", 2)
            ),
            measure(
                3,
                n("E", 4, 2, "quarter", 1) + n("G", 4, 2, "quarter", 1) + n("C", 4, 3, "quarter", 1, dotted = true) + n("D", 4, 1, "eighth", 1),
                n("C", 3, 4, "half", 2) + n("G", 3, 4, "half", 2)
            ),
            measure(
                4,
                n("E", 4, 8, "whole", 1),
                n("C", 3, 8, "whole", 2)
            ),
            measure(
                5,
                n("F", 4, 2, "quarter", 1) + n("F", 4, 2, "quarter", 1) + n("F", 4, 3, "quarter", 1, dotted = true) + n("F", 4, 1, "eighth", 1),
                n("F", 3, 4, "half", 2) + n("A", 3, 4, "half", 2)
            ),
            measure(
                6,
                n("F", 4, 2, "quarter", 1) + n("E", 4, 2, "quarter", 1) + n("E", 4, 2, "quarter", 1) + n("E", 4, 2, "quarter", 1),
                n("A", 3, 4, "half", 2) + n("G", 3, 4, "half", 2)
            ),
            measure(
                7,
                n("G", 4, 2, "quarter", 1) + n("G", 4, 2, "quarter", 1) + n("F", 4, 2, "quarter", 1) + n("D", 4, 2, "quarter", 1),
                n("G", 3, 8, "whole", 2)
            ),
            measure(
                8,
                n("C", 4, 8, "whole", 1),
                n("E", 3, 8, "whole", 2)
            )
        ).joinToString("\n")
    )
}
