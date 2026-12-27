package app.pianotutor.menu

import android.content.pm.ActivityInfo
import android.hardware.usb.UsbDevice
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.pianotutor.listen.MidiPiano
import app.pianotutor.listen.sendsMidi
import app.pianotutor.play.noteName
import app.pianotutor.ui.AppColors
import app.pianotutor.ui.ScreenHeader
import kotlinx.coroutines.delay

private class Orientation(val label: String, val value: Int, val icon: DpSize? = null)

private val ORIENTATIONS = listOf(
    Orientation("Default", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
    Orientation("Auto-rotate", ActivityInfo.SCREEN_ORIENTATION_SENSOR),
    Orientation("Portrait", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, DpSize(10.dp, 18.dp)),
    Orientation("Landscape", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, DpSize(18.dp, 10.dp)),
)

@Composable
fun SettingsScreen(settings: Settings, piano: MidiPiano, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).displayCutoutPadding().padding(16.dp)) {
        ScreenHeader("Settings", onBack)
        Row(
            Modifier.toggleable(settings.easyChords, role = Role.Switch, onValueChange = settings::changeEasyChords).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text("Easy chords", style = MaterialTheme.typography.titleMedium)
                Text("Accept a chord when most of its notes are heard", style = MaterialTheme.typography.bodyMedium)
            }
            Switch(settings.easyChords, onCheckedChange = null)
        }
        PianoConnection(piano)
        Column(Modifier.padding(12.dp)) {
            Text("Screen orientation", style = MaterialTheme.typography.titleMedium)
            Text("Default follows your phone's own rotation setting", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (orientation in ORIENTATIONS) {
                    FilterChip(
                        selected = settings.orientation == orientation.value,
                        onClick = { settings.changeOrientation(orientation.value) },
                        label = { Text(orientation.label) },
                        leadingIcon = orientation.icon?.let {
                            { Box(Modifier.size(it).border(1.5.dp, LocalContentColor.current, RoundedCornerShape(2.dp))) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PianoConnection(piano: MidiPiano) {
    var usb by remember { mutableStateOf<UsbDevice?>(null) }
    var lastKey by remember(piano.name) { mutableStateOf<Int?>(null) }
    LaunchedEffect(piano) {
        while (true) {
            usb = piano.usbDevice()
            delay(1000)
        }
    }
    LaunchedEffect(piano) { piano.keyChanges.collect { if (it.down) lastKey = it.midi } }

    val name = usb?.productName ?: "Something"
    val status = when {
        piano.name != null -> "${piano.name} is connected by MIDI. Songs listen to it instead of the microphone."
        usb == null -> "Nothing is connected by USB. On the piano, use the square port marked USB TO HOST or MIDI. A flat port is usually for memory sticks."
        usb?.sendsMidi == true -> "$name has MIDI, but the phone couldn't open it. Unplug it and plug it in again."
        else -> "$name is connected by USB, but it doesn't send MIDI."
    }
    Column(Modifier.padding(12.dp)) {
        Text("Piano connection", style = MaterialTheme.typography.titleMedium)
        Text(status, style = MaterialTheme.typography.bodyMedium)
        if (piano.name != null) {
            Text(lastKey?.let { "Last key: ${noteName(it)}${it / 12 - 1}" } ?: "Press a piano key to test it", color = AppColors.heard)
        }
    }
}
