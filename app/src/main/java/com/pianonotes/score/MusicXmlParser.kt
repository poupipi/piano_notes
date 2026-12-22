package com.pianonotes.score

import com.pianonotes.model.Clef
import com.pianonotes.model.DisplayedAccidental
import com.pianonotes.model.NoteDurationType
import com.pianonotes.model.ScoreMeasure
import com.pianonotes.model.ScoreNoteEvent
import com.pianonotes.model.ScorePiece
import com.pianonotes.model.ScoreStep
import com.pianonotes.model.StaffNoteFactory
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Pure-Kotlin/JVM MusicXML parser supporting `.musicxml`, `.xml`, and compressed `.mxl` archives.
 *
 * Converts a simple piano score (1 or 2 staves, or 2 separate single-staff parts) into a
 * chronological sequence of [ScoreMeasure]s and [ScoreStep]s aligned across Treble and Bass clefs.
 */
object MusicXmlParser {

    fun parse(
        inputStream: InputStream,
        fallbackTitle: String = "Partition importée",
        subtitle: String = "",
        id: String = "score_${UUID.randomUUID().toString().take(8)}",
        isBuiltIn: Boolean = false
    ): ScorePiece {
        val rawBytes = inputStream.readBytes()
        if (rawBytes.isEmpty()) {
            throw IllegalArgumentException("Le fichier de partition est vide.")
        }
        val xmlBytes = if (isZipArchive(rawBytes)) {
            extractMusicXmlFromMxl(rawBytes)
        } else {
            rawBytes
        }
        return parseXmlBytes(
            xmlBytes = xmlBytes,
            fallbackTitle = fallbackTitle,
            subtitle = subtitle,
            id = id,
            isBuiltIn = isBuiltIn
        )
    }

    fun parseXmlString(
        xml: String,
        fallbackTitle: String = "Partition",
        subtitle: String = "",
        id: String = "score_${UUID.randomUUID().toString().take(8)}",
        isBuiltIn: Boolean = false
    ): ScorePiece = parseXmlBytes(
        xmlBytes = xml.toByteArray(Charsets.UTF_8),
        fallbackTitle = fallbackTitle,
        subtitle = subtitle,
        id = id,
        isBuiltIn = isBuiltIn
    )

    private fun parseXmlBytes(
        xmlBytes: ByteArray,
        fallbackTitle: String,
        subtitle: String,
        id: String,
        isBuiltIn: Boolean
    ): ScorePiece {
        val doc = try {
            newSecureDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        } catch (e: Exception) {
            throw IllegalArgumentException("Impossible de lire le fichier MusicXML : format XML invalide.", e)
        }
        val root = doc.documentElement
            ?: throw IllegalArgumentException("Document MusicXML vide.")

        if (root.tagName != "score-partwise" && !root.tagName.endsWith(":score-partwise")) {
            throw IllegalArgumentException(
                "Format MusicXML non supporté (${root.tagName}). Exportez en « MusicXML (partwise) » depuis MuseScore ou Flat.io."
            )
        }

        val title = extractTitle(root) ?: fallbackTitle
        val composer = extractComposer(root)
        val parts = childElements(root, "part")
        if (parts.isEmpty()) {
            throw IllegalArgumentException("Aucune portée trouvée dans la partition MusicXML.")
        }

        val warnings = linkedSetOf<String>()

        // Detect whether the score is a single grand-staff part (standard Piano MusicXML)
        // or two separate 1-staff parts (e.g. Right Hand + Left Hand exported as 2 parts).
        val firstPartHasTwoStaves = partUsesMultipleStaves(parts.first())
        val parsed = if (firstPartHasTwoStaves || parts.size == 1) {
            parseSingleGrandStaffPart(parts.first(), warnings)
        } else {
            parseTwoSingleStaffParts(parts[0], parts[1], warnings)
        }

        val totalPlayable = parsed.measures.sumOf { measure -> measure.steps.count { it.isPlayable } }
        if (totalPlayable == 0) {
            throw IllegalArgumentException("Cette partition ne contient aucune note jouable.")
        }

        val effectiveSubtitle = subtitle.ifBlank {
            if (composer.isNotBlank()) composer else "${parsed.measures.size} mesures"
        }

        return ScorePiece(
            id = id,
            title = title,
            subtitle = effectiveSubtitle,
            composer = composer,
            keySignatureFifths = parsed.keySignatureFifths,
            timeNumerator = parsed.timeNumerator,
            timeDenominator = parsed.timeDenominator,
            measures = parsed.measures,
            isBuiltIn = isBuiltIn,
            importWarnings = warnings.toList()
        )
    }

