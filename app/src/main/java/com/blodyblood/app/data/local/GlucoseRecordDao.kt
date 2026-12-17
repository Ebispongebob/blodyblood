package com.blodyblood.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.blodyblood.app.data.model.GlucoseRecord
import kotlinx.coroutines.flow.Flow

data class MemberCountRow(
    val memberId: Long,
    val count: Int,
)

@Dao
interface GlucoseRecordDao {
    @Query("SELECT * FROM glucose_records ORDER BY measured_at DESC, id DESC")
    fun observeAll(): Flow<List<GlucoseRecord>>

    @Query("SELECT * FROM glucose_records WHERE member_id = :memberId ORDER BY measured_at DESC, id DESC")
    fun observeByMember(memberId: Long): Flow<List<GlucoseRecord>>

    @Query("SELECT * FROM glucose_records ORDER BY measured_at ASC, id ASC")
    suspend fun getAllSnapshot(): List<GlucoseRecord>

    @Query("SELECT * FROM glucose_records WHERE member_id = :memberId ORDER BY measured_at ASC, id ASC")
    suspend fun getSnapshotByMember(memberId: Long): List<GlucoseRecord>

    @Query("SELECT * FROM glucose_records WHERE measured_at BETWEEN :startMillis AND :endMillis ORDER BY measured_at DESC")
    fun observeInRange(startMillis: Long, endMillis: Long): Flow<List<GlucoseRecord>>

    @Query("SELECT * FROM glucose_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): GlucoseRecord?

    @Query("SELECT * FROM glucose_records ORDER BY measured_at DESC LIMIT 1")
    suspend fun getLatest(): GlucoseRecord?

    @Query("SELECT COUNT(*) FROM glucose_records WHERE measured_at BETWEEN :startMillis AND :endMillis")
    suspend fun countInRange(startMillis: Long, endMillis: Long): Int

    @Query("SELECT COUNT(*) FROM glucose_records WHERE member_id = :memberId")
    suspend fun countByMember(memberId: Long): Int

    @Query("SELECT member_id AS memberId, COUNT(*) AS count FROM glucose_records GROUP BY member_id")
    fun observeCountsByMember(): Flow<List<MemberCountRow>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(record: GlucoseRecord): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(records: List<GlucoseRecord>): List<Long>

    @Update
    suspend fun update(record: GlucoseRecord)

    @Delete
    suspend fun delete(record: GlucoseRecord)

    @Query("DELETE FROM glucose_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM glucose_records WHERE member_id = :memberId")
    suspend fun deleteByMember(memberId: Long)
}
