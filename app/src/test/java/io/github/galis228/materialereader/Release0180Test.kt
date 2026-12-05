package io.github.galis228.materialereader

import io.github.galis228.materialereader.ai.IntelRepo
import io.github.galis228.materialereader.ai.TextFacts
import io.github.galis228.materialereader.ui.ai.MapDecor
import io.github.galis228.materialereader.ui.ai.PlaceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Release0180Test {
    private val first = List(12) { "Я вышел из дома рано. Мне не спалось, и мой пёс бежал рядом. Меня ждал старый друг, и я торопился." }.joinToString("\n")
    private val third = List(12) { "Он вышел из дома рано. Ему не спалось, и его пёс бежал рядом. Его ждал старый друг, и он торопился." }.joinToString("\n")
    private val dialogue = List(12) { "— Я не пойду, — сказал он. — Мне страшно.\nОн отвернулся, и она взяла его за руку. Он молчал, она ждала." }.joinToString("\n")

    @Test fun firstPersonIsFound() {
        assertTrue(TextFacts.firstPersonShare(first) > .9f)
        assertEquals(0f, TextFacts.firstPersonShare(third), .001f)
        // «я» in the characters' lines is not the narrator's
        assertTrue(TextFacts.firstPersonShare(dialogue) < .3f)
        assertTrue(TextFacts.firstPersonCount(first) >= 48)
    }

    @Test fun narratorWords() {
        assertTrue(IntelRepo.isNarratorWord("Главный герой"))
        assertTrue(IntelRepo.isNarratorWord("Рассказчик"))
        assertTrue(!IntelRepo.isNarratorWord("Эцио Аудиторе"))
    }

    @Test fun placeKinds() {
        assertEquals(PlaceKind.CHURCH, MapDecor.kindOf("Собор Санта-Мария", ""))
        assertEquals(PlaceKind.PALACE, MapDecor.kindOf("палаццо Аудиторе", ""))
        assertEquals(PlaceKind.CITY, MapDecor.kindOf("Город Флоренция", ""))
        assertEquals(PlaceKind.PORT, MapDecor.kindOf("Венецианская гавань", ""))
        assertEquals(PlaceKind.TAVERN, MapDecor.kindOf("Розовый бутон", "таверна у реки"))
        assertEquals(PlaceKind.NONE, MapDecor.kindOf("Монтериджони", "родное место дяди"))
    }
}
