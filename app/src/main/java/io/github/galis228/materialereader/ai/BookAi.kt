package io.github.galis228.materialereader.ai

import io.github.galis228.materialereader.parse.ParsedBook
import kotlinx.coroutines.flow.Flow

/** Reading helpers on top of [Ai]. Everything uses only the text up to the reader's position — no spoilers. */
class BookAi(private val ai: Ai, private val book: ParsedBook, private val level: Int = 1) {

    private val system = "Ты — помощник читателя книги «${book.title}». Отвечай по-русски, коротко и по делу. " +
        "Опирайся только на данный фрагмент книги. Не придумывай событий и не рассказывай, что будет дальше. " +
        "Оформляй ответ в Markdown: короткие абзацы, списки, главное **жирным**, таблица — если что-то сравниваешь." + " " + levelHint(level)

    private fun text(from: Int, to: Int) = buildString {
        for (i in from.coerceAtLeast(0) until to.coerceAtMost(book.blocks.size)) { append(book.blocks[i].text); append('\n') }
    }

    /** The last [budget] characters of the book before [block]. */
    private fun recent(block: Int, budget: Int): String {
        val sb = StringBuilder()
        var i = block.coerceAtMost(book.blocks.size - 1)
        while (i >= 0 && sb.length < budget) { sb.insert(0, book.blocks[i].text + "\n"); i-- }
        return sb.takeLast(budget).toString()
    }

    suspend fun explain(pageText: String, single: Boolean = false): Flow<String> {
        val t = pageText.take(ai.budgetChars())
        val what = if (single) "абзаце" else "фрагменте"
        return ai.stream(system, "Объясни простыми словами, что происходит в этом $what, и поясни сложные слова и отсылки, если они есть.\n\nТекст:\n$t")
    }

    suspend fun recap(block: Int): Flow<String> {
        val t = recent(block, ai.budgetChars())
        return ai.stream(system, "Читатель вернулся к книге после перерыва. Напомни в 4–6 предложениях, что происходило перед этим местом, " +
            "кто главные действующие лица и на чём остановилось действие.\n\nТекст перед местом остановки:\n$t")
    }

    /** Who is [name]: collects paragraphs mentioning it (first and latest mentions) up to [block]. */
    suspend fun whoIs(name: String, block: Int): Flow<String> {
        val budget = ai.budgetChars()
        val stem = stem(name)
        val hits = (0..block.coerceAtMost(book.blocks.size - 1)).filter { book.blocks[it].text.contains(stem, ignoreCase = true) }
        if (hits.isEmpty()) return kotlinx.coroutines.flow.flowOf("В прочитанной части книги «$name» пока не встречается.")
        val picked = LinkedHashSet<Int>()
        hits.take(3).forEach { picked += it }
        hits.reversed().forEach { if (picked.sumOf { i -> book.blocks[i].text.length } < budget) picked += it }
        val ctx = picked.sorted().joinToString("\n…\n") { book.blocks[it].text }.take(budget)
        return ai.stream(system, "Кто такой (или что такое) «$name»? Расскажи, что о нём известно к этому моменту: " +
            "роль в истории, отношения с другими персонажами. Только по фрагментам ниже.\n\n$ctx")
    }

    suspend fun ask(question: String, block: Int): Flow<String> {
        val t = recent(block, ai.budgetChars())
        return ai.stream(system, "Вопрос читателя: $question\n\nОтветь по тексту, прочитанному к этому моменту:\n$t")
    }

    companion object {
        /** How deep explanations go, from the settings (0 = like for a child … 3 = academic). */
        fun levelHint(level: Int) = when (level) {
            0 -> "Объясняй очень просто, как ребёнку: короткие предложения, бытовые примеры, без терминов."
            2 -> "Объясняй подробно: с контекстом эпохи, мотивами героев и связями между событиями."
            3 -> "Объясняй академично: литературоведческие понятия, исторический и культурный контекст, интерпретации."
            else -> "Объясняй простым живым языком."
        }

        /** "Мысль — пояснение" lines into pairs. */
        fun parsePoints(text: String): List<Pair<String, String>> = text.lines()
            .map { it.trim().trimStart('-', '•', '*', ' ').replace(Regex("^\\d+[.)]\\s*"), "") }
            .mapNotNull { l -> val i = l.indexOf(" — ").takeIf { it > 0 } ?: l.indexOf(" - ").takeIf { it > 0 } ?: return@mapNotNull null
                l.substring(0, i).trim().trim('*') to l.substring(i + 3).trim() }
            .filter { it.first.isNotEmpty() && it.second.isNotEmpty() }

        /** Character map lines into names, descriptions and links between them. */
        fun parseCharacters(text: String): List<Triple<String, String, List<Pair<String, String>>>> = text.lines().mapNotNull { raw ->
            val l = raw.trim().trimStart('-', '•', '*', ' ').replace("**", "")
            val i = l.indexOf(" — ").takeIf { it > 0 } ?: l.indexOf(" - ").takeIf { it > 0 } ?: return@mapNotNull null
            val name = l.substring(0, i).trim().removeSuffix(":").replace(Regex("\\s*\\[[^]]*]"), "").trim()
            val rest = l.substring(i + 3)
            val j = rest.indexOf("связи:", ignoreCase = true)
            val desc = (if (j >= 0) rest.substring(0, j) else rest).trim().trimEnd(';', ',', '.').trim()
            val links = if (j < 0) emptyList() else rest.substring(j + 6).split(Regex(",\\s*(?![^()]*\\))")).mapNotNull { part ->
                val p = part.trim().trimEnd('.')
                if (p.isEmpty() || p.startsWith("нет", true)) null
                else p.substringBefore("(").trim() to p.substringAfter("(", "").substringBefore(")").trim()
            }
            if (name.isEmpty() || name.length > 40) null else Triple(name, desc, links)
        }

        /** "Имя [Семья] — …" → the family/side in brackets, if the model gave one. */
        fun parseGroups(text: String): Map<String, String> = text.lines().mapNotNull { raw ->
            val l = raw.trim().trimStart('-', '•', '*', ' ').replace("**", "")
            val m = Regex("^(.+?)\\s*\\[([^]]+)]").find(l.substringBefore(" — ")) ?: return@mapNotNull null
            m.groupValues[1].trim() to m.groupValues[2].trim()
        }.toMap()

        /** Crude Russian stem so «Веры», «Вере», «Верой» all match «Вера». */
        fun stem(name: String): String {
            val w = name.trim()
            if (w.length <= 3) return w
            val st = w.dropLastWhile { it.lowercaseChar() in "аеёиоуыэюяйь" }
            return if (st.length >= 3) st else w
        }

        fun split(text: String, max: Int): List<String> {
            val out = ArrayList<String>()
            var rest = text
            while (rest.length > max) {
                var cut = rest.lastIndexOf('\n', max).takeIf { it > max / 2 } ?: rest.lastIndexOf(". ", max).takeIf { it > max / 2 } ?: max
                if (cut <= 0) cut = max
                out += rest.substring(0, cut); rest = rest.substring(cut).trimStart()
            }
            if (rest.isNotBlank()) out += rest
            return out
        }
    }
}
