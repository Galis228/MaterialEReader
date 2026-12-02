package io.github.galis228.materialereader

import io.github.galis228.materialereader.ui.RulerCfg
import io.github.galis228.materialereader.ui.RulerStyle
import io.github.galis228.materialereader.ui.ai.AiLooks
import io.github.galis228.materialereader.ui.ai.parseWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Release0150Test {
    @Test fun rulerKeepsFiveLinesAndMoves() {
        val c = RulerCfg(on = true, style = RulerStyle.FRAME, lines = 5, vol = false, top = false)
        val back = RulerCfg.of(c.json())
        assertEquals(5, back.lines)
        assertEquals(false, back.vol)
        assertEquals(false, back.top)
        assertEquals(RulerStyle.FRAME, back.style)
        // old settings without the new keys: volume keys and «to the top» are on
        val old = RulerCfg.of("""{"on":true,"st":"BAR","ln":7}""")
        assertEquals(5, old.lines)
        assertTrue(old.vol && old.top)
    }

    @Test fun wordsFromTheAnswer() {
        val w = parseWords("Трудные слова:\n- **палаццо** — дворец знатной семьи.\n- **кондотьер** – командир наёмников\nПросто текст")
        assertEquals(listOf("палаццо" to "дворец знатной семьи", "кондотьер" to "командир наёмников"), w)
    }

    @Test fun everyScreenHasNamedLooks() {
        assertEquals(10, AiLooks.SCREENS.size)
        assertEquals(4, AiLooks.screen("map").vars.size)
        assertTrue(AiLooks.SCREENS.all { s -> s.vars.size >= 3 && s.vars.all { it.name.isNotBlank() } })
        assertEquals(listOf("Связи", "Досье", "Стороны", "Действующие лица"), AiLooks.screen("map").vars.map { it.name })
    }
}
