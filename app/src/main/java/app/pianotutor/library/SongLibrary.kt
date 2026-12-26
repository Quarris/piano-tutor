package app.pianotutor.library

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.pianotutor.song.MidiParser
import app.pianotutor.song.MusicXmlParser
import app.pianotutor.song.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class SongLibrary(private val context: Context) {
    data class Entry(val title: String, val imported: File?)

    private val folder = File(context.filesDir, "songs").apply { mkdirs() }

    fun entries(): List<Entry> {
        val imported = folder.listFiles().orEmpty().map { Entry(it.nameWithoutExtension, it) }
        val builtIn = context.assets.list(ASSETS).orEmpty().map { Entry(it.removeSuffix(".mid"), null) }
        return imported.sortedBy { it.title } + builtIn.sortedBy { it.title }
    }

    suspend fun load(entry: Entry): Song = withContext(Dispatchers.IO) {
        parse(entry.title, entry.imported?.readBytes() ?: context.assets.open("$ASSETS/${entry.title}.mid").use { it.readBytes() })
    }

    suspend fun import(uri: Uri) = withContext(Dispatchers.IO) {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Imported song"
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        parse(name, bytes)
        File(folder, name.replace('/', '_')).writeBytes(bytes)
    }

    private fun parse(title: String, bytes: ByteArray): Song {
        val header = bytes.copyOf(4).decodeToString()
        require(header != "%PDF") { "PDFs must be converted to MusicXML first" }
        return if (header == "MThd") MidiParser.parse(title, bytes) else MusicXmlParser.parse(title, bytes)
    }

    private companion object {
        const val ASSETS = "songs"
    }
}
