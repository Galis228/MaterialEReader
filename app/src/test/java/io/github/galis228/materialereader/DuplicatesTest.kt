package io.github.galis228.materialereader

import io.github.galis228.materialereader.data.normTitle
import io.github.galis228.materialereader.data.sameBook
import org.junit.Assert.*
import org.junit.Test

class DuplicatesTest {
    @Test fun sameBookAcrossEditions() {
        assertTrue(sameBook("Тайные виды на гору Фудзи", "Виктор Пелевин", "Тайные виды на гору Фудзи", "Виктор Олегович Пелевин"))
        assertTrue(sameBook("Человек недостойный", "Осаму Дадзай", "ЧЕЛОВЕК НЕДОСТОЙНЫЙ (сборник)", ""))
        assertTrue(sameBook("Ёжик в тумане", "", "Ежик в тумане!", "Козлов"))
    }

    @Test fun differentBooksStayApart() {
        assertFalse(sameBook("Чапаев и Пустота", "Пелевин", "Тайные виды на гору Фудзи", "Пелевин"))
        assertFalse(sameBook("Идиот", "Достоевский", "Идиот", "Другой Автор"))
        assertFalse(sameBook("", "", "", ""))
    }

    @Test fun titleNormal() {
        assertEquals("assassin s creed origins", normTitle("Assassin’s Creed. Origins"))
    }
}
