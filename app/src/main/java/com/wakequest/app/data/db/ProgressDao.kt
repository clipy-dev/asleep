package com.wakequest.app.data.db

import androidx.room.*
import com.wakequest.app.data.model.PlayerProgress
import com.wakequest.app.data.model.WakeEvent
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgressDao {
    @Query("SELECT * FROM player_progress WHERE id = 1")
    fun observeProgress(): Flow<PlayerProgress?>

    @Query("SELECT * FROM player_progress WHERE id = 1")
    suspend fun getProgress(): PlayerProgress?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(progress: PlayerProgress)

    @Insert
    suspend fun insertWakeEvent(event: WakeEvent)

    @Query("SELECT * FROM wake_events ORDER BY dateEpochDay DESC LIMIT :limit")
    fun observeRecentEvents(limit: Int = 30): Flow<List<WakeEvent>>

    @Query("SELECT COUNT(*) FROM wake_events WHERE success = 1")
    suspend fun successCount(): Int
}
