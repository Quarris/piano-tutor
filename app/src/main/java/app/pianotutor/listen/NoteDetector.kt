package app.pianotutor.listen

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import kotlin.math.sqrt

data class Onset(val midi: Int, val time: Double, val strength: Float)

class NoteDetector(model: ByteArray) : AutoCloseable {
    private val environment = OrtEnvironment.getEnvironment().apply { setTelemetry(false) }
    private val session = environment.createSession(model, OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) })

    private val window = FloatArray(WINDOW_SIZE)
    private val levels = ArrayDeque<Float>()

    fun hear(samples: FloatArray, now: Double): List<Onset> {
        window.copyInto(window, 0, samples.size)
        samples.copyInto(window, window.size - samples.size)
        if (isQuiet(samples)) return emptyList()
        val input = OnnxTensor.createTensor(environment, FloatBuffer.wrap(window), longArrayOf(1, WINDOW_SIZE.toLong(), 1))
        return input.use {
            session.run(mapOf(INPUT to it), setOf(NOTES, ONSETS)).use { result ->
                findOnsets(result.floats(ONSETS), result.floats(NOTES), now)
            }
        }
    }

    // In near silence the model amplifies background noise into phantom notes, so it only runs on sound that stands out.
    private fun isQuiet(samples: FloatArray): Boolean {
        var energy = 0f
        for (i in 1 until samples.size) energy += (samples[i] - samples[i - 1]).let { it * it }
        levels += sqrt(energy / samples.size)
        if (levels.size > BACKGROUND_MEMORY) levels.removeFirst()
        return levels.takeLast(3).max() < BACKGROUND_MARGIN * levels.min()
    }

    private fun OrtSession.Result.floats(name: String): FloatBuffer = (get(name).get() as OnnxTensor).floatBuffer

    private fun findOnsets(onsets: FloatBuffer, notes: FloatBuffer, now: Double): List<Onset> = buildList {
        for (key in 0 until KEYS) {
            val note = (FIRST_FRAME until FRAMES).maxOf { notes[it * KEYS + key] }
            if (note < MIN_NOTE) continue
            for (frame in FIRST_FRAME..LAST_FRAME) {
                val onset = onsets[frame * KEYS + key]
                if (onset < MIN_ONSET) continue
                val isPeak = (maxOf(FIRST_FRAME, frame - PEAK_RADIUS)..minOf(LAST_FRAME, frame + PEAK_RADIUS))
                    .all { onsets[it * KEYS + key] <= onset }
                if (isPeak) add(Onset(key + LOWEST_KEY, now - (FRAMES - frame) * FRAME_SECONDS, onset * note))
            }
        }
    }

    override fun close() = session.close()

    companion object {
        const val SAMPLE_RATE = 22050

        private const val WINDOW_SIZE = 43844
        private const val BACKGROUND_MEMORY = 200
        private const val BACKGROUND_MARGIN = 2f
        private const val INPUT = "serving_default_input_2:0"
        private const val NOTES = "StatefulPartitionedCall:1"
        private const val ONSETS = "StatefulPartitionedCall:2"
        private const val LOWEST_KEY = 21
        private const val KEYS = 88
        private const val FRAMES = 172
        private const val FRAME_SECONDS = 256.0 / SAMPLE_RATE
        private const val PEAK_RADIUS = 5
        private const val MIN_ONSET = 0.45f
        private const val MIN_NOTE = 0.2f

        // The model has no audio after the window, so its last few frames always look like a faint new note.
        private const val LAST_FRAME = FRAMES - 4
        private const val FIRST_FRAME = FRAMES - 50
    }
}
