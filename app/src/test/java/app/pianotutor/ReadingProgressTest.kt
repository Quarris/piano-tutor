package app.pianotutor

import app.pianotutor.convert.ReadingProgress
import app.pianotutor.convert.Stave
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingProgressTest {
    @Test
    fun `moves forward through tiles, staves and pages`() {
        val progress = ReadingProgress()
        val shares = mutableListOf<Float>()
        fun step(move: ReadingProgress.() -> Unit) {
            progress.move()
            shares += progress.share
        }
        for (page in 1..2) {
            step { startPage(page, 2, 2) }
            repeat(2) { step { tileSeen() } }
            step { startStaves(2) }
            step { symbolRead(0, 0.5f, true) }
            step { symbolRead(0, 0.4f, false) }
            assertEquals(listOf(Stave(0.5f, 1), Stave()), progress.staves.toList())
            step { staveRead(0) }
            step { staveRead(1) }
        }
        assertEquals(shares.sorted(), shares)
        assertEquals(0f, shares.first())
        assertEquals(0.5f, shares[7], 0.001f)
        assertEquals(1f, shares.last(), 0.001f)
    }
}
