package com.wakequest.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A single alarm entry.
 * [repeatDays] is a bitmask: bit 0 = Monday ... bit 6 = Sunday. 0 = one-shot alarm.
 * [soundUri] is the content:// URI of a local music file chosen as the ringtone,
 * or null to fall back to the default system alarm sound.
 */
@Entity(tableName = "alarms")
data class Alarm(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val enabled: Boolean = true,
    val repeatDays: Int = 0,
    val soundUri: String? = null,
    val soundTitle: String = "",
    val vibrate: Boolean = true,
    val volume: Float = 0.8f,
    val snoozeMinutes: Int = 5,
    val missionType: MissionType = MissionType.NONE,
    val createdAt: Long = System.currentTimeMillis(),
    // v3: profile tag for scenario modes (feature #3). Free-form string (e.g. "weekday", "trip").
    val profileTag: String = "",
    // v3: volume fade-in over this many seconds (feature #1). 0 = play at target volume immediately.
    val fadeInSeconds: Int = 20,
    // v3: vibration waveform preset (feature #1).
    val vibrationPattern: VibrationPattern = VibrationPattern.DEFAULT,
    // v3: speak alarm label via TTS as well as (or instead of) the ringtone (feature #8).
    val ttsEnabled: Boolean = false,
    // v3: use accelerometer-based smart wake window within 30 minutes before the alarm (feature #7).
    val smartWakeEnabled: Boolean = false
) {
    companion object {
        const val MON = 1 shl 0
        const val TUE = 1 shl 1
        const val WED = 1 shl 2
        const val THU = 1 shl 3
        const val FRI = 1 shl 4
        const val SAT = 1 shl 5
        const val SUN = 1 shl 6
        val ALL_DAYS = intArrayOf(MON, TUE, WED, THU, FRI, SAT, SUN)
    }

    fun isRepeating(): Boolean = repeatDays != 0
    fun dayEnabled(dayBit: Int): Boolean = (repeatDays and dayBit) != 0
}

/** A "wake-up mission" the user must complete to silence the alarm — core to the gamified loop. */
enum class MissionType {
    NONE, MATH_PROBLEM, SHAKE_PHONE, TYPE_PHRASE, STEP_COUNT
}

/**
 * Vibration waveform presets. The actual long[] pattern is produced by [pattern()] —
 * [RingingService] passes it to [android.os.VibrationEffect.createWaveform] with repeat=0.
 */
enum class VibrationPattern {
    OFF,
    DEFAULT,       // steady alternating buzz
    HEARTBEAT,     // thump-thump … pause
    URGENT,        // short rapid pulses
    SOS;           // morse-ish, dot dot dot dash dash dash dot dot dot

    fun pattern(): LongArray = when (this) {
        OFF -> longArrayOf(0)
        DEFAULT -> longArrayOf(0, 800, 500)
        HEARTBEAT -> longArrayOf(0, 120, 80, 120, 600)
        URGENT -> longArrayOf(0, 180, 120, 180, 120, 180, 400)
        SOS -> longArrayOf(0, 120, 100, 120, 100, 120, 300, 350, 100, 350, 100, 350, 300, 120, 100, 120, 100, 120, 600)
    }
}
