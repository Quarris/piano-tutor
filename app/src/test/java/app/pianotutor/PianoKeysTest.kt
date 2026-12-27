package app.pianotutor

import app.pianotutor.listen.KeyChange
import app.pianotutor.listen.MidiReader
import app.pianotutor.listen.PianoKeys
import org.junit.Assert.assertEquals
import org.junit.Test

class PianoKeysTest {
    private val changes = mutableListOf<KeyChange>()
    private val keys = PianoKeys(changes::add)
    private val reader = MidiReader(keys)

    private fun MidiReader.send(vararg bytes: Int) = read(ByteArray(bytes.size) { bytes[it].toByte() }, 0, bytes.size)

    private fun assertChanges(vararg expected: Pair<Int, Boolean>) {
        assertEquals(expected.map { (midi, down) -> KeyChange(midi, down) }, changes)
        changes.clear()
    }

    @Test
    fun `reads presses and releases on any channel`() {
        reader.send(0x90, 60, 80, 0x93, 64, 1, 0x80, 60, 64, 0x93, 64, 0)
        assertChanges(60 to true, 64 to true, 60 to false, 64 to false)
    }

    @Test
    fun `reads a chord sent without repeating the message type`() {
        reader.send(0x90, 60, 80, 64, 80, 67, 80, 60, 0)
        assertChanges(60 to true, 64 to true, 67 to true, 60 to false)
    }

    @Test
    fun `reads a message split up and interrupted by clock and sensing bytes`() {
        reader.send(0xFE, 0x90)
        reader.send(60, 0xF8)
        reader.send(0xFE, 80)
        assertChanges(60 to true)
    }

    @Test
    fun `ignores pedals, instrument changes and other data`() {
        reader.send(0xB0, 64, 127, 0xC0, 5, 0xE0, 0, 64, 0xD0, 90, 0xF0, 0x43, 60, 80, 0xF7, 60, 80, 0x90, 62, 80)
        assertChanges(62 to true)
    }

    @Test
    fun `reads only the given part of the buffer`() {
        val bytes = byteArrayOf(60, 0x90.toByte(), 62, 80, 64, 80)
        reader.read(bytes, 1, 3)
        assertChanges(62 to true)
    }

    @Test
    fun `counts a key once when two ports send it, and releases held keys on unplugging`() {
        val second = MidiReader(keys)
        reader.send(0x90, 60, 80)
        second.send(0x91, 60, 80)
        reader.send(0x90, 64, 80)
        keys.releaseAll()
        reader.send(0x80, 60, 0)
        assertChanges(60 to true, 64 to true, 60 to false, 64 to false)
    }
}
