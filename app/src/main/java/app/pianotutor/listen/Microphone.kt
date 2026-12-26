package app.pianotutor.listen

import android.Manifest
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder.AudioSource
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

private const val HOP = 2048
private const val MAX_READ = NoteDetector.SAMPLE_RATE

@RequiresPermission(Manifest.permission.RECORD_AUDIO)
fun listenToPiano(context: Context): Flow<List<Onset>> = flow {
    val recorder = openRecorder(context)
    try {
        NoteDetector(context.assets.open("nmp.onnx").use { it.readBytes() }).use { detector ->
            val halver = Halver()
            val chunk = FloatArray(MAX_READ)
            recorder.startRecording()
            recorder.read(chunk, 0, MAX_READ, AudioRecord.READ_BLOCKING)
            while (currentCoroutineContext().isActive) {
                var count = recorder.read(chunk, 0, HOP, AudioRecord.READ_BLOCKING)
                check(count >= 0) { "Microphone stopped" }
                count += recorder.read(chunk, count, MAX_READ - count, AudioRecord.READ_NON_BLOCKING).coerceAtLeast(0)
                val now = System.nanoTime() / 1e9
                emit(detector.hear(halver.halve(chunk, count), now))
            }
        }
    } finally {
        recorder.release()
    }
}.flowOn(Dispatchers.Default)

@RequiresPermission(Manifest.permission.RECORD_AUDIO)
private fun openRecorder(context: Context): AudioRecord {
    val rawSupported = context.getSystemService(AudioManager::class.java)
        .getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
    return AudioRecord(
        if (rawSupported) AudioSource.UNPROCESSED else AudioSource.VOICE_RECOGNITION,
        NoteDetector.SAMPLE_RATE * 2,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_FLOAT,
        NoteDetector.SAMPLE_RATE * 2 * Float.SIZE_BYTES,
    ).also { check(it.state == AudioRecord.STATE_INITIALIZED) { "Microphone unavailable" } }
}
