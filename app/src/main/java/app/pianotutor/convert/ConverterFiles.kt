package app.pianotutor.convert

import android.content.Context
import android.net.Uri
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.IOException

class ConverterFiles(private val context: Context, private val pdf: Uri, private val onCrash: () -> Unit) : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val path = request.url.path.orEmpty().removePrefix("/")
        if (request.url.host != HOST) return null
        val content = try {
            if (path == "song.pdf") context.contentResolver.openInputStream(pdf) else context.assets.open(path)
        } catch (_: IOException) {
            null
        }
        return WebResourceResponse(TYPES[path.substringAfterLast('.')] ?: "application/octet-stream", null, content)
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        onCrash()
        return true
    }

    companion object {
        private const val HOST = "appassets.androidplatform.net"
        const val PAGE = "https://$HOST/app.html"

        private val TYPES = mapOf(
            "html" to "text/html",
            "js" to "text/javascript",
            "wasm" to "application/wasm",
        )
    }
}
