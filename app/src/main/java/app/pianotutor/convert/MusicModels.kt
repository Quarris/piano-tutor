package app.pianotutor.convert

import android.content.Context
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private class Model(val name: String, val path: String, val size: Long, val sha256: String)

class MusicModels(context: Context) {
    private val folder = File(context.noBackupFilesDir, "music-reader")

    val ready get() = MODELS.all { file(it).exists() }

    fun file(name: String) = file(MODELS.first { it.name == name })

    private fun file(model: Model) = File(folder, model.sha256)

    suspend fun download(onBytes: (Long) -> Unit) = withContext(Dispatchers.IO) {
        folder.mkdirs()
        var done = 0L
        for (model in MODELS) {
            if (!file(model).exists()) {
                val part = File(folder, "part")
                val digest = MessageDigest.getInstance("SHA-256")
                val connection = (URL(SOURCE + model.path).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 30_000
                }
                DigestInputStream(connection.inputStream, digest).use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(1 shl 16)
                        var got = 0L
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            got += count
                            onBytes(done + got)
                        }
                    }
                }
                if (digest.digest().joinToString("") { "%02x".format(it) } != model.sha256) throw IOException("Damaged download")
                if (!part.renameTo(file(model))) throw IOException("Couldn't store the music reader")
            }
            done += model.size
            onBytes(done)
        }
    }

    companion object {
        private const val SOURCE = "https://huggingface.co/hyperraccoon/homr-web/resolve/f1b4bc68b55fa54fe77350e5560dc3c2c7109850/"

        private val MODELS = listOf(
            Model(
                "segmentation", "segnet_308-3296ccd40960f90ca6ab9c035cca945675d30a0f.onnx", 57311361,
                "6ed36640db4ef5d223098b6d5efe4eda97c66b24a2c72faab8a018c749003a8d",
            ),
            Model(
                "encoder", "encoder_pytorch_model_617-b37c78a93962ecd3b4d64c17c1e4e9452e695497.onnx", 52827838,
                "5d3e126bf82659119f043d02e175049fb6caee258d10722655baa2e5dbbc0101",
            ),
            Model(
                "decoder", "decoder_pytorch_model_617-b37c78a93962ecd3b4d64c17c1e4e9452e695497.onnx", 47357593,
                "a9ec701ded132e720807b1d0910bc6ee0677cba1c2807a4d4c82cdf5ba48c691",
            ),
            Model(
                "staffRelations", "staff_relations_pdmx2-cc40992a36690003f7ed2bebe197016f19242fa6.onnx", 1573197,
                "893336b40287303b335b3c9ff9c678316e6f00d95e87973fe12cd0e4d0b2a582",
            ),
            Model(
                "staffPieces", "staff_pieces_h1-165e413e0edb2d8d2486e2bface8f345e6641ec9.onnx", 1378747,
                "24c77f647cb0f8f01480089c2f43648c7aead76e75d0ab26667445f3e2fd3f65",
            ),
            Model(
                "numbers", "numbers_v1.onnx", 14226192,
                "9631b7de3c1300f1388d1580d1ed455a9bf19bf4c65be68c16da93ee5b4f8f48",
            ),
        )

        val DOWNLOAD_SIZE = MODELS.sumOf { it.size }
    }
}
