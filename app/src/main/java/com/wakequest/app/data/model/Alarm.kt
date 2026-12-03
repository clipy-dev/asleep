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
    val createdAt: Long = System.currentTimeMillis()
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
