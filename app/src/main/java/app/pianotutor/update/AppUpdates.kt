package app.pianotutor.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException

class AppUpdates(private val context: Context, private val waitUntilIdle: suspend () -> Unit) {
    var status by mutableStateOf<String?>(null)
        private set
    var needsPermission by mutableStateOf<Update?>(null)
        private set

    private var busy = false
    private var attempted: String? = null

    suspend fun run(asked: Boolean) {
        if (busy) return
        busy = true
        try {
            if (asked) status = "Checking for updates…"
            val update = Updater.check()
            val allowed = context.packageManager.canRequestPackageInstalls()
            needsPermission = update.takeUnless { allowed }
            when {
                update == null -> if (asked) show("You have the latest version")
                !allowed -> if (asked) askPermission()
                asked || update.version != attempted -> install(update)
            }
        } catch (_: IOException) {
            if (asked) show("Couldn't check for updates")
        } finally {
            status = null
            busy = false
        }
    }

    private suspend fun install(update: Update) {
        try {
            Updater.install(context, update, onProgress = { status = "Updating to ${update.version}: $it%" }) {
                status = null
                waitUntilIdle()
                attempted = update.version
                show("Installing ${update.version}. Open the app again when it closes.")
            }
        } catch (_: IOException) {
            show("Update download failed")
        }
    }

    private fun askPermission() {
        show("Allow Piano Tutor to install updates, then go back")
        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
    }

    private fun show(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}
