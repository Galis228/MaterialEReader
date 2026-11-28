package io.github.galis228.materialereader

import io.github.galis228.materialereader.ai.IEvent
import io.github.galis228.materialereader.ai.IPerson
import io.github.galis228.materialereader.ai.IPlace
import io.github.galis228.materialereader.ai.IRel
import io.github.galis228.materialereader.ai.ITheme
import io.github.galis228.materialereader.ai.IUnit
import io.github.galis228.materialereader.ai.Intel
import io.github.galis228.materialereader.ai.IntelRules
import io.github.galis228.materialereader.ai.IntelTidy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelRulesTest {
    private fun person(n: String, g: String = "", m: Int = 10, sex: String = "") = IPerson(n, g, "", HashSet(), 0, m, mutableSetOf(0), "", sex = sex)

    @Test fun groupsAreFamiliesNotRoles() {
        assertEquals("Аудиторе", IntelRules.cleanGroup("семья Аудиторе"))
        assertEquals("Пацци", IntelRules.cleanGroup("Семейство Пацци"))
        assertEquals("", IntelRules.cleanGroup("друг"))
        assertEquals("", IntelRules.cleanGroup("доктор"))
        assertEquals("", IntelRules.cleanGroup("семья"))
        assertEquals("", IntelRules.cleanGroup("слуга Лоренцо Медичи"))
        assertEquals("", IntelRules.cleanGroup("друг семьи Аудиторе"))
        assertEquals("", IntelRules.cleanGroup("неизвестно"))
        assertEquals("Шайка Вьери", IntelRules.cleanGroup("шайка Вьери"))
        assertEquals("Аудиторе", IntelRules.familyBySurname("Эцио Аудиторе", listOf("Аудиторе", "Пацци")))
        assertEquals("", IntelRules.familyBySurname("Леонардо да Винчи", listOf("Аудиторе")))
    }

    @Test fun tiesWordedFromEitherSide() {
        val sex = mapOf("Джованни Аудиторе" to "m", "Эцио Аудиторе" to "m", "Клаудия" to "f")
        val r = IRel("Эцио Аудиторе", "Джованни Аудиторе", "", "family", 0, kind = "parent")
        assertEquals("Джованни Аудиторе" to "отец", IntelRules.seen(r, "Эцио Аудиторе") { sex[it] ?: "" })
        assertEquals("Эцио Аудиторе" to "сын", IntelRules.seen(r, "Джованни Аудиторе") { sex[it] ?: "" })
        val s = IRel("Эцио Аудиторе", "Клаудия", "", "family", 0, kind = "sibling")
        assertEquals("Клаудия" to "сестра", IntelRules.seen(s, "Эцио Аудиторе") { sex[it] ?: "" })
        assertEquals("Эцио Аудиторе" to "брат", IntelRules.seen(s, "Клаудия") { sex[it] ?: "" })
        assertFalse(IntelRules.isTie("упоминает"))
        assertEquals("servant", IntelRules.kindFromLabel("домоправительница", "other"))
    }

    @Test fun sexAndNames() {
        assertEquals("f", IntelRules.guessSex("Мария Аудиторе"))
        assertEquals("m", IntelRules.guessSex("Эцио Аудиторе"))
        assertEquals("m", IntelRules.guessSex("Никита"))
        assertTrue(IntelRules.looksNameless("неведомый враг"))
        assertTrue(IntelRules.looksNameless("Юноша в черном плаще"))
        assertFalse(IntelRules.looksNameless("Федерико"))
        assertTrue(IntelRules.isAuthor("Оливер Боуден", "Оливер Боуден"))
        assertFalse(IntelRules.isAuthor("Эцио Аудиторе", "Оливер Боуден"))
    }

    @Test fun placesAndDates() {
        assertTrue(IntelRules.isGenericPlace("сад"))
        assertTrue(IntelRules.isGenericPlace("полутемное помещение"))
        assertFalse(IntelRules.isGenericPlace("палаццо Веккьо"))
        assertEquals(IntelRules.placeKey("дом Аудиторе"), IntelRules.placeKey("палаццо Аудиторе"))
        assertEquals("", IntelRules.cleanDate("null"))
        assertEquals("", IntelRules.cleanDate("не указано"))
        assertEquals("ночь", IntelRules.cleanDate("ночь"))
    }

    @Test fun partTitles() {
        assertEquals("Глава 3", IntelRules.chapterTitle("3", 3, "Assassin's Creed. Ренессанс", "Оливер Боуден"))
        assertEquals("Глава 1", IntelRules.chapterTitle("Оливер Боуден. Assassin's Creed. Ренессанс", 1, "Assassin's Creed. Ренессанс", "Оливер Боуден"))
        assertEquals("Флоренция", IntelRules.chapterTitle("Флоренция", 2, "Assassin's Creed. Ренессанс", "Оливер Боуден"))
        assertEquals("Главы 3–5", IntelRules.unitTitle("Глава 3", "Глава 5", 3))
        assertTrue(IntelRules.isFrontMatter("Содержание", 900, "Книга", "Автор"))
        assertTrue(IntelRules.isFrontMatter("Оливер Боуден. Assassin's Creed. Ренессанс", 300, "Assassin's Creed. Ренессанс", "Оливер Боуден"))
    }

    @Test fun tidyCleansTheBook() {
        val i = Intel("b")
        i.units += IUnit(0, "Оливер Боуден. Assassin's Creed. Ренессанс", 0, 10, 10)
        listOf(person("Эцио Аудиторе", "семья", 300), person("Джованни Аудиторе", "семья Аудиторе", 30), person("Мария Аудиторе", "семья Аудиторе", 16),
            person("мать Эцио", "семья Аудиторе", 7), person("Оливер Боуден", "автор", 2), person("неведомый враг", "враг", 1)).forEach { i.people[it.name] = it }
        i.rels += IRel("Эцио Аудиторе", "Мария Аудиторе", "мать", "family", 0)
        i.rels += IRel("Мария Аудиторе", "Эцио Аудиторе", "сын", "family", 0)
        i.rels += IRel("Мария Аудиторе", "Франческо Пацци", "упоминает", "other", 0)
        listOf("Санта-Тринита", "церковь Санта-Тринита", "сад", "дом Аудиторе", "палаццо Аудиторе").forEach { i.places[it] = IPlace(it, "", mutableSetOf(0), HashSet()) }
        i.events += IEvent(1, 0, "Побег по крышам", "", "conflict", 2, listOf("Эцио Аудиторе"), "null", null)
        i.events += IEvent(2, 0, "побег по крышам", "", "conflict", 1, listOf("Эцио Аудиторе"), "", null)
        listOf("Месть", "Власть", "Семья").forEach { i.themes[it] = ITheme(it, true, "", HashMap(), ArrayList(), HashSet()) }

        IntelTidy.tidy(i, "Assassin's Creed. Ренессанс", "Оливер Боуден")

        assertEquals("Глава 1", i.units[0].title)
        assertNull(i.people["Оливер Боуден"])
        assertNull("«мать Эцио» merged into Мария", i.people["мать Эцио"])
        assertTrue(i.people["Мария Аудиторе"]!!.aliases.contains("мать Эцио"))
        assertEquals("Аудиторе", i.people["Эцио Аудиторе"]!!.group)
        assertEquals("f", i.people["Мария Аудиторе"]!!.sex)
        assertTrue(i.people["неведомый враг"]!!.minor)
        assertEquals("one tie for mother/son, «упоминает» dropped", 1, i.rels.size)
        assertNull(i.places["сад"])
        assertEquals(2, i.places.size)
        assertEquals(1, i.events.size)
        assertEquals("", i.events[0].date)
        assertTrue(i.themes.values.none { it.motif })
    }
}
