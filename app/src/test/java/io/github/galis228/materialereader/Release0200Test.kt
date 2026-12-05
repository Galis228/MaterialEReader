package io.github.galis228.materialereader

import io.github.galis228.materialereader.data.Achievement
import io.github.galis228.materialereader.data.ChapterTime
import io.github.galis228.materialereader.parse.Block
import io.github.galis228.materialereader.parse.Chapter
import io.github.galis228.materialereader.parse.ParsedBook
import io.github.galis228.materialereader.ui.editDistance
import io.github.galis228.materialereader.ui.fold
import io.github.galis228.materialereader.ui.foldContains
import io.github.galis228.materialereader.ui.searchBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Release0200Test {
    private val books = listOf<Long>(1, 5, 10, 20, 50, 100, 200, 300, 500, 1000)

    @Test fun achievementClimbsLevelByLevel() {
        val a = Achievement("📚", "Книжная полка", "Дочитать %n книг", 27, books)
        assertEquals(4, a.level)                 // 1, 5, 10, 20 reached
        assertEquals(50L, a.need)
        assertEquals("Платина", a.tierName)
        assertEquals("Дочитать 50 книг", a.hint)
        assertEquals((27 - 20) / 30f, a.fraction, 0.001f) // from 20 towards 50
        assertFalse(a.maxed)
        val top = a.copy(have = 5000)
        assertTrue(top.maxed); assertEquals(10, top.level); assertEquals(1f, top.fraction, 0f)
        assertEquals("Миф", top.tierName)
        val none = a.copy(have = 0)
        assertFalse(none.done); assertEquals("", none.tierName)
    }

    @Test fun bigNumbersAreReadable() {
        assertEquals("1 000 000", Achievement.fmt(1_000_000))
        assertEquals("Миф 3", Achievement.tierName(12))
    }

    @Test fun searchIgnoresYoAndCase() {
        assertEquals("еще ежик", fold("ЕЩЁ Ёжик"))
        assertTrue(foldContains("Ёлка в лесу", "елка"))
        assertTrue(foldContains("ёлка", ""))
        assertEquals(1, editDistance("расколников", "раскольников", 2))
        assertEquals(3, editDistance("кот", "собака", 2)) // stops early: more than the limit
    }

    @Test fun bookSearchFindsTyposAndYo() {
        val book = ParsedBook("t", "a", listOf(
            Block(Block.Kind.PARAGRAPH, "Раскольников вышел на улицу и ещё долго стоял."),
            Block(Block.Kind.PARAGRAPH, "Соня ждала Раскольникова у моста."),
        ), listOf(Chapter("Часть первая", 0)))
        assertEquals(1, searchBook(book, "еще").size)          // «ещё» found by «еще»
        assertEquals(2, searchBook(book, "раскольников").size) // exact, any case
        assertEquals(2, searchBook(book, "расколников").size)  // a typo: both forms of the name
        assertTrue(searchBook(book, "мостик").isEmpty() || searchBook(book, "мостик").all { it.match.startsWith("мост") })
    }

    @Test fun slowestChapterPerWord() {
        val words = mapOf(0 to 1000, 1 to 1000, 2 to 100)
        val times = mapOf(0 to 10 * 60_000L, 1 to 25 * 60_000L, 2 to 60_000L)
        assertEquals(1 to 25, ChapterTime.slowest(times) { words[it] ?: 0 })
        // one chapter only: nothing to compare
        assertEquals(null, ChapterTime.slowest(mapOf(0 to 10 * 60_000L)) { 1000 })
    }
}
