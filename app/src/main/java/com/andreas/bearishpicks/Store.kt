package com.andreas.bearishpicks

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

const val DEFAULT_ALPHA = 0.55f

/** Last good feed and quotes, plus each widget's background strength. */
class Store(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("bearish", Context.MODE_PRIVATE)

    fun feed(): Feed? = p.getString("feed", null)?.let { runCatching { parseFeed(it) }.getOrNull() }

    fun quotes(): Map<String, Quote> = p.getString("quotes", null)?.let { s ->
        runCatching {
            val o = JSONObject(s)
            o.keys().asSequence().associateWith { quoteFrom(o.getJSONObject(it)) }
        }.getOrNull()
    } ?: emptyMap()

    val loadedAt: Long get() = p.getLong("loadedAt", 0L)
    val error: String? get() = p.getString("error", null)

    fun defaultAlpha(): Float = p.getFloat("alpha_default", DEFAULT_ALPHA)
    fun alpha(appWidgetId: Int): Float = p.getFloat("alpha_$appWidgetId", defaultAlpha())
    fun setAlpha(appWidgetId: Int, a: Float) = p.edit().putFloat("alpha_$appWidgetId", a).apply()
    fun setDefaultAlpha(a: Float) = p.edit().putFloat("alpha_default", a).apply()
    fun forget(appWidgetId: Int) = p.edit().remove("alpha_$appWidgetId").apply()

    /** Feed first, then each pick's chart. A failed symbol keeps its last quote. */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        try {
            // Bust raw.githubusercontent.com's cache every 5 minutes.
            val raw = httpGet(BuildConfig.FEED_URL + "?t=" + System.currentTimeMillis() / 300_000)
            val feed = parseFeed(raw)
            val old = quotes()
            val out = JSONObject()
            var fetched = 0
            for (pick in feed.picks) {
                val q = runCatching { fetchQuote(pick.sym) }.getOrNull()?.also { fetched++ } ?: old[pick.sym]
                if (q != null) out.put(pick.sym, q.toJson())
            }
            val pricesDown = feed.picks.isNotEmpty() && fetched == 0
            p.edit()
                .putString("feed", raw)
                .putString("quotes", out.toString())
                .putLong("loadedAt", System.currentTimeMillis())
                .putString("error", if (pricesDown) "prices unavailable" else null)
                .apply()
        } catch (e: Exception) {
            p.edit().putString("error", e.message ?: e.javaClass.simpleName).apply()
            throw e
        }
    }
}
