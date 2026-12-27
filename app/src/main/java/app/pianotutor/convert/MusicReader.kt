package app.pianotutor.convert

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

class Tensors(val shapes: String, val data: ByteArray)

class MusicReader(private val modelFile: (String) -> File) : AutoCloseable {
    private val environment = OrtEnvironment.getEnvironment().apply { setTelemetry(false) }
    private val sessions = ConcurrentHashMap<String, OrtSession>()

    fun load() = listOf("segmentation", "encoder", "decoder").forEach(::session)

    /** What each pixel of a square gray tile belongs to: a stem, a notehead, a clef, a staff line or another symbol. */
    fun classify(tile: ByteArray): ByteArray {
        val side = sqrt(tile.size.toFloat()).toLong()
        val gray = FloatArray(tile.size) { shade(tile[it]).toFloat() }
        return floats(gray + gray + gray, 1, 3, side, side).use { input ->
            session("segmentation").run(mapOf("input" to input)).use { result ->
                val scores = result.floats("output")
                ByteArray(tile.size) { pixel ->
                    var best = 0
                    for (kind in 1 until scores.size / tile.size)
                        if (scores[kind * tile.size + pixel] > scores[best * tile.size + pixel]) best = kind
                    best.toByte()
                }
            }
        }
    }

    /** Frees the 150 MB that [classify] takes, until it's used again. */
    fun finishTiles() {
        sessions.remove("segmentation")?.close()
    }

    /** The symbols on a picture of one stave, each as eight doubles: the numbers of its [BRANCHES], then where it is. */
    fun readStave(picture: ByteArray, onSymbol: (share: Float, isNote: Boolean) -> Unit): ByteArray {
        val pixels = FloatArray(picture.size) { ((shade(picture[it]) / 255.0 - MEAN) / DEVIATION).toFloat() }
        val encoded = floats(pixels, 1, 1, picture.size / STAVE_WIDTH, STAVE_WIDTH).use { input ->
            session("encoder").run(mapOf("input" to input))
        }
        val end = picture.indices.maxOf { if (shade(picture[it]) < 255) it % STAVE_WIDTH else 1 }
        val symbols = encoded.use { writeSymbols(it.tensor("output")) { x, isNote -> onSymbol((x / end).toFloat().coerceIn(0f, 1f), isNote) } }
        val bytes = ByteBuffer.allocate(symbols.size * Double.SIZE_BYTES).order(ByteOrder.nativeOrder())
        symbols.forEach(bytes::putDouble)
        return bytes.array()
    }

    private fun writeSymbols(picture: OnnxTensor, onSymbol: (Double, Boolean) -> Unit): List<Double> {
        val decoder = session("decoder")
        val width = picture.info.shape.last()
        val symbols = mutableListOf<Double>()
        var chosen = BRANCHES.associateWith { if (it == "rhythms") START else NOTHING }
        var memory = decoder.inputNames.filter { it.startsWith("cache_in") }
            .associateWith { floats(FloatArray(0), 1, HEADS, 0, width / HEADS) }
        // The memory holds the picture after the first symbol, so from then on the decoder only takes its first column.
        val firstColumn = floats(FloatArray(width.toInt()).also(picture.floatBuffer::get), 1, 1, width)
        try {
            for (step in 0 until MOST_SYMBOLS) {
                if (Thread.interrupted()) throw CancellationException()
                val last = (chosen - "positions").mapValues { longs(it.value, 1, 1) } + ("cache_len" to longs(step.toLong(), 1))
                val context = "context" to if (step == 0) picture else firstColumn
                val result = try {
                    decoder.run(last + memory + context)
                } finally {
                    (last + memory).values.forEach(OnnxTensor::close)
                }
                memory = memory.mapValues { result.tensor(it.key.replace("in", "out")) }
                chosen = BRANCHES.associateWith { result.floats("out_$it").indexOfHighest() }
                if (chosen["rhythms"] == END) break
                val (x, y) = result.floats("attention").map(Float::toDouble)
                symbols += chosen.values.map(Long::toDouble) + x + y
                onSymbol(x, chosen["pitchs"] != NOTHING)
            }
        } finally {
            (memory.values + firstColumn).forEach(OnnxTensor::close)
        }
        return symbols
    }

    fun run(model: String, input: Tensors): Tensors {
        val data = ByteBuffer.wrap(input.data).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val given = input.shapes.split(' ').associate { entry ->
            val (name, dims) = entry.split(':')
            val shape = dims.split('x').map(String::toLong).toLongArray()
            name to floats(FloatArray(shape.reduce(Long::times).toInt()).also(data::get), *shape)
        }
        try {
            session(model).run(given).use { result ->
                val shapes = result.joinToString(" ") { "${it.key}:${(it.value.info as TensorInfo).shape.joinToString("x")}" }
                val outputs = result.map { (it.value as OnnxTensor).byteBuffer }
                val bytes = ByteBuffer.allocate(outputs.sumOf(ByteBuffer::remaining))
                outputs.forEach(bytes::put)
                return Tensors(shapes, bytes.array())
            }
        } finally {
            given.values.forEach(OnnxTensor::close)
        }
    }

    private fun session(model: String): OrtSession = sessions.computeIfAbsent(model) {
        val options = OrtSession.SessionOptions().apply {
            val threads = when (model) {
                "segmentation" -> 1 // Tiles are read side by side instead.
                "decoder" -> 2 // It mostly moves memory around, which more threads don't speed up.
                else -> THREADS
            }
            setIntraOpNumThreads(threads)
            // Reusing memory makes the other models faster, but the encoder runs only once a stave and would hold on to 300 MB.
            setCPUArenaAllocator(model != "encoder")
        }
        environment.createSession(modelFile(model).path, options)
    }

    private fun shade(pixel: Byte) = pixel.toInt() and 0xff
    private fun floats(values: FloatArray, vararg shape: Long) = OnnxTensor.createTensor(environment, FloatBuffer.wrap(values), shape)
    private fun longs(value: Long, vararg shape: Long) = OnnxTensor.createTensor(environment, LongBuffer.wrap(longArrayOf(value)), shape)
    private fun OrtSession.Result.tensor(name: String) = get(name).get() as OnnxTensor
    private fun OrtSession.Result.floats(name: String) = tensor(name).floatBuffer.let { FloatArray(it.remaining()).also(it::get) }
    private fun FloatArray.indexOfHighest() = indices.maxBy(::get).toLong()

    override fun close() = sessions.values.forEach(OrtSession::close)

    companion object {
        val THREADS = Runtime.getRuntime().availableProcessors().coerceAtMost(4)
        private const val STAVE_WIDTH = 1280L
        private val BRANCHES = listOf("rhythms", "pitchs", "lifts", "articulations", "slurs", "positions")
        private const val START = 1L
        private const val END = 2L
        private const val NOTHING = 0L
        private const val MOST_SYMBOLS = 608
        private const val HEADS = 8L
        private const val MEAN = 0.7931
        private const val DEVIATION = 0.1738
    }
}
