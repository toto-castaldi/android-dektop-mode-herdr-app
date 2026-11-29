package io.github.totocastaldi.herdrdesktop.terminal

import android.content.res.AssetManager
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily

/**
 * The terminal font, JetBrains Mono (OFL-1.1, `assets/terminal-font/`), with its real bold, italic and
 * bold italic faces. Glyphs it lacks come, in order, from Noto Sans Symbols 2 and Noto Sans Symbols (OFL-1.1,
 * same folder: the symbols coding agents draw, BUG-004) and then from the system's monospace fallback (CJK,
 * emoji). If the assets cannot be read the system monospace font is used for every face.
 */
class TerminalFonts private constructor(
    val regular: Typeface,
    val bold: Typeface,
    val italic: Typeface,
    val boldItalic: Typeface
) {
    fun face(bold: Boolean, italic: Boolean): Typeface = when {
        bold && italic -> boldItalic
        bold -> this.bold
        italic -> this.italic
        else -> regular
    }

    companion object {
        private const val DIR = "terminal-font"
        private const val FAMILY = "JetBrainsMono"
        private const val SYSTEM_FALLBACK = "monospace"
        private val SYMBOL_FALLBACKS = listOf("NotoSansSymbols2-Regular", "NotoSansSymbols-Regular")

        @Volatile
        private var loaded: TerminalFonts? = null

        /** The fonts, read once from [assets]. */
        fun get(assets: AssetManager): TerminalFonts = loaded ?: synchronized(this) {
            loaded ?: load(assets).also { loaded = it }
        }

        /** The system monospace font for every face, without assets (tests, previews). */
        val SYSTEM = TerminalFonts(Typeface.MONOSPACE, Typeface.MONOSPACE, Typeface.MONOSPACE, Typeface.MONOSPACE)

        private fun load(assets: AssetManager): TerminalFonts = runCatching {
            fun family(file: String) = FontFamily.Builder(Font.Builder(assets, "$DIR/$file.ttf").build()).build()
            val symbols = SYMBOL_FALLBACKS.map(::family)
            fun face(name: String): Typeface {
                val builder = Typeface.CustomFallbackBuilder(family("$FAMILY-$name"))
                symbols.forEach(builder::addCustomFallback)
                return builder.setSystemFallback(SYSTEM_FALLBACK).build()
            }
            TerminalFonts(face("Regular"), face("Bold"), face("Italic"), face("BoldItalic"))
        }.getOrDefault(SYSTEM)
    }
}
