package io.github.galis228.materialereader.ai

/**
 * Facts taken from the book's text itself, without AI: which capitalised words are names and how often
 * they occur (all case forms, whole words only), who appears next to whom, where the headings are.
 * The AI gets these as hints, and its answers are checked against them.
 */
object TextFacts {

    /** Titles before a name: «лорд Эмброуз» is a named man, not a nameless figure. */
    val TITLES = setOf(
        "лорд", "леди", "сэр", "граф", "графиня", "князь", "княгиня", "барон", "баронесса", "герцог", "герцогиня", "маркиз", "маркиза",
        "мистер", "миссис", "мисс", "доктор", "профессор", "господин", "госпожа", "синьор", "синьора", "мадам", "месье", "мадемуазель",
        "фрау", "герр", "дон", "донья", "отец", "мать", "брат", "сестра", "капитан", "генерал", "полковник", "майор", "лейтенант", "король", "королева", "принц", "принцесса",
    )
    private val PARTICLES = setOf("де", "да", "ди", "дю", "дель", "делла", "фон", "ван", "ла", "ле", "о", "мак", "ибн", "бен", "аль", "эль")

    /** Capitalised words that are not names. */
    private val STOP = setOf(
        "он", "она", "оно", "они", "я", "мы", "вы", "ты", "это", "этот", "эта", "эти", "что", "как", "когда", "где", "куда", "откуда", "почему", "зачем",
        "но", "и", "а", "да", "нет", "так", "там", "тут", "здесь", "вот", "все", "всё", "его", "ее", "её", "их", "мне", "меня", "нам", "нас", "вас", "вам",
        "тебе", "тебя", "ему", "ей", "им", "кто", "чем", "чего", "если", "хотя", "потом", "теперь", "тогда", "уже", "еще", "ещё", "ну", "ой", "ах", "эх", "ох",
        "бог", "господи", "господь", "боже", "бога", "богу", "глава", "часть", "книга", "пролог", "эпилог", "приложение", "примечание", "конец",
        "январь", "февраль", "март", "апрель", "май", "июнь", "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь",
        "понедельник", "вторник", "среда", "четверг", "пятница", "суббота", "воскресенье", "один", "одна", "два", "две", "три",
        "мой", "моя", "мое", "моё", "мои", "твой", "твоя", "наш", "наша", "ваш", "ваша", "свой", "своя", "сам", "сама", "сами", "весь", "вся",
        "впрочем", "однако", "конечно", "может", "можно", "нужно", "надо", "очень", "только", "даже", "просто", "именно", "между", "после", "перед", "через",
        "при", "про", "для", "без", "под", "над", "из", "от", "до", "по", "на", "в", "с", "к", "у", "о", "об", "не", "ни", "же", "ли", "бы",
    )
    private val ENDINGS = listOf(
        "ский", "ского", "скому", "ским", "ском", "ская", "ской", "скую", "ские", "ских",
        "цкий", "цкого", "цкому", "цким", "цком", "цкая", "цкой", "цкую",
        "ого", "ому", "ыми", "ими", "ова", "ову", "овой", "овым", "ове", "ева", "еву", "евой", "евым", "ина", "ину", "иной", "иным", "ине",
        "ым", "им", "ой", "ей", "ою", "ею", "ом", "ем", "ам", "ям", "ах", "ях", "ии", "ия", "ию", "ий",
        "у", "ю", "а", "я", "е", "и", "ы", "ь",
    ).sortedByDescending { it.length }
    private val WORD = Regex("\\p{L}[\\p{L}\\-’']*")

    /** A rough stem shared by the case forms of a name: Роберт, Роберта, Робертом → «роберт». */
    fun stem(word: String): String {
        val w = word.lowercase().replace('ё', 'е')
        for (e in ENDINGS) if (w.length - e.length >= 3 && w.endsWith(e)) return w.dropLast(e.length)
        return w
    }

    /** Positions of words in a text, and whether each one opens a sentence. */
    internal class Tok(val word: String, val start: Int, val sentenceStart: Boolean)

    internal fun tokens(text: String): List<Tok> {
        val out = ArrayList<Tok>()
        for (m in WORD.findAll(text)) {
            var k = m.range.first - 1
            while (k >= 0 && (text[k].isWhitespace() || text[k] in "«\"(“„—–-")) k--
            val opens = k < 0 || text[k] in ".!?…:\n"
            out += Tok(m.value, m.range.first, opens)
        }
        return out
    }

    /** A text split into words once, for many lookups. */
    class Index(val text: String) {
        internal val toks = tokens(text)
        internal val lower: Set<String> = toks.map { it.word }.filter { it.first().isLowerCase() }.toHashSet()
    }

