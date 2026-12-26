package app.pianotutor

import app.pianotutor.listen.Halver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class HalverTest {
    private fun halveInChunks(hertz: Double): List<Float> {
        val samples = FloatArray(44100) { sin(2 * PI * hertz * it / 44100).toFloat() }
        val halver = Halver()
        return listOf(0..2047, 2048..5000, 5001..9999, 10000..44099)
            .flatMap { halver.halve(samples.sliceArray(it), it.count()).toList() }
    }

    @Test
    fun `keeps piano notes intact across chunks`() {
        val output = halveInChunks(440.0)
        assertEquals(22050, output.size)
        val delay = 7.5
        output.drop(50).forEachIndexed { i, value ->
            assertEquals(sin(2 * PI * 440 * (i + 50 - delay) / 22050).toFloat(), value, 0.01f)
        }
    }

    @Test
    fun `removes pitches too high for the lower rate`() {
        assertTrue(halveInChunks(15000.0).drop(50).all { abs(it) < 0.01f })
    }
}
