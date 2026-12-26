package app.pianotutor.play

import android.Manifest.permission.RECORD_AUDIO
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.pianotutor.listen.listenToPiano
import app.pianotutor.song.Hand
import app.pianotutor.song.Song
import app.pianotutor.ui.AppColors
import kotlinx.coroutines.flow.catch

private const val ACCEPT_MOST = "acceptMost"

@Composable
fun PlayerScreen(song: Song, sound: PianoSound, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var acceptMost by remember { mutableStateOf(settings.getBoolean(ACCEPT_MOST, false)) }
    var player by remember { mutableStateOf(Player(song, null, acceptMost)) }
    fun restart(hand: Hand? = player.hand) {
        player = Player(song, hand, acceptMost)
    }

    BackHandler(onBack = onBack)
    KeepScreenOn()
    val micProblem = listenWithMicrophone { player }

    LaunchedEffect(player) {
        var last = withFrameNanos { it }
        while (true) withFrameNanos { frame ->
            player.advance(((frame - last) / 1e9).coerceAtMost(0.1), frame / 1e9)
            last = frame
        }
    }

    Column(Modifier.fillMaxSize().displayCutoutPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(song.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1)
            micProblem?.let { Text(it, color = AppColors.wrong, style = MaterialTheme.typography.bodySmall) }
            if (song.hasHands) {
                for ((hand, label) in listOf(Hand.LEFT to "Left", null to "Both", Hand.RIGHT to "Right")) {
                    FilterChip(player.hand == hand, onClick = { restart(hand) }, label = { Text(label) })
                }
            }
            FilterChip(
                selected = acceptMost,
                onClick = {
                    acceptMost = !acceptMost
                    settings.edit { putBoolean(ACCEPT_MOST, acceptMost) }
                    restart()
                },
                label = { Text("Easy chords") },
            )
            TextButton(onClick = { restart() }) { Text("Restart") }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            FallingNotes(song, player, sound, Modifier.fillMaxSize())
            if (player.finished) Text("Well played!", style = MaterialTheme.typography.displaySmall, color = AppColors.heard)
        }
    }
}

@Composable
private fun listenWithMicrophone(player: () -> Player): String? {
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
            listenToPiano(context).catch { problem = it.message }.collect { player().hear(it) }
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