    private data class ParsedScoreBody(
        val keySignatureFifths: Int,
        val timeNumerator: Int,
        val timeDenominator: Int,
        val measures: List<ScoreMeasure>
    )

    private fun parseSingleGrandStaffPart(
        partElement: Element,
        warnings: MutableSet<String>
    ): ParsedScoreBody {
        val measureElements = childElements(partElement, "measure")
        var divisions = 1
        var keyFifths = 0
        var firstKeyFifths: Int? = null
        var timeNumerator = 4
        var timeDenominator = 4
        var firstTimeCaptured = false

        val staffClefs = mutableMapOf(
            1 to Clef.TREBLE,
            2 to Clef.BASS
        )

        val measures = mutableListOf<ScoreMeasure>()
        var nextPlayableIndex = 0

        for ((measureIdx, measureEl) in measureElements.withIndex()) {
            val displayNumber = measureEl.getAttribute("number").toIntOrNull() ?: (measureIdx + 1)
            val trebleByTick = linkedMapOf<Int, ScoreNoteEvent>()
            val bassByTick = linkedMapOf<Int, ScoreNoteEvent>()

            // Active accidental alteration per (Clef, stepLetter, octave) within this measure
            val measureAlterState = mutableMapOf<Triple<Clef, String, Int>, Int>()

            var cursorTick = 0
            var lastNoteStartTick = 0
            var maxTick = 0

            val children = childElementNodes(measureEl)
            for (child in children) {
                when (child.tagName) {
                    "attributes" -> {
                        childText(child, "divisions")?.toIntOrNull()?.takeIf { it > 0 }?.let {
                            divisions = it
                        }
                        childElement(child, "key")?.let { keyEl ->
                            childText(keyEl, "fifths")?.toIntOrNull()?.let { fifths ->
                                keyFifths = fifths.coerceIn(-7, 7)
                                if (firstKeyFifths == null) firstKeyFifths = keyFifths
                            }
                        }
                        childElement(child, "time")?.let { timeEl ->
                            val beats = childText(timeEl, "beats")?.toIntOrNull()
                            val beatType = childText(timeEl, "beat-type")?.toIntOrNull()
                            if (beats != null && beatType != null && beats > 0 && beatType > 0) {
                                timeNumerator = beats
                                timeDenominator = beatType
                                if (!firstTimeCaptured) {
                                    firstTimeCaptured = true
                                }
                            }
                        }
                        for (clefEl in childElements(child, "clef")) {
                            val staffNum = clefEl.getAttribute("number").toIntOrNull() ?: 1
                            val sign = childText(clefEl, "sign")?.trim()?.uppercase()
                            if (sign == "F") {
                                staffClefs[staffNum] = Clef.BASS
                            } else if (sign == "G") {
                                staffClefs[staffNum] = Clef.TREBLE
                            }
                        }
                    }

                    "backup" -> {
                        val dur = childText(child, "duration")?.toIntOrNull() ?: 0
                        cursorTick = (cursorTick - dur).coerceAtLeast(0)
                    }

                    "forward" -> {
                        val dur = childText(child, "duration")?.toIntOrNull() ?: 0
                        cursorTick += dur
                        if (cursorTick > maxTick) maxTick = cursorTick
                    }

                    "note" -> {
                        if (childElement(child, "grace") != null) continue
                        val isChord = childElement(child, "chord") != null
                        val dur = (childText(child, "duration")?.toIntOrNull() ?: divisions).coerceAtLeast(1)
                        val noteTick = if (isChord) lastNoteStartTick else cursorTick
                        if (!isChord) {
                            lastNoteStartTick = cursorTick
                            cursorTick += dur
                        }
                        if (noteTick + dur > maxTick) maxTick = noteTick + dur

                        val staffNum = childText(child, "staff")?.toIntOrNull() ?: 1
                        val clef = staffClefs[staffNum] ?: if (staffNum >= 2) Clef.BASS else Clef.TREBLE
                        val targetMap = if (clef == Clef.BASS) bassByTick else trebleByTick

                        val event = parseNoteElement(
                            noteEl = child,
                            clef = clef,
                            durationTicks = dur,
                            divisions = divisions,
                            keyFifths = keyFifths,
                            measureAlterState = measureAlterState
                        )
                        mergeEventAtTick(targetMap, noteTick, event, clef, warnings)
                    }
                }
            }

            val measureTicks = maxOf(
                maxTick,
                ((divisions.toFloat() * timeNumerator * 4f) / timeDenominator).toInt().coerceAtLeast(1)
            )
            val allTicks = (trebleByTick.keys + bassByTick.keys).toSortedSet()
            val steps = mutableListOf<ScoreStep>()
            for ((stepIdx, tick) in allTicks.withIndex()) {
                val trebleEv = trebleByTick[tick]
                val bassEv = bassByTick[tick]
                val hasAttack = (trebleEv?.requiresAttack == true) || (bassEv?.requiresAttack == true)
                val playableIdx = if (hasAttack) nextPlayableIndex++ else null
                steps.add(
                    ScoreStep(
                        measureIndex = measureIdx,
                        stepInMeasure = stepIdx,
                        tickOffset = tick,
                        playableIndex = playableIdx,
                        treble = trebleEv,
                        bass = bassEv
                    )
                )
            }
            measures.add(
                ScoreMeasure(
                    number = displayNumber,
                    totalTicks = measureTicks,
                    steps = steps
                )
            )
        }

        return ParsedScoreBody(
            keySignatureFifths = firstKeyFifths ?: keyFifths,
            timeNumerator = timeNumerator,
            timeDenominator = timeDenominator,
            measures = measures
        )
    }

