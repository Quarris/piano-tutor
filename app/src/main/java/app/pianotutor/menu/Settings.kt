package app.pianotutor.menu

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

class Settings(context: Context) {
    private val store = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var easyChords by mutableStateOf(store.getBoolean(EASY_CHORDS, false))
        private set

    fun changeEasyChords(on: Boolean) {
        easyChords = on
        store.edit { putBoolean(EASY_CHORDS, on) }
    }

    private companion object {
        const val EASY_CHORDS = "acceptMost"
    }
}
