package com.wakequest.app.ui.screens.alarmedit

import android.Manifest
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wakequest.app.R
import com.wakequest.app.ringtone.BuiltInSounds
import com.wakequest.app.ringtone.LocalMusicPicker
import com.wakequest.app.ringtone.LocalTrack
import com.wakequest.app.ringtone.RingtonePreviewPlayer
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundPickerSheet(onDismiss: () -> Unit, onSelected: (uriString: String, title: String) -> Unit) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val preview = remember { RingtonePreviewPlayer(context) }

    var tracks by remember { mutableStateOf<List<LocalTrack>>(emptyList()) }
    var permissionGranted by remember { mutableStateOf(false) }

    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        if (granted) scope.launch { tracks = LocalMusicPicker.queryAudioTracks(context) }
    }

    LaunchedEffect(Unit) {
        val already = androidx.core.content.ContextCompat.checkSelfPermission(context, permission) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        permissionGranted = already
        if (already) tracks = LocalMusicPicker.queryAudioTracks(context)
    }

    DisposableEffect(Unit) { onDispose { preview.stop() } }

    ModalBottomSheet(onDismissRequest = { preview.stop(); onDismiss() }, sheetState = sheetState) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
            item {
                Text(
                    stringResource(R.string.sound_section_builtin),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp)
                )
            }
            items(BuiltInSounds.all) { sound ->
                ListItem(
                    headlineContent = { Text(sound.displayName) },
                    trailingContent = {
                        IconButton(onClick = { preview.play(BuiltInSounds.uriFor(context, sound.resId)) }) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(R.string.cd_preview))
                        }
                    },
                    modifier = Modifier.clickableRow {
                        onSelected(BuiltInSounds.uriFor(context, sound.resId).toString(), sound.displayName)
                    }
                )
            }

            item {
                Divider(Modifier.padding(vertical = 8.dp))
                Text(
                    stringResource(R.string.sound_section_local_music),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp, 4.dp, 16.dp, 4.dp)
                )
            }

            if (!permissionGranted) {
                item {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.sound_permission_rationale))
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { launcher.launch(permission) }) {
                            Text(stringResource(R.string.action_grant_permission))
                        }
                    }
                }
            } else if (tracks.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.sound_no_local_tracks),
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(tracks) { track ->
                    ListItem(
                        headlineContent = { Text(track.title) },
                        supportingContent = { Text(track.artist.ifBlank { stringResource(R.string.unknown_artist) }) },
                        trailingContent = {
                            IconButton(onClick = { preview.play(track.uri) }) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(R.string.cd_preview))
                            }
                        },
                        modifier = Modifier.clickableRow {
                            onSelected(track.uri.toString(), track.title)
                        }
                    )
                }
            }
        }
    }
}

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)
