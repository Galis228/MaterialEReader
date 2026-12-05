package io.github.galis228.materialereader

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.em
import io.github.galis228.materialereader.data.ChapterDecor
import io.github.galis228.materialereader.data.ReaderFont
import io.github.galis228.materialereader.ui.BlockSpec
import io.github.galis228.materialereader.ui.forSlice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Release0190Test {
    private val spec = BlockSpec(TextStyle(textIndent = TextIndent(firstLine = 1.5.em)), 0f, 0f, 0f, 0f, hang = true)

    @Test fun openingQuoteHangsIntoTheIndent() {
        val quoted = spec.forSlice(0, "«Ну что же», — сказал он.").textIndent!!.firstLine
        assertEquals(1.0f, quoted.value, 0.001f)
        // a dialogue dash and a letter keep the full indent
        assertEquals(1.5f, spec.forSlice(0, "— Ну что же?").textIndent!!.firstLine.value, 0.001f)
        assertEquals(1.5f, spec.forSlice(0, "Ну что же.").textIndent!!.firstLine.value, 0.001f)
        // a continuation on the next page has no indent at all
        assertEquals(0f, spec.forSlice(12, "«Ну").textIndent!!.firstLine.value, 0.001f)
        // and with the setting off nothing changes
        assertEquals(1.5f, spec.copy(hang = false).forSlice(0, "«Ну что же»").textIndent!!.firstLine.value, 0.001f)
    }

    @Test fun newFontAndOrnamentsHaveNames() {
        assertTrue(ReaderFont.GOLOS.label.startsWith("Golos"))
        assertEquals(ChapterDecor.NONE, ChapterDecor.valueOf("NONE"))
        assertTrue(ChapterDecor.entries.filter { it != ChapterDecor.NONE && it != ChapterDecor.LINE }.all { it.glyph.isNotBlank() })
    }
}
