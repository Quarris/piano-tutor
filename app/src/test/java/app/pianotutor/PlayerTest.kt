package app.pianotutor

import app.pianotutor.listen.Onset
import app.pianotutor.play.Player
import app.pianotutor.song.Note
import app.pianotutor.song.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerTest {
    private val song = Song(
        "test",
        listOf(60 to 0.0, 60 to 1.0, 60 to 2.0, 64 to 2.0, 67 to 2.0).map { (midi, start) -> Note(midi, start, 1.0, null) },
    )
    private var now = 100.0

    private fun Player.run(seconds: Double) = repeat((seconds * 100).toInt()) {
        now += 0.01
        advance(0.01, now)
    }

    private fun Player.press(vararg notes: Int, at: Double = now, strength: Float = 0.8f) = hear(notes.map { Onset(it, at, strength) })

    @Test
    fun `waits at the line until the note is played`() {
        val player = Player(song, null, false)
        player.run(10.0)
        assertEquals(0.0, player.position, 1e-9)
        assertTrue(player.waiting)
        player.press(62)
        assertEquals(setOf(62), player.wrong)
        assertTrue(player.waiting)
        player.press(60)
        player.run(0.3)
        assertEquals(0.3, player.position, 1e-6)
    }

    @Test
    fun `one press never counts for two repeated notes`() {
        val player = Player(song, null, false)
        player.run(5.0)
        val pressed = now
        player.press(60)
        player.run(5.0)
        player.press(60, at = pressed + 0.03)
        assertEquals(1.0, player.position, 1e-9)
        assertTrue(player.waiting)
        player.press(60)
        assertFalse(player.waiting)
    }

    @Test
    fun `chords need every note unless most is allowed`() {
        for (acceptMost in listOf(false, true)) {
            val player = Player(song, null, acceptMost)
            repeat(2) {
                player.run(5.0)
                player.press(60)
            }
            player.run(5.0)
            player.press(60, 64)
            assertEquals(!acceptMost, player.waiting)
            player.press(67)
            player.run(5.0)
            assertTrue(player.finished)
        }
    }

    @Test
    fun `a touched key counts once even when the microphone hears it too`() {
        val player = Player(song, null, false)
        player.run(5.0)
        assertFalse(player.touch(62, now))
        assertTrue(player.touch(60, now))
        val touched = now
        player.run(5.0)
        player.press(60, at = touched + 0.25)
        assertEquals(1.0, player.position, 1e-9)
        assertTrue(player.waiting)
        assertTrue(player.touch(60, now))
        assertFalse(player.waiting)
    }

    @Test
    fun `an octave overtone does not count as the note`() {
        val player = Player(song, null, false)
        player.run(5.0)
        player.hear(listOf(Onset(48, now, 0.8f), Onset(60, now, 0.2f)))
        assertTrue(player.waiting)
    }
}
