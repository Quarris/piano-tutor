package app.pianotutor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.pianotutor.library.LibraryScreen
import app.pianotutor.play.PianoSound
import app.pianotutor.play.PlayerScreen
import app.pianotutor.song.Song
import app.pianotutor.ui.AppColors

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
                Surface {
                    val sound = remember { PianoSound(this) }
                    DisposableEffect(sound) { onDispose { sound.close() } }
                    var playing by remember { mutableStateOf<Song?>(null) }
                    LibraryScreen(visible = playing == null, onPlay = { playing = it })
                    playing?.let { PlayerScreen(it, sound, onBack = { playing = null }) }
                }
            }
        }
    }
}
