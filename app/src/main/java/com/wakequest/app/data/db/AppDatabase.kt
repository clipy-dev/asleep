package com.wakequest.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.wakequest.app.data.model.Alarm
import com.wakequest.app.data.model.MissionType
import com.wakequest.app.data.model.PlayerProgress
import com.wakequest.app.data.model.VibrationPattern
import com.wakequest.app.data.model.WakeEvent

class Converters {
    @TypeConverter
    fun fromMissionType(value: MissionType): String = value.name

    @TypeConverter
    fun toMissionType(value: String): MissionType =
        runCatching { MissionType.valueOf(value) }.getOrDefault(MissionType.NONE)

    @TypeConverter
    fun fromVibrationPattern(value: VibrationPattern): String = value.name

    @TypeConverter
    fun toVibrationPattern(value: String): VibrationPattern =
        runCatching { VibrationPattern.valueOf(value) }.getOrDefault(VibrationPattern.DEFAULT)
}

@Database(
    entities = [Alarm::class, WakeEvent::class, PlayerProgress::class],
    version = 3, // v3: added Alarm.profileTag/fadeInSeconds/vibrationPattern/ttsEnabled/smartWakeEnabled
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun progressDao(): ProgressDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "asleep.db"
                )
                    // Pre-release app with no shipped users yet; destructive migration is fine
                    // until the first real release defines a proper migration path.
                    .fallbackToDestructiveMigration()
                    .build().also { INSTANCE = it }
            }
    }
}
