package app.pianotutor.play

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.pow

class PianoSound(context: Context) : AutoCloseable {
    private val pool = SoundPool.Builder()
        .setMaxStreams(12)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .build()
    private val recordings = context.assets.list(FOLDER).orEmpty()
        .map { it.removeSuffix(".ogg").toInt() }
        .sortedBy { abs(it - MIDDLE_C) }
        .associateWith { midi -> context.assets.openFd("$FOLDER/$midi.ogg").use { pool.load(it, 1) } }

    fun press(midi: Int): Int {
        val recorded = recordings.keys.minBy { abs(it - midi) }
        return pool.play(recordings.getValue(recorded), 1f, 1f, 1, 0, 2f.pow((midi - recorded) / 12f))
    }

    suspend fun release(stream: Int) {
        for (step in FADE_STEPS - 1 downTo 1) {
            val volume = step.toFloat() / FADE_STEPS
            pool.setVolume(stream, volume, volume)
            delay(15)
        }
        pool.stop(stream)
    }

    override fun close() = pool.release()

    private companion object {
        const val FOLDER = "piano"
        const val MIDDLE_C = 60
        const val FADE_STEPS = 8
    }
}
