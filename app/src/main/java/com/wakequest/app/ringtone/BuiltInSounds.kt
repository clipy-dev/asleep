package com.wakequest.app.ringtone

import com.wakequest.app.R

/**
 * Built-in alarm tones bundled as res/raw, so the app has good defaults even before the user
 * picks a local-music track. Sourced from the AOSP stock-sounds set, via
 * https://github.com/Aleks-Levet/Android-stock-sounds-library (device-extracted AOSP media assets).
 * [resId] is played with "android.resource://<package>/<resId>" as the Alarm.soundUri.
 */
data class BuiltInSound(val key: String, val displayName: String, val resId: Int)

object BuiltInSounds {
    val all: List<BuiltInSound> = listOf(
        BuiltInSound("argon", "Argon", R.raw.alarm_argon),
        BuiltInSound("carbon", "Carbon", R.raw.alarm_carbon),
        BuiltInSound("helium", "Helium", R.raw.alarm_helium),
        BuiltInSound("oxygen", "Oxygen", R.raw.alarm_oxygen),
        BuiltInSound("platinum", "Platinum", R.raw.alarm_platinum),
        BuiltInSound("buzzer", "Buzzer", R.raw.alarm_buzzer),
        BuiltInSound("rooster", "Rooster", R.raw.alarm_rooster),
        BuiltInSound("beep", "Beep", R.raw.alarm_beep)
    )

    fun uriFor(context: android.content.Context, resId: Int): android.net.Uri =
        android.net.Uri.parse("android.resource://${context.packageName}/$resId")

    val default: BuiltInSound get() = all.first()
}
