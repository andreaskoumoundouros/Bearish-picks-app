@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.andreas.bearishpicks

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Opened when a widget is added, from the widget's long-press settings (reconfigure),
 * or from the app, where it edits the default for widgets with no settings of their own.
 */
class SettingsActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private val forWidget get() = widgetId != AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))

        val store = Store(this)
        val start = if (forWidget) store.config(widgetId) else store.defaultConfig()
        setContent {
            AppTheme {
                SettingsScreen(start, forWidget, onBack = { finish() }, onSave = ::save)
            }
        }
    }

    private fun save(c: WidgetConfig, applyToAll: Boolean) {
        val store = Store(this)
        lifecycleScope.launch {
            val manager = GlanceAppWidgetManager(this@SettingsActivity)
            if (forWidget) {
                store.setConfig(widgetId, c)
                BearishWidget.redraw(this@SettingsActivity, manager.getGlanceIdBy(widgetId))
                RefreshWorker.schedule(this@SettingsActivity)
                RefreshWorker.runNow(this@SettingsActivity)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            } else {
                store.setDefaultConfig(c)
                if (applyToAll) {
                    for (id in manager.getGlanceIds(BearishWidget::class.java)) store.setConfig(manager.getAppWidgetId(id), c)
                }
                BearishWidget.redrawAll(this@SettingsActivity)
            }
            finish()
        }
    }
}

@Composable
private fun SettingsScreen(start: WidgetConfig, forWidget: Boolean, onBack: () -> Unit, onSave: (WidgetConfig, Boolean) -> Unit) {
    var c by remember { mutableStateOf(start) }
    var applyToAll by remember { mutableStateOf(true) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (forWidget) "Widget settings" else "Default widget settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back") } },
            )
        },
    ) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Preview(c)

            Heading("Background")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Palette.entries.forEach { p ->
                    FilterChip(selected = c.palette == p, onClick = { c = c.copy(palette = p) }, label = { Text(p.label) })
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Strength")
                Text("${(c.alpha * 100).roundToInt()}%", fontWeight = FontWeight.SemiBold)
            }
            Slider(value = c.alpha, onValueChange = { c = c.copy(alpha = it) }, valueRange = 0f..1f, steps = 19)

            Heading("Text")
            Choices("Color", Ink.entries, c.ink, { it.label }) { c = c.copy(ink = it) }
            Choices("Size", TextSize.entries, c.size, { it.label }) { c = c.copy(size = it) }

            Heading("Lists")
            c.order.forEachIndexed { i, name ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = name in c.enabled, onCheckedChange = { on ->
                        c = c.copy(enabled = if (on) c.enabled + name else c.enabled - name)
                    })
                    Text(name, Modifier.weight(1f))
                    IconButton(onClick = { c = c.copy(order = c.order.move(i, -1)) }, enabled = i > 0) {
                        Icon(Icons.Filled.KeyboardArrowUp, "Move $name up")
                    }
                    IconButton(onClick = { c = c.copy(order = c.order.move(i, 1)) }, enabled = i < c.order.size - 1) {
                        Icon(Icons.Filled.KeyboardArrowDown, "Move $name down")
                    }
                }
            }
            Text("The first list shown is the big number at the top.", style = MaterialTheme.typography.bodySmall)

            Heading("Row details")
            Toggle("Price line since the open", c.showLine) { c = c.copy(showLine = it) }
            Toggle("Last price and day range (taller sizes)", c.showRange) { c = c.copy(showRange = it) }
            Toggle("Top headline (taller sizes)", c.showHeadline) { c = c.copy(showHeadline = it) }

            if (!forWidget) {
                HorizontalDivider()
                Toggle("Also apply to widgets already placed", applyToAll) { applyToAll = it }
            }
            Button(onClick = { onSave(c, applyToAll) }, Modifier.fillMaxWidth(), enabled = c.enabled.isNotEmpty()) { Text("Save") }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun <T> List<T>.move(i: Int, by: Int): List<T> {
    val j = (i + by).coerceIn(indices)
    return toMutableList().apply { add(j, removeAt(i)) }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun <T> Choices(label: String, options: List<T>, selected: T, name: (T) -> String, onPick: (T) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.width(56.dp))
        options.forEach { o -> FilterChip(selected = o == selected, onClick = { onPick(o) }, label = { Text(name(o)) }) }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = onChange)
    }
}

/** A stand-in of the widget over a stand-in wallpaper, in the current day or night mode. */
@Composable
private fun Preview(c: WidgetConfig) {
    val context: Context = LocalContext.current
    val t = c.tones(context, isSystemInDarkTheme())
    val k = c.size.scale
    val first = c.shown.firstOrNull() ?: "Bullish"
    Box(
        Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF3A6EA5), Color(0xFF9BC4E2), Color(0xFFF1E6C8))))
            .padding(18.dp)
    ) {
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(t.ground)
                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(18.dp)).padding(14.dp)
        ) {
            Text("Picks", color = t.soft, fontSize = (13 * k).sp)
            Text("+1.42%", color = t.ink, fontSize = (28 * k).sp, fontWeight = FontWeight.Bold)
            Text("${first.lowercase()} avg from open", color = t.soft, fontSize = (13 * k).sp)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ACN", color = t.ink, fontSize = (15 * k).sp, fontWeight = FontWeight.Bold, modifier = Modifier.width((52 * k).dp))
                Box(Modifier.weight(1f).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                    if (c.showLine) Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(t.line))
                }
                Text("+2.31%", color = t.ink, fontSize = (15 * k).sp, fontWeight = FontWeight.Bold)
            }
            if (c.showRange) Text("312.40  L 305.10  H 314.85", color = t.soft, fontSize = (12 * k).sp)
        }
    }
}
