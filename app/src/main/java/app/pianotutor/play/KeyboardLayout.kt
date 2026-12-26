package app.pianotutor.play

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import app.pianotutor.song.Song

private val BLACK_KEYS = setOf(1, 3, 6, 8, 10)
private val NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

fun isBlackKey(midi: Int) = midi % 12 in BLACK_KEYS
fun noteName(midi: Int) = NAMES[midi % 12]

class KeyboardLayout(song: Song, size: Size) {
    val top = size.height * 0.7f
    val whiteKeys: List<Int>
    val blackKeys: List<Int>
    private val bounds: Map<Int, Rect>

    init {
        var lowest = song.notes.minOf { it.midi } / 12 * 12
        var highest = song.notes.maxOf { it.midi } / 12 * 12 + 11
        if (highest - lowest < MIN_RANGE) lowest -= 12
        if (highest - lowest < MIN_RANGE) highest += 12
        val (black, white) = (lowest..highest).partition(::isBlackKey)
        blackKeys = black
        whiteKeys = white

        val width = size.width / white.size
        val whiteBounds = white.withIndex().associate { (i, midi) -> midi to Rect(i * width, top, (i + 1) * width, size.height) }
        val blackBounds = black.associateWith {
            val centre = whiteBounds.getValue(it - 1).right
            Rect(centre - width * 0.3f, top, centre + width * 0.3f, top + (size.height - top) * 0.62f)
        }
        bounds = whiteBounds + blackBounds
    }

    fun boundsOf(midi: Int) = bounds.getValue(midi)

    fun keyAt(point: Offset) = (blackKeys + whiteKeys).firstOrNull { boundsOf(it).contains(point) }

    private companion object {
        const val MIN_RANGE = 35
    }
}
