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

    class Pick(val name: String, val bytes: ByteArray) {
        val isPdf = bytes.startsWith("%PDF")
    }

    private val folder = File(context.filesDir, "songs").apply { mkdirs() }

    fun entries(): List<Entry> {
        val imported = folder.listFiles().orEmpty().map { Entry(it.nameWithoutExtension, it) }
        val builtIn = context.assets.list(ASSETS).orEmpty().map { Entry(it.removeSuffix(".mid"), null) }
        return imported.sortedBy { it.title } + builtIn.sortedBy { it.title }
    }

    suspend fun load(entry: Entry): Song = withContext(Dispatchers.IO) {
        parse(entry.title, entry.imported?.readBytes() ?: context.assets.open("$ASSETS/${entry.title}.mid").use { it.readBytes() })
    }

    suspend fun open(uri: Uri): Pick = withContext(Dispatchers.IO) {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Imported song"
        Pick(name, context.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
    }

    suspend fun save(name: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        parse(name, bytes)
        File(folder, name.replace('/', '_')).writeBytes(bytes)
    }

    private fun parse(title: String, bytes: ByteArray): Song =
        if (bytes.startsWith("MThd")) MidiParser.parse(title, bytes) else MusicXmlParser.parse(title, bytes)

    private companion object {
        const val ASSETS = "songs"

        fun ByteArray.startsWith(header: String) = copyOf(header.length).decodeToString() == header
    }
}
