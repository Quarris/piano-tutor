package app.pianotutor.song

import java.nio.ByteBuffer

object MidiParser {
    private const val DRUM_CHANNEL = 9
    private val PIANO_PROGRAMS = 0..7

    fun parse(title: String, bytes: ByteArray): Song {
        val data = ByteBuffer.wrap(bytes)
        require(data.remaining() >= 14 && data.int == 0x4D546864) { "Not a MIDI file" }
        val headerLength = data.int
        data.short
        val trackCount = data.short.toInt()
        val division = data.short.toInt()
        require(division > 0) { "Unsupported MIDI timing" }
        data.position(8 + headerLength)

        val notes = mutableListOf<RawNote>()
        val tempo = mutableListOf<Pair<Double, Double>>()
        val programs = mutableMapOf<Int, Int>()
        var track = 0
        while (track < trackCount && data.remaining() >= 8) {
            val isTrack = data.int == 0x4D54726B
            val end = (data.position() + 4 + data.int).coerceAtMost(data.limit())
            if (isTrack) readTrack(data, end, track++, division, notes, tempo, programs)
            data.position(end)
        }

        val pianos = notes.filter { (programs[it.part] ?: 0) in PIANO_PROGRAMS }
        return buildSong(title, pianos.ifEmpty { notes }, TempoMap(tempo))
    }

    private fun readTrack(
        data: ByteBuffer,
        end: Int,
        track: Int,
        division: Int,
        notes: MutableList<RawNote>,
        tempo: MutableList<Pair<Double, Double>>,
        programs: MutableMap<Int, Int>,
    ) {
        val open = mutableMapOf<Int, Double>()
        var beat = 0.0
        var status = 0
        while (data.position() < end) {
            beat += data.varLength().toDouble() / division
            val next = data.get(data.position()).toInt() and 0xFF
            if (next >= 0x80) {
                status = next
                data.get()
            }
            val channel = status and 0x0F
            val part = track * 16 + channel
            when (status shr 4) {
                0x8, 0x9 -> {
                    val midi = data.get().toInt()
                    val velocity = data.get().toInt()
                    val key = channel * 128 + midi
                    open.remove(key)?.let { if (channel != DRUM_CHANNEL) notes += RawNote(midi, it, beat, part) }
                    if (status shr 4 == 0x9 && velocity > 0) open[key] = beat
                }
                0xA, 0xB, 0xE -> data.short
                0xC -> programs[part] = data.get().toInt()
                0xD -> data.get()
                else -> {
                    val type = if (status == 0xFF) data.get().toInt() else 0
                    val length = data.varLength()
                    val after = data.position() + length
                    if (type == 0x51 && length == 3) {
                        val micros = (0 until 3).fold(0) { value, _ -> (value shl 8) or (data.get().toInt() and 0xFF) }
                        tempo += beat to micros / 1e6
                    }
                    data.position(after)
                }
            }
        }
    }

    private fun ByteBuffer.varLength(): Int {
        var value = 0
        while (true) {
            val byte = get().toInt()
            value = (value shl 7) or (byte and 0x7F)
            if (byte >= 0) return value
        }
    }
}
