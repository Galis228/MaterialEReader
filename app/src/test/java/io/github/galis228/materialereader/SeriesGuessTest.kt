package io.github.galis228.materialereader

import io.github.galis228.materialereader.data.BookEntry
import io.github.galis228.materialereader.parse.BookFormat
import io.github.galis228.materialereader.data.SeriesGuess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesGuessTest {
    private fun b(id: String, title: String, author: String = "Анджей Сапковский", series: String = "", year: String = "") =
        BookEntry(id, title, author, BookFormat.EPUB, "$id.epub", false, 10, 100, series = series, year = year)

    @Test fun numbersInTitles() {
        assertEquals(3f, SeriesGuess.numberIn("Ведьмак. Том 3")!!, 0f)
        assertEquals(2f, SeriesGuess.numberIn("Дюна 2")!!, 0f)
        assertEquals(2f, SeriesGuess.numberIn("Война и мир. Часть II")!!, 0f)
        assertEquals(1f, SeriesGuess.numberIn("Книга первая. Начало")!!, 0f)
        assertEquals(null, SeriesGuess.numberIn("Мастер и Маргарита"))
    }

    @Test fun stemsAndNames() {
        assertEquals("Ведьмак", SeriesGuess.stem("Ведьмак. Последнее желание"))
        assertEquals("Assassin's Creed", SeriesGuess.stem("Assassin's Creed: Ренессанс"))
        assertEquals("Дюна", SeriesGuess.stem("Дюна 2"))
        assertEquals("Ведьмак", SeriesGuess.nameFor(listOf(b("1", "Ведьмак. Последнее желание"), b("2", "Ведьмак. Меч предназначения"))))
    }

    @Test fun suggestsAndOrders() {
        val books = listOf(
            b("2", "Ведьмак. Книга 2. Меч предназначения"), b("1", "Ведьмак. Книга 1. Последнее желание"),
            b("x", "Сезон гроз"), b("o", "Другая книга", author = "Кто-то"),
            b("s", "Ведьмак. Кровь эльфов", series = "Ведьмак"),
        )
        val s = SeriesGuess.suggestions(books, emptySet())
        assertEquals(1, s.size)
        assertEquals("Ведьмак", s[0].name)
        assertEquals(listOf("1", "2"), s[0].ids)
        assertTrue(SeriesGuess.suggestions(books, setOf(s[0].key)).isEmpty())
    }
}