    /** Every case form of [name]'s words that counts as that person in [text]: whole words, with a capital letter. */
    fun count(text: String, name: String): Int = positions(Index(text), name).size

    /** Where [name] is mentioned: one position per mention («Константин Голгофский» counts once). */
    fun positions(text: String, name: String): List<Int> = positions(Index(text), name)

    fun positions(idx: Index, name: String): List<Int> {
        val keys = nameStems(name)
        if (keys.isEmpty()) return emptyList()
        val lowerWords = idx.lower
        val hits = ArrayList<Int>()
        var lastEnd = -10
        for (t in idx.toks) {
            if (!t.word.first().isUpperCase()) continue
            if (stem(t.word) !in keys) continue
            // a capital at the start of a sentence might be a common word: «Жене» vs «жене»
            if (t.sentenceStart && t.word.lowercase() in lowerWords) continue
            // the next word of the same name right after the previous one is the same mention
            if (t.start - lastEnd <= 2) { lastEnd = t.start + t.word.length; continue }
            hits += t.start; lastEnd = t.start + t.word.length
        }
        return hits
    }

    /** The stems that identify a name: its proper words, without titles and particles. */
    fun nameStems(name: String): Set<String> =
        name.split(' ', '-').map { it.trim('.', ',', '«', '»') }.filter { w ->
            w.length >= 2 && w.first().isUpperCase() && w.lowercase() !in TITLES && w.lowercase() !in PARTICLES && w.lowercase() !in STOP
        }.map { stem(it) }.filter { it.length >= 2 }.toSet()

    private fun lowercaseForms(text: String): Set<String> = WORD.findAll(text).map { it.value }.filter { it.first().isLowerCase() }.toHashSet()

    /** A capitalised word that looks like a name, how often its forms occur, and its most common form. */
    data class Candidate(val stem: String, val form: String, val count: Int, val midSentence: Int)

    /**
     * Names in [text]: capitalised words seen in the middle of a sentence at least twice (or once with a title before them),
     * that are not common words written with a capital. Most frequent first.
     */
    fun candidates(text: String, min: Int = 2): List<Candidate> = candidates(Index(text), min)

