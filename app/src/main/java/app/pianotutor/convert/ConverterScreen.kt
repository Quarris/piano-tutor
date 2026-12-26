package app.pianotutor.convert

import android.annotation.SuppressLint
import android.net.Uri
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.pianotutor.ui.AppColors

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ConverterScreen(pdf: Uri, title: String, onConverted: (String) -> Unit, onCrash: () -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().displayCutoutPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Converting $title", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, maxLines = 1)
            OutlinedButton(onClick = onClose) { Text("Cancel") }
        }
        AndroidView(
            modifier = Modifier.weight(1f),
            factory = { context ->
                WebView(context).apply {
                    setBackgroundColor(AppColors.background.toArgb())
                    keepScreenOn = true
                    settings.javaScriptEnabled = true
                    webViewClient = ConverterFiles(context, pdf, onCrash)
                    addJavascriptInterface(ConverterResult(this, onConverted), "pianoTutor")
                    loadUrl(ConverterFiles.PAGE)
                }
            },
            onRelease = WebView::destroy,
        )
    }
}

private class ConverterResult(private val view: View, private val onConverted: (String) -> Unit) {
    @JavascriptInterface
    fun save(musicXml: String) {
        view.post { onConverted(musicXml) }
    }
}
