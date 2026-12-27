package app.pianotutor.listen

data class KeyChange(val midi: Int, val down: Boolean)

class PianoKeys(private val onChange: (KeyChange) -> Unit) {
    private val held = mutableSetOf<Int>()

    @Synchronized
    fun change(midi: Int, down: Boolean) {
        if (if (down) held.add(midi) else held.remove(midi)) onChange(KeyChange(midi, down))
    }

    @Synchronized
    fun releaseAll() = held.toList().forEach { change(it, down = false) }
}

class MidiReader(private val keys: PianoKeys) {
    private var status = 0
    private var key: Int? = null

    fun read(bytes: ByteArray, offset: Int, count: Int) {
        for (i in offset until offset + count) read(bytes[i].toInt() and 0xFF)
    }

    private fun read(byte: Int) {
        val midi = key
        when {
            // Clock and sensing bytes can arrive in the middle of another message.
            byte >= REAL_TIME -> return
            byte >= NOTE_OFF -> {
                status = byte
                key = null
            }
            status >= CONTROLS -> return
            midi == null -> key = byte
            else -> {
                keys.change(midi, down = status >= NOTE_ON && byte > 0)
                key = null
            }
        }
    }

    private companion object {
        const val NOTE_OFF = 0x80
        const val NOTE_ON = 0x90
        const val CONTROLS = 0xA0
        const val REAL_TIME = 0xF8
    }
}
