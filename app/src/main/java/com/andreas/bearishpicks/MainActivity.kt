@file:OptIn(ExperimentalMaterial3Api::class)

package com.andreas.bearishpicks

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context),
        content = content,
    )
}

/** Up and down, readable in both modes. The sign is always in the text too. */
@Composable
private fun moveColor(v: Double?): Color {
    val dark = isSystemInDarkTheme()
    return when {
        v == null || v == 0.0 -> MaterialTheme.colorScheme.onSurface
        v > 0 -> if (dark) Color(0xFF81C995) else Color(0xFF1E7D3A)
        else -> if (dark) Color(0xFFF28B82) else Color(0xFFB3261E)
    }
}

private fun parsePct(s: String): Double? = s.removeSuffix("%").toDoubleOrNull()

private data class Snapshot(val feed: Feed?, val view: ViewData, val loadedAt: Long, val error: String?)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { AppTheme { App() } }
    }
}

@Composable
private fun App() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun load(): Snapshot {
        val s = Store(context)
        val f = s.feed()
        return Snapshot(f, buildView(f, s.quotes(), System.currentTimeMillis(), s.loadedAt, s.error), s.loadedAt, s.error)
    }
    var snap by remember { mutableStateOf(load()) }
    var busy by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    fun refresh() {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { Store(context).refresh() }
            snap = load()
            BearishWidget.redrawAll(context)
            busy = false
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Tech Picks") },
                    actions = {
                        IconButton(onClick = ::refresh, enabled = !busy) { Icon(Icons.Filled.Refresh, "Refresh") }
                        IconButton(onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) }) {
                            Icon(Icons.Filled.Settings, "Widget settings")
                        }
                    },
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))
                TabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Today") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Record") })
                }
            }
        },
    ) { inner ->
        val pad = PaddingValues(start = 16.dp, end = 16.dp, top = inner.calculateTopPadding() + 12.dp, bottom = inner.calculateBottomPadding() + 16.dp)
        if (tab == 0) Today(snap, pad) else Record(snap.feed?.history.orEmpty(), pad)
    }
}

// ---- Today ----

@Composable
private fun Today(s: Snapshot, pad: PaddingValues) {
    val f = s.feed
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column {
                val date = f?.let { LocalDate.parse(it.date).format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())) }
                Text(date ?: "No data yet", style = MaterialTheme.typography.titleLarge)
                Text(
                    listOfNotNull(
                        s.view.noun.takeIf { f != null },
                        s.error?.let { "last refresh failed: $it" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (f != null && f.done) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat("Tech avg", f.tech, Modifier.weight(1f))
                    Stat("SPY", f.spy, Modifier.weight(1f))
                    Stat("QQQ", f.qqq, Modifier.weight(1f))
                }
            }
        }
        if (f != null && f.note.isNotEmpty()) item { Note(f.note) }
        items(s.view.sections, key = { it.name }) { sec -> ListCard(sec) }
        if (s.view.sections.isEmpty()) item {
            Text(s.view.empty ?: "Nothing to show", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Stat(label: String, v: Double?, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(pct(v), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = moveColor(v))
        }
    }
}

