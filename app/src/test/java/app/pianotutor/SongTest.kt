package app.pianotutor

import app.pianotutor.song.Hand
import app.pianotutor.song.MidiParser
import app.pianotutor.song.MusicXmlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SongTest {
    private fun builtIn(name: String) = MidiParser.parse(name, File("src/main/assets/songs/$name.mid").readBytes())

    @Test
    fun `every built-in song loads`() {
        val files = File("src/main/assets/songs").listFiles()!!
        assertEquals(6, files.size)
        files.forEach { assertTrue(MidiParser.parse(it.name, it.readBytes()).steps(null).size > 20) }
    }

    @Test
    fun `midi hands and timing`() {
        val song = builtIn("Ode to Joy")
        assertTrue(song.hasHands)
        assertEquals(listOf(setOf(64), setOf(64), setOf(65), setOf(67)), song.steps(Hand.RIGHT).take(4).map { it.notes })
        assertEquals(setOf(48, 55), song.steps(Hand.LEFT).first().notes)
        assertEquals(setOf(48, 55, 64), song.steps(null).first().notes)
        assertEquals(0.6, song.steps(Hand.RIGHT)[1].start, 1e-6)
        assertFalse(builtIn("Mary Had a Little Lamb").hasHands)
    }

    @Test
    fun `musicxml chords staves ties and tempo`() {
        fun note(step: String, octave: Int, duration: Int, staff: Int, extra: String = "") =
            "<note>$extra<pitch><step>$step</step><octave>$octave</octave></pitch><duration>$duration</duration><staff>$staff</staff></note>"
        val tieStart = "<tie type=\"start\"/>"
        val tieStop = "<tie type=\"stop\"/>"
        val song = MusicXmlParser.parse(
            "test",
            """<!DOCTYPE score-partwise PUBLIC "x" "http://www.musicxml.org/dtds/partwise.dtd">
            <score-partwise><part id="P1">
            <measure><attributes><divisions>2</divisions><staves>2</staves></attributes><direction><sound tempo="60"/></direction>
            ${note("C", 4, 2, 1)}${note("E", 4, 2, 1, "<chord/>")}${note("G", 4, 6, 1, tieStart)}
            <backup><duration>8</duration></backup>${note("C", 3, 8, 2)}</measure>
            <measure>${note("G", 4, 2, 1, tieStop)}${note("A", 4, 2, 1)}</measure>
            </part></score-partwise>""".toByteArray(),
        )
        assertEquals(listOf(setOf(60, 64), setOf(67), setOf(69)), song.steps(Hand.RIGHT).map { it.notes })
        assertEquals(listOf(0.0, 1.0, 5.0), song.steps(Hand.RIGHT).map { it.start })
        assertEquals(4.0, song.notes.single { it.midi == 67 }.duration, 1e-9)
        assertEquals(listOf(setOf(48)), song.steps(Hand.LEFT).map { it.notes })
    }
}
