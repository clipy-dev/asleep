package com.wakequest.app.ui.screens.alarmedit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wakequest.app.R
import com.wakequest.app.data.model.Alarm
import com.wakequest.app.data.model.MissionType
import com.wakequest.app.data.model.VibrationPattern
import com.wakequest.app.ringtone.BuiltInSounds
import com.wakequest.app.ui.AlarmEditViewModel
import com.wakequest.app.ui.AppViewModelFactory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditScreen(alarmId: Long, onDone: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as android.app.Application
    val vm: AlarmEditViewModel = viewModel(factory = AppViewModelFactory(app))

    var alarm by remember { mutableStateOf(Alarm(hour = 7, minute = 0)) }
    var loaded by remember { mutableStateOf(false) }
    var showSoundPicker by remember { mutableStateOf(false) }

    LaunchedEffect(alarmId) {
        val existing = vm.load(alarmId)
        if (existing != null) alarm = existing
        loaded = true
    }

    if (!loaded) return

    val timeState = rememberTimePickerState(
        initialHour = alarm.hour,
        initialMinute = alarm.minute,
        is24Hour = true
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (alarm.id == 0L) stringResource(R.string.title_new_alarm) else stringResource(R.string.title_edit_alarm)) },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.Filled.ArrowBack, contentDescription = null) }
                },
                actions = {
                    if (alarm.id != 0L) {
                        IconButton(onClick = { vm.delete(alarm) { onDone() } }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.cd_delete))
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(shadowElevation = 8.dp) {
                Button(
                    onClick = {
                        val toSave = alarm.copy(hour = timeState.hour, minute = timeState.minute)
                        vm.save(toSave) { onDone() }
                    },
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) { Text(stringResource(R.string.action_save)) }
            }
        }
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            TimePicker(state = timeState)

            OutlinedTextField(
                value = alarm.label,
                onValueChange = { alarm = alarm.copy(label = it) },
                label = { Text(stringResource(R.string.label_label)) },
                modifier = Modifier.fillMaxWidth()
            )

            RepeatDaysPicker(
                repeatDays = alarm.repeatDays,
                onChange = { alarm = alarm.copy(repeatDays = it) }
            )

            SectionLabel(stringResource(R.string.label_sound))
            OutlinedCard(onClick = { showSoundPicker = true }, modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(alarm.soundTitle.ifBlank { BuiltInSounds.default.displayName })
                }
            }

            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.label_vibrate), modifier = Modifier.weight(1f))
                Switch(checked = alarm.vibrate, onCheckedChange = { alarm = alarm.copy(vibrate = it) })
            }

            // Vibration pattern picker (feature #1)
            if (alarm.vibrate) {
                SectionLabel(stringResource(R.string.label_vibration_pattern))
                VibrationPatternPicker(
                    selected = alarm.vibrationPattern,
                    onSelect = { alarm = alarm.copy(vibrationPattern = it) }
                )
            }

            // Fade-in slider (feature #1)
            SectionLabel(stringResource(R.string.label_fade_in))
            Slider(
                value = alarm.fadeInSeconds.toFloat(),
                onValueChange = { alarm = alarm.copy(fadeInSeconds = it.toInt()) },
                valueRange = 0f..60f,
                steps = 11
            )
            Text(
                if (alarm.fadeInSeconds == 0) stringResource(R.string.fade_in_off)
                else stringResource(R.string.fade_in_seconds_format, alarm.fadeInSeconds)
            )

            // TTS announcement (feature #8)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.label_tts), modifier = Modifier.weight(1f))
                Switch(checked = alarm.ttsEnabled, onCheckedChange = { alarm = alarm.copy(ttsEnabled = it) })
            }

            // Smart wake (feature #7)
            Column {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.label_smart_wake), modifier = Modifier.weight(1f))
                    Switch(checked = alarm.smartWakeEnabled, onCheckedChange = { alarm = alarm.copy(smartWakeEnabled = it) })
                }
                Text(
                    stringResource(R.string.label_smart_wake_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Scenario / profile tag (feature #3)
            OutlinedTextField(
                value = alarm.profileTag,
                onValueChange = { alarm = alarm.copy(profileTag = it) },
                label = { Text(stringResource(R.string.label_profile_tag)) },
                placeholder = { Text(stringResource(R.string.profile_hint)) },
                modifier = Modifier.fillMaxWidth()
            )

            SectionLabel(stringResource(R.string.label_snooze))
            Slider(
                value = alarm.snoozeMinutes.toFloat(),
                onValueChange = { alarm = alarm.copy(snoozeMinutes = it.toInt()) },
                valueRange = 1f..15f,
                steps = 13
            )
            Text(stringResource(R.string.snooze_minutes_format, alarm.snoozeMinutes))

            SectionLabel(stringResource(R.string.label_mission))
            MissionPicker(
                selected = alarm.missionType,
                onSelect = { alarm = alarm.copy(missionType = it) }
            )

            Spacer(Modifier.height(72.dp))
        }
    }

    if (showSoundPicker) {
        SoundPickerSheet(
            onDismiss = { showSoundPicker = false },
            onSelected = { uri, title ->
                alarm = alarm.copy(soundUri = uri, soundTitle = title)
                showSoundPicker = false
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun RepeatDaysPicker(repeatDays: Int, onChange: (Int) -> Unit) {
    val labels = stringArrayResource(R.array.weekday_short)
    val bits = Alarm.ALL_DAYS
    Column {
        SectionLabel(stringResource(R.string.label_repeat))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            bits.indices.forEach { i ->
                val enabled = (repeatDays and bits[i]) != 0
                FilterChip(
                    selected = enabled,
                    onClick = { onChange(repeatDays xor bits[i]) },
                    label = { Text(labels[i]) }
                )
            }
        }
    }
}

@Composable
private fun VibrationPatternPicker(selected: VibrationPattern, onSelect: (VibrationPattern) -> Unit) {
    val options = listOf(
        VibrationPattern.OFF to R.string.vibration_off,
        VibrationPattern.DEFAULT to R.string.vibration_default,
        VibrationPattern.HEARTBEAT to R.string.vibration_heartbeat,
        VibrationPattern.URGENT to R.string.vibration_urgent,
        VibrationPattern.SOS to R.string.vibration_sos
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { (p, labelRes) ->
            FilterChip(
                selected = selected == p,
                onClick = { onSelect(p) },
                label = { Text(stringResource(labelRes)) }
            )
        }
    }
}

@Composable
private fun MissionPicker(selected: MissionType, onSelect: (MissionType) -> Unit) {
    val options = listOf(
        MissionType.NONE to R.string.mission_none,
        MissionType.MATH_PROBLEM to R.string.mission_math,
        MissionType.SHAKE_PHONE to R.string.mission_shake,
        MissionType.TYPE_PHRASE to R.string.mission_type_phrase,
        MissionType.STEP_COUNT to R.string.mission_steps
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { (type, labelRes) ->
            FilterChip(
                selected = selected == type,
                onClick = { onSelect(type) },
                label = { Text(stringResource(labelRes)) }
            )
        }
    }
}
