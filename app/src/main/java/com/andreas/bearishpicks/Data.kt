package com.andreas.bearishpicks

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.roundToInt

val NY: ZoneId = ZoneId.of("America/New_York")

/** One day's bearish list, as the scheduled task writes it to bearish.json. */
data class Pick(val sym: String, val headline: String, val close: Double?)
data class Feed(
    val at: Long,
    val date: String,
    val done: Boolean,
    val bear: Double?,
    val tech: Double?,
    val picks: List<Pick>,
)

/** One symbol's regular session, from Yahoo's 5-minute chart. */
data class Quote(
    val day: String,
    val open: Double,
    val last: Double,
    val hi: Double,
    val lo: Double,
    val pts: List<Double>,
)

private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")
private val SYMBOL = Regex("""[A-Z][A-Z.\-]{0,7}""")

private fun JSONObject.num(k: String): Double? =
    if (has(k) && !isNull(k)) optDouble(k).takeIf { it.isFinite() } else null

fun parseFeed(text: String): Feed {
    val o = JSONObject(text)
    val date = o.optString("date")
    require(DATE.matches(date)) { "feed has no date" }
    val done = o.optBoolean("done", false)
    val arr = o.optJSONArray("picks") ?: JSONArray()
    val picks = (0 until arr.length())
        .mapNotNull { arr.optJSONObject(it) }
        .mapNotNull { p ->
            val sym = p.optString("sym").trim()
            if (!SYMBOL.matches(sym)) null
            else Pick(sym, p.optString("headline").trim(), if (done) p.num("close") else null)
        }
        .take(3)
    val at = runCatching { Instant.parse(o.optString("at")).toEpochMilli() }.getOrDefault(0L)
    return Feed(at, date, done, if (done) o.num("bear") else null, if (done) o.num("tech") else null, picks)
}

fun httpGet(url: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10_000
    c.readTimeout = 15_000
    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) BearishPicks/1.0")
    c.setRequestProperty("Accept", "application/json")
    try {
        val code = c.responseCode
        if (code !in 200..299) throw IOException("HTTP $code from ${c.url.host}")
        return c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}

private fun <T> thin(a: List<T>, n: Int): List<T> =
    if (a.size <= n) a else List(n) { i -> a[(i * (a.size - 1).toDouble() / (n - 1)).roundToInt()] }

fun fetchQuote(sym: String): Quote {
    val url = "https://query1.finance.yahoo.com/v8/finance/chart/" +
        URLEncoder.encode(sym, "UTF-8") + "?interval=5m&range=1d"
    val r = JSONObject(httpGet(url)).getJSONObject("chart").getJSONArray("result").getJSONObject(0)
    val meta = r.getJSONObject("meta")
    val bars = r.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)
    fun series(k: String): List<Double> {
        val a = bars?.optJSONArray(k) ?: return emptyList()
        return (0 until a.length()).mapNotNull { i -> if (a.isNull(i)) null else a.optDouble(i).takeIf { it.isFinite() } }
    }
    val closes = series("close")
    val open = series("open").firstOrNull() ?: meta.num("regularMarketOpen") ?: throw IOException("no open for $sym")
    val last = meta.num("regularMarketPrice") ?: closes.lastOrNull() ?: throw IOException("no price for $sym")
    if (open <= 0) throw IOException("bad open for $sym")
    val hi = maxOf(series("high").maxOrNull() ?: meta.num("regularMarketDayHigh") ?: last, last)
    val lo = minOf(series("low").minOrNull() ?: meta.num("regularMarketDayLow") ?: last, last)
    val t = meta.optLong("regularMarketTime", System.currentTimeMillis() / 1000) * 1000
    val day = Instant.ofEpochMilli(t).atZone(NY).toLocalDate().toString()
    return Quote(day, open, last, hi, lo, thin(closes, 60))
}

fun Quote.toJson(): JSONObject = JSONObject()
    .put("day", day).put("o", open).put("last", last).put("hi", hi).put("lo", lo)
    .put("pts", JSONArray(pts))

fun quoteFrom(o: JSONObject): Quote {
    val a = o.getJSONArray("pts")
    return Quote(o.getString("day"), o.getDouble("o"), o.getDouble("last"), o.getDouble("hi"), o.getDouble("lo"),
        List(a.length()) { a.getDouble(it) })
}

// ---- What the widget shows ----

data class RowData(val sym: String, val pct: String, val meta: String, val headline: String, val quote: Quote?)
data class ViewData(
    val label: String,
    val hero: String,
    val noun: String,
    val vs: String?,
    val rows: List<RowData>,
    val empty: String?,
)

fun pct(v: Double?): String = if (v == null) "-" else String.format(Locale.US, "%+.2f%%", v)
fun price(v: Double): String = String.format(Locale.US, if (v >= 1000) "%.0f" else "%.2f", v)

/**
 * The hero is the list's average move: from the open while the market runs,
 * open to close once the evening run has written the result.
 */
fun buildView(feed: Feed?, quotes: Map<String, Quote>, nowMs: Long, loadedAt: Long, error: String?): ViewData {
    val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMs), NY)
    val stale = error != null && nowMs - loadedAt > 45 * 60_000
    if (feed == null) {
        return ViewData("Bearish", if (error != null) "No feed" else "Loading",
            if (error != null) "can't reach the feed" else "first refresh", null, emptyList(), "Picks come after 8:45 ET")
    }
    val today = now.toLocalDate().toString()
    val minute = now.hour * 60 + now.minute
    val isToday = feed.date == today
    val opened = !isToday || minute >= 9 * 60 + 30
    val closed = !isToday || minute >= 16 * 60

    fun live(p: Pick): Quote? = quotes[p.sym]?.takeIf { it.day == feed.date }
    fun move(p: Pick): Double? =
        if (feed.done && p.close != null) p.close
        else live(p)?.takeIf { opened }?.let { (it.last - it.open) / it.open * 100 }

    val moves = feed.picks.mapNotNull(::move)
    val avg = if (moves.isEmpty()) null else moves.average()
    val ageDays = if (feed.at > 0) (nowMs - feed.at) / 86_400_000 else 0
    val tail = (if (ageDays >= 2) " · ${ageDays}d ago" else "") + (if (stale) " · offline" else "")
    val weekday = if (isToday) "" else LocalDate.parse(feed.date).dayOfWeek
        .getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())

    val (hero, noun) = when {
        feed.picks.isEmpty() -> "None today" to "no bearish picks$tail"
        feed.done && feed.bear != null -> pct(feed.bear) to "avg at close$tail"
        avg != null -> pct(avg) to ((if (closed) "avg at close" else "avg from open") + tail)
        else -> "Opens 9:30" to "${feed.picks.size} picks today$tail"
    }
    val rows = feed.picks.map { p ->
        val q = live(p)
        val meta = q?.let { "${price(it.last)}  L ${price(it.lo)}  H ${price(it.hi)}" }
            ?: if (opened) "No prices" else "Opens 9:30"
        RowData(p.sym, pct(move(p)), meta, p.headline, q)
    }
    return ViewData(
        label = "Bearish" + if (weekday.isNotEmpty()) " · $weekday" else "",
        hero = hero,
        noun = noun,
        vs = if (feed.done && feed.tech != null) "Tech ${pct(feed.tech)}" else null,
        rows = rows,
        empty = if (rows.isEmpty()) "Nothing bearish today" else null,
    )
}
