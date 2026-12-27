package app.pianotutor.play

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.toSize
import app.pianotutor.listen.MidiPiano
import app.pianotutor.song.Hand
import app.pianotutor.ui.AppColors
import kotlinx.coroutines.launch

private const val SECONDS_ON_SCREEN = 3f
private const val GAP = 2f

private class Touch(val midi: Int, val stream: Int, val color: Color)

@Composable
fun FallingNotes(player: Player?, sound: PianoSound, piano: MidiPiano, modifier: Modifier) {
    val song = player?.song
    var layout by remember(song) { mutableStateOf<KeyboardLayout?>(null) }
    val text = rememberTextMeasurer(cacheSize = 64)
    val scope = rememberCoroutineScope()
    val touches = remember(player) { mutableStateMapOf<PointerId, Touch>() }
    val pianoKeys = remember(player) { mutableStateMapOf<Int, Color>() }

    fun press(midi: Int) = when {
        player == null -> AppColors.pressed
        player.touch(midi, System.nanoTime() / 1e9) -> AppColors.heard
        player.waiting -> AppColors.wrong
        else -> AppColors.pressed
    }

    LaunchedEffect(player, piano) {
        piano.keyChanges.collect { (midi, down) -> if (down) pianoKeys[midi] = press(midi) else pianoKeys.remove(midi) }
    }

    Canvas(
        modifier
            .onSizeChanged { layout = KeyboardLayout(song, it.toSize()) }
            .pointerInput(player) {
                awaitPointerEventScope {
                    while (true) for (pointer in awaitPointerEvent().changes) {
                        val key = if (pointer.pressed) layout?.keyAt(pointer.position) else null
                        val held = touches[pointer.id]
                        if (held?.midi == key) continue
                        touches.remove(pointer.id)?.let { scope.launch { sound.release(it.stream) } }
                        if (key != null) touches[pointer.id] = Touch(key, sound.press(key), press(key))
                    }
                }
            },
    ) {
        layout?.let {
            drawLanes(it)
            if (player != null) drawNotes(it, player, text)
            drawKeys(it, player, pianoKeys + touches.values.associate { touch -> touch.midi to touch.color }, text)
        }
    }
}

private fun colorOf(hand: Hand?) = if (hand == Hand.LEFT) AppColors.leftHand else AppColors.rightHand

private fun DrawScope.drawLanes(layout: KeyboardLayout) {
    for (midi in layout.whiteKeys.filter { it % 12 == 0 || it % 12 == 5 }) {
        val x = layout.boundsOf(midi).left
        drawLine(AppColors.lane, Offset(x, 0f), Offset(x, layout.top), GAP)
    }
}

private fun DrawScope.drawNotes(layout: KeyboardLayout, player: Player, text: TextMeasurer) {
    val scale = layout.top / SECONDS_ON_SCREEN
    clipRect(bottom = layout.top) {
        for (note in player.song.notes) {
            if (note.end < player.position || note.start > player.position + SECONDS_ON_SCREEN) continue
            val key = layout.boundsOf(note.midi)
            val top = layout.top - ((note.end - player.position) * scale).toFloat() + GAP
            val bottom = layout.top - ((note.start - player.position) * scale).toFloat()
            val practised = player.hand == null || note.hand == player.hand
            val color = colorOf(note.hand).let { if (isBlackKey(note.midi)) it.darker() else it }
            val bounds = Rect(key.left + GAP, top, key.right - GAP, bottom)
            drawRoundRect(color.copy(alpha = if (practised) 1f else 0.25f), bounds.topLeft, bounds.size, CornerRadius(key.width * 0.15f))
            if (practised) drawLabel(text, noteName(note.midi), bounds, AppColors.background)
        }
    }
}

private fun DrawScope.drawKeys(
    layout: KeyboardLayout,
    player: Player?,
    pressed: Map<Int, Color>,
    text: TextMeasurer,
) {
    val hands = if (player?.waiting == true) {
        player.song.notes.filter { it.midi in player.expected && it.start <= player.position + 0.05 && it.end > player.position }
            .associate { it.midi to it.hand }
    } else {
        emptyMap()
    }

    fun fill(midi: Int, idle: Color) = pressed[midi] ?: when {
        player == null -> idle
        midi in player.heard -> AppColors.heard
        midi in player.wrong -> AppColors.wrong
        midi in player.expected && player.waiting -> colorOf(hands[midi])
        else -> idle
    }

    for (midi in layout.whiteKeys) {
        val key = layout.boundsOf(midi)
        drawRoundRect(
            fill(midi, AppColors.whiteKey), Offset(key.left + GAP / 2, key.top),
            Size(key.width - GAP, key.height), CornerRadius(key.width * 0.08f),
        )
        if (midi % 12 == 0) drawLabel(text, "C${midi / 12 - 1}", key, AppColors.blackKey)
    }
    for (midi in layout.blackKeys) {
        val key = layout.boundsOf(midi)
        drawRoundRect(AppColors.background, key.topLeft, key.size, CornerRadius(key.width * 0.1f))
        drawRoundRect(
            fill(midi, AppColors.blackKey), Offset(key.left + GAP, key.top),
            Size(key.width - 2 * GAP, key.height - GAP), CornerRadius(key.width * 0.1f),
        )
    }
}

private fun DrawScope.drawLabel(text: TextMeasurer, label: String, box: Rect, color: Color) {
    val style = TextStyle(color, (box.width * 0.4f).coerceAtMost(MAX_LABEL_PX).toSp(), FontWeight.Bold)
    val measured = text.measure(label, style, softWrap = false)
    drawText(measured, topLeft = Offset(box.center.x - measured.size.width / 2f, box.bottom - measured.size.height - GAP))
}

private fun Color.darker() = Color(red * 0.75f, green * 0.75f, blue * 0.75f)

private const val MAX_LABEL_PX = 48f