    fun candidates(idx: Index, min: Int = 2): List<Candidate> {
        val toks = idx.toks
        val lowerWords = idx.lower
        val lowerStems = lowerWords.map { stem(it) }.groupingBy { it }.eachCount()
        val mid = HashMap<String, Int>(); val all = HashMap<String, Int>(); val forms = HashMap<String, HashMap<String, Int>>()
        for ((k, t) in toks.withIndex()) {
            val w = t.word
            if (!w.first().isUpperCase() || w.length < 2 || w.all { it.isUpperCase() } && w.length > 1 && w.length < 5 && toks.getOrNull(k + 1)?.word?.all { it.isUpperCase() } == true) continue
            val lw = w.lowercase()
            if (lw in STOP || lw in TITLES) continue
            val s = stem(w); if (s.length < 2) continue
            val titled = toks.getOrNull(k - 1)?.word?.lowercase() in TITLES
            if (t.sentenceStart && lw in lowerWords && !titled) continue
            all[s] = (all[s] ?: 0) + 1
            if (!t.sentenceStart || titled) mid[s] = (mid[s] ?: 0) + 1
            forms.getOrPut(s) { HashMap() }.merge(w, 1, Int::plus)
        }
        return all.keys.mapNotNull { s ->
            val m = mid[s] ?: 0
            // a common word that only sometimes gets a capital: «Свет», «Дом» mid-sentence once, lowercase a lot
            if (m < 1) return@mapNotNull null
            if ((lowerStems[s] ?: 0) > (all[s] ?: 0) * 2) return@mapNotNull null
            if ((all[s] ?: 0) < min) return@mapNotNull null
            val form = forms[s]!!.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.length }).first().key
            Candidate(s, form, all[s]!!, m)
        }.sortedByDescending { it.count }
    }

    /** Which names occur in the same paragraph, and how often: the likeliest ties. */
    fun together(paragraphs: List<String>, stems: Collection<String>): Map<Pair<String, String>, Int> {
        val want = stems.toSet()
        val out = HashMap<Pair<String, String>, Int>()
        for (p in paragraphs) {
            val here = tokens(p).filter { it.word.first().isUpperCase() }.map { stem(it.word) }.filter { it in want }.toSortedSet().toList()
            for (a in here.indices) for (b in a + 1 until here.size) out.merge(here[a] to here[b], 1, Int::plus)
        }
        return out
    }

    // ---------------- headings ----------------

    private val NUMBERED = Regex("^(глава|часть|книга|раздел|chapter|part|book)\\s+([\\p{L}\\d]+)", RegexOption.IGNORE_CASE)
    private val ROMAN = Regex("^[IVXLC]{1,6}\\.?(\\s|$)")
    private val ARABIC = Regex("^\\d{1,3}[.)]?(\\s|$)")
    private val STARS = Regex("^[*\\s•·◆◇❖~—\\-]{3,}$")

    /** Is this short line a heading in a book without a table of contents? */
    fun looksLikeHeading(text: String, nextLen: Int): Boolean {
        val t = text.trim()
        if (t.isEmpty() || t.length > 70) return false
        if (STARS.matches(t)) return true
        if (NUMBERED.containsMatchIn(t) || ROMAN.containsMatchIn(t) && t.length < 50 || ARABIC.matches(t)) return nextLen > 40
        if (t.last() in ".,;:" || t.count { it == ' ' } > 8) return false
        val letters = t.filter { it.isLetter() }
        if (letters.length >= 4 && letters.all { it.isUpperCase() }) return nextLen > 40
        return false
    }

    /** A readable name for a stretch without a heading: its first words. */
    fun firstWords(text: String, n: Int = 4): String {
        val w = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(n).joinToString(" ").trim(',', ';', ':', '—', '-')
        return if (w.isBlank()) "" else "«$w…»"
    }

    // ---------------- checking the AI's answers ----------------

    private val TEMPLATE = Regex("^(персонаж|герой|героиня|действующее лицо)(\\s+(повести|романа|книги|рассказа|пьесы|произведения|истории))?\\s*,?\\s*(котор(ый|ая|ое|ые)\\s+)?", RegexOption.IGNORE_CASE)

    /** «Персонаж повести, который ищет брата» → «Ищет брата». Empty when nothing is left. */
    fun cleanAbout(about: String): String {
        val t = about.trim()
        val m = TEMPLATE.find(t) ?: return t
        val rest = t.substring(m.range.last + 1).trim()
        return rest.replaceFirstChar { it.uppercase() }
    }

    /** A description that says nothing: empty, a template, or a few words. */
    fun weakAbout(about: String): Boolean {
        val t = about.trim()
        if (t.length < 12) return true
        if (TEMPLATE.containsMatchIn(t) && cleanAbout(t).length < 12) return true
        return Regex("^(упоминается|появляется|участвует|присутствует|человек|мужчина|женщина)(?![\\p{L}])", RegexOption.IGNORE_CASE).containsMatchIn(t) && t.length < 40
    }

    /** Whether a person is a passing figure, judged by the text: few mentions in few parts. */
    fun minorByCounts(mentions: Int, parts: Int, top: Int): Boolean = mentions < maxOf(8, top / 25) && parts < 3

    private val FIRST = setOf("я", "меня", "мне", "мной", "мною", "мой", "моя", "моё", "мое", "мои", "моего", "моей", "моих", "моим", "моему", "моими", "моею", "мою")
    private val THIRD = setOf("он", "она", "его", "её", "ее", "ему", "ей", "им", "ним", "ней", "него", "неё", "нее", "нему", "нею")
    private fun narration(text: String): Sequence<String> = text.lineSequence().map { it.trim() }
        .filter { it.isNotEmpty() && it[0] !in "—–-«\"„“" } // dialogue lines are the characters' «я», not the narrator's
        .map { it.replace(Regex("«[^»]{0,400}»|\"[^\"]{0,400}\"|„[^“]{0,400}“"), " ").lowercase() }

    /** How many of the personal pronouns of the narration are «я / меня / мой…» (0 when there are too few to tell). */
    fun firstPersonShare(text: String): Float {
        var f = 0; var t = 0
        narration(text).forEach { line -> Regex("\\p{L}+").findAll(line).forEach { w -> if (w.value in FIRST) f++ else if (w.value in THIRD) t++ } }
        return if (f + t < 30 || f < 12) 0f else f.toFloat() / (f + t)
    }

    /** How often the narrator says «я» and the like: the narrator's mentions. */
    fun firstPersonCount(text: String): Int = narration(text).sumOf { line -> Regex("\\p{L}+").findAll(line).count { it.value in FIRST } }

    /** A few lines of the narration said by «я», for the AI to see who is speaking. */
    fun firstPersonLines(text: String, n: Int): String = text.lineSequence().map { it.trim() }
        .filter { l -> l.length in 60..500 && l[0] !in "—–-«" && Regex("(?<![\\p{L}])(я|меня|мне)(?![\\p{L}])", RegexOption.IGNORE_CASE).containsMatchIn(l) }
        .take(n).joinToString("\n") { "• " + it.take(300) }
}
