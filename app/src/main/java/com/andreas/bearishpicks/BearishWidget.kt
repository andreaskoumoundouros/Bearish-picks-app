package com.andreas.bearishpicks

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.glance.color.ColorProvider as DayNight

private val RED_DAY = Color(0xFF9E0117)
private val RED_NIGHT = Color(0xFF69040D)
private val INK = ColorProvider(Color.White)
private val SOFT = ColorProvider(Color(0xFFF3D9DD))

/** Bumped after each refresh or settings change, so a running session recomposes. */
private val VERSION = longPreferencesKey("version")

class BearishWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(
        setOf(DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp), DpSize(110.dp, 250.dp), DpSize(250.dp, 250.dp))
    )
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Body() }
    }

    companion object {
        /** Redraw every placed widget from the store. */
        suspend fun redrawAll(context: Context) {
            val manager = GlanceAppWidgetManager(context)
            val widget = BearishWidget()
            for (id in manager.getGlanceIds(BearishWidget::class.java)) redraw(context, id, widget)
        }

        suspend fun redraw(context: Context, id: GlanceId, widget: BearishWidget = BearishWidget()) {
            updateAppWidgetState(context, id) { it[VERSION] = System.currentTimeMillis() }
            widget.update(context, id)
        }
    }
}

class BearishWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BearishWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
        RefreshWorker.runNow(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        RefreshWorker.schedule(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val store = Store(context)
        appWidgetIds.forEach(store::forget)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        RefreshWorker.cancel(context)
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        RefreshWorker.runNow(context)
    }
}

private fun style(size: TextUnit, color: ColorProvider = INK, bold: Boolean = false, end: Boolean = false) = TextStyle(
    color = color,
    fontSize = size,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    textAlign = if (end) TextAlign.End else TextAlign.Start,
)

@Composable
private fun Body() {
    val context = LocalContext.current
    currentState(VERSION) // read so that a bump recomposes
    val glanceId = LocalGlanceId.current
    val store = Store(context)
    val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
    val alpha = store.alpha(appWidgetId)
    val v = buildView(store.feed(), store.quotes(), System.currentTimeMillis(), store.loadedAt, store.error)

    val size = LocalSize.current
    val wide = size.width >= 250.dp
    val tall = size.height >= 220.dp
    val narrow = size.width < 160.dp
    val pad = 14.dp
    val ground = DayNight(day = RED_DAY.copy(alpha = alpha), night = RED_NIGHT.copy(alpha = alpha))

    Box(
        GlanceModifier.fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
            .background(ground)
            .padding(pad)
    ) {
        if (wide && !tall) {
            val half = (size.width - pad * 2 - 12.dp) / 2
            Row(GlanceModifier.fillMaxSize()) {
                Column(GlanceModifier.defaultWeight().fillMaxHeight()) { Head(v, 28.sp, showVs = size.height >= 150.dp) }
                Spacer(GlanceModifier.width(12.dp))
                Column(GlanceModifier.defaultWeight().fillMaxHeight()) { Picks(v, half, meta = false, news = false, small = false) }
            }
        } else {
            Column(GlanceModifier.fillMaxSize()) {
                Head(v, if (narrow) 24.sp else 30.sp, showVs = tall)
                Spacer(GlanceModifier.height(8.dp))
                Box(GlanceModifier.defaultWeight().fillMaxWidth()) {
                    Picks(v, size.width - pad * 2, meta = tall, news = wide && tall, small = narrow)
                }
            }
        }
    }
}

@Composable
private fun Head(v: ViewData, hero: TextUnit, showVs: Boolean) {
    Column(GlanceModifier.fillMaxWidth()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(v.label, GlanceModifier.defaultWeight(), style(13.sp, SOFT), maxLines = 1)
            Image(
                provider = ImageProvider(R.drawable.ic_refresh),
                contentDescription = "Refresh",
                modifier = GlanceModifier.size(20.dp).clickable(actionRunCallback<RefreshAction>()),
                colorFilter = ColorFilter.tint(SOFT),
            )
        }
        Text(v.hero, style = style(hero, bold = true), maxLines = 1)
        Text(v.noun, style = style(13.sp, SOFT), maxLines = 2)
        if (showVs && v.vs != null) {
            Spacer(GlanceModifier.height(4.dp))
            Text(v.vs, style = style(13.sp, bold = true), maxLines = 2)
        }
    }
}

@Composable
private fun Picks(v: ViewData, width: Dp, meta: Boolean, news: Boolean, small: Boolean) {
    if (v.empty != null) {
        Text(v.empty, style = style(13.sp, SOFT), maxLines = 2)
        return
    }
    LazyColumn(GlanceModifier.fillMaxSize()) {
        for (s in v.sections) {
            item(itemId = ("head:" + s.name).hashCode().toLong()) { SectionHead(s) }
            items(s.rows, itemId = { it.key.hashCode().toLong() }) { r -> PickRow(r, width, meta, news, small) }
        }
    }
}

@Composable
private fun SectionHead(s: Section) {
    Row(GlanceModifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(s.name.uppercase(), GlanceModifier.defaultWeight(), style(11.sp, SOFT, bold = true), maxLines = 1)
        Text(s.avg, style = style(11.sp, SOFT, bold = true, end = true), maxLines = 1)
    }
}

@Composable
private fun PickRow(r: RowData, width: Dp, meta: Boolean, news: Boolean, small: Boolean) {
    val context = LocalContext.current
    val z = if (small) 13.sp else 15.sp
    val tickerW = if (small) 44.dp else 52.dp
    val pctW = if (small) 56.dp else 64.dp
    val sparkW = width - tickerW - pctW - 8.dp
    val sparkH = if (meta) 24.dp else 18.dp
    val open = Intent(Intent.ACTION_VIEW, Uri.parse("https://finance.yahoo.com/quote/" + Uri.encode(r.sym)))

    Column(GlanceModifier.fillMaxWidth().padding(vertical = 5.dp).clickable(actionStartActivity(open))) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(r.sym, GlanceModifier.width(tickerW), style(z, bold = true), maxLines = 1)
            Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                if (sparkW >= 28.dp) {
                    Image(
                        provider = ImageProvider(sparkBitmap(context, r.quote, sparkW.value, sparkH.value)),
                        contentDescription = if (r.quote != null) "${r.sym} price since open" else null,
                        modifier = GlanceModifier.size(sparkW, sparkH),
                    )
                }
            }
            Text(r.pct, GlanceModifier.width(pctW), style(z, bold = true, end = true), maxLines = 1)
        }
        if (meta) Text(r.meta, style = style(12.sp, SOFT), maxLines = 1)
        if (news && r.headline.isNotEmpty()) Text(r.headline, style = style(12.sp, SOFT), maxLines = 2)
    }
}
