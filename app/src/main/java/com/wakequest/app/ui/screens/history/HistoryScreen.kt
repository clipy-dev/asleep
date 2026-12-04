package com.wakequest.app.ui.screens.history

import android.app.Application
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wakequest.app.R
import com.wakequest.app.data.model.WakeEvent
import com.wakequest.app.ui.AppViewModelFactory
import com.wakequest.app.ui.HistoryViewModel
import java.time.LocalDate
import java.time.ZoneId

/**
 * Last-30-day history + stats (feature #2). Draws the streak over time as a simple polyline
 * on a Canvas so it works offline with no chart dependency.
 */
@Composable
fun HistoryScreen() {
    val context = LocalContext.current
    val vm: HistoryViewModel = viewModel(
        factory = AppViewModelFactory(context.applicationContext as Application)
    )
    val events by vm.events.collectAsState()

    val stats = remember(events) { if (events.isEmpty()) null else computeStats(events) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(
            stringResource(R.string.history_title),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
        )

        if (stats == null) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.history_empty))
                }
            }
            return@Column
        }


        // Stat tiles
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                label = stringResource(R.string.history_on_time_rate),
                value = "${stats.onTimeRatePct}%",
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = stringResource(R.string.history_total_wakes),
                value = "${stats.totalSuccess}",
                modifier = Modifier.weight(1f)
            )
        }
        StatTile(
            label = stringResource(R.string.history_avg_snooze),
            value = String.format("%.1f", stats.avgSnoozes)
        )

        Text(
            stringResource(R.string.history_streak_chart),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
        )

        StreakSparkline(
            dailyStreak = stats.dailyStreak,
            modifier = Modifier.fillMaxWidth().height(160.dp)
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun StreakSparkline(dailyStreak: List<Int>, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceVariant
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = surface)
    ) {
        Canvas(Modifier.fillMaxSize().padding(16.dp)) {
            if (dailyStreak.size < 2) return@Canvas
            val maxVal = (dailyStreak.max()).coerceAtLeast(1)
            val w = size.width
            val h = size.height
            val stepX = w / (dailyStreak.size - 1).coerceAtLeast(1)
            val path = Path()
            dailyStreak.forEachIndexed { i, v ->
                val x = i * stepX
                val y = h - (v.toFloat() / maxVal) * h
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = accent,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 5f)
            )
            // dots for every day
            dailyStreak.forEachIndexed { i, v ->
                val x = i * stepX
                val y = h - (v.toFloat() / maxVal) * h
                drawCircle(accent, radius = 4f, center = Offset(x, y))
            }
        }
    }
}

private data class Stats(
    val onTimeRatePct: Int,
    val totalSuccess: Int,
    val avgSnoozes: Double,
    val dailyStreak: List<Int>
)

private fun computeStats(events: List<WakeEvent>): Stats {
    val totalSuccess = events.count { it.success }
    val onTime = if (events.isEmpty()) 0 else (totalSuccess * 100) / events.size
    // reactionMillis > 0 is proxy for "actually responded" — crude avg snoozes isn't captured
    // in WakeEvent yet, so compute as (events - success) / distinctDays as an estimate.
    val distinctDays = events.map { it.dateEpochDay }.distinct().size.coerceAtLeast(1)
    val avgSnoozes = (events.size - totalSuccess).toDouble() / distinctDays

    // Reconstruct the streak day-by-day across the 30-day window.
    val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
    val start = today - 29
    val successByDay = events.filter { it.success }.map { it.dateEpochDay }.toSet()
    val daily = mutableListOf<Int>()
    var running = 0
    for (d in start..today) {
        running = if (d in successByDay) running + 1 else 0
        daily.add(running)
    }
    return Stats(
        onTimeRatePct = onTime,
        totalSuccess = totalSuccess,
        avgSnoozes = avgSnoozes,
        dailyStreak = daily
    )
}
