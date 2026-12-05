package io.github.galis228.materialereader.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** One day of reading. */
data class Day(val date: LocalDate, val millis: Long, val words: Int)

/**
 * Reading log by day: minutes and words, plus time per author for the year in review.
 * Kept in stats.json; small enough to rewrite on every change.
 */
class Stats private constructor(ctx: Context) {
    private val file = File(ctx.filesDir, "stats.json")
    private val prefs = ctx.getSharedPreferences("stats", 0)
    private val days = HashMap<String, LongArray>() // date -> [millis, words]
    private val authors = HashMap<String, Long>()  // "year|author" -> millis
    private val _rev = MutableStateFlow(0)
    /** Changes whenever the log changes, so screens can recompose. */
    val rev: StateFlow<Int> = _rev.asStateFlow()

    init { load() }

    var yearGoal: Int
        get() = prefs.getInt("goal", 12)
        set(v) { prefs.edit().putInt("goal", v.coerceIn(1, 500)).apply(); _rev.value++ }

    /** Minutes a day to read; 0 = no daily goal. */
    var dayGoal: Int
        get() = prefs.getInt("day_goal", 20)
        set(v) { prefs.edit().putInt("day_goal", v.coerceIn(0, 600)).apply(); _rev.value++ }

    /** Days the daily goal was met. */
    @Synchronized fun goalDays(): Int = if (dayGoal <= 0) 0 else days.count { it.value[0] >= dayGoal * 60_000L }

    /** Days in a row the daily goal was met, counting today only once it is. */
    @Synchronized fun goalStreak(): Int {
        if (dayGoal <= 0) return 0
        val need = dayGoal * 60_000L
        var d = LocalDate.now()
        if ((days[d.toString()]?.get(0) ?: 0L) < need) d = d.minusDays(1)
        var n = 0
        while ((days[d.toString()]?.get(0) ?: 0L) >= need) { n++; d = d.minusDays(1) }
        return n
    }

    /** Months that had at least one day of reading. */
    @Synchronized fun readingMonths(): Int = days.filter { it.value[0] >= 60_000L }.keys.map { it.take(7) }.toSet().size

    // ---- event counters for achievements ----
    fun count(key: String): Long = prefs.getLong("c_$key", 0L)
    fun bump(key: String, n: Long = 1) { prefs.edit().putLong("c_$key", count(key) + n).apply() }
    /** Counts at most once per day (e.g. days when you read at night). */
    private fun onceToday(key: String) {
        val t = LocalDate.now().toString()
        if (prefs.getString("d_$key", "") != t) { prefs.edit().putString("d_$key", t).apply(); bump(key) }
    }
    fun addLanguage(lang: String) {
        val set = prefs.getStringSet("langs", emptySet())!!.toMutableSet()
        if (set.add(lang)) prefs.edit().putStringSet("langs", set).apply()
    }
    fun languages(): Int = prefs.getStringSet("langs", emptySet())!!.size
    /** Longest sitting, in minutes: reading with no break longer than 10 minutes. */
    fun longestSitting(): Long = prefs.getLong("s_max", 0L) / 60_000
    @Synchronized fun readingDays(): Int = days.count { it.value[0] >= 60_000L }
    @Synchronized fun totalWords(): Long = days.values.sumOf { it[1] }

    @Synchronized fun addReading(millis: Long, author: String) {
        if (millis <= 0) return
        val today = LocalDate.now()
        if (days[today.toString()] == null) {
            // back after a month away
            val last = days.filter { it.value[0] >= 60_000L }.keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.maxOrNull()
            if (last != null && java.time.temporal.ChronoUnit.DAYS.between(last, today) >= 30) bump("comeback")
        }
        val hour = java.time.LocalTime.now().hour
        if (hour in 0..4) onceToday("night")
        if (hour in 5..7) onceToday("morning")
        if (today.dayOfWeek.value >= 6) onceToday("weekend")
        val now = System.currentTimeMillis()
        val len = (if (now - prefs.getLong("s_last", 0L) < 10 * 60_000L) prefs.getLong("s_len", 0L) else 0L) + millis
        prefs.edit().putLong("s_last", now).putLong("s_len", len).putLong("s_max", maxOf(len, prefs.getLong("s_max", 0L))).apply()
        days.getOrPut(today.toString()) { LongArray(2) }[0] += millis
        if (author.isNotBlank()) authors.merge("${today.year}|$author", millis, Long::plus)
        save()
    }

