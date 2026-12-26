package app.pianotutor.play

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pianotutor.listen.Onset
import app.pianotutor.song.Hand
import app.pianotutor.song.Song
import kotlin.math.abs

class Player(private val song: Song, val hand: Hand?, private val acceptMost: Boolean) {
    private val steps = song.steps(hand)
    private var index = 0
    private var armed = false
    private var listenFrom = 0.0
    private var lastOnset = 0.0

    var position by mutableDoubleStateOf(-LEAD_IN)
        private set
    var expected by mutableStateOf(steps.first().notes)
        private set
    var heard by mutableStateOf(emptySet<Int>())
        private set
    var wrong by mutableStateOf(emptySet<Int>())
        private set

    val waiting get() = index < steps.size && position >= steps[index].start
    val finished get() = index == steps.size && position >= song.duration

    fun advance(seconds: Double, now: Double) {
        val limit = if (index < steps.size) steps[index].start else song.duration
        position = (position + seconds).coerceAtMost(limit)
        if (!armed && inReach()) {
            armed = true
            listenFrom = maxOf(listenFrom, now)
        }
    }

    fun hear(onsets: List<Onset>) {
        if (!armed) return
        val fresh = onsets.filter { it.time >= listenFrom }
        wrong = fresh.filter { it.midi !in expected && it.strength > CLEAR_STRENGTH }.mapTo(mutableSetOf()) { it.midi }
        val right = fresh.filter { it.midi in expected && !isOvertoneOfAnother(it, fresh) }
        if (right.isEmpty()) return
        heard = heard + right.map { it.midi }
        lastOnset = maxOf(lastOnset, right.maxOf { it.time })
        if (heard.size >= if (acceptMost) expected.size / 2 + 1 else expected.size) nextStep()
    }

    private fun nextStep() {
        index++
        heard = emptySet()
        wrong = emptySet()
        expected = steps.getOrNull(index)?.notes.orEmpty()
        listenFrom = lastOnset + REPEAT_GAP
        armed = index < steps.size && inReach()
    }

    private fun inReach() = index < steps.size && position >= steps[index].start - EARLY

    private fun isOvertoneOfAnother(onset: Onset, onsets: List<Onset>) = onsets.any {
        it.midi !in expected && abs(it.midi - onset.midi) in OVERTONES &&
            abs(it.time - onset.time) < REPEAT_GAP && it.strength > 2 * onset.strength
    }

    private companion object {
        const val LEAD_IN = 2.5
        const val EARLY = 0.5
        const val REPEAT_GAP = 0.1
        const val CLEAR_STRENGTH = 0.4f
        val OVERTONES = setOf(7, 12, 19, 24)
    }
}
