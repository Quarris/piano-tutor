package app.pianotutor.convert

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OnnxValue
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Tensors(val shapes: String, val data: ByteArray)

class MusicReader(private val modelFile: (String) -> File) : AutoCloseable {
    private val environment = OrtEnvironment.getEnvironment().apply { setTelemetry(false) }
    private val sessions = mutableMapOf<String, OrtSession>()
    private var previous: OrtSession.Result? = null

    // The decoder's memory is about 45 MB for every note it writes, so it stays here: "cache_out" of one run feeds "cache_in" of the next.
    @Synchronized
    fun run(model: String, input: Tensors): Tensors {
        val session = sessions.getOrPut(model) {
            val options = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(THREADS)
                // Reusing memory makes the other models faster, but the encoder runs only once a line and would hold on to 300 MB.
                setCPUArenaAllocator(model != "encoder")
            }
            environment.createSession(modelFile(model).path, options)
        }
        val given = read(session, input)
        try {
            val kept = (session.inputNames - given.keys).associateWith { previous!!.get(it.replace("in", "out")).get() as OnnxTensor }
            val result = session.run(given + kept)
            val output = write(result.filterNot { it.key.startsWith("cache_") })
            previous?.close()
            previous = result
            return output
        } finally {
            given.values.forEach(OnnxTensor::close)
        }
    }

    private fun read(session: OrtSession, input: Tensors): Map<String, OnnxTensor> {
        val data = ByteBuffer.wrap(input.data).order(ByteOrder.nativeOrder())
        return input.shapes.split(' ').associate { entry ->
            val (name, dims) = entry.split(':')
            val shape = dims.split('x').map(String::toLong).toLongArray()
            val type = (session.inputInfo.getValue(name).info as TensorInfo).type
            val bytes = data.slice().order(ByteOrder.nativeOrder())
            bytes.limit(shape.fold(type.size) { size, dim -> size * dim.toInt() })
            data.position(data.position() + bytes.limit())
            name to when (type) {
                OnnxJavaType.INT64 -> OnnxTensor.createTensor(environment, bytes.asLongBuffer(), shape)
                else -> OnnxTensor.createTensor(environment, bytes.asFloatBuffer(), shape)
            }
        }
    }

    private fun write(outputs: List<Map.Entry<String, OnnxValue>>): Tensors {
        val shapes = outputs.joinToString(" ") { "${it.key}:${(it.value.info as TensorInfo).shape.joinToString("x")}" }
        val buffers = outputs.map { (it.value as OnnxTensor).byteBuffer }
        val data = ByteBuffer.allocate(buffers.sumOf(ByteBuffer::remaining))
        buffers.forEach(data::put)
        return Tensors(shapes, data.array())
    }

    @Synchronized
    override fun close() {
        previous?.close()
        sessions.values.forEach(OrtSession::close)
    }

    private companion object {
        val THREADS = Runtime.getRuntime().availableProcessors().coerceAtMost(4)
    }
}
