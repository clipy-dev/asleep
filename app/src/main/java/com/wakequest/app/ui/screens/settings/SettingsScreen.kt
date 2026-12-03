package com.wakequest.app.ui.screens.settings

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wakequest.app.R
import com.wakequest.app.data.repo.AppLanguage
import com.wakequest.app.ui.AppViewModelFactory
import com.wakequest.app.ui.SettingsViewModel
import com.wakequest.app.util.LocaleHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as android.app.Application
    val vm: SettingsViewModel = viewModel(factory = AppViewModelFactory(app))
    val languageTag by vm.languageTag.collectAsState()
    val darkMode by vm.darkMode.collectAsState()
    var showLanguageDialog by remember { mutableStateOf(false) }

    // Re-checked every time this screen resumes, since both permissions are only grantable
    // through the system Settings app (there is no in-app request dialog for either).
    var canScheduleExact by remember { mutableStateOf(canScheduleExactAlarms(context)) }
    var canFullScreen by remember { mutableStateOf(canUseFullScreenIntent(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canScheduleExact = canScheduleExactAlarms(context)
                canFullScreen = canUseFullScreenIntent(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_settings)) }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxWidth()) {
            if (!canScheduleExact) {
                PermissionWarningBanner(
                    text = stringResource(R.string.settings_permission_exact_alarm_missing),
                    actionLabel = stringResource(R.string.action_grant_permission),
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }
            if (!canFullScreen) {
                PermissionWarningBanner(
                    text = stringResource(R.string.settings_permission_full_screen_missing),
                    actionLabel = stringResource(R.string.action_grant_permission),
                    onClick = {
                        val intent = if (Build.VERSION.SDK_INT >= 34) {
                            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
                        } else {
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                )
            }

            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_language)) },
                supportingContent = { Text(AppLanguage.entries.firstOrNull { it.tag == languageTag }?.displayName ?: stringResource(R.string.settings_language_system)) },
                modifier = Modifier.clickableSimple { showLanguageDialog = true }
            )
            Divider()
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_dark_mode)) },
                trailingContent = {
                    Switch(checked = darkMode, onCheckedChange = { vm.setDarkMode(it) })
                }
            )
            Divider()
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_about)) },
                supportingContent = { Text(stringResource(R.string.settings_about_desc)) }
            )
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(stringResource(R.string.settings_language)) },
            text = {
                Column {
                    AppLanguage.entries.forEach { lang ->
                        ListItem(
                            headlineContent = { Text(if (lang == AppLanguage.SYSTEM) stringResource(R.string.settings_language_system) else lang.displayName) },
                            leadingContent = {
                                RadioButton(
                                    selected = languageTag == lang.tag,
                                    onClick = {
                                        vm.setLanguage(lang.tag)
                                        LocaleHelper.applyLanguage(lang.tag)
                                        showLanguageDialog = false
                                    }
                                )
                            },
                            modifier = Modifier.clickableSimple {
                                vm.setLanguage(lang.tag)
                                LocaleHelper.applyLanguage(lang.tag)
                                showLanguageDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }
}

private fun Modifier.clickableSimple(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)

private fun canScheduleExactAlarms(context: android.content.Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    return alarmManager.canScheduleExactAlarms()
}

private fun canUseFullScreenIntent(context: android.content.Context): Boolean {
    if (Build.VERSION.SDK_INT < 34) return true
    return NotificationManagerCompat.from(context).canUseFullScreenIntent()
}

@Composable
private fun PermissionWarningBanner(text: String, actionLabel: String, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 0.dp),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = onClick, contentPadding = PaddingValues(0.dp)) {
                    Text(actionLabel, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
