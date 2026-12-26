package app.pianotutor.menu

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.pianotutor.BuildConfig
import app.pianotutor.ui.ScreenHeader
import app.pianotutor.update.AppUpdates

@Composable
fun AboutScreen(updates: AppUpdates, onUpdate: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().displayCutoutPadding().padding(16.dp)) {
        ScreenHeader("About", onBack)
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge)
            Text("Updates install by themselves when you open the app.")
            FilledTonalButton(onClick = onUpdate, enabled = updates.status == null) { Text(updates.status ?: "Check for updates") }
            TextButton(onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.REPO}#credits")))
            }) { Text("Source code and credits") }
        }
    }
}
