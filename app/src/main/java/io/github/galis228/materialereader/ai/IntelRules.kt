package io.github.galis228.materialereader.ai

/**
 * Rules that keep what the AI found about a book clean: ties worded by the app from fixed kinds,
 * families instead of roles, no generic places, no duplicate events, readable part titles.
 * Pure functions, so they're covered by unit tests.
 */
object IntelRules {

    // ---------------- ties ----------------

    /** Fixed kinds of ties the AI picks from: rel(a, b, kind) means "b is kind of a". */
    val KINDS = linkedMapOf(
        "parent" to "родитель", "child" to "ребёнок", "sibling" to "брат или сестра", "spouse" to "супруг", "betrothed" to "жених или невеста",
        "love" to "возлюбленный", "relative" to "родственник", "friend" to "друг", "ally" to "союзник", "mentor" to "наставник",
        "student" to "ученик", "master" to "хозяин", "servant" to "слуга", "colleague" to "коллега", "rival" to "соперник", "enemy" to "враг", "other" to "другое",
    )
    private val INVERSE = mapOf("parent" to "child", "child" to "parent", "mentor" to "student", "student" to "mentor", "master" to "servant", "servant" to "master")
    fun inverse(kind: String) = INVERSE[kind] ?: kind

    /** The line style family on the map for a kind. */
    fun styleOf(kind: String) = when (kind) {
        "parent", "child", "sibling", "spouse", "relative" -> "family"
        "betrothed", "love" -> "love"
        "friend", "ally", "mentor", "student" -> "friend"
        "enemy", "rival" -> "enemy"
        else -> "other"
    }

    /** Russian word for [kind], in the gender of the person it describes. */
    fun word(kind: String, sex: String): String? {
        val f = sex == "f"; val m = sex == "m"
        return when (kind) {
            "parent" -> if (f) "мать" else if (m) "отец" else "родитель"
            "child" -> if (f) "дочь" else if (m) "сын" else "ребёнок"
            "sibling" -> if (f) "сестра" else if (m) "брат" else "брат или сестра"
            "spouse" -> if (f) "жена" else if (m) "муж" else "супруг"
            "betrothed" -> if (f) "невеста" else if (m) "жених" else "жених или невеста"
            "love" -> if (f) "возлюбленная" else "возлюбленный"
            "relative" -> if (f) "родственница" else "родственник"
            "friend" -> if (f) "подруга" else "друг"
            "ally" -> if (f) "союзница" else "союзник"
            "mentor" -> if (f) "наставница" else "наставник"
            "student" -> if (f) "ученица" else "ученик"
            "master" -> if (f) "хозяйка" else "хозяин"
            "servant" -> if (f) "служанка" else "слуга"
            "colleague" -> "коллега"
            "rival" -> if (f) "соперница" else "соперник"
            "enemy" -> "враг"
            else -> null
        }
    }

    /** Old free-text labels and non-ties: "упоминает", "говорит о" — not a relation at all. */
    private val NOT_A_TIE = Regex("упомина|говорит о|слышал|рассказыва|видит|встреча(ет|л)|знает о|думает о|пишет", RegexOption.IGNORE_CASE)
    fun isTie(label: String) = !NOT_A_TIE.containsMatchIn(label)

    /** A kind from an old free-text label (data read before 0.12). */
    fun kindFromLabel(label: String, type: String): String {
        val l = label.lowercase()
        return when {
            Regex("(?<![\\p{L}])(отец|мать|родител)").containsMatchIn(l) -> "parent"
            Regex("(?<![\\p{L}])(сын|дочь|ребён)").containsMatchIn(l) -> "child"
            Regex("(?<![\\p{L}])(брат|сестр)").containsMatchIn(l) -> "sibling"
            Regex("(?<![\\p{L}])(муж|жена|супруг)").containsMatchIn(l) -> "spouse"
            Regex("(?<![\\p{L}])(жених|невест|помолвл)").containsMatchIn(l) -> "betrothed"
            Regex("возлюбл|любов").containsMatchIn(l) -> "love"
            Regex("слуг|служан|домоправ").containsMatchIn(l) -> "servant"
            Regex("хозя|работодат").containsMatchIn(l) -> "master"
            Regex("соперн").containsMatchIn(l) -> "rival"
            Regex("враг|недоброж").containsMatchIn(l) -> "enemy"
            Regex("друг|подруг").containsMatchIn(l) -> "friend"
            Regex("союзн").containsMatchIn(l) -> "ally"
            Regex("коллег").containsMatchIn(l) -> "colleague"
            Regex("наставн|учител").containsMatchIn(l) -> "mentor"
            Regex("учени").containsMatchIn(l) -> "student"
            Regex("родствен|дяд|тёт|тет|кузен|племян|дед|бабуш").containsMatchIn(l) -> "relative"
            type == "family" -> "relative"; type == "love" -> "love"; type == "friend" -> "friend"; type == "enemy" -> "enemy"
            else -> "other"
        }
    }

