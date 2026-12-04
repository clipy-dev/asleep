package com.wakequest.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.wakequest.app.R
import com.wakequest.app.ui.screens.alarmedit.AlarmEditScreen
import com.wakequest.app.ui.screens.alarmlist.AlarmListScreen
import com.wakequest.app.ui.screens.history.HistoryScreen
import com.wakequest.app.ui.screens.rewards.RewardsScreen
import com.wakequest.app.ui.screens.ringing.RingingScreen
import com.wakequest.app.ui.screens.settings.SettingsScreen
import com.wakequest.app.ui.screens.social.SocialScreen

object Routes {
    const val ALARMS = "alarms"
    const val REWARDS = "rewards"
    const val HISTORY = "history"
    const val SOCIAL = "social"
    const val SETTINGS = "settings"
    const val EDIT = "edit/{alarmId}"
    const val RINGING = "ringing/{alarmId}"
    fun edit(id: Long) = "edit/$id"
    fun ringing(id: Long) = "ringing/$id"
}

private data class TopLevelDest(val route: String, val labelRes: Int, val icon: ImageVector)
private val topLevelDestinations = listOf(
    TopLevelDest(Routes.ALARMS, R.string.nav_alarms, Icons.Filled.Alarm),
    TopLevelDest(Routes.REWARDS, R.string.nav_rewards, Icons.Filled.EmojiEvents),
    TopLevelDest(Routes.HISTORY, R.string.nav_history, Icons.Filled.ShowChart),
    TopLevelDest(Routes.SOCIAL, R.string.nav_social, Icons.Filled.Groups),
    TopLevelDest(Routes.SETTINGS, R.string.nav_settings, Icons.Filled.Settings)
)

@Composable
fun AsleepApp(startRingingAlarmId: Long?) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination

    Scaffold(
        bottomBar = {
            val showBar = topLevelDestinations.any { it.route == currentRoute?.route }
            if (showBar) {
                NavigationBar {
                    topLevelDestinations.forEach { dest ->
                        val selected = currentRoute?.hierarchy?.any { it.route == dest.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = stringResource(dest.labelRes)) },
                            label = { Text(stringResource(dest.labelRes)) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = if (startRingingAlarmId != null) Routes.ringing(startRingingAlarmId) else Routes.ALARMS,
            modifier = androidx.compose.ui.Modifier.padding(padding)
        ) {
            composable(Routes.ALARMS) {
                AlarmListScreen(
                    onAddAlarm = { navController.navigate(Routes.edit(0)) },
                    onEditAlarm = { navController.navigate(Routes.edit(it)) }
                )
            }
            composable(Routes.REWARDS) { RewardsScreen() }
            composable(Routes.HISTORY) { HistoryScreen() }
            composable(Routes.SOCIAL) { SocialScreen() }
            composable(Routes.SETTINGS) { SettingsScreen() }
            composable(
                Routes.EDIT,
                arguments = listOf(navArgument("alarmId") { type = NavType.LongType })
            ) { entry ->
                val alarmId = entry.arguments?.getLong("alarmId") ?: 0L
                AlarmEditScreen(
                    alarmId = alarmId,
                    onDone = { navController.popBackStack() }
                )
            }
            composable(
                Routes.RINGING,
                arguments = listOf(navArgument("alarmId") { type = NavType.LongType })
            ) { entry ->
                val alarmId = entry.arguments?.getLong("alarmId") ?: 0L
                RingingScreen(
                    alarmId = alarmId,
                    onDismissed = {
                        navController.navigate(Routes.ALARMS) {
                            popUpTo(0)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun stringResource(id: Int): String =
    androidx.compose.ui.res.stringResource(id)
