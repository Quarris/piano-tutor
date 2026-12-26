package app.pianotutor.song

import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

object MusicXmlParser {
    private val SEMITONES = mapOf("C" to 0, "D" to 2, "E" to 4, "F" to 5, "G" to 7, "A" to 9, "B" to 11)

    fun parse(title: String, bytes: ByteArray): Song {
        val isZip = bytes.size > 1 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        val root = readXml(if (isZip) unzipScore(bytes) else bytes)
        require(root.tagName == "score-partwise") { "Not a MusicXML score" }

        val parts = root.children("part")
        val piano = parts.firstOrNull { part ->
            part.descendants("staves").any { it.textContent.trim().toInt() >= 2 }
        }
        val notes = mutableListOf<RawNote>()
        val tempo = mutableListOf<Pair<Double, Double>>()
        parts.forEachIndexed { index, part -> readPart(part, index, if (piano == null || part === piano) notes else null, tempo) }
        return buildSong(title, notes, TempoMap(tempo))
    }

    private fun readPart(part: Element, index: Int, notes: MutableList<RawNote>?, tempo: MutableList<Pair<Double, Double>>) {
        val tied = mutableMapOf<Int, RawNote>()
        var divisions = 1.0
        var transpose = 0
        var measureStart = 0.0
        for (measure in part.children("measure")) {
            var beat = measureStart
            var measureEnd = measureStart
            var chordStart = beat
            for (item in measure.children()) {
                val duration = (item.number("duration") ?: 0.0) / divisions
                when (item.tagName) {
                    "attributes" -> {
                        item.number("divisions")?.let { divisions = it }
                        item.children("transpose").firstOrNull()?.let {
                            transpose = ((it.number("chromatic") ?: 0.0) + 12 * (it.number("octave-change") ?: 0.0)).toInt()
                        }
                    }
                    "backup" -> beat -= duration
                    "forward" -> beat += duration
                    "direction", "sound" -> (listOf(item) + item.descendants("sound"))
                        .firstNotNullOfOrNull { it.getAttribute("tempo").toDoubleOrNull() }
                        ?.let { tempo += beat to 60 / it }
                    "note" -> if (item.children("grace").isEmpty()) {
                        val start = if (item.children("chord").isEmpty()) beat else chordStart
                        val pitch = item.children("pitch").firstOrNull()
                        if (pitch != null && notes != null) {
                            val midi = pitch.midi() + transpose
                            val staff = item.number("staff")?.toInt() ?: 1
                            val key = staff * 128 + midi
                            val ties = item.children("tie").map { it.getAttribute("type") }
                            val previous = if ("stop" in ties) tied.remove(key) else null
                            if (previous != null) notes -= previous
                            val note = RawNote(midi, previous?.start ?: start, start + duration, index * 16 + staff)
                            notes += note
                            if ("start" in ties) tied[key] = note
                        }
                        chordStart = start
                        beat = maxOf(beat, start + duration)
                    }
                }
                measureEnd = maxOf(measureEnd, beat)
            }
            measureStart = measureEnd
        }
    }

    private fun Element.midi(): Int {
        val step = SEMITONES.getValue(children("step").first().textContent.trim())
        return 12 * (number("octave")!!.toInt() + 1) + step + (number("alter") ?: 0.0).toInt()
    }

    private fun Element.number(tag: String) = children(tag).firstOrNull()?.textContent?.trim()?.toDoubleOrNull()

    private fun Element.children(tag: String? = null): List<Element> {
        val nodes = childNodes
        return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }.filter { tag == null || it.tagName == tag }
    }

    private fun Element.descendants(tag: String): List<Element> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun unzipScore(bytes: ByteArray): ByteArray {
        ZipInputStream(bytes.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.forEach {
                val isScore = it.name.endsWith(".xml") || it.name.endsWith(".musicxml")
                if (isScore && !it.name.startsWith("META-INF")) return zip.readBytes()
            }
        }
        error("No score inside this file")
    }

    private fun readXml(bytes: ByteArray): Element {
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        builder.setEntityResolver { _, _ -> InputSource(StringReader("")) }
        return builder.parse(bytes.inputStream()).documentElement
    }
}
