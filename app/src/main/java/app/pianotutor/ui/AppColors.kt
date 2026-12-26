package app.pianotutor.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

object AppColors {
    val background = Color(0xFF12141A)
    val rightHand = Color(0xFF4FA3FF)
    val leftHand = Color(0xFFFF9F43)
    val heard = Color(0xFF3DDC97)
    val wrong = Color(0xFFFF5C5C)
    val pressed = Color(0xFF9AA3B5)
    val whiteKey = Color(0xFFF4F5F7)
    val blackKey = Color(0xFF1C1F27)
    val lane = Color(0xFF242833)

    val scheme = darkColorScheme(
        primary = rightHand,
        onPrimary = background,
        background = background,
        surface = background,
        secondaryContainer = lane,
    )
}
