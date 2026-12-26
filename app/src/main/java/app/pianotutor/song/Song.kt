package app.pianotutor.song

enum class Hand { RIGHT, LEFT }

data class Note(val midi: Int, val start: Double, val duration: Double, val hand: Hand?) {
    val end get() = start + duration
}

class Step(val start: Double, val notes: Set<Int>)

class Song(val title: String, notes: List<Note>) {
    val notes: List<Note>
    val duration: Double
    val hasHands: Boolean

    init {
        require(notes.isNotEmpty()) { "No piano notes found" }
        val offset = notes.minOf { it.start }
        this.notes = notes.map { it.copy(start = it.start - offset) }.sortedBy { it.start }
        duration = this.notes.maxOf { it.end }
        hasHands = this.notes.any { it.hand != null }
    }

    fun steps(hand: Hand?): List<Step> {
        val groups = mutableListOf<MutableList<Note>>()
        for (note in notes) {
            if (hand != null && note.hand != hand) continue
            val group = groups.lastOrNull()
            if (group != null && note.start - group.first().start < CHORD_SPREAD) group += note
            else groups += mutableListOf(note)
        }
        return groups.map { group -> Step(group.first().start, group.mapTo(mutableSetOf()) { it.midi }) }
    }

    private companion object {
        const val CHORD_SPREAD = 0.04
    }
}

internal class RawNote(val midi: Int, val start: Double, val end: Double, val part: Int)

internal class TempoMap(changes: List<Pair<Double, Double>>) {
    private val changes = changes.sortedBy { it.first }

    fun seconds(beat: Double): Double {
        var seconds = 0.0
        var from = 0.0
        var perBeat = DEFAULT_SECONDS_PER_BEAT
        for ((at, next) in changes) {
            if (at >= beat) break
            seconds += (at - from) * perBeat
            from = at
            perBeat = next
        }
        return seconds + (beat - from) * perBeat
    }

    private companion object {
        const val DEFAULT_SECONDS_PER_BEAT = 0.5
    }
}

internal fun buildSong(title: String, raw: List<RawNote>, tempo: TempoMap): Song {
    val parts = raw.groupBy { it.part }
        .mapValues { (_, notes) -> notes.map { it.midi }.average() }
        .entries.sortedByDescending { it.value }.map { it.key }
    return Song(title, raw.filter { it.midi in 21..108 }.map {
        val start = tempo.seconds(it.start)
        Note(it.midi, start, tempo.seconds(it.end) - start, if (parts.size == 2) Hand.entries[parts.indexOf(it.part)] else null)
    })
}
