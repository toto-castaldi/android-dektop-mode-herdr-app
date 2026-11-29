package io.github.totocastaldi.herdrdesktop.terminal

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Glyphs of the fallback fonts stay in their cell, and graphemes no font has are drawn as U+FFFD (BUG-004). */
@RunWith(AndroidJUnit4::class)
class CellPainterGlyphTest {
    private val fonts = TerminalFonts.get(InstrumentationRegistry.getInstrumentation().targetContext.assets)
    private val painter = CellPainter(TEXT_SIZE, fonts)
    private val cell = painter.metrics

    @Test
    fun agentSymbolsAreDrawnInsideTheirCell() {
        for (symbol in TerminalFontsTest.AGENT_SYMBOLS) {
            val pixels = draw(symbol)

            assertTrue("$symbol is not drawn", inked(pixels, 0, cell.widthPx))
            // One pixel of antialiasing may touch the next cell.
            assertTrue("$symbol covers the next cell", !inked(pixels, cell.widthPx + 1, cell.widthPx * COLUMNS))
        }
    }

    @Test
    fun aGraphemeNoFontHasIsDrawnAsTheReplacementCharacter() {
        // U+0378 is unassigned: no font has it.
        val unknown = draw("͸")

        assertTrue(unknown.sameAs(draw("�")))
        assertTrue(!inked(unknown, cell.widthPx + 1, cell.widthPx * COLUMNS))
    }

    @Test
    fun theGridDoesNotMoveAfterAMissingGlyph() {
        assertTrue(draw("͸", after = "x").sameAs(draw("�", after = "x")))
        assertEquals(draw(" ", after = "x").let { column(it, 1) }, column(draw("͸", after = "x"), 1))
    }

    private fun draw(text: String, after: String = " "): Bitmap {
        val cells = listOf(text, after, " ").map { Cell(it, null, null, CellAttributes(0), CellWidth.NARROW) }
        val screen = ScreenSnapshot(TerminalSize(COLUMNS, 1), FOREGROUND, BACKGROUND, null, cells)
        val bitmap = Bitmap.createBitmap(cell.widthPx * COLUMNS, cell.heightPx, Bitmap.Config.ARGB_8888)
        painter.draw(Canvas(bitmap), screen, focused = false, bitmap.width.toFloat(), bitmap.height.toFloat())
        return bitmap
    }

    private fun inked(bitmap: Bitmap, from: Int, to: Int): Boolean =
        (from until to).any { x -> (0 until bitmap.height).any { y -> bitmap.getPixel(x, y) != OPAQUE_BACKGROUND } }

    private fun column(bitmap: Bitmap, column: Int): List<Int> =
        (column * cell.widthPx until (column + 1) * cell.widthPx).flatMap { x ->
            (0 until bitmap.height).map { y -> bitmap.getPixel(x, y) }
        }

    private companion object {
        const val TEXT_SIZE = 40f
        const val COLUMNS = 3
        const val FOREGROUND = 0xFFFFFF
        const val BACKGROUND = 0x000000
        const val OPAQUE_BACKGROUND = 0xFF000000.toInt()
    }
}
