package app.pianotutor

import app.pianotutor.convert.MusicReader
import app.pianotutor.convert.Tensors
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicReaderTest {
    private val model = File(javaClass.getResource("/memory.onnx")!!.toURI())

    private fun MusicReader.hear(shapes: String, note: Float, step: Long): Pair<String, Float> {
        val data = ByteBuffer.allocate(12).order(ByteOrder.nativeOrder()).putFloat(note).putLong(step).array()
        val output = run("decoder", Tensors(shapes, data))
        return output.shapes to ByteBuffer.wrap(output.data).order(ByteOrder.nativeOrder()).getFloat()
    }

    @Test
    fun `keeps the decoder's memory between runs until it starts afresh`() = MusicReader { model }.use { reader ->
        val start = "note:1x1 step:1 cache_in0:1x0"
        val next = "note:1x1 step:1"
        assertEquals("answer:1x1" to 2f, reader.hear(start, 2f, 1))
        assertEquals("answer:1x1" to 10f, reader.hear(next, 3f, 2))
        assertEquals("answer:1x1" to 27f, reader.hear(next, 4f, 3))
        assertEquals("answer:1x1" to 5f, reader.hear(start, 5f, 1))
    }
}
