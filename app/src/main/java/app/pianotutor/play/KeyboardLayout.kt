package app.pianotutor.play

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import app.pianotutor.song.Song

private val BLACK_KEYS = setOf(1, 3, 6, 8, 10)
private val NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

fun isBlackKey(midi: Int) = midi % 12 in BLACK_KEYS
fun noteName(midi: Int) = NAMES[midi % 12]

class KeyboardLayout(song: Song?, size: Size) {
    val top: Float
    val whiteKeys: List<Int>
    val blackKeys: List<Int>
    private val bounds: Map<Int, Rect>

    init {
        val minRange = if (size.width < size.height) 23 else 35
        var lowest = (song?.notes?.minOf { it.midi } ?: MIDDLE_C) / 12 * 12
        var highest = (song?.notes?.maxOf { it.midi } ?: (MIDDLE_C + 12)) / 12 * 12 + 11
        if (highest - lowest < minRange) lowest -= 12
        if (highest - lowest < minRange) highest += 12
        val (black, white) = (lowest..highest).partition(::isBlackKey)
        blackKeys = black
        whiteKeys = white

        val width = size.width / white.size
        val share = if (song == null) 1f else 0.3f
        top = size.height - minOf(size.height * share, width * KEY_LENGTH)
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
        const val MIDDLE_C = 60
        const val KEY_LENGTH = 7
    }
}
