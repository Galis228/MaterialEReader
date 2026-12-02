package io.github.galis228.materialereader

import io.github.galis228.materialereader.data.FootnoteWords
import org.junit.Assert.*
import org.junit.Test

class FootnoteWordsTest {
    @Test fun phraseBeforeMark() {
        val t = "Он вздохнул: «C'est la vie»"
        assertEquals("C'est la vie", FootnoteWords.phraseBefore(t, t.length))
        val u = "и сказал memento mori, уходя"
        assertEquals("memento mori", FootnoteWords.phraseBefore(u, u.indexOf(',')))
        assertNull(FootnoteWords.phraseBefore("обычное русское слово", 21))
        assertEquals("Vale", FootnoteWords.phraseBefore("Он крикнул: Vale!", 17))
    }

    @Test fun noteParsed() {
        assertEquals("Такова жизнь" to "французский", FootnoteWords.parseNote("Такова жизнь (франц.).", "C'est la vie"))
        assertEquals("Помни о смерти" to "латынь", FootnoteWords.parseNote("Memento mori — помни о смерти (лат.)", "memento mori"))
        assertEquals("Прощай" to "", FootnoteWords.parseNote("Прощай.", "Vale"))
        assertNull(FootnoteWords.parseNote("Имеется в виду знаменитый роман Пруста.", "Swann"))
        assertNull(FootnoteWords.parseNote("Opus magnum", "opus"))
    }
}
