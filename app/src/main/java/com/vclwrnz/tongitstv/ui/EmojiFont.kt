package com.vclwrnz.tongitstv.ui

import android.content.Context
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle

/**
 * The iOS emoji font (app/src/main/assets/fonts/emoji.ttf). Every emoji drawn in the game uses it instead of the phone's own emoji.
 * If the file is missing or cannot load, [emojify] leaves the text alone and the system emoji are used.
 */
object EmojiFonts {
    private var cached: FontFamily? = null
    private var tried = false

    fun get(ctx: Context): FontFamily? {
        if (!tried) {
            tried = true
            cached = try { FontFamily(Typeface.createFromAsset(ctx.assets, "fonts/emoji.ttf")) } catch (_: Throwable) { null }
        }
        return cached
    }
}

@Composable
fun rememberEmojiFont(): FontFamily? {
    val ctx = LocalContext.current.applicationContext
    return remember { EmojiFonts.get(ctx) }
}

private fun isEmojiCp(cp: Int): Boolean = when {
    cp >= 0x1F000 -> true
    cp == 0x2660 || cp == 0x2663 || cp == 0x2665 || cp == 0x2666 -> false   // card suits stay normal text
    cp in 0x2600..0x27BF -> true
    cp in 0x2B00..0x2BFF -> true
    cp in 0x2300..0x23FF -> true
    cp == 0x200D || cp == 0xFE0F || cp == 0x20E3 -> true
    else -> false
}

/** The text with every emoji (and joined sequences like 👩‍👧) set in the emoji font. [hide] makes them invisible (for the outline layer). */
fun emojify(text: String, font: FontFamily?, hide: Boolean = false): AnnotatedString {
    if (font == null) return AnnotatedString(text)
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            val emoji = isEmojiCp(text.codePointAt(i))
            var j = i
            while (j < text.length && isEmojiCp(text.codePointAt(j)) == emoji) j += Character.charCount(text.codePointAt(j))
            val part = text.substring(i, j)
            if (emoji) withStyle(SpanStyle(fontFamily = font, color = if (hide) Color.Transparent else Color.Unspecified)) { append(part) }
            else append(part)
            i = j
        }
    }
}
