package io.github.galis228.materialereader.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.time.LocalDate

/**
 * A badge earned by reading, with a ladder of levels in [tiers] (10 books, then 20, 50, 100…).
 * [level] is how many steps are reached, [need] the next one (or the last when all are done).
 */
data class Achievement(val icon: String, val title: String, val hintTpl: String, val have: Long, val tiers: List<Long>, val group: String = "") {
    val level get() = tiers.count { have >= it }
    val done get() = level > 0
    val maxed get() = level == tiers.size
    val need get() = tiers[level.coerceAtMost(tiers.size - 1)]
    /** Progress from the step reached to the next one. */
    val fraction: Float get() {
        if (maxed) return 1f
        val from = if (level == 0) 0L else tiers[level - 1]
        return ((have - from).toFloat() / (need - from).coerceAtLeast(1)).coerceIn(0f, 1f)
    }
    val hint get() = hintTpl.replace("%n", fmt(need))
    val tierName get() = if (level == 0) "" else tierName(level)
    val medal get() = if (level == 0) "" else MEDALS.getOrElse(level - 1) { MEDALS.last() }
    val key get() = "$title#$level"

    companion object {
        val TIERS = listOf("Бронза", "Серебро", "Золото", "Платина", "Изумруд", "Сапфир", "Рубин", "Алмаз", "Легенда", "Миф")
        val MEDALS = listOf("🥉", "🥈", "🥇", "💠", "💚", "💙", "❤️", "💎", "👑", "🌟")
        fun tierName(level: Int) = TIERS.getOrElse(level - 1) { "Миф ${level - TIERS.size + 1}" }
        /** 1000000 → «1 000 000». */
        fun fmt(n: Long): String = "%,d".format(n).replace(',', ' ')
    }
}

object Achievements {
    /** Bumped when the ladders change: the next check only remembers what is earned, so old badges don't pop up again. */
    private const val VERSION = 2

    private fun l(vararg n: Long) = n.toList()

