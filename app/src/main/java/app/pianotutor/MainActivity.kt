package app.pianotutor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.pianotutor.library.LibraryScreen
import app.pianotutor.listen.MidiPiano
import app.pianotutor.menu.AboutScreen
import app.pianotutor.menu.HomeScreen
import app.pianotutor.menu.Settings
import app.pianotutor.menu.SettingsScreen
import app.pianotutor.play.PianoScreen
import app.pianotutor.play.PianoSound
import app.pianotutor.song.Song
import app.pianotutor.ui.AppColors
import app.pianotutor.update.AppUpdates
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private sealed interface Screen {
    data object Home : Screen
    data object Library : Screen
    data object Settings : Screen
    data object About : Screen
    data class Piano(val song: Song?) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent {
            MaterialTheme(colorScheme = AppColors.scheme) {
                Surface { App() }
            }
        }
    }
}

@Composable
private fun App() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = remember { Settings(context) }
    val activity = LocalActivity.current
    LaunchedEffect(settings.orientation) { activity?.requestedOrientation = settings.orientation }
    val sound = remember { PianoSound(context) }
    DisposableEffect(sound) { onDispose { sound.close() } }
    val piano = remember { MidiPiano(context.applicationContext) }
    DisposableEffect(piano) { onDispose { piano.close() } }

    var stack by remember { mutableStateOf(listOf<Screen>(Screen.Home)) }
    fun open(screen: Screen) {
        stack = if (screen in stack) stack.dropLastWhile { it != screen } else stack + screen
    }
    fun back() {
        stack = stack.dropLast(1)
    }
    BackHandler(enabled = stack.size > 1, onBack = ::back)

    val idle by rememberUpdatedState(stack.last() !is Screen.Piano && stack.last() != Screen.Library)
    val updates = remember { AppUpdates(context) { snapshotFlow { idle }.first { it } } }
    fun update(asked: Boolean) {
        scope.launch { updates.run(asked) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { update(asked = false) }

    when (val screen = stack.last()) {
        Screen.Home -> HomeScreen(
            updates,
            onPlay = { open(Screen.Piano(null)) },
            onLibrary = { open(Screen.Library) },
            onSettings = { open(Screen.Settings) },
            onAbout = { open(Screen.About) },
            onUpdate = { update(asked = true) },
        )
        Screen.Library -> LibraryScreen(onPlay = { open(Screen.Piano(it)) }, onBack = ::back)
        Screen.Settings -> SettingsScreen(settings, piano, onBack = ::back)
        Screen.About -> AboutScreen(updates, onUpdate = { update(asked = true) }, onBack = ::back)
        is Screen.Piano -> PianoScreen(
            screen.song,
            sound,
            piano,
            settings.easyChords,
            onBack = ::back,
            onLibrary = { open(Screen.Library) },
            onSettings = { open(Screen.Settings) },
        )
    }
}
