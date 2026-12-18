package com.andreas.bearishpicks

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path

/** The day's price line, with the open as a dashed level. Glance has no canvas, so this is a bitmap. */
fun sparkBitmap(context: Context, q: Quote?, widthDp: Float, heightDp: Float, lineColor: Int, dashColor: Int): Bitmap {
    val d = context.resources.displayMetrics.density
    val w = (widthDp * d).toInt().coerceAtLeast(1)
    val h = (heightDp * d).toInt().coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = dashColor
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * d
        pathEffect = DashPathEffect(floatArrayOf(3 * d, 4 * d), 0f)
    }
    if (q == null || q.pts.size < 2) {
        c.drawLine(0f, h / 2f, w.toFloat(), h / 2f, dash)
        return bmp
    }
    val all = q.pts + q.open
    val lo = all.min()
    val hi = all.max()
    val span = (hi - lo).takeIf { it > 0 } ?: 1.0
    val pad = 3 * d
    fun y(v: Double) = (pad + (1 - (v - lo) / span) * (h - 2 * pad)).toFloat()
    c.drawLine(0f, y(q.open), w.toFloat(), y(q.open), dash)
    val path = Path()
    q.pts.forEachIndexed { i, v ->
        val x = i * (w - 1f) / (q.pts.size - 1)
        if (i == 0) path.moveTo(x, y(v)) else path.lineTo(x, y(v))
    }
    c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = lineColor
        style = Paint.Style.STROKE
        strokeWidth = 2 * d
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    })
    return bmp
}
