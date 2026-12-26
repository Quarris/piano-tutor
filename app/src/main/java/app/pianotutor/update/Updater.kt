package app.pianotutor.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.IntentCompat
import app.pianotutor.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class Update(val version: String, val url: String)

object Updater {
    suspend fun check(): Update? = withContext(Dispatchers.IO) {
        if (BuildConfig.REPO.isEmpty()) return@withContext null
        try {
            val body = open("https://api.github.com/repos/${BuildConfig.REPO}/releases/latest").inputStream.use { it.readBytes() }
            val release = JSONObject(body.decodeToString())
            val version = release.getString("tag_name").removePrefix("v")
            val assets = release.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") }
            if (apk != null && isNewer(version, BuildConfig.VERSION_NAME)) Update(version, apk.getString("browser_download_url")) else null
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
    }

    suspend fun install(context: Context, update: Update, onProgress: (String) -> Unit) {
        val packages = context.packageManager
        if (!packages.canRequestPackageInstalls()) {
            Toast.makeText(context, "Allow Piano Tutor to install updates, then tap update again", Toast.LENGTH_LONG).show()
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            return
        }
        val installer = packages.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        try {
            val id = withContext(Dispatchers.IO) { installer.createSession(params) }
            installer.openSession(id).use { session ->
                download(update, session, onProgress)
                onProgress("Installing…")
                val result = PendingIntent.getBroadcast(
                    context, id, Intent(context, InstallReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                session.commit(result.intentSender)
            }
        } catch (_: IOException) {
            Toast.makeText(context, "Update download failed", Toast.LENGTH_LONG).show()
        }
    }

    private suspend fun download(update: Update, session: PackageInstaller.Session, onProgress: (String) -> Unit) =
        withContext(Dispatchers.IO) {
            val connection = open(update.url)
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                session.openWrite("update.apk", 0, total).use { output ->
                    val buffer = ByteArray(1 shl 16)
                    var done = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        done += count
                        if (total > 0) withContext(Dispatchers.Main) { onProgress("Downloading ${done * 100 / total}%") }
                    }
                    session.fsync(output)
                }
            }
        }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 30_000
    }

    internal fun isNewer(candidate: String, current: String): Boolean {
        val (new, old) = listOf(candidate, current).map { version -> version.split(".").map { it.toIntOrNull() ?: 0 } }
        return (0 until maxOf(new.size, old.size)).map { new.getOrElse(it) { 0 } - old.getOrElse(it) { 0 } }
            .firstOrNull { it != 0 }?.let { it > 0 } ?: false
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                    ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            else -> Toast.makeText(
                context,
                "Update failed: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
}
