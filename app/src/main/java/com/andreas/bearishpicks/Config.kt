package com.andreas.bearishpicks

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

val ALL_LISTS = listOf("Bullish", "Bearish", "Watch")

enum class Palette(val label: String, val day: Long, val night: Long) {
    RED("Red", 0xFF9E0117, 0xFF69040D),
    BLACK("Black", 0xFF1A1B1E, 0xFF000000),
    NAVY("Navy", 0xFF16305C, 0xFF0B1A33),
    GREEN("Green", 0xFF155C3A, 0xFF0A3622),
    WALLPAPER("Wallpaper", 0, 0),
}

enum class Ink(val label: String) { AUTO("Auto"), LIGHT("Light"), DARK("Dark") }

enum class TextSize(val label: String, val scale: Float) {
    COMPACT("Compact", 0.9f), NORMAL("Normal", 1f), LARGE("Large", 1.15f)
}

/** Everything a person can set for one widget. */
data class WidgetConfig(
    val alpha: Float = DEFAULT_ALPHA,
    val palette: Palette = Palette.RED,
    val ink: Ink = Ink.AUTO,
    val size: TextSize = TextSize.NORMAL,
    val order: List<String> = ALL_LISTS,
    val enabled: Set<String> = setOf("Bullish", "Bearish"),
    val showLine: Boolean = true,
    val showRange: Boolean = true,
    val showHeadline: Boolean = true,
) {
    /** Enabled lists, in the chosen order. */
    val shown: List<String> get() = order.filter { it in enabled }

    fun toJson(): String = JSONObject()
        .put("alpha", alpha.toDouble()).put("palette", palette.name).put("ink", ink.name).put("size", size.name)
        .put("order", JSONArray(order)).put("enabled", JSONArray(enabled.toList()))
        .put("line", showLine).put("range", showRange).put("headline", showHeadline)
        .toString()

    companion object {
        fun fromJson(s: String?, fallback: WidgetConfig = WidgetConfig()): WidgetConfig {
            if (s == null) return fallback
            return runCatching {
                val o = JSONObject(s)
                fun strings(k: String) = o.optJSONArray(k)?.let { a -> List(a.length()) { a.getString(it) } }
                val order = (strings("order") ?: ALL_LISTS).filter { it in ALL_LISTS }.distinct()
                WidgetConfig(
                    alpha = o.optDouble("alpha", fallback.alpha.toDouble()).toFloat().coerceIn(0f, 1f),
                    palette = runCatching { Palette.valueOf(o.getString("palette")) }.getOrDefault(fallback.palette),
                    ink = runCatching { Ink.valueOf(o.getString("ink")) }.getOrDefault(fallback.ink),
                    size = runCatching { TextSize.valueOf(o.getString("size")) }.getOrDefault(fallback.size),
                    order = order + ALL_LISTS.filter { it !in order },
                    enabled = strings("enabled")?.toSet() ?: fallback.enabled,
                    showLine = o.optBoolean("line", fallback.showLine),
                    showRange = o.optBoolean("range", fallback.showRange),
                    showHeadline = o.optBoolean("headline", fallback.showHeadline),
                )
            }.getOrDefault(fallback)
        }
    }
}

/** Resolved colors for one mode (day or night). */
data class Tones(val ground: Color, val ink: Color, val soft: Color, val line: Color)

private val DARK_INK = Color(0xFF1B1B1F)
private val YELLOW = Color(0xFFFFD57B)

fun WidgetConfig.tones(context: Context, night: Boolean): Tones {
    val ground = when (palette) {
        Palette.WALLPAPER -> Color(context.getColor(if (night) android.R.color.system_accent1_800 else android.R.color.system_accent1_100))
        else -> Color(if (night) palette.night else palette.day)
    }
    val lightGround = palette == Palette.WALLPAPER && !night
    val ink = when (ink) {
        Ink.LIGHT -> Color.White
        Ink.DARK -> DARK_INK
        Ink.AUTO -> if (lightGround) DARK_INK else Color.White
    }
    val darkInk = ink == DARK_INK
    val line = when {
        palette == Palette.WALLPAPER -> Color(context.getColor(if (darkInk) android.R.color.system_accent1_600 else android.R.color.system_accent1_200))
        darkInk -> Color(0xFF8A0314)
        else -> YELLOW
    }
    return Tones(ground.copy(alpha = alpha), ink, ink.copy(alpha = 0.78f), line)
}

fun isNight(context: Context): Boolean =
    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