    private fun parseTwoSingleStaffParts(
        rightPart: Element,
        leftPart: Element,
        warnings: MutableSet<String>
    ): ParsedScoreBody {
        val rightParsed = parseSingleGrandStaffPart(rightPart, warnings)
        val leftParsed = parseSingleGrandStaffPart(leftPart, warnings)
        val measureCount = maxOf(rightParsed.measures.size, leftParsed.measures.size)

        val mergedMeasures = mutableListOf<ScoreMeasure>()
        var nextPlayableIndex = 0

        for (i in 0 until measureCount) {
            val rMeasure = rightParsed.measures.getOrNull(i)
            val lMeasure = leftParsed.measures.getOrNull(i)
            val totalTicks = maxOf(rMeasure?.totalTicks ?: 1, lMeasure?.totalTicks ?: 1)

            val trebleByTick = linkedMapOf<Int, ScoreNoteEvent>()
            val bassByTick = linkedMapOf<Int, ScoreNoteEvent>()
            rMeasure?.steps?.forEach { step ->
                val ev = step.treble ?: step.bass
                if (ev != null) trebleByTick[step.tickOffset] = ev
            }
            lMeasure?.steps?.forEach { step ->
                val ev = step.bass ?: step.treble
                if (ev != null) bassByTick[step.tickOffset] = ev
            }

            val allTicks = (trebleByTick.keys + bassByTick.keys).toSortedSet()
            val steps = mutableListOf<ScoreStep>()
            for ((stepIdx, tick) in allTicks.withIndex()) {
                val trebleEv = trebleByTick[tick]
                val bassEv = bassByTick[tick]
                val hasAttack = (trebleEv?.requiresAttack == true) || (bassEv?.requiresAttack == true)
                val playableIdx = if (hasAttack) nextPlayableIndex++ else null
                steps.add(
                    ScoreStep(
                        measureIndex = i,
                        stepInMeasure = stepIdx,
                        tickOffset = tick,
                        playableIndex = playableIdx,
                        treble = trebleEv,
                        bass = bassEv
                    )
                )
            }
            mergedMeasures.add(
                ScoreMeasure(
                    number = rMeasure?.number ?: lMeasure?.number ?: (i + 1),
                    totalTicks = totalTicks,
                    steps = steps
                )
            )
        }

        return ParsedScoreBody(
            keySignatureFifths = rightParsed.keySignatureFifths,
            timeNumerator = rightParsed.timeNumerator,
            timeDenominator = rightParsed.timeDenominator,
            measures = mergedMeasures
        )
    }

