package app.pianotutor.listen

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class Halver {
    private val taps = FloatArray(TAPS) {
        val x = it - TAPS / 2
        val sinc = if (x == 0) 0.5 else sin(PI * x / 2) / (PI * x)
        (sinc * (0.5 + 0.5 * cos(2 * PI * x / (TAPS + 1)))).toFloat()
    }
    private var pending = FloatArray(TAPS - 1)

    fun halve(samples: FloatArray, count: Int): FloatArray {
        val input = pending + samples.copyOf(count)
        val output = FloatArray((input.size - TAPS + 2) / 2) { i ->
            var sum = 0f
            for (tap in taps.indices) sum += taps[tap] * input[2 * i + tap]
            sum
        }
        pending = input.copyOfRange(output.size * 2, input.size)
        return output
    }

    private companion object {
        const val TAPS = 31
    }
}
