package io.github.galis228.materialereader

import io.github.galis228.materialereader.ai.TextFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression checks of the local text rules on longer prose (test/resources/regression). The texts are written for the
 * tests in the manner of classic Russian prose — not quotes from real books. Change the expectations only on purpose.
 */
class RegressionTextTest {
    private fun res(n: String) = javaClass.getResource("/regression/$n")!!.readText()
    private val third = res("third_person.txt")
    private val first = res("first_person.txt")

    @Test fun namesFoundInThirdPersonProse() {
        val c = TextFacts.candidates(third).map { it.form }
        for (n in listOf("Лизавета", "Прохор", "Ветров", "Обломцев", "Курагин", "Степан")) assertTrue("$n in $c", n in c)
        // pronouns, sentence-initial words and chapter words are not names
        for (n in listOf("Он", "Она", "Глава", "Ночью", "Барин")) assertFalse("$n in $c", n in c)
    }

    @Test fun mentionsCountAcrossCases() {
        assertEquals(7, TextFacts.count(third, "Лизавета Петровна"))
        assertEquals(5, TextFacts.count(third, "Прохор"))
        assertEquals(5, TextFacts.count(third, "Степан Аркадьевич Обломцев")) // «Обломцев», «Обломцеву», «Степан»
        assertEquals(5, TextFacts.count(third, "Андрей Ильич Ветров"))      // «Ветров», «Ветровым», «Андрей Ильич»
        assertEquals(2, TextFacts.count(third, "Курагин"))                  // «Курагин», «Курагине»
    }

    @Test fun chapterHeadingsAreSeen() {
        assertEquals(listOf("Глава первая", "Глава вторая"), third.lines().filter { TextFacts.looksLikeHeading(it, 300) })
    }

    @Test fun narratorIsTold() {
        // too little text to tell: no guess
        assertEquals(0f, TextFacts.firstPersonShare(first), 0f)
        val longFirst = List(3) { first }.joinToString("\n")
        val longThird = List(3) { third }.joinToString("\n")
        assertTrue(TextFacts.firstPersonShare(longFirst) > 0.7f)
        assertTrue(TextFacts.firstPersonShare(longThird) < 0.2f)
        // the narrator's «я» is counted, a character's «я» in dialogue is not
        assertFalse(TextFacts.firstPersonCount("— Я приду завтра, — сказал он.") > 0)
        assertTrue(TextFacts.firstPersonCount("Я пошёл с ней.") > 0)
    }

    @Test fun nameInFirstPersonProse() {
        assertEquals(listOf("Николай"), TextFacts.candidates(first).map { it.form })
    }
}
