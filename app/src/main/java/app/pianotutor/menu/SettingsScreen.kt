package app.pianotutor.menu

import android.content.pm.ActivityInfo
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.pianotutor.ui.ScreenHeader

private class Orientation(val label: String, val value: Int, val icon: DpSize? = null)

private val ORIENTATIONS = listOf(
    Orientation("Default", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
    Orientation("Auto-rotate", ActivityInfo.SCREEN_ORIENTATION_SENSOR),
    Orientation("Portrait", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, DpSize(10.dp, 18.dp)),
    Orientation("Landscape", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, DpSize(18.dp, 10.dp)),
)

@Composable
fun SettingsScreen(settings: Settings, onBack: () -> Unit) {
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
