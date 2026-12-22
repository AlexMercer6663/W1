package com.retrowave.player

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.retrowave.player.ui.RetroTheme
import com.retrowave.player.ui.makePal

/** Окно настройки виджета: открывается при добавлении виджета на домашний экран. */
@UnstableApi
class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))

        val prefs = Prefs(this)
        setContent {
            val pal = makePal(prefs.dark, prefs.themeIndex, prefs.iconColor)
            RetroTheme(pal) {
                var t by remember { mutableFloatStateOf(prefs.widgetTransparency) }
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(pal.bg2)
                        .systemBarsPadding()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("Виджет KnightWave", color = pal.accent, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    Spacer(Modifier.height(24.dp))
                    Text("Прозрачность фона: ${(t * 100).toInt()}%", color = pal.text, fontSize = 16.sp)
                    Slider(
                        value = t,
                        onValueChange = { t = it },
                        colors = SliderDefaults.colors(
                            thumbColor = pal.accent,
                            activeTrackColor = pal.accent,
                            inactiveTrackColor = pal.muted.copy(alpha = 0.35f),
                        ),
                    )
                    Text(
                        "0% — непрозрачный фон, 100% — виджет без фона. Изменить можно позже в настройках приложения.",
                        color = pal.muted,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = {
                            prefs.widgetTransparency = t
                            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                            WidgetUpdater.refresh(applicationContext, widgetId)
                            finish()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = pal.accent, contentColor = pal.onAccent),
                    ) { Text("Готово") }
                }
            }
        }
    }
}
