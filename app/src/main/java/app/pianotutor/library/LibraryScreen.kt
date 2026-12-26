package app.pianotutor.library

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.pianotutor.convert.ConverterScreen
import app.pianotutor.song.Song
import app.pianotutor.update.Update
import app.pianotutor.update.Updater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

private data class Pdf(val uri: Uri, val title: String)

@Composable
fun LibraryScreen(visible: Boolean, onPlay: (Song) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val library = remember { SongLibrary(context) }
    var entries by remember { mutableStateOf(library.entries()) }

    fun attempt(action: suspend () -> Unit) = scope.launch {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Toast.makeText(context, "Couldn't open that song: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun save(name: String, bytes: ByteArray) = attempt {
        library.save(name, bytes)
        entries = library.entries()
    }

    var pdf by remember { mutableStateOf<Pdf?>(null) }
    val importSong = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) attempt {
            val pick = library.open(uri)
            if (pick.isPdf) pdf = Pdf(uri, File(pick.name).nameWithoutExtension) else save(pick.name, pick.bytes)
        }
    }

    var update by remember { mutableStateOf<Update?>(null) }
    LaunchedEffect(Unit) { update = Updater.check() }

    if (!visible) return
    pdf?.let { (uri, title) ->
        ConverterScreen(
            pdf = uri,
            title = title,
            onConverted = {
                pdf = null
                save("$title.musicxml", it.encodeToByteArray())
            },
            onCrash = {
                pdf = null
                Toast.makeText(context, "The phone ran out of memory converting that PDF", Toast.LENGTH_LONG).show()
            },
            onClose = { pdf = null },
        )
        return
    }
    Column(Modifier.fillMaxSize().displayCutoutPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Piano Tutor", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            update?.let { UpdateButton(it) }
            OutlinedButton(onClick = { importSong.launch(arrayOf("*/*")) }) { Text("Import song") }
        }
        LazyColumn(Modifier.padding(top = 12.dp)) {
            items(entries) { entry ->
                Row(
                    Modifier.fillMaxWidth().clickable { attempt { onPlay(library.load(entry)) } }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(entry.title, Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.titleMedium)
                    entry.imported?.let { file ->
                        TextButton(onClick = {
                            file.delete()
                            entries = library.entries()
                        }) { Text("Remove") }
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun UpdateButton(update: Update) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<String?>(null) }
    Button(
        enabled = progress == null,
        onClick = {
            scope.launch {
                progress = "Starting…"
                Updater.install(context, update) { progress = it }
                progress = null
            }
        },
    ) { Text(progress ?: "Update to ${update.version}") }
}
