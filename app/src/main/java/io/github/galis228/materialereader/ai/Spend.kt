package io.github.galis228.materialereader.ai

import android.content.Context
import java.time.YearMonth

/**
 * Money spent on cloud models this month (an estimate from the text sent and received) and the month's limit.
 * At 80% a warning comes once; at the limit cloud requests stop until next month or a higher limit.
 */
object Spend {
    private fun p(ctx: Context) = ctx.getSharedPreferences("ai_spend", 0)
    private fun month() = YearMonth.now().toString()

    /** Dollars a month; 0 = no limit. */
    fun limit(ctx: Context): Double = p(ctx).getFloat("limit", 0f).toDouble()
    fun setLimit(ctx: Context, v: Double) { p(ctx).edit().putFloat("limit", v.coerceIn(0.0, 1000.0).toFloat()).apply() }
    fun thisMonth(ctx: Context): Double = p(ctx).getFloat("m_" + month(), 0f).toDouble()

    /** Estimated cost of one request: about 3.2 characters per token. */
    fun cost(model: String, inChars: Int, outChars: Int): Double {
        val (i, o) = IntelRepo.price(model)
        return inChars / 3.2 / 1e6 * i + outChars / 3.2 / 1e6 * o
    }

    fun check(ctx: Context) {
        val lim = limit(ctx)
        if (lim > 0 && thisMonth(ctx) >= lim) {
            val sum = "%.2f".format(java.util.Locale.US, lim)
            throw AiException("Лимит на облачный ИИ в этом месяце исчерпан (\$$sum). Поднять его или выбрать модель на телефоне — в «Модели ИИ».")
        }
    }

    fun add(ctx: Context, dollars: Double) {
        if (dollars <= 0) return
        val k = "m_" + month()
        val now = p(ctx).getFloat(k, 0f) + dollars.toFloat()
        p(ctx).edit().putFloat(k, now).apply()
        val lim = limit(ctx)
        if (lim > 0 && now >= lim * 0.8 && p(ctx).getString("warned", "") != month()) {
            p(ctx).edit().putString("warned", month()).apply()
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(ctx, "Облачный ИИ: потрачено 80% месячного лимита", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
}
