package com.wakequest.app.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wakequest.app.R
import com.wakequest.app.data.repo.AppLanguage
import com.wakequest.app.ui.AppViewModelFactory
import com.wakequest.app.ui.SettingsViewModel
import com.wakequest.app.util.LocaleHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as android.app.Application
    val vm: SettingsViewModel = viewModel(factory = AppViewModelFactory(app))
    val languageTag by vm.languageTag.collectAsState()
    val darkMode by vm.darkMode.collectAsState()
    var showLanguageDialog by remember { mutableStateOf(false) }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_settings)) }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxWidth()) {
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
