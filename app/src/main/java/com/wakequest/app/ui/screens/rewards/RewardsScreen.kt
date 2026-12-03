package com.wakequest.app.ui.screens.rewards

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wakequest.app.R
import com.wakequest.app.data.model.PlayerProgress
import com.wakequest.app.data.model.RewardCatalog
import com.wakequest.app.ui.AppViewModelFactory
import com.wakequest.app.ui.RewardsViewModel
import com.wakequest.app.ui.theme.StreakFlame
import com.wakequest.app.ui.theme.RewardViolet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RewardsScreen() {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as android.app.Application
    val vm: RewardsViewModel = viewModel(factory = AppViewModelFactory(app))
    val progress by vm.progress.collectAsState()
    val p = progress ?: PlayerProgress()

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_rewards)) }) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            StreakHero(p)
            StatRow(p)
            Text(stringResource(R.string.rewards_badges_title), style = MaterialTheme.typography.titleLarge)
            BadgeGrid(p)
        }
    }
}

@Composable
private fun StreakHero(p: PlayerProgress) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Filled.LocalFireDepartment,
                contentDescription = null,
                tint = StreakFlame,
                modifier = Modifier.size(64.dp)
            )
            Text(
                text = "${p.currentStreak}",
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                stringResource(R.string.rewards_day_streak),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.rewards_best_streak_format, p.bestStreak), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun StatRow(p: PlayerProgress) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        StatCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Filled.EmojiEvents,
            tint = MaterialTheme.colorScheme.primary,
            value = "Lv.${p.level}",
            label = stringResource(R.string.rewards_level)
        )
        StatCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Filled.EmojiEvents,
            tint = RewardViolet,
            value = "${p.totalXp} XP",
            label = stringResource(R.string.rewards_total_xp)
        )
        StatCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Filled.Diamond,
            tint = RewardViolet,
            value = "${p.gems}",
            label = stringResource(R.string.rewards_gems)
        )
    }
}

@Composable
private fun StatCard(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, value: String, label: String) {
    OutlinedCard(modifier = modifier) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = tint)
            Spacer(Modifier.height(4.dp))
            Text(value, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BadgeGrid(p: PlayerProgress) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.heightIn(max = 400.dp)
    ) {
        items(RewardCatalog.rewards) { reward ->
            val unlocked = p.bestStreak >= reward.requiredStreak
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = if (unlocked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (unlocked) Icons.Filled.EmojiEvents else Icons.Filled.Lock,
                            contentDescription = null,
                            tint = if (unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.rewards_streak_days_format, reward.requiredStreak),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
