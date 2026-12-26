package app.pianotutor.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.pianotutor.update.AppUpdates

@Composable
fun HomeScreen(
    updates: AppUpdates,
    onPlay: () -> Unit,
    onLibrary: () -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit,
    onUpdate: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).displayCutoutPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Piano Tutor", Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.displaySmall)
        val width = Modifier.width(260.dp)
        Button(onClick = onPlay, width) { Text("Play") }
        for ((label, open) in listOf("Library" to onLibrary, "Settings" to onSettings, "About" to onAbout)) {
            FilledTonalButton(onClick = open, width) { Text(label) }
        }
        updates.status?.let { Text(it) }
        updates.needsPermission?.let { Button(onClick = onUpdate, width) { Text("Update to ${it.version}") } }
    }
}
