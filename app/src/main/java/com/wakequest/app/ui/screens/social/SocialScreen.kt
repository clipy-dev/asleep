package com.wakequest.app.ui.screens.social

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wakequest.app.R
import com.wakequest.app.ui.AppViewModelFactory
import com.wakequest.app.ui.social.SocialViewModel

/**
 * Social tab (features #5/#6/#10): login or register, then view the weekly league and
 * kick friends awake. When the backend URL is still the placeholder, shows a hint and
 * everything else stays disabled so the local experience is never blocked.
 */
@Composable
fun SocialScreen() {
    val context = LocalContext.current
    val vm: SocialViewModel = viewModel(
        factory = AppViewModelFactory(context.applicationContext as Application)
    )
    val session by vm.session.collectAsState()
    val backendUnconfigured = vm.isBackendUnconfigured

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (backendUnconfigured) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(
                    stringResource(R.string.auth_offline_hint),
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        if (session == null) {
            AuthCard(vm, enabled = !backendUnconfigured)
        } else {
            SignedInHeader(vm)
            LeagueCard(vm)
            FriendsCard(vm)
        }
    }
}

@Composable
private fun AuthCard(vm: SocialViewModel, enabled: Boolean) {
    val state by vm.form.collectAsState()
    val isLogin = state.mode == SocialViewModel.AuthMode.LOGIN
    Card(shape = RoundedCornerShape(16.dp)) {
        Column(
            Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(if (isLogin) R.string.auth_title_login else R.string.auth_title_register),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            OutlinedTextField(
                value = state.username,
                onValueChange = vm::setUsername,
                label = { Text(stringResource(R.string.auth_username)) },
                singleLine = true,
                enabled = enabled && !state.submitting,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = state.password,
                onValueChange = vm::setPassword,
                label = { Text(stringResource(R.string.auth_password)) },
                singleLine = true,
                enabled = enabled && !state.submitting,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            state.error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(
                onClick = vm::submitAuth,
                enabled = enabled && !state.submitting,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.submitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(stringResource(if (isLogin) R.string.auth_login else R.string.auth_register))
                }
            }
            TextButton(
                onClick = {
                    vm.switchMode(
                        if (isLogin) SocialViewModel.AuthMode.REGISTER
                        else SocialViewModel.AuthMode.LOGIN
                    )
                },
                enabled = enabled
            ) {
                Text(
                    stringResource(
                        if (isLogin) R.string.auth_switch_to_register
                        else R.string.auth_switch_to_login
                    )
                )
            }
        }
    }
}

@Composable
private fun SignedInHeader(vm: SocialViewModel) {
    val session by vm.session.collectAsState()
    val lastSync by vm.lastSyncMillis.collectAsState()
    val s = session ?: return
    Card(shape = RoundedCornerShape(16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.auth_signed_in_as, s.username),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = lastSync?.let {
                        stringResource(R.string.sync_last_format, java.text.DateFormat.getTimeInstance().format(java.util.Date(it)))
                    } ?: stringResource(R.string.sync_never),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = vm::syncAndRefresh) {
                Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.sync_now))
            }
            IconButton(onClick = vm::signOut) {
                Icon(Icons.Filled.Logout, contentDescription = stringResource(R.string.auth_sign_out))
            }
        }
    }
}

@Composable
private fun LeagueCard(vm: SocialViewModel) {
    val league by vm.league.collectAsState()
    Card(shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.league_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
            Spacer(Modifier.height(8.dp))
            if (league.yourRank > 0) {
                Text(
                    stringResource(R.string.league_your_rank_format, league.yourRank),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
            }
            if (league.loading && league.entries.isEmpty()) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
            league.entries.take(10).forEachIndexed { i, e ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${e.rank}.",
                        modifier = Modifier.width(32.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        e.username,
                        modifier = Modifier.weight(1f),
                        fontWeight = if (e.isYou) FontWeight.Bold else FontWeight.Normal,
                        color = if (e.isYou) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Text("🔥 ${e.streak}", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(12.dp))
                    Text("${e.xp} XP", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (i < league.entries.size - 1) HorizontalDivider()
            }
            league.error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun FriendsCard(vm: SocialViewModel) {
    val friends by vm.friends.collectAsState()
    var newFriend by rememberSaveable { mutableStateOf("") }
    Card(shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Group, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.friends_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newFriend,
                    onValueChange = { newFriend = it },
                    label = { Text(stringResource(R.string.auth_username)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (newFriend.isNotBlank()) {
                            vm.addFriend(newFriend.trim())
                            newFriend = ""
                        }
                    }
                ) { Text(stringResource(R.string.friends_add)) }
            }
            Spacer(Modifier.height(12.dp))
            if (friends.friends.isEmpty() && !friends.loading) {
                Text(
                    stringResource(R.string.friends_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            friends.friends.forEach { f ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(f.username, fontWeight = FontWeight.SemiBold)
                        Text("🔥 ${f.streak}", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(onClick = { vm.kickFriend(f.username) }) {
                        Text(stringResource(R.string.friends_kick))
                    }
                }
            }
            friends.lastKickMessage?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            friends.error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