    fun all(ctx: Context): List<Achievement> {
        val books = Library.get(ctx).books.value
        val stats = Stats.get(ctx)
        val done = books.filter { it.finished }
        val finished = done.size.toLong()
        val hours = books.sumOf { it.readingMillis } / 3_600_000L
        val highlights = books.flatMap { b -> b.highlights.filter { !it.isJournal } }
        val quotes = highlights.size.toLong()
        val notes = highlights.count { it.note.isNotBlank() }.toLong()
        val bookmarks = books.sumOf { it.bookmarks.size }.toLong()
        val words = Words.get(ctx).all.value.size.toLong()
        val history = io.github.galis228.materialereader.ai.AiHistory.get(ctx).all.value
        val ai = history.size.toLong()
        val maps = history.count { it.kind == "Карта персонажей" }.toLong()
        val bestDay = (stats.yearDays(LocalDate.now().year).maxOfOrNull { it.millis } ?: 0L) / 60_000
        val year = LocalDate.now().year
        val thisYear = books.count { it.finishedAt > 0 && java.time.Instant.ofEpochMilli(it.finishedAt).atZone(java.time.ZoneId.systemDefault()).year == year }.toLong()
        val bySeries = books.filter { it.series.isNotEmpty() }.groupBy { it.series.lowercase() }.values
        val series = bySeries.count { s -> s.size >= 2 && s.all { it.finished } }.toLong()
        val binge = bySeries.maxOfOrNull { s -> s.count { it.finished } }?.toLong() ?: 0L
        val classics = done.count { b -> Regex("\\d{4}").find(b.year)?.value?.toIntOrNull()?.let { it < 1900 } == true }.toLong()
        val bricks = done.count { it.pages >= 500 }.toLong()
        val pages = done.sumOf { it.pages.toLong() }
        val authors = done.map { it.author.split(',').first().trim().lowercase() }.filter { it.isNotEmpty() }.toSet().size.toLong()
        val genres = done.flatMap { it.genres }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet().size.toLong()
        val shelved = Library.get(ctx).shelfList.value.size.toLong()
        val wpm = if (ReadingSpeed.calibrated(ctx)) ReadingSpeed.wpm(ctx).toLong() else 0L
        val goal = stats.yearGoal.toLong().coerceAtLeast(1)

        val list = listOf(
            // books
            Achievement("📚", "Книжная полка", "Дочитать %n книг", finished, l(1, 5, 10, 20, 50, 100, 200, 300, 500, 1000), "Книги"),
            Achievement("📄", "Страница за страницей", "Прочитать %n страниц в дочитанных книгах", pages, l(500, 2_000, 5_000, 10_000, 25_000, 50_000, 100_000, 250_000), "Книги"),
            Achievement("🧱", "Кирпич", "Дочитать %n книг толще 500 страниц", bricks, l(1, 3, 5, 10, 20, 50, 100), "Книги"),
            Achievement("🏛️", "Классик", "Дочитать %n книг, написанных до 1900 года", classics, l(1, 5, 10, 20, 40, 75, 150), "Книги"),
            Achievement("✒️", "Разные голоса", "Дочитать книги %n разных авторов", authors, l(3, 10, 25, 50, 100, 200, 400), "Книги"),
            Achievement("🎭", "Всеядный", "Дочитать книги %n разных жанров", genres, l(3, 5, 10, 15, 25, 40), "Книги"),
            Achievement("📺", "Как сериал", "Дочитать %n книг одной серии", binge, l(2, 3, 5, 7, 10, 15, 25), "Книги"),
            Achievement("🔗", "Вся серия", "Дочитать %n серий целиком", series, l(1, 3, 5, 10, 20, 40), "Книги"),
            Achievement("🎯", "Цель года", "Дочитать за $year год %n книг (цель — $goal)", thisYear, l(goal / 2, goal, goal * 3 / 2, goal * 2, goal * 3).filter { it > 0 }.distinct(), "Книги"),
            // time and habit
            Achievement("⏳", "Часы за книгой", "Провести за чтением %n часов", hours, l(1, 10, 25, 50, 100, 250, 500, 1000, 2500, 5000), "Время"),
            Achievement("🔥", "Без перерыва", "Читать %n дней подряд", stats.bestStreak().toLong(), l(3, 7, 14, 30, 60, 100, 200, 365, 730, 1000), "Время"),
            Achievement("📅", "Год с книгой", "Читать в %n разных дней", stats.readingDays().toLong(), l(7, 30, 60, 100, 200, 365, 500, 1000, 2000), "Время"),
            Achievement("🗓️", "Месяц за месяцем", "Читать в %n разных месяцах", stats.readingMonths().toLong(), l(2, 6, 12, 24, 36, 60, 120), "Время"),
            Achievement("✅", "Норма дня", "Выполнить дневную цель %n раз", stats.goalDays().toLong(), l(1, 7, 30, 60, 100, 200, 365, 1000), "Время"),
            Achievement("🏃", "Марафон", "Читать %n минут за один день", bestDay, l(60, 120, 180, 240, 300, 420, 600), "Время"),
            Achievement("🪑", "За один присест", "Читать %n минут без перерыва", stats.longestSitting(), l(30, 60, 90, 120, 180, 240, 360), "Время"),
            Achievement("🦉", "Сова", "Читать после полуночи %n раз", stats.count("night"), l(1, 10, 25, 50, 100, 250, 500), "Время"),
            Achievement("🐦", "Ранняя пташка", "Читать до 8 утра %n раз", stats.count("morning"), l(1, 10, 25, 50, 100, 250, 500), "Время"),
            Achievement("☕", "Выходной читатель", "Читать в %n выходных дней", stats.count("weekend"), l(4, 10, 20, 50, 100, 200, 500), "Время"),
            Achievement("👋", "Вернулся", "Вернуться к чтению после месяца перерыва %n раз", stats.count("comeback"), l(1, 3, 5, 10), "Время"),
            Achievement("🔠", "Миллион слов", "Прочитать %n слов", stats.totalWords(), l(10_000, 50_000, 100_000, 250_000, 500_000, 1_000_000, 2_500_000, 5_000_000, 10_000_000, 25_000_000), "Время"),
            Achievement("⚡", "Быстрый читатель", "Читать со скоростью %n слов в минуту", wpm, l(150, 200, 250, 300, 400, 500), "Время"),
            // words and quotes
            Achievement("✍️", "Цитатник", "Выделить %n цитат", quotes, l(1, 10, 20, 50, 100, 250, 500, 1000, 2500), "Слова"),
            Achievement("📝", "На полях", "Написать %n заметок к выделениям", notes, l(1, 5, 10, 25, 50, 100, 250, 500), "Слова"),
            Achievement("🔖", "Закладки", "Поставить %n закладок", bookmarks, l(1, 10, 25, 50, 100, 250, 500), "Слова"),
            Achievement("📤", "Делюсь прочитанным", "Поделиться цитатой %n раз", stats.count("share"), l(1, 5, 10, 25, 50, 100, 250), "Слова"),
            Achievement("🗃️", "Словарный запас", "Собрать %n карточек слов", words, l(10, 50, 100, 200, 500, 1000, 2000, 5000), "Слова"),
            Achievement("📖", "Толковый", "Узнать значение %n слов", stats.count("meaning"), l(1, 10, 50, 100, 250, 500, 1000, 2500), "Слова"),
            Achievement("🔤", "Переводчик", "Перевести %n фрагментов", stats.count("translate"), l(10, 50, 100, 250, 500, 1000, 2000, 5000), "Слова"),
            Achievement("🌍", "Полиглот", "Переводить с %n языков", stats.languages().toLong(), l(2, 3, 5, 7, 10, 15), "Слова"),
            Achievement("🔎", "Дотошник", "Открыть %n сносок", stats.count("footnote"), l(10, 50, 100, 250, 500, 1000, 2500, 5000), "Слова"),
            // library and AI
            Achievement("🗄️", "Коллекционер", "Собрать %n книг в библиотеке", books.size.toLong(), l(10, 25, 50, 100, 200, 500, 1000, 2000), "Библиотека"),
            Achievement("🗂", "Расставил по полкам", "Создать %n полок", shelved, l(1, 3, 5, 10, 20, 40), "Библиотека"),
            Achievement("🛒", "Охотник за книгами", "Скачать %n книг из каталогов", stats.count("catalog"), l(1, 5, 10, 25, 50, 100, 200, 500), "Библиотека"),
            Achievement("✨", "Исследователь", "Спросить ИИ о книге %n раз", ai, l(1, 10, 25, 50, 100, 250, 500, 1000, 2500), "Библиотека"),
            Achievement("🗺️", "Картограф", "Построить %n карт персонажей", maps, l(1, 5, 10, 30, 50, 100, 200), "Библиотека"),
        )
        // the badge of badges: every level earned anywhere counts
        val levels = list.sumOf { it.level }.toLong()
        return list + Achievement("🏆", "Охотник за достижениями", "Получить %n уровней достижений", levels, l(5, 10, 25, 50, 100, 150, 200, 250, 300), "Библиотека")
    }

    /** Shows a toast for every badge or level earned since the last check. The first check (and the first after an update) only remembers. */
    fun check(ctx: Context) {
        val p = ctx.getSharedPreferences("achievements", 0)
        val list = runCatching { all(ctx) }.getOrNull() ?: return
        // every level reached counts as seen, not only the top one, so a level is never announced twice
        val now = list.flatMap { a -> (1..a.level).map { "${a.title}#$it" } }.toSet()
        val fresh = p.getInt("ver", 1) == VERSION
        val seen = if (fresh) p.getStringSet("seen", null) else null
        p.edit().putStringSet("seen", now + (seen ?: emptySet())).putInt("ver", VERSION).apply()
        if (seen == null) return
        val news = list.filter { it.done && it.key !in seen }
        if (news.isEmpty()) return
        Handler(Looper.getMainLooper()).post {
            news.take(2).forEach { a ->
                Toast.makeText(ctx, "${a.icon} ${a.title}: ${a.medal} ${a.tierName} — уровень ${a.level} из ${a.tiers.size}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
