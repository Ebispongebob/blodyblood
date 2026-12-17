package com.blodyblood.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.blodyblood.app.data.model.Reminder
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY hour ASC, minute ASC, id ASC")
    fun observeAll(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders WHERE member_id = :memberId ORDER BY hour ASC, minute ASC, id ASC")
    fun observeByMember(memberId: Long): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders ORDER BY hour ASC, minute ASC, id ASC")
    suspend fun getAllSnapshot(): List<Reminder>

    @Query("SELECT * FROM reminders WHERE member_id = :memberId ORDER BY hour ASC, minute ASC, id ASC")
    suspend fun getSnapshotByMember(memberId: Long): List<Reminder>

    @Query("SELECT * FROM reminders WHERE enabled = 1 ORDER BY hour ASC, minute ASC, id ASC")
    suspend fun getEnabled(): List<Reminder>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): Reminder?

    @Query("SELECT COUNT(*) FROM reminders WHERE member_id = :memberId AND type != 'POST_MEAL_TIMER'")
    suspend fun countScheduledByMember(memberId: Long): Int

    @Query("SELECT member_id AS memberId, COUNT(*) AS count FROM reminders WHERE type != 'POST_MEAL_TIMER' GROUP BY member_id")
    fun observeScheduledCountsByMember(): Flow<List<MemberCountRow>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(reminder: Reminder): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(reminders: List<Reminder>): List<Long>

    @Update
    suspend fun update(reminder: Reminder)

    @Delete
    suspend fun delete(reminder: Reminder)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM reminders WHERE member_id = :memberId")
    suspend fun deleteByMember(memberId: Long)
}
