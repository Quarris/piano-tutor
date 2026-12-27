package app.pianotutor

import app.pianotutor.convert.MusicReader
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** The models here are tiny stand-ins that count, so their answers are known. */
class MusicReaderTest {
    private fun reader() = MusicReader { File(javaClass.getResource("/$it.onnx")!!.toURI()) }

    @Test
    fun `gives each pixel its highest class`() = reader().use {
        val tile = byteArrayOf(0, 200.toByte(), 255.toByte(), 50)
        assertArrayEquals(byteArrayOf(1, 0, 0, 1), it.classify(tile))
        it.finishTiles()
        assertArrayEquals(byteArrayOf(1, 0, 0, 1), it.classify(tile))
    }

    @Test
    fun `reads a stave symbol by symbol until the end`() = reader().use {
        val picture = ByteArray(2 * 1280) { -1 }.also { pixels -> pixels[400] = 0 }
        val heard = mutableListOf<Pair<Float, Boolean>>()
        repeat(2) { _ ->
            heard.clear()
            val symbols = ByteBuffer.wrap(it.readStave(picture) { share, isNote -> heard += share to isNote }).order(ByteOrder.nativeOrder()).asDoubleBuffer()
            assertEquals(
                listOf(4, 1, 0, 0, 0, 0, 100, 2) + listOf(5, 0, 1, 0, 0, 0, 200, 1) + listOf(6, 1, 2, 0, 0, 0, 300, 1),
                List(symbols.remaining()) { i -> symbols[i].toInt() },
            )
        }
        assertEquals(listOf(0.25f to true, 0.5f to false, 0.75f to true), heard)
    }
}
