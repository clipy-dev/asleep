package com.wakequest.app.ui.screens.ringing

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wakequest.app.R
import com.wakequest.app.alarm.RingingService
import com.wakequest.app.data.model.Alarm
import com.wakequest.app.data.model.MissionType
import com.wakequest.app.data.repo.AlarmRepository
import com.wakequest.app.data.repo.ProgressRepository
import com.wakequest.app.ui.theme.SunriseAmber
import kotlinx.coroutines.launch
import kotlin.random.Random

@Composable
fun RingingScreen(alarmId: Long, onDismissed: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var alarm by remember { mutableStateOf<Alarm?>(null) }
    var missionSolved by remember { mutableStateOf(false) }
    val startedAt = remember { System.currentTimeMillis() }

    LaunchedEffect(alarmId) {
        alarm = AlarmRepository(context.applicationContext).getAlarm(alarmId)
        if (alarm?.missionType == MissionType.NONE || alarm == null) missionSolved = true
    }

    fun finishDismiss() {
        val stopIntent = android.content.Intent(context, RingingService::class.java)
            .setAction(RingingService.ACTION_STOP)
        context.startService(stopIntent)
        scope.launch {
            ProgressRepository(context.applicationContext)
                .recordSuccess(alarmId, System.currentTimeMillis() - startedAt)
            onDismissed()
        }
    }

    fun snooze() {
        val snoozeIntent = android.content.Intent(context, RingingService::class.java)
            .setAction(RingingService.ACTION_SNOOZE)
        context.startService(snoozeIntent)
        onDismissed()
    }

    Surface(color = SunriseAmber, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                Modifier.fillMaxWidth().weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = String.format("%02d:%02d", alarm?.hour ?: 0, alarm?.minute ?: 0),
                    style = MaterialTheme.typography.displayLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                if (!alarm?.label.isNullOrBlank()) {
                    Text(alarm!!.label, color = Color.White)
                }
            }

            AnimatedVisibility(visible = !missionSolved) {
                MissionCard(
                    mission = alarm?.missionType ?: MissionType.NONE,
                    onSolved = { missionSolved = true }
                )
            }

            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Button(
                    onClick = { finishDismiss() },
                    enabled = missionSolved,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = SunriseAmber)
                ) {
                    Text(stringResource(R.string.action_im_awake), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { snooze() }, enabled = missionSolved) {
                    Icon(Icons.Filled.Snooze, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_snooze), color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun MissionCard(mission: MissionType, onSolved: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            when (mission) {
                MissionType.MATH_PROBLEM -> MathMission(onSolved)
                MissionType.TYPE_PHRASE -> TypePhraseMission(onSolved)
                MissionType.SHAKE_PHONE -> ShakeMission(onSolved)
                MissionType.STEP_COUNT -> StepMission(onSolved)
                MissionType.NONE -> {}
            }
        }
    }
}

@Composable
private fun MathMission(onSolved: () -> Unit) {
    val a = remember { Random.nextInt(12, 50) }
    val b = remember { Random.nextInt(12, 50) }
    var input by remember { mutableStateOf("") }
    Text(stringResource(R.string.mission_math_prompt, a, b), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = input,
        onValueChange = { input = it.filter(Char::isDigit) },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(8.dp))
    Button(onClick = { if (input.toIntOrNull() == a + b) onSolved() }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.action_submit))
    }
}

@Composable
private fun TypePhraseMission(onSolved: () -> Unit) {
    val phrase = stringResource(R.string.mission_phrase_text)
    var input by remember { mutableStateOf("") }
    Text(stringResource(R.string.mission_phrase_prompt, phrase), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(value = input, onValueChange = { input = it }, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    Button(onClick = { if (input.trim().equals(phrase, ignoreCase = true)) onSolved() }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.action_submit))
    }
}

@Composable
private fun ShakeMission(onSolved: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var shakes by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val sensorManager = context.getSystemService(android.content.Context.SENSOR_SERVICE) as android.hardware.SensorManager
        val accel = sensorManager.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
        var lastShakeTime = 0L
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(event: android.hardware.SensorEvent) {
                val magnitude = kotlin.math.sqrt(event.values[0] * event.values[0] + event.values[1] * event.values[1] + event.values[2] * event.values[2]) - android.hardware.SensorManager.GRAVITY_EARTH
                val now = System.currentTimeMillis()
                if (magnitude > 12 && now - lastShakeTime > 400) {
                    lastShakeTime = now
                    shakes++
                    if (shakes >= 15) onSolved()
                }
            }
            override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
        }
        accel?.let { sensorManager.registerListener(listener, it, android.hardware.SensorManager.SENSOR_DELAY_GAME) }
        onDispose { sensorManager.unregisterListener(listener) }
    }
    Text(stringResource(R.string.mission_shake_prompt), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    LinearProgressIndicator(progress = { (shakes / 15f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun StepMission(onSolved: () -> Unit) {
    // Fallback mission for devices without a step sensor registered: a tap-count proxy.
    var taps by remember { mutableIntStateOf(0) }
    Text(stringResource(R.string.mission_steps_prompt), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    LinearProgressIndicator(progress = { (taps / 20f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    Button(onClick = { taps++; if (taps >= 20) onSolved() }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.mission_step_button))
    }
}
