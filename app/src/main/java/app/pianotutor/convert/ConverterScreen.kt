package app.pianotutor.convert

import android.annotation.SuppressLint
import android.net.Uri
import android.util.Base64
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.IOException
import kotlin.concurrent.thread

private sealed interface Step {
    data class Asking(val problem: String?) : Step
    data object Downloading : Step
    data object Reading : Step
}

@Composable
fun ConverterScreen(pdf: Uri, title: String, onConverted: (String) -> Unit, onCrash: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val models = remember { MusicModels(context) }
    var step by remember { mutableStateOf(if (models.ready) Step.Reading else Step.Asking(null)) }
    var downloaded by remember { mutableStateOf(0L) }
    var page by remember { mutableStateOf("Reading the music") }

    BackHandler(onBack = onClose)
    Column(
        Modifier.fillMaxSize().displayCutoutPadding().padding(horizontal = 24.dp, vertical = 16.dp).keepScreenOn(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Converting $title", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, maxLines = 1)
            OutlinedButton(onClick = onClose) { Text("Cancel") }
        }
        when (val now = step) {
            is Step.Asking -> {
                Text(now.problem ?: "The first PDF needs a music reader. It's a ${megabytes(MusicModels.DOWNLOAD_SIZE)} MB download, which is then kept.")
                Button(onClick = { step = if (models.ready) Step.Reading else Step.Downloading }) {
                    Text(if (now.problem == null) "Download and convert" else "Try again")
                }
            }
            Step.Downloading -> {
                Text("Getting ready: ${megabytes(downloaded)} of ${megabytes(MusicModels.DOWNLOAD_SIZE)} MB")
                LinearProgressIndicator({ downloaded.toFloat() / MusicModels.DOWNLOAD_SIZE }, Modifier.fillMaxWidth())
                LaunchedEffect(Unit) {
                    step = try {
                        models.download { downloaded = it }
                        Step.Reading
                    } catch (_: IOException) {
                        Step.Asking("The music reader couldn't be downloaded. Check your connection and try again.")
                    }
                }
            }
            Step.Reading -> {
                Text(page)
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Converter(
                    pdf = pdf,
                    models = models,
                    onPage = { number, total -> page = "Reading page $number of $total" },
                    onConverted = onConverted,
                    onFailed = { step = Step.Asking(it) },
                    onCrash = onCrash,
                )
            }
        }
    }
}

private fun megabytes(bytes: Long) = (bytes + 500_000) / 1_000_000

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun Converter(
    pdf: Uri,
    models: MusicModels,
    onPage: (Int, Int) -> Unit,
    onConverted: (String) -> Unit,
    onFailed: (String) -> Unit,
    onCrash: () -> Unit,
) {
    val reader = remember { MusicReader(models::file) }
    AndroidView(
        // The page only runs the reader. A web page that small would still paint over the whole screen.
        modifier = Modifier.size(1.dp).alpha(0f),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                webViewClient = ConverterFiles(context, pdf, onCrash)
                addJavascriptInterface(ConverterCalls(this, reader, onPage, onConverted, onFailed), "pianoTutor")
                loadUrl(ConverterFiles.PAGE)
            }
        },
        onRelease = {
            it.destroy()
            thread { reader.close() }
        },
    )
}

private class ConverterCalls(
    private val view: View,
    private val reader: MusicReader,
    private val onPage: (Int, Int) -> Unit,
    private val onConverted: (String) -> Unit,
    private val onFailed: (String) -> Unit,
) {
    @JavascriptInterface
    fun run(model: String, shapes: String, data: String): String {
        val output = reader.run(model, Tensors(shapes, Base64.decode(data, Base64.DEFAULT)))
        return "${output.shapes}|${Base64.encodeToString(output.data, Base64.NO_WRAP)}"
    }

    @JavascriptInterface
    fun progress(page: Int, total: Int) {
        view.post { onPage(page, total) }
    }

    @JavascriptInterface
    fun save(musicXml: String) {
        view.post { onConverted(musicXml) }
    }

    @JavascriptInterface
    fun fail(kind: String) {
        view.post { onFailed(FAILURES[kind] ?: "Something went wrong. Please try again.") }
    }

    private companion object {
        val FAILURES = mapOf(
            "no-music" to "No printed sheet music was found in that file.",
            "unreadable" to "That file can't be opened. It may be damaged or password protected.",
            "too-large" to "That file is too large. The limit is 200 MB and 200 pages.",
        )
    }
}
