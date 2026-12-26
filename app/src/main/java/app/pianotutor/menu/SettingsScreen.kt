package app.pianotutor.menu

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pianotutor.ui.ScreenHeader

@Composable
fun SettingsScreen(settings: Settings, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().displayCutoutPadding().padding(16.dp)) {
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
    }
}
