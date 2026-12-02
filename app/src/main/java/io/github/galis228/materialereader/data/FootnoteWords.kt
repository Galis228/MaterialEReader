package io.github.galis228.materialereader.data

import io.github.galis228.materialereader.parse.ParsedBook

/**
 * Foreign words a book explains in its footnotes: «c'est la vie¹» with the note «Такова жизнь (франц.)».
 * No AI: the word is the run of Latin (or other non-Cyrillic) words just before the note mark, the translation is the note.
 */
object FootnoteWords {
    class Found(val word: String, val translation: String, val lang: String, val block: Int, val context: String)

    private val LANGS = linkedMapOf(
        "франц" to "французский", "фр" to "французский", "лат" to "латынь", "нем" to "немецкий", "англ" to "английский",
        "итал" to "итальянский", "исп" to "испанский", "греч" to "греческий", "др.-греч" to "древнегреческий", "польск" to "польский",
        "укр" to "украинский", "яп" to "японский", "кит" to "китайский", "араб" to "арабский", "ивр" to "иврит", "санскр" to "санскрит",
        "португ" to "португальский", "голл" to "голландский", "шв" to "шведский", "чеш" to "чешский", "тур" to "турецкий",
    )
    private val LANG_MARK = Regex("[(\\[]?\\s*(?:пер(?:ев)?\\.?\\s*)?(?:с\\s+)?(" + LANGS.keys.joinToString("|") { Regex.escape(it) } + ")[а-я]*\\.?\\s*(?:яз\\.?)?\\s*[)\\]]?", RegexOption.IGNORE_CASE)
    /** Notes that comment rather than translate. */
    private val COMMENT = Regex("^\\s*(имеется в виду|здесь|см\\.|прим|так в|речь идёт|речь идет|автор|игра слов|намёк|намек|цитата)", RegexOption.IGNORE_CASE)

    private fun foreign(c: Char) = c.isLetter() && Character.UnicodeScript.of(c.code) != Character.UnicodeScript.CYRILLIC

    /** Is the book's own text mostly Cyrillic (so Latin words in it are foreign)? */
    fun cyrillicBook(book: ParsedBook): Boolean {
        var cyr = 0; var lat = 0
        for (b in book.blocks.asSequence().take(400)) for (c in b.text) if (c.isLetter()) { if (Character.UnicodeScript.of(c.code) == Character.UnicodeScript.CYRILLIC) cyr++ else lat++ }
        return cyr > lat * 2
    }

    /** The foreign words, 1–8 of them, that end right at [end] in [text]; null if the mark follows a Russian word. */
    fun phraseBefore(text: String, end: Int): String? {
        var i = end.coerceAtMost(text.length)
        // skip closing quotes and punctuation between the word and the mark: «Vale!»¹
        while (i > 0 && (text[i - 1].isWhitespace() || text[i - 1] in "»\"”’'.,!?;:…)")) i--
        if (i == 0 || !foreign(text[i - 1])) return null
        var start = i; var words = 0
        var j = i
        while (j > 0) {
            var k = j
            while (k > 0 && (foreign(text[k - 1]) || text[k - 1] in "'’-")) k--
            if (k == j) break
            words++; start = k
            if (words >= 8) break
            // the next word back must be foreign too, with only spaces or a comma between
            var m = k
            while (m > 0 && text[m - 1] in " ,\u00A0") m--
            if (m == 0 || m == k || !foreign(text[m - 1])) break
            j = m
        }
        return text.substring(start, i).trim().trim('-', '\'').takeIf { p -> p.count { it.isLetter() } >= 2 }
    }

    /** Translation and language from a note: «Такова жизнь (франц.)» → ("Такова жизнь", "французский"). */
    fun parseNote(note: String, phrase: String): Pair<String, String>? {
        var t = note.trim().replace(Regex("\\s+"), " ")
        if (t.isEmpty() || t.length > 220 || COMMENT.containsMatchIn(t)) return null
        val lang = LANG_MARK.find(t)?.groupValues?.get(1)?.lowercase()?.let { LANGS[it] } ?: ""
        t = t.replace(LANG_MARK, " ").trim()
        // «C'est la vie — такова жизнь»: drop the repeated foreign words
        if (t.startsWith(phrase, true)) t = t.substring(phrase.length).trimStart(' ', '—', '–', '-', ':', ',', '.')
        t = t.trim().trim('.', ',', ';', ' ', '—').trim()
        if (t.length < 2 || t.count { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.CYRILLIC } < 2) return null
        return t.replaceFirstChar { it.uppercase() } to lang
    }

    /** Adds a book's footnote words to «Слова» once per book (again only if this collector learns more). Returns how many were new. */
    suspend fun collect(ctx: android.content.Context, id: String, book: ParsedBook, title: String, force: Boolean = false): Int {
        val prefs = ctx.getSharedPreferences("footnote_words", 0)
        if (!force && prefs.getInt(id, 0) >= VERSION) return 0
        val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { find(book) { t, r -> io.github.galis228.materialereader.ui.sentenceAround(t, r) } }
        val now = System.currentTimeMillis()
        val n = Words.get(ctx).addFromFootnotes(found.mapIndexed { k, f ->
            Word(now + k, f.word, f.context, f.translation, "", title, now, source = "footnote", lang = f.lang, bookId = id, block = f.block)
        })
        prefs.edit().putInt(id, VERSION).apply()
        return n
    }
    private const val VERSION = 1

    /** Every foreign word with its footnote translation in [book]. */
    fun find(book: ParsedBook, sentence: (String, IntRange) -> String): List<Found> {
        if (book.notes.isEmpty() || !cyrillicBook(book)) return emptyList()
        val out = LinkedHashMap<String, Found>()
        book.blocks.forEachIndexed { bi, b ->
            for (r in b.allRefs) {
                val note = r.id?.let { book.notes[it] } ?: continue
                val phrase = phraseBefore(b.text, r.start) ?: continue
                val (tr, lang) = parseNote(note, phrase) ?: continue
                val key = phrase.lowercase()
                if (key !in out) out[key] = Found(phrase, tr, lang, bi, sentence(b.text, (r.start - phrase.length).coerceAtLeast(0) until r.start))
            }
        }
        return out.values.toList()
    }
}
