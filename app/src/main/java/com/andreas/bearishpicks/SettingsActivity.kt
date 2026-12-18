package com.andreas.bearishpicks

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Opened when a widget is added, from the widget's long-press settings (reconfigure),
 * or from the launcher, where it sets the default for widgets that have no own value.
 */
class SettingsActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))

        val store = Store(this)
        val start = if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) store.alpha(widgetId) else store.defaultAlpha()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Settings(
                        start = start,
                        forOneWidget = widgetId != AppWidgetManager.INVALID_APPWIDGET_ID,
                        onSave = ::save,
                        onRefresh = { RefreshWorker.runNow(this) },
                    )
                }
            }
        }
    }

    private fun save(alpha: Float) {
        val store = Store(this)
        lifecycleScope.launch {
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                store.setAlpha(widgetId, alpha)
                val glanceId = GlanceAppWidgetManager(this@SettingsActivity).getGlanceIdBy(widgetId)
                BearishWidget.redraw(this@SettingsActivity, glanceId)
                RefreshWorker.schedule(this@SettingsActivity)
                RefreshWorker.runNow(this@SettingsActivity)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            } else {
                store.setDefaultAlpha(alpha)
                BearishWidget.redrawAll(this@SettingsActivity)
            }
            finish()
        }
    }
}

@Composable
private fun Settings(start: Float, forOneWidget: Boolean, onSave: (Float) -> Unit, onRefresh: () -> Unit) {
    var alpha by remember { mutableFloatStateOf(start) }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Background strength", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(
            if (forOneWidget) "For this widget. Long-press it and tap the settings icon to change it later."
            else "Default for widgets that have no setting of their own.",
            fontSize = 14.sp,
        )

        // Preview over a stand-in wallpaper.
        Box(
            Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF3A6EA5), Color(0xFF9BC4E2), Color(0xFFE8D9B5))))
                .padding(20.dp)
        ) {
            Column(
                Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF9E0117).copy(alpha = alpha)).padding(14.dp)
            ) {
                Text("Bearish", color = Color(0xFFF3D9DD), fontSize = 13.sp)
                Text("+2.17%", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("avg at close", color = Color(0xFFF3D9DD), fontSize = 13.sp)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Clear")
            Text("${(alpha * 100).roundToInt()}%", fontWeight = FontWeight.SemiBold)
            Text("Solid")
        }
        Slider(value = alpha, onValueChange = { alpha = it }, valueRange = 0f..1f, steps = 19)
        Text("Text stays white, so below about 30% it can be hard to read on a light wallpaper.", fontSize = 13.sp)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { onSave(alpha) }) { Text("Save") }
            OutlinedButton(onClick = onRefresh) { Text("Refresh data now") }
        }
    }
}