/** The morning note: one "Label: text" line each, the label in bold. */
@Composable
private fun Note(note: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Morning note", style = MaterialTheme.typography.titleSmall)
            note.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
                val i = line.indexOf(": ")
                Text(
                    buildAnnotatedString {
                        if (i in 1..12) {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(line.substring(0, i)) }
                            append("  ")
                            append(line.substring(i + 2))
                        } else append(line)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ListCard(sec: Section) {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(sec.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("avg ${sec.avg}", style = MaterialTheme.typography.titleSmall, color = moveColor(parsePct(sec.avg)))
            }
            sec.rows.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp))
                Column(
                    Modifier.fillMaxWidth()
                        .clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://finance.yahoo.com/quote/" + Uri.encode(r.sym)))) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.sym, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.width(64.dp))
                        Sparkline(r.quote, Modifier.weight(1f).height(32.dp).padding(horizontal = 8.dp))
                        Text(
                            r.pct, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                            color = moveColor(parsePct(r.pct)), textAlign = TextAlign.End, modifier = Modifier.width(80.dp),
                        )
                    }
                    Text(r.meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (r.headline.isNotEmpty()) Text(r.headline, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun Sparkline(q: Quote?, modifier: Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val dash = MaterialTheme.colorScheme.outline
    Canvas(modifier) {
        val dashed = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))
        if (q == null || q.pts.size < 2) {
            drawLine(dash, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3f, pathEffect = dashed)
            return@Canvas
        }
        val all = q.pts + q.open
        val lo = all.min()
        val span = (all.max() - lo).takeIf { it > 0 } ?: 1.0
        fun y(v: Double) = (4 + (1 - (v - lo) / span) * (size.height - 8)).toFloat()
        drawLine(dash, Offset(0f, y(q.open)), Offset(size.width, y(q.open)), 3f, pathEffect = dashed)
        val path = Path()
        q.pts.forEachIndexed { i, v ->
            val x = i * size.width / (q.pts.size - 1)
            if (i == 0) path.moveTo(x, y(v)) else path.lineTo(x, y(v))
        }
        drawPath(path, line, style = Stroke(width = 5f, cap = StrokeCap.Round))
    }
}

// ---- Record ----

private data class Summary(val label: String, val value: String, val v: Double?)

@Composable
private fun Record(history: List<Day>, pad: PaddingValues) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (history.isEmpty()) {
            item { Text("No evaluated days yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            return@LazyColumn
        }
        val bulls = history.mapNotNull { it.bull }
        val edges = history.mapNotNull { d -> if (d.bull != null && d.tech != null) d.bull - d.tech else null }
        val bears = history.mapNotNull { it.bear }
        val watches = history.mapNotNull { it.watch }
        fun avg(a: List<Double>) = if (a.isEmpty()) null else a.average()
        val rows = listOf(
            Summary("Days evaluated", history.size.toString(), null),
            Summary("Avg bullish day", pct(avg(bulls)), avg(bulls)),
            Summary("Bullish minus tech avg", pct(avg(edges)), avg(edges)),
            Summary("Days bullish beat tech", "${edges.count { it > 0 }} of ${edges.size}", null),
            Summary("Avg bearish day", pct(avg(bears)), avg(bears)),
            Summary("Avg watch-list day", pct(avg(watches)), avg(watches)),
        )
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rows.forEach { s ->
                        Row {
                            Text(s.label, Modifier.weight(1f))
                            Text(s.value, fontWeight = FontWeight.Bold, color = if (s.v != null) moveColor(s.v) else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text("Bullish minus tech average, by day", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    EdgeBars(history, Modifier.fillMaxWidth().height(120.dp))
                }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 14.dp)) {
                listOf("Day", "Bull", "Bear", "Tech").forEachIndexed { i, h ->
                    Text(h, Modifier.weight(if (i == 0) 1.4f else 1f), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = if (i == 0) TextAlign.Start else TextAlign.End)
                }
            }
        }
        items(history.reversed(), key = { it.date }) { d ->
            Row(Modifier.padding(horizontal = 14.dp)) {
                Text(LocalDate.parse(d.date).format(DateTimeFormatter.ofPattern("EEE MMM d", Locale.getDefault())), Modifier.weight(1.4f))
                listOf(d.bull, d.bear, d.tech).forEach { v ->
                    Text(pct(v), Modifier.weight(1f), textAlign = TextAlign.End, color = moveColor(v))
                }
            }
        }
    }
}

@Composable
private fun EdgeBars(history: List<Day>, modifier: Modifier) {
    val up = moveColor(1.0)
    val down = moveColor(-1.0)
    val axis = MaterialTheme.colorScheme.outlineVariant
    val edges = history.map { d -> if (d.bull != null && d.tech != null) d.bull - d.tech else null }
    Canvas(modifier) {
        val most = edges.filterNotNull().maxOfOrNull { kotlin.math.abs(it) }?.takeIf { it > 0 } ?: 1.0
        val mid = size.height / 2
        drawLine(axis, Offset(0f, mid), Offset(size.width, mid), 2f)
        val slot = size.width / edges.size.coerceAtLeast(1)
        edges.forEachIndexed { i, e ->
            if (e == null) return@forEachIndexed
            val h = (e / most * (mid - 4)).toFloat()
            val x = i * slot + slot * 0.2f
            drawRect(if (e >= 0) up else down, Offset(x, if (h >= 0) mid - h else mid), androidx.compose.ui.geometry.Size(slot * 0.6f, kotlin.math.abs(h)))
        }
    }
}
