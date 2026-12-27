package app.pianotutor.convert

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class Stave(val read: Float = 0f, val notes: Int = 0)

class ReadingProgress {
    var page by mutableStateOf(0)
        private set
    var pages by mutableStateOf(0)
        private set
    var tilesLeft by mutableStateOf(0)
        private set
    val staves = mutableStateListOf<Stave>()
    private var tiles = 0

    /** How much of all the pages is read, from 0 to 1. */
    val share: Float
        get() {
            val seen = 1 - tilesLeft / tiles.toFloat()
            val read = if (staves.isEmpty()) 0f else staves.map(Stave::read).average().toFloat()
            return (page - 1 + SEEING * seen + (1 - SEEING) * read) / pages
        }

    fun startPage(number: Int, total: Int, tiles: Int) {
        page = number
        pages = total
        this.tiles = tiles
        tilesLeft = tiles
        staves.clear()
    }

    fun tileSeen() {
        tilesLeft--
    }

    fun startStaves(count: Int) {
        staves += List(count) { Stave() }
    }

    fun symbolRead(stave: Int, x: Float, isNote: Boolean) {
        val before = staves[stave]
        staves[stave] = Stave(maxOf(before.read, x), before.notes + if (isNote) 1 else 0)
    }

    fun staveRead(stave: Int) {
        staves[stave] = staves[stave].copy(read = 1f)
    }

    private companion object {
        const val SEEING = 0.4f
    }
}
