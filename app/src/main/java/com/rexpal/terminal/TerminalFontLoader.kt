package com.rexpal.terminal

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

data class TerminalTypefaces(
    val regular: Typeface,
    val bold: Typeface,
    val italic: Typeface,
    val boldItalic: Typeface,
)

object TerminalFontLoader {
    private const val REGULAR_ASSET = "fonts/JetBrainsMonoNerdFontMono-Regular.ttf"
    private const val BOLD_ASSET = "fonts/JetBrainsMonoNerdFontMono-Bold.ttf"
    private const val ITALIC_ASSET = "fonts/JetBrainsMonoNerdFontMono-Italic.ttf"
    private const val BOLD_ITALIC_ASSET = "fonts/JetBrainsMonoNerdFontMono-BoldItalic.ttf"

    @Volatile
    private var cachedTypefaces: TerminalTypefaces? = null

    @Volatile
    private var cachedComposeFamily: FontFamily? = null

    fun loadTypefaces(context: Context): TerminalTypefaces {
        cachedTypefaces?.let { return it }
        val assets = context.applicationContext.assets
        val loaded = runCatching {
            TerminalTypefaces(
                regular = Typeface.createFromAsset(assets, REGULAR_ASSET),
                bold = Typeface.createFromAsset(assets, BOLD_ASSET),
                italic = Typeface.createFromAsset(assets, ITALIC_ASSET),
                boldItalic = Typeface.createFromAsset(assets, BOLD_ITALIC_ASSET),
            )
        }.getOrElse {
            TerminalTypefaces(
                regular = Typeface.MONOSPACE,
                bold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD),
                italic = Typeface.create(Typeface.MONOSPACE, Typeface.ITALIC),
                boldItalic = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD_ITALIC),
            )
        }
        cachedTypefaces = loaded
        return loaded
    }

    fun composeFontFamily(context: Context): FontFamily {
        cachedComposeFamily?.let { return it }
        val assets = context.applicationContext.assets
        val family = runCatching {
            FontFamily(
                Font(REGULAR_ASSET, assets, FontWeight.Normal, FontStyle.Normal),
                Font(BOLD_ASSET, assets, FontWeight.Bold, FontStyle.Normal),
                Font(ITALIC_ASSET, assets, FontWeight.Normal, FontStyle.Italic),
                Font(BOLD_ITALIC_ASSET, assets, FontWeight.Bold, FontStyle.Italic),
            )
        }.getOrElse { FontFamily.Monospace }
        cachedComposeFamily = family
        return family
    }
}
