package app.pianotutor.convert

import ai.onnxruntime.OrtException
import android.annotation.SuppressLint
import android.net.Uri
import android.util.Base64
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.IOException
import java.util.concurrent.CancellationException
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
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
                val progress = remember { ReadingProgress() }
                Converter(pdf, models, progress, onConverted, onFailed = { step = Step.Asking(it) }, onCrash)
                Progress(progress)
            }
        }
    }
}

@Composable
private fun Progress(progress: ReadingProgress) {
    val stage = when {
        progress.pages == 0 -> "Opening the file"
        progress.tilesLeft > 0 -> "Looking at the page"
        progress.staves.isEmpty() -> "Finding the staves"
        else -> "Reading the notes"
    }
    Row {
        Text(if (progress.pages > 1) "Page ${progress.page} of ${progress.pages}: ${stage.lowercase()}" else stage, Modifier.weight(1f))
        if (progress.pages > 0) Text("${(progress.share * 100).toInt()}%")
    }
    if (progress.pages == 0) LinearProgressIndicator(Modifier.fillMaxWidth()) else LinearProgressIndicator({ progress.share }, Modifier.fillMaxWidth())
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(progress.staves) { index, stave ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Stave ${index + 1}", Modifier.width(72.dp))
                LinearProgressIndicator({ stave.read }, Modifier.weight(1f))
                Text("${stave.notes} notes", Modifier.width(80.dp), textAlign = TextAlign.End)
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
    progress: ReadingProgress,
    onConverted: (String) -> Unit,
    onFailed: (String) -> Unit,
    onCrash: () -> Unit,
) {
    var calls by remember { mutableStateOf<ConverterCalls?>(null) }
    AndroidView(
        // The page only runs the reader. A web page that small would still paint over the whole screen.
        modifier = Modifier.size(1.dp).alpha(0f),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                webViewClient = ConverterFiles(context, pdf, onCrash)
                addJavascriptInterface(ConverterCalls(this, models, progress, onConverted, onFailed).also { calls = it }, "pianoTutor")
                loadUrl(ConverterFiles.PAGE)
            }
        },
        onRelease = {
            it.destroy()
            calls?.close()
        },
    )
}

private class ConverterCalls(
    private val page: WebView,
    models: MusicModels,
    private val progress: ReadingProgress,
    private val onConverted: (String) -> Unit,
    private val onFailed: (String) -> Unit,
) : AutoCloseable {
    private val reader = MusicReader(models::file)
    private val workers = Executors.newFixedThreadPool(MusicReader.THREADS)
    private val staveWorker = Executors.newSingleThreadExecutor()
    private var staves = 0

    init {
        work { reader.load() }
    }

    @JavascriptInterface
    fun tile(id: Int, data: String) = work {
        answer(id, encode(reader.classify(decode(data))))
        page.post { progress.tileSeen() }
    }

    @JavascriptInterface
    fun stave(id: Int, data: String) {
        val stave = staves++
        work(staveWorker) {
            val symbols = reader.readStave(decode(data)) { share, isNote -> page.post { progress.symbolRead(stave, share, isNote) } }
            answer(id, encode(symbols))
            page.post { progress.staveRead(stave) }
        }
    }

    @JavascriptInterface
    fun run(id: Int, model: String, shapes: String, data: String) = work {
        val output = reader.run(model, Tensors(shapes, decode(data)))
        answer(id, "${output.shapes}|${encode(output.data)}")
    }

    @JavascriptInterface
    fun page(number: Int, total: Int, tiles: Int) {
        page.post { progress.startPage(number, total, tiles) }
    }

    @JavascriptInterface
    fun staves(total: Int) {
        staves = 0
        page.post { progress.startStaves(total) }
        work { reader.finishTiles() }
    }

    @JavascriptInterface
    fun save(musicXml: String) {
        page.post { onConverted(musicXml) }
    }

    @JavascriptInterface
    fun fail(kind: String) {
        page.post { onFailed(FAILURES[kind] ?: "Something went wrong. Please try again.") }
    }

    private fun work(worker: Executor = workers, job: () -> Unit) = worker.execute {
        try {
            job()
        } catch (_: CancellationException) {
        } catch (_: OrtException) {
            fail("")
        }
    }

    private fun answer(id: Int, reply: String) {
        page.post { page.evaluateJavascript("answer($id, '$reply')", null) }
    }

    private fun encode(data: ByteArray) = Base64.encodeToString(data, Base64.NO_WRAP)
    private fun decode(data: String) = Base64.decode(data, Base64.DEFAULT)

    override fun close() {
        val all = listOf(workers, staveWorker)
        all.forEach { it.shutdownNow() }
        thread {
            all.forEach { it.awaitTermination(1, TimeUnit.MINUTES) }
            reader.close()
        }
    }

    private companion object {
        val FAILURES = mapOf(
            "no-music" to "No printed sheet music was found in that file.",
            "unreadable" to "That file can't be opened. It may be damaged or password protected.",
            "too-large" to "That file is too large. The limit is 200 MB and 200 pages.",
        )
    }
}