    /**
     * How [viewer] sees the other end of [r]: (other name, words). For «Федерико» and rel(Эцио, Федерико, sibling)
     * → ("Эцио", "брат"), for «Эцио» and rel(Эцио, Джованни, parent) → ("Джованни", "отец").
     */
    fun seen(r: IRel, viewer: String, sexOf: (String) -> String): Pair<String, String> {
        val (other, kind) = if (r.a == viewer) r.b to r.kind else r.a to inverse(r.kind)
        val w = word(kind, sexOf(other)) ?: otherLabel(r.label)
        return other to w
    }

    /** The AI's own words for an "other" tie, unless they say nothing («вопрос о связи», «неизвестно», «связь»). */
    private val EMPTY_LABEL = Regex("вопрос|связ|отношени|неизвест|неясн|непонят|unknown|other|другое|\\?", RegexOption.IGNORE_CASE)
    fun otherLabel(label: String): String = label.trim().takeIf { it.isNotEmpty() && !EMPTY_LABEL.containsMatchIn(it) } ?: "знакомы"
    fun emptyLabel(label: String) = label.isBlank() || EMPTY_LABEL.containsMatchIn(label)

    /** Edit distance, for names the AI spelled two ways («Голгофский» / «Голгоский»). */
    fun distance(a: String, b: String): Int {
        val x = a.lowercase(); val y = b.lowercase()
        var prev = IntArray(y.length + 1) { it }
        for (i in 1..x.length) {
            val cur = IntArray(y.length + 1); cur[0] = i
            for (j in 1..y.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (x[i - 1] == y[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[y.length]
    }

    /**
     * A real family: its name is in someone's name («Голгофский» in «Константин Голгофский»), or two of its people are kin.
     * Otherwise it's a label the AI made up («Гроф» for unrelated people) — not a family.
     */
    fun isRealFamily(family: String, members: List<IPerson>, rels: List<IRel>): Boolean {
        val stem = family.lowercase().split(' ').last().let { it.take(maxOf(4, it.length - 2)) }
        if (members.any { p -> (listOf(p.name) + p.aliases).any { n -> n.lowercase().split(' ', '-').any { w -> w.startsWith(stem) } } }) return true
        val names = members.map { it.name }.toSet()
        return rels.any { it.a in names && it.b in names && styleOf(it.kind) == "family" }
    }

    /** Straight quotes from the AI ('Песни о Пингвине', "Пирамида") become «ёлочки». */
    fun ruQuotes(s: String): String = s.replace(Regex("(^|[\\s(—–-])['\"„“]([^'\"„“”]{1,80})['\"“”]"), "$1«$2»")

    // ---------------- people ----------------

    private val ROLE_WORDS = setOf(
        "семья", "семейство", "род", "друг", "друзья", "враг", "враги", "доктор", "врач", "слуга", "слуги", "автор", "неизвестно", "неизвестный",
        "незнакомец", "группа", "домоправительница", "персонаж", "главный герой", "герой", "противник", "союзник", "союзники", "знакомый",
        "горожане", "стража", "стражники", "прохожий", "нет", "-", "—", "другие", "прочие", "остальные", "люди", "банда", "шайка",
    )

    /** Family or side from what the AI wrote: «семья Аудиторе» → «Аудиторе»; roles («друг», «доктор», «слуга Лоренцо») → "". */
    fun cleanGroup(raw: String): String {
        var g = raw.trim().trim('.', '«', '»', '"')
        if (g.isEmpty() || g.lowercase() in ROLE_WORDS) return ""
        g = g.replace(Regex("^(семья|семейство|род|дом|клан)\\s+", RegexOption.IGNORE_CASE), "")
        // a role with a name after it is still a role: «слуга Лоренцо Медичи», «друг семьи Аудиторе»
        if (Regex("^(слуга|друг|подруга|враг|служанка|доктор|врач|знакомый|сестра|брат|мать|отец|жена|муж)(?![\\p{L}])", RegexOption.IGNORE_CASE).containsMatchIn(g)) return ""
        if (g.lowercase() in ROLE_WORDS) return ""
        return g.replaceFirstChar { it.uppercase() }
    }

    /** Picks the family from the book's list that [g] means («Аудиторе» ~ «Аудиторе»; «Пацци» ~ «семья Пацци»). */
    fun matchFamily(g: String, families: List<String>): String {
        if (g.isBlank()) return ""
        families.firstOrNull { it.equals(g, true) }?.let { return it }
        val stem = g.lowercase().take(maxOf(4, g.length - 2))
        return families.firstOrNull { it.lowercase().startsWith(stem) || g.lowercase().startsWith(it.lowercase().take(maxOf(4, it.length - 2))) }
            // a typo of a known family («Голгоский» for «Голгофский»)
            ?: families.firstOrNull { it.length >= 6 && g.length >= 6 && distance(it, g) <= (if (minOf(it.length, g.length) >= 9) 2 else 1) }
            ?: g
    }

    /** A person's family by surname when the AI didn't give one: «Эцио Аудиторе» with a family «Аудиторе». */
    fun familyBySurname(name: String, families: List<String>): String {
        val words = name.split(' ').filter { it.length > 2 }.map { it.lowercase() }
        return families.firstOrNull { f -> f.split(' ').last().lowercase().let { fw -> words.drop(1).any { w -> w.startsWith(fw.take(maxOf(4, fw.length - 2))) } } } ?: ""
    }

    /** Russian names: -а/-я are mostly female (Мария, Клаудия, Кристина); used only when the AI didn't say. */
    fun guessSex(name: String): String {
        val first = name.trim().split(' ').firstOrNull()?.lowercase() ?: return ""
        if (first.length < 2) return ""
        if (first in setOf("никита", "илья", "фома", "лука", "кузьма", "савва", "данила", "миша", "саша", "женя", "ваня", "коля", "петя", "дима", "dottore", "доктор")) return "m"
        if (first.matches(Regex("(мать|сестра|дочь|жена|невеста|тётя|тетя|бабушка|госпожа|синьора|леди|мадам|графиня|княгиня).*"))) return "f"
        if (first.matches(Regex("(отец|брат|сын|муж|жених|дядя|дедушка|господин|синьор|лорд|граф|князь).*"))) return "m"
        return if (first.last() in "ая") "f" else "m"
    }

    /** A nameless or descriptive figure: «неведомый враг», «Юноша в черном плаще», «мать Эцио». */
    fun looksNameless(name: String): Boolean {
        val n = name.trim()
        if (n.isEmpty()) return true
        // «лорд Эмброуз», «доктор Фауст»: a title before a proper name is still a name
        val words = n.split(' ').filter { it.isNotBlank() }
        if (words.size >= 2 && words[0].lowercase() in TextFacts.TITLES && words.drop(1).any { it.first().isUpperCase() }) return false
        if (n.first().isLowerCase()) return true
        return Regex("^(юноша|девушка|мужчина|женщина|старик|старуха|человек|незнакомец|незнакомка|некто|солдат|стражник|слуга|мальчик|девочка)(?![\\p{L}])", RegexOption.IGNORE_CASE).containsMatchIn(n)
    }

    /** The author of the book is not a character. */
    fun isAuthor(name: String, author: String): Boolean {
        if (author.isBlank()) return false
        val a = author.lowercase().split(' ', ',', '.').filter { it.length > 2 }.toSet()
        val n = name.lowercase().split(' ', '.').filter { it.length > 2 }.toSet()
        return n.isNotEmpty() && a.isNotEmpty() && (a.containsAll(n) || n.containsAll(a))
    }

    // ---------------- places ----------------

    /** «сад», «башня», «узкая улочка», «полутемное помещение» — no proper name, not a place of the book. */
    fun isGenericPlace(name: String): Boolean = name.split(' ', '-').none { w -> w.firstOrNull()?.isUpperCase() == true }

    /** Words that identify a place: «церковь Санта-Тринита» and «Санта-Тринита» share {санта-тринита}. */
    fun placeKey(name: String): Set<String> = name.split(' ').filter { w -> w.firstOrNull()?.isUpperCase() == true }
        .map { it.lowercase().let { w -> w.take(maxOf(4, w.length - 2)) } }.toSet()

    // ---------------- events ----------------

    private fun stems(s: String) = s.lowercase().split(Regex("[^\\p{L}]+")).filter { it.length > 3 }.map { it.take(5) }.toSet()

    /** Two events of the same part that are one: same title words, or the same kind with the same people. */
    fun sameEvent(a: IEvent, b: IEvent): Boolean {
        if (a.unit != b.unit) return false
        val sa = stems(a.title); val sb = stems(b.title)
        if (sa.isNotEmpty() && sb.isNotEmpty()) {
            val j = (sa intersect sb).size.toDouble() / (sa union sb).size
            if (j >= 0.5) return true
        }
        val pa = a.people.toSet(); val pb = b.people.toSet()
        return a.type == b.type && pa.size >= 2 && pb.size >= 2 && (pa.containsAll(pb) || pb.containsAll(pa))
    }

    /** «null», «не указано», «неизвестно» are not dates. */
    fun cleanDate(d: String): String {
        val t = d.trim()
        return if (t.isEmpty() || t.lowercase().matches(Regex("null|none|нет|-|—|не указано|неизвестно|не ясно|неясно|н/д|\\?"))) "" else t
    }

    fun cap(s: String) = s.trim().replaceFirstChar { it.uppercase() }

    // ---------------- parts of the book ----------------

    private val FRONT = Regex("^(содержание|оглавление|аннотация|от издательства|посвящение|благодарности|об авторе|copyright|выходные данные|титул|обложка|cover|contents|title page|annotation)", RegexOption.IGNORE_CASE)
    private val ROMAN = Regex("^[IVXLCDM]+\\.?$")

    /** Front matter: the cover, title page, contents, dedication — skipped when reading. */
    fun isFrontMatter(title: String, chars: Int, bookTitle: String, author: String): Boolean {
        val t = title.trim()
        if (FRONT.containsMatchIn(t)) return true
        val tl = t.lowercase()
        val looksLikeBook = bookTitle.length > 3 && (tl.contains(bookTitle.lowercase().take(24)) || (author.length > 3 && tl.contains(author.lowercase().split(' ').last())))
        return looksLikeBook && chars < 6000
    }

    /** A readable part title: «3» → «Глава 3»; the book's own title or empty → «Глава N». */
    fun chapterTitle(raw: String, n: Int, bookTitle: String, author: String): String {
        val t = raw.trim().trim('.', ' ')
        if (t.isEmpty()) return "Глава $n"
        if (t.all { it.isDigit() } || ROMAN.matches(t)) return "Глава $t"
        val tl = t.lowercase()
        if (bookTitle.length > 3 && tl.contains(bookTitle.lowercase().take(24))) return "Глава $n"
        if (author.length > 3 && tl.startsWith(author.lowercase().take(12))) return "Глава $n"
        return t
    }

    /** A part made of several chapters: «Глава 3 — Глава 5» → «Главы 3–5»; otherwise «first … last». */
    fun unitTitle(first: String, last: String, count: Int): String {
        if (count <= 1) return first
        val a = Regex("^Глава (\\S+)$").find(first)?.groupValues?.get(1)
        val b = Regex("^Глава (\\S+)$").find(last)?.groupValues?.get(1)
        if (a != null && b != null) return "Главы $a–$b"
        return "$first … $last"
    }
}
