package io.github.galis228.materialereader

import io.github.galis228.materialereader.ai.*
import org.junit.Assert.*
import org.junit.Test

class Fixes0132Test {
    private fun person(n: String, g: String = "", first: Int = 0, aliases: Set<String> = emptySet()) =
        IPerson(n, g, "", aliases.toMutableSet(), first, 5, mutableSetOf(first), "")

    @Test fun familyTypoFolds() {
        assertEquals("Голгофский", IntelRules.matchFamily("Голгоский", listOf("Голгофский", "Гроф")))
        assertEquals("Гроф", IntelRules.matchFamily("Гроф", listOf("Голгофский", "Гроф")))
        assertEquals("Ростов", IntelRules.matchFamily("Ростов", listOf("Болконский")))
    }

    @Test fun madeUpFamilyIsNotReal() {
        val grof = listOf(person("Жиль де Рэ", "Гроф"), person("Роберт", "Гроф"), person("Эмброуз Савиль", "Гроф"))
        assertFalse(IntelRules.isRealFamily("Гроф", grof, emptyList()))
        val golg = listOf(person("Константин Параклетович Голгофский", "Голгофский"), person("Ирина", "Голгофский"))
        assertTrue(IntelRules.isRealFamily("Голгофский", golg, emptyList()))
        val kin = listOf(person("Эцио", "Аудиторе"), person("Клаудия", "Аудиторе"))
        assertTrue(IntelRules.isRealFamily("Аудиторе", kin, listOf(IRel("Эцио", "Клаудия", "", "family", 0, kind = "sibling"))))
    }

    @Test fun tidyClearsMadeUpFamilies() {
        val i = Intel("b")
        listOf(person("Жиль де Рэ", "Гроф"), person("Роберт", "Гроф"), person("Константин Голгофский", "Голгофский"), person("Ирина", "Голгофский"),
            person("Женя Эпштейн", "Голгоский")).forEach { i.people[it.name] = it }
        i.units += IUnit(0, "Глава 1", 0, 10, 10)
        IntelTidy.tidy(i, "Книга", "Автор")
        assertEquals("", i.people["Роберт"]!!.group)
        assertEquals("Голгофский", i.people["Ирина"]!!.group)
        assertTrue(i.families.none { it == "Голгоский" || it == "Гроф" })
    }

    @Test fun vagueTieWords() {
        assertEquals("знакомы", IntelRules.otherLabel("вопрос о связи"))
        assertEquals("попутчик", IntelRules.otherLabel("попутчик"))
        val i = Intel("b")
        i.people["А"] = person("А"); i.people["Б"] = person("Б")
        i.rels += IRel("А", "Б", "вопрос о связи", "other", 0, kind = "other")
        i.rels += IRel("А", "Б", "", "friend", 0, kind = "friend")
        IntelTidy.dedupeRels(i)
        assertEquals(listOf("friend"), i.rels.map { it.kind })
    }

    @Test fun quotesBecomeRussian() {
        assertEquals("Создание «Песни о Пингвине»", IntelRules.ruQuotes("Создание 'Песни о Пингвине'"))
        assertEquals("Он прочёл «Пирамиду»", IntelRules.ruQuotes("Он прочёл \"Пирамиду\""))
        assertEquals("don't", IntelRules.ruQuotes("don't"))
    }

    @Test fun sameThemesMerge() {
        val i = Intel("b")
        i.themes["Оккультные темы"] = ITheme("Оккультные темы", false, "", mutableMapOf(1 to 2), mutableListOf(), mutableSetOf())
        i.themes["Магия и оккультизм"] = ITheme("Магия и оккультизм", false, "", mutableMapOf(3 to 3), mutableListOf(), mutableSetOf())
        i.themes["Потребности человека"] = ITheme("Потребности человека", false, "", mutableMapOf(2 to 1), mutableListOf(), mutableSetOf())
        i.themes["Человек и общество"] = ITheme("Человек и общество", false, "", mutableMapOf(2 to 1), mutableListOf(), mutableSetOf())
        IntelTidy.mergeThemes(i)
        assertEquals(3, i.themes.size)
        assertTrue(i.themes.values.any { it.weight.keys == setOf(1, 3) })
    }

    @Test fun meetNeedsTwoPeople() {
        val i = Intel("b")
        i.units += IUnit(0, "Глава 1", 0, 10, 10)
        i.events += IEvent(1, 0, "Голгофский начинает холотропное дыхание", "", "meet", 2, listOf("Голгофский"), "", null)
        i.events += IEvent(2, 0, "Голгофский видит Жанну", "", "meet", 2, listOf("Голгофский", "Жанна"), "", null)
        IntelTidy.tidy(i, "Книга", "Автор")
        assertEquals("turn", i.events.first { it.id == 1L }.type)
        assertEquals("meet", i.events.first { it.id == 2L }.type)
    }

    @Test fun nothingPastTheReader() {
        val i = Intel("b")
        (0 until 4).forEach { i.units += IUnit(it, "Часть ${it + 1}", it * 10, it * 10 + 10, it * 10 + 10) }
        i.people["Рано"] = person("Рано", first = 0); i.people["Поздно"] = person("Поздно", first = 3)
        i.events += IEvent(1, 0, "Начало", "", "turn", 2, listOf("Рано"), "", null)
        i.events += IEvent(2, 3, "Финал", "", "turn", 3, listOf("Поздно"), "", null)
        i.recaps[3] = IRecap(3, "конец", "", "", emptyList(), emptyList(), "", "", "", null)
        assertTrue(i.cutAt(12))
        assertEquals(setOf("Рано"), i.people.keys)
        assertEquals(listOf(1L), i.events.map { it.id })
        assertTrue(i.recaps.isEmpty())
        assertEquals(1, i.units.indexOfLast { it.doneTo > it.start })
        assertFalse(i.cutAt(35))
    }
}
