package app.pianotutor.play

import android.Manifest.permission.RECORD_AUDIO
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.pianotutor.listen.MidiPiano
import app.pianotutor.listen.listenToPiano
import app.pianotutor.song.Hand
import app.pianotutor.song.Song
import app.pianotutor.ui.AppColors
import kotlinx.coroutines.flow.catch

private const val WIDE_DP = 600

@Composable
fun PianoScreen(
    song: Song?,
    sound: PianoSound,
    piano: MidiPiano,
    easyChords: Boolean,
    onBack: () -> Unit,
    onLibrary: () -> Unit,
    onSettings: () -> Unit,
) {
    var player by remember { mutableStateOf(song?.let { Player(it, null, easyChords) }) }
    val wide = LocalConfiguration.current.screenWidthDp >= WIDE_DP

    KeepScreenOn()
    val micProblem = if (song != null && piano.name == null) listenWithMicrophone { player } else null

    LaunchedEffect(player) {
        val current = player ?: return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { frame ->
            current.advance(((frame - last) / 1e9).coerceAtMost(0.1), frame / 1e9)
            last = frame
        }
    }

    val controls: @Composable () -> Unit = {
        player?.let { SongControls(it, micProblem) { hand -> player = Player(it.song, hand, easyChords) } }
    }
    Column(Modifier.fillMaxSize().displayCutoutPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                song?.title.orEmpty(), Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (wide) controls()
            TextButton(onClick = onLibrary) { Text("Library") }
            TextButton(onClick = onSettings) { Text("Settings") }
        }
        if (!wide) controls()
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            FallingNotes(player, sound, piano, Modifier.fillMaxSize())
            if (player?.finished == true) Text("Well played!", style = MaterialTheme.typography.displaySmall, color = AppColors.heard)
        }
    }
}

@Composable
private fun SongControls(player: Player, micProblem: String?, restart: (Hand?) -> Unit) {
    Row(
        Modifier.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (player.song.hasHands) {
            for ((hand, label) in listOf(Hand.LEFT to "Left", null to "Both", Hand.RIGHT to "Right")) {
                FilterChip(player.hand == hand, onClick = { restart(hand) }, label = { Text(label) })
            }
        }
        TextButton(onClick = { restart(player.hand) }) { Text("Restart") }
        micProblem?.let { Text(it, color = AppColors.wrong, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun listenWithMicrophone(player: () -> Player?): String? {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var allowed by remember { mutableStateOf(context.checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED) }
    var problem by remember { mutableStateOf<String?>(null) }
    val askPermission = rememberLauncherForActivityResult(RequestPermission()) {
        allowed = it
        if (!it) problem = "Microphone is off"
    }
    LaunchedEffect(allowed) {
        if (context.checkSelfPermission(RECORD_AUDIO) != PERMISSION_GRANTED) {
            askPermission.launch(RECORD_AUDIO)
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            listenToPiano(context).catch { problem = it.message }.collect { player()?.hear(it) }
        }
    }
    return problem
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
