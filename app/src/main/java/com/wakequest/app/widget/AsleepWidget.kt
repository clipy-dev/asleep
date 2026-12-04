package com.wakequest.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.wakequest.app.MainActivity
import com.wakequest.app.R
import com.wakequest.app.data.repo.AlarmRepository
import com.wakequest.app.data.repo.ProgressRepository
import kotlinx.coroutines.flow.first

/**
 * Home-screen widget (feature #4). Displays the current streak, the mascot's current mood line
 * (which changes with time-to-alarm), and the next alarm's countdown. Tapping the widget opens
 * the main app. Glance reruns this composable on every update so pulled values are always fresh.
 */
class AsleepWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val progress = ProgressRepository(context).observeProgress().first()
        val nextAlarmMillis = AlarmRepository(context).nextScheduledMillis()
        val streak = progress?.currentStreak ?: 0
        val mascotLine = mascotLineFor(context, streak, nextAlarmMillis)
        val countdown = countdownLabel(context, nextAlarmMillis)

        provideContent {
            GlanceTheme {
                WidgetContent(
                    streak = streak,
                    mascotLine = mascotLine,
                    countdownLabel = countdown
                )
            }
        }
    }

    // We go with a fixed dark card for the widget — the mascot graphics work better against
    // dark, and Glance's day/night ColorProvider factory moved packages between versions,
    // so staying on the always-safe single-color form keeps the build portable.


    @Composable
    private fun WidgetContent(streak: Int, mascotLine: String, countdownLabel: String) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(Color(0xFF111827)))
                .cornerRadius(20.dp)
                .padding(16.dp)
                .clickable(actionStartActivity<MainActivity>())
        ) {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.Top,
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = "🔥 $streak",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFFF9600)),
                        fontSize = TextUnit(26f, TextUnitType.Sp),
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    text = countdownLabel,
                    style = TextStyle(
                        color = ColorProvider(Color(0xFF9CA3AF)),
                        fontSize = TextUnit(14f, TextUnitType.Sp)
                    )
                )
                Spacer(GlanceModifier.height(8.dp))
                Text(
                    text = mascotLine,
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFF3F4F6)),
                        fontSize = TextUnit(13f, TextUnitType.Sp)
                    )
                )
            }
        }
    }

    private fun countdownLabel(context: Context, nextMillis: Long?): String {
        if (nextMillis == null) return context.getString(R.string.widget_no_alarm)
        val diff = nextMillis - System.currentTimeMillis()
        if (diff <= 0) return context.getString(R.string.widget_no_alarm)
        val mins = (diff / 60_000L).toInt()
        val human = when {
            mins < 60 -> "${mins}m"
            mins < 24 * 60 -> "${mins / 60}h ${mins % 60}m"
            else -> "${mins / (24 * 60)}d ${(mins % (24 * 60)) / 60}h"
        }
        return context.getString(R.string.widget_next_in_format, human)
    }

    private fun mascotLineFor(context: Context, streak: Int, nextMillis: Long?): String {
        if (nextMillis == null) return context.getString(R.string.widget_mascot_bedtime)
        val hoursUntil = (nextMillis - System.currentTimeMillis()) / 3_600_000.0
        return when {
            hoursUntil < 0.5 -> context.getString(R.string.widget_mascot_worried)
            hoursUntil < 8.0 && streak > 0 -> context.getString(R.string.widget_mascot_sleepy)
            streak > 0 -> context.getString(R.string.widget_mascot_happy, streak)
            else -> context.getString(R.string.widget_mascot_bedtime)
        }
    }
}

class AsleepWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AsleepWidget()
}

/** Trigger a widget refresh from anywhere (e.g. after a successful wake-up). */
suspend fun refreshAsleepWidgets(context: Context) {
    AsleepWidget().updateAll(context)
}

class RefreshCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        AsleepWidget().update(context, glanceId)
    }
}