    private fun parseNoteElement(
        noteEl: Element,
        clef: Clef,
        durationTicks: Int,
        divisions: Int,
        keyFifths: Int,
        measureAlterState: MutableMap<Triple<Clef, String, Int>, Int>
    ): ScoreNoteEvent {
        val typeText = childText(noteEl, "type")
        val durationType = NoteDurationType.fromMusicXmlType(typeText, durationTicks, divisions)
        val dotted = childElement(noteEl, "dot") != null

        if (childElement(noteEl, "rest") != null) {
            return ScoreNoteEvent(
                note = null,
                durationType = durationType,
                durationTicks = durationTicks,
                dotted = dotted
            )
        }

        val pitchEl = childElement(noteEl, "pitch")
            ?: return ScoreNoteEvent(
                note = null,
                durationType = durationType,
                durationTicks = durationTicks,
                dotted = dotted
            )

        val step = childText(pitchEl, "step")?.trim()?.uppercase() ?: "C"
        val octave = childText(pitchEl, "octave")?.toIntOrNull() ?: 4
        val alter = childText(pitchEl, "alter")?.toFloatOrNull()?.toInt() ?: 0

        val isTiedStop = childElements(noteEl, "tie").any {
            it.getAttribute("type").equals("stop", ignoreCase = true)
        }

        val stateKey = Triple(clef, step, octave)
        val prevAlter = measureAlterState[stateKey] ?: StaffNoteFactory.keySignatureAlterForStep(step, keyFifths)
        val explicitAccText = childText(noteEl, "accidental")?.trim()?.lowercase()
        val displayedAccidental = when {
            isTiedStop -> DisplayedAccidental.NONE
            explicitAccText == "sharp" -> DisplayedAccidental.SHARP
            explicitAccText == "flat" -> DisplayedAccidental.FLAT
            explicitAccText == "natural" -> DisplayedAccidental.NATURAL
            alter != prevAlter -> when {
                alter > 0 -> DisplayedAccidental.SHARP
                alter < 0 -> DisplayedAccidental.FLAT
                else -> DisplayedAccidental.NATURAL
            }
            else -> DisplayedAccidental.NONE
        }
        measureAlterState[stateKey] = alter

        val staffNote = StaffNoteFactory.fromMusicXml(
            step = step,
            alter = alter,
            octave = octave,
            clef = clef
        )
        return ScoreNoteEvent(
            note = staffNote,
            durationType = durationType,
            durationTicks = durationTicks,
            dotted = dotted,
            isTiedContinuation = isTiedStop,
            displayedAccidental = displayedAccidental
        )
    }

    private fun mergeEventAtTick(
        targetMap: MutableMap<Int, ScoreNoteEvent>,
        tick: Int,
        incoming: ScoreNoteEvent,
        clef: Clef,
        warnings: MutableSet<String>
    ) {
        val existing = targetMap[tick]
        if (existing == null) {
            targetMap[tick] = incoming
            return
        }
        // Prefer real note over rest
        if (existing.isRest && !incoming.isRest) {
            targetMap[tick] = incoming
            return
        }
        if (incoming.isRest) return

        // Both are real notes at the same tick on the same staff (chord within one hand).
        // Keep the outer melody note (highest for Treble, lowest for Bass) and note a friendly warning.
        val existingMidi = existing.note?.midiNumber ?: return
        val incomingMidi = incoming.note?.midiNumber ?: return
        if (existingMidi != incomingMidi) {
            warnings.add("Certains accords à plusieurs notes dans une même main ont été simplifiés en une note par main.")
            val keepIncoming = if (clef == Clef.TREBLE) {
                incomingMidi > existingMidi
            } else {
                incomingMidi < existingMidi
            }
            if (keepIncoming) {
                targetMap[tick] = incoming
            }
        }
    }

