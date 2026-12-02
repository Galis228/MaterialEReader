package io.github.galis228.materialereader.data

import io.github.galis228.materialereader.parse.NaturalOrder

/**
 * Guessing series in the library: books of one author whose titles share a beginning («Ведьмак. Последнее желание»,
 * «Ведьмак. Меч предназначения») or carry a number («Дюна 2»). Also the order of a series and a name for it.
 */
object SeriesGuess {
    class Suggestion(val key: String, val name: String, val ids: List<String>)

    private val ROMAN = mapOf("i" to 1, "ii" to 2, "iii" to 3, "iv" to 4, "v" to 5, "vi" to 6, "vii" to 7, "viii" to 8, "ix" to 9, "x" to 10, "xi" to 11, "xii" to 12)
    private val WORDS = mapOf("перв" to 1, "втор" to 2, "трет" to 3, "четв" to 4, "пят" to 5, "шест" to 6, "седьм" to 7, "восьм" to 8, "девят" to 9, "десят" to 10)
    private val SEP = Regex("""\s*[.:;—–(\[]\s*|\s+-\s+|\s+(?:книга|том|часть|book|vol\.?|volume|part)\s+""", RegexOption.IGNORE_CASE)

    /** The number of a volume found in its title: «Том 3», «Дюна 2», «Часть II», «Книга первая»; null if none. */
    fun numberIn(title: String): Float? {
        val t = title.lowercase()
        Regex("""(?:книга|том|часть|book|vol\.?|volume|part|№|#)\s*(\d{1,3}(?:[.,]\d)?)""").find(t)?.let { return it.groupValues[1].replace(',', '.').toFloatOrNull() }
        Regex("""(?:книга|том|часть|book|part)\s+([ivx]{1,4})\b""").find(t)?.let { ROMAN[it.groupValues[1]]?.let { n -> return n.toFloat() } }
        Regex("""(?:книга|том|часть)\s+(\p{L}+)""").find(t)?.let { m -> WORDS.entries.firstOrNull { m.groupValues[1].startsWith(it.key) }?.let { return it.value.toFloat() } }
        Regex("""(?:^|\s)(\d{1,2})(?:\s*$|[.:)])""").find(t)?.let { return it.groupValues[1].toFloatOrNull() }
        Regex("""\s([ivx]{1,4})\s*$""").find(t)?.let { ROMAN[it.groupValues[1]]?.let { n -> return n.toFloat() } }
        return null
    }

    /** Story order for books put together: the series number, a number in the title, the year, then when they were added. */
    fun smartOrder(books: List<BookEntry>): List<BookEntry> = books.sortedWith { a, b ->
        val na = a.seriesIndex.takeIf { it > 0f } ?: numberIn(a.title); val nb = b.seriesIndex.takeIf { it > 0f } ?: numberIn(b.title)
        val ya = a.year.take(4).toIntOrNull(); val yb = b.year.take(4).toIntOrNull()
        when {
            na != null && nb != null && na != nb -> na.compareTo(nb)
            na != null && nb == null -> -1
            na == null && nb != null -> 1
            ya != null && yb != null && ya != yb -> ya.compareTo(yb)
            else -> NaturalOrder.compare(a.title, b.title).takeIf { it != 0 } ?: a.addedAt.compareTo(b.addedAt)
        }
    }

    /** The part of a title before «.», «:», «—», «(», «Книга N» and the like; the whole title if there's none. */
    fun stem(title: String): String {
        val t = title.trim()
        val m = SEP.find(t)?.takeIf { it.range.first >= 3 } ?: Regex("""\s+\d{1,3}\s*$""").find(t)?.takeIf { it.range.first >= 3 }
        return (if (m != null) t.substring(0, m.range.first) else t).trim().trimEnd(',', '.', ' ')
    }

    /** A name for a series of [books]: their common title beginning, or «Книги автора». */
    fun nameFor(books: List<BookEntry>): String {
        if (books.isEmpty()) return ""
        val stems = books.map { stem(it.title) }
        if (stems.distinctBy { it.lowercase() }.size == 1 && books.size > 1) return stems.first()
        var p = books.first().title.trim()
        books.drop(1).forEach { b -> while (p.isNotEmpty() && !b.title.trim().startsWith(p, true)) p = p.dropLast(1) }
        p = p.trimEnd(' ', '.', ':', '-', '—', '(', ',').replace(Regex("""\s+\d*$"""), "").trim()
        // a cut word is no name: back to the last whole word
        if (p.isNotEmpty() && books.any { b -> b.title.length > p.length && b.title[p.length].isLetter() }) p = p.substringBeforeLast(' ', "").trim()
        if (p.length >= 3) return p
        val author = books.map { it.author.split(',').first().trim() }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        return author?.let { "Книги: $it" } ?: stems.first()
    }

    /**
     * Books that look like one series and aren't one yet: one author, a shared title beginning (two or more books)
     * or the same first two words (three or more). [no] are suggestions the reader turned down.
     */
    fun suggestions(books: List<BookEntry>, no: Set<String>): List<Suggestion> {
        val free = books.filter { it.series.isBlank() && !it.hidden && !it.isComic && it.author.isNotBlank() }
        val out = ArrayList<Suggestion>(); val used = HashSet<String>()
        free.groupBy { it.author.split(',').first().trim().lowercase() }.forEach { (author, mine) ->
            if (mine.size < 2) return@forEach
            mine.groupBy { stem(it.title).lowercase() }.forEach { (s, g) ->
                if (g.size >= 2 && s.length >= 3) {
                    val key = "$author|$s"
                    if (key !in no) { out += Suggestion(key, stem(g.first().title), smartOrder(g).map { it.id }); used += g.map { it.id } }
                }
            }
            mine.filter { it.id !in used }.groupBy { it.title.lowercase().split(' ').filter { w -> w.isNotBlank() }.take(2).joinToString(" ") }.forEach { (s, g) ->
                if (g.size >= 3 && s.length >= 6 && s.contains(' ')) {
                    val key = "$author|$s"
                    if (key !in no) out += Suggestion(key, nameFor(g), smartOrder(g).map { it.id })
                }
            }
        }
        return out.sortedByDescending { it.ids.size }
    }
}
