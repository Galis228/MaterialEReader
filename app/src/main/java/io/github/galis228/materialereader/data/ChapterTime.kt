package io.github.galis228.materialereader.data

import android.content.Context
import org.json.JSONObject

/** Reading time per chapter of each book: where the reading went fast and where it slowed down. */
object ChapterTime {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("chapter_time", 0)

    @Synchronized fun add(ctx: Context, bookId: String, chapter: Int, millis: Long) {
        if (millis <= 0 || chapter < 0) return
        val p = prefs(ctx)
        val o = runCatching { JSONObject(p.getString(bookId, "{}")!!) }.getOrDefault(JSONObject())
        o.put("$chapter", o.optLong("$chapter") + millis)
        p.edit().putString(bookId, o.toString()).apply()
    }

    fun of(ctx: Context, bookId: String): Map<Int, Long> {
        val o = runCatching { JSONObject(prefs(ctx).getString(bookId, "{}")!!) }.getOrDefault(JSONObject())
        return o.keys().asSequence().mapNotNull { k -> k.toIntOrNull()?.let { it to o.optLong(k) } }.toMap()
    }

    /** The chapter that took longest per word read (at least 2 minutes spent there), with its minutes per 1000 words. */
    fun slowest(times: Map<Int, Long>, wordsIn: (Int) -> Int): Pair<Int, Int>? =
        times.filter { it.value >= 120_000L && wordsIn(it.key) >= 200 }
            .map { (ch, ms) -> ch to (ms / 60_000.0 * 1000 / wordsIn(ch)).toInt() }
            .takeIf { it.size >= 2 }?.maxByOrNull { it.second }
}