    private fun partUsesMultipleStaves(partEl: Element): Boolean {
        for (measureEl in childElements(partEl, "measure")) {
            for (attrEl in childElements(measureEl, "attributes")) {
                val staves = childText(attrEl, "staves")?.toIntOrNull() ?: 1
                if (staves >= 2) return true
            }
            for (noteEl in childElements(measureEl, "note")) {
                val staff = childText(noteEl, "staff")?.toIntOrNull() ?: 1
                if (staff >= 2) return true
            }
        }
        return false
    }

    private fun extractTitle(root: Element): String? {
        val workTitle = childElement(root, "work")?.let { childText(it, "work-title") }?.trim()
        if (!workTitle.isNullOrBlank()) return workTitle
        val movementTitle = childText(root, "movement-title")?.trim()
        if (!movementTitle.isNullOrBlank()) return movementTitle
        return null
    }

    private fun extractComposer(root: Element): String {
        val identification = childElement(root, "identification") ?: return ""
        val creators = childElements(identification, "creator")
        val composer = creators.firstOrNull { it.getAttribute("type").equals("composer", ignoreCase = true) }
            ?: creators.firstOrNull()
        return composer?.textContent?.trim().orEmpty()
    }

    private fun isZipArchive(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()

    private fun extractMusicXmlFromMxl(zipBytes: ByteArray): ByteArray {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        if (entries.isEmpty()) {
            throw IllegalArgumentException("Archive .mxl vide.")
        }

        // Standard MusicXML container pointer: META-INF/container.xml
        val containerBytes = entries["META-INF/container.xml"]
        if (containerBytes != null) {
            try {
                val containerDoc = newSecureDocumentBuilder().parse(ByteArrayInputStream(containerBytes))
                val rootfiles = containerDoc.getElementsByTagName("rootfile")
                for (i in 0 until rootfiles.length) {
                    val el = rootfiles.item(i) as? Element ?: continue
                    val fullPath = el.getAttribute("full-path")
                    if (fullPath.isNotBlank() && entries.containsKey(fullPath)) {
                        return entries.getValue(fullPath)
                    }
                }
            } catch (_: Exception) {
                // Fall back to scanning XML entries below
            }
        }

        val fallbackEntry = entries.entries.firstOrNull { (name, _) ->
            !name.startsWith("META-INF/", ignoreCase = true) &&
                (name.endsWith(".musicxml", ignoreCase = true) || name.endsWith(".xml", ignoreCase = true))
        }
        return fallbackEntry?.value
            ?: throw IllegalArgumentException("Aucun fichier MusicXML trouvé dans l'archive .mxl.")
    }

    private fun newSecureDocumentBuilder() = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        isValidating = false
        trySetFeature("http://apache.org/xml/features/disallow-doctype-decl", false)
        trySetFeature("http://xml.org/sax/features/external-general-entities", false)
        trySetFeature("http://xml.org/sax/features/external-parameter-entities", false)
        trySetFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
    }.newDocumentBuilder()

    private fun DocumentBuilderFactory.trySetFeature(name: String, value: Boolean) {
        try {
            setFeature(name, value)
        } catch (_: Exception) {
            // Android's XML parser supports a subset of Xerces features
        }
    }

    private fun childElementNodes(parent: Element): List<Element> {
        val result = mutableListOf<Element>()
        var node = parent.firstChild
        while (node != null) {
            if (node.nodeType == Node.ELEMENT_NODE) {
                result.add(node as Element)
            }
            node = node.nextSibling
        }
        return result
    }

    private fun childElements(parent: Element, tagName: String): List<Element> =
        childElementNodes(parent).filter { it.tagName == tagName }

    private fun childElement(parent: Element, tagName: String): Element? =
        childElementNodes(parent).firstOrNull { it.tagName == tagName }

    private fun childText(parent: Element, tagName: String): String? =
        childElement(parent, tagName)?.textContent
}
