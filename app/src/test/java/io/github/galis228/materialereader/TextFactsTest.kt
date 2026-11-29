package io.github.galis228.materialereader

import io.github.galis228.materialereader.ai.IntelRules
import io.github.galis228.materialereader.ai.TextFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextFactsTest {
    private val text = """
        Женя вошла в комнату. Его жена спала, а женщина у окна молчала.
        Роберт посмотрел на Женю и сказал Роберту-младшему пару слов. Потом Женей восхищались все.
        — Где Константин Голгофский? — спросила она. Голгофского нигде не было.
        Константин пришёл позже, и Голгофскому налили чаю. Жене было скучно.
        Он думал о жене.
    """.trimIndent()

    @Test fun shortNameDoesNotCountCommonWords() {
        // Женя, Женю, Женей — three; «жена», «женщина», «жене» lowercase and «Жене» at a sentence start don't count
        assertEquals(3, TextFacts.count(text, "Женя"))
    }

    @Test fun fullNameCountsOncePerMention() {
        // «Константин Голгофский», «Голгофского», «Константин», «Голгофскому»
        assertEquals(4, TextFacts.count(text, "Константин Голгофский"))
    }

    @Test fun stemsJoinCaseForms() {
        assertEquals(TextFacts.stem("Роберт"), TextFacts.stem("Робертом"))
        assertEquals(TextFacts.stem("Голгофский"), TextFacts.stem("Голгофского"))
        assertEquals(TextFacts.stem("Женя"), TextFacts.stem("Женю"))
    }

    @Test fun candidatesFindNamesNotPronouns() {
        val c = TextFacts.candidates(text).map { it.form }
        assertTrue(c.any { it.startsWith("Жен") })
        assertTrue(c.any { it.startsWith("Голгоф") })
        assertFalse(c.any { it == "Он" || it == "Его" || it == "Где" })
    }

    @Test fun titlesAreNotNameless() {
        assertFalse(IntelRules.looksNameless("лорд Эмброуз"))
        assertTrue(IntelRules.looksNameless("незнакомец в плаще"))
        assertEquals(setOf(TextFacts.stem("Эмброуз")), TextFacts.nameStems("лорд Эмброуз"))
    }

    @Test fun headingsWithoutContents() {
        assertTrue(TextFacts.looksLikeHeading("Глава 3", 500))
        assertTrue(TextFacts.looksLikeHeading("* * *", 0))
        assertTrue(TextFacts.looksLikeHeading("IV", 300))
        assertTrue(TextFacts.looksLikeHeading("ПЕСНЯ О ПИНГВИНЕ", 300))
        assertFalse(TextFacts.looksLikeHeading("Он пришёл домой.", 300))
        assertEquals("«Константин сидел у окна…»", TextFacts.firstWords("Константин сидел у окна и думал", 4))
    }

    @Test fun templateDescriptionsAreCleaned() {
        assertEquals("Ищет брата по всему городу", TextFacts.cleanAbout("Персонаж повести, который ищет брата по всему городу"))
        assertTrue(TextFacts.weakAbout("Персонаж повести"))
        assertFalse(TextFacts.weakAbout("Старший брат героя, весельчак и задира"))
    }

    @Test fun manyMentionsAreNeverMinor() {
        assertFalse(TextFacts.minorByCounts(91, 6, 400))
        assertTrue(TextFacts.minorByCounts(3, 1, 400))
    }

    @Test fun togetherCountsPairs() {
        val paras = listOf("Роберт и Женя спорили.", "Женя ушла. Роберт остался.", "Константин молчал.")
        val t = TextFacts.together(paras, listOf(TextFacts.stem("Роберт"), TextFacts.stem("Женя"), TextFacts.stem("Константин")))
        assertEquals(2, t.values.maxOrNull())
    }
}