    @Synchronized fun addWords(words: Int) {
        if (words <= 0) return
        days.getOrPut(LocalDate.now().toString()) { LongArray(2) }[1] += words.toLong()
        save()
    }

    @Synchronized fun day(d: LocalDate): Day = days[d.toString()].let { Day(d, it?.get(0) ?: 0L, (it?.get(1) ?: 0L).toInt()) }

    /** The last [n] days, oldest first. */
    fun lastDays(n: Int): List<Day> { val t = LocalDate.now(); return (n - 1 downTo 0).map { day(t.minusDays(it.toLong())) } }

    /** Days in a row with at least a minute of reading, counting today only if it already has some. */
    @Synchronized fun streak(): Int {
        var d = LocalDate.now()
        if ((days[d.toString()]?.get(0) ?: 0L) < 60_000L) d = d.minusDays(1)
        var n = 0
        while ((days[d.toString()]?.get(0) ?: 0L) >= 60_000L) { n++; d = d.minusDays(1) }
        return n
    }

    @Synchronized fun bestStreak(): Int {
        val dates = days.filter { it.value[0] >= 60_000L }.keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.sorted()
        var best = 0; var cur = 0; var prev: LocalDate? = null
        for (d in dates) { cur = if (prev != null && d == prev.plusDays(1)) cur + 1 else 1; best = maxOf(best, cur); prev = d }
        return best
    }

    @Synchronized fun yearDays(year: Int): List<Day> =
        days.filterKeys { it.startsWith("$year-") }.map { (k, v) -> Day(LocalDate.parse(k), v[0], v[1].toInt()) }.sortedBy { it.date }

    @Synchronized fun topAuthors(year: Int, n: Int = 3): List<Pair<String, Long>> =
        authors.filterKeys { it.startsWith("$year|") }.map { it.key.substringAfter('|') to it.value }.sortedByDescending { it.second }.take(n)

    private fun load() {
        runCatching {
            val o = JSONObject(file.readText())
            o.optJSONObject("days")?.let { d -> d.keys().forEach { k -> val a = d.getJSONArray(k); days[k] = longArrayOf(a.getLong(0), a.getLong(1)) } }
            o.optJSONObject("authors")?.let { a -> a.keys().forEach { k -> authors[k] = a.getLong(k) } }
        }
    }

    private val writer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "stats").apply { isDaemon = true } }
    @Volatile private var pending: java.util.concurrent.ScheduledFuture<*>? = null

    /** Counts change on every page: the file is written in the background a few seconds later, once. */
    private fun save() {
        _rev.value++
        if (pending?.isDone == false) return
        pending = writer.schedule({ synchronized(this) { write() } }, 3, java.util.concurrent.TimeUnit.SECONDS)
    }

    private fun write() {
        runCatching {
            val o = JSONObject()
            o.put("days", JSONObject().apply { days.forEach { (k, v) -> put(k, org.json.JSONArray().put(v[0]).put(v[1])) } })
            o.put("authors", JSONObject().apply { authors.forEach { (k, v) -> put(k, v) } })
            val tmp = File(file.path + ".tmp"); tmp.writeText(o.toString()); tmp.renameTo(file)
        }
    }

    /** After restoring a backup. */
    @Synchronized fun reload() { days.clear(); authors.clear(); load(); _rev.value++ }

    companion object {
        @Volatile private var instance: Stats? = null
        fun get(ctx: Context): Stats = instance ?: synchronized(this) { instance ?: Stats(ctx.applicationContext).also { instance = it } }
    }
}
