package com.blodyblood.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.blodyblood.app.data.model.FamilyMember
import kotlinx.coroutines.flow.Flow

@Dao
interface FamilyMemberDao {
    @Query("SELECT * FROM family_members ORDER BY id ASC")
    fun observeAll(): Flow<List<FamilyMember>>

    @Query("SELECT * FROM family_members ORDER BY id ASC")
    suspend fun getAllSnapshot(): List<FamilyMember>

    @Query("SELECT * FROM family_members WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FamilyMember?

    @Query("SELECT * FROM family_members WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): FamilyMember?

    @Query("SELECT COUNT(*) FROM family_members")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(member: FamilyMember): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(member: FamilyMember): Long

    @Update
    suspend fun update(member: FamilyMember)

    @Query("DELETE FROM family_members WHERE id = :id")
    suspend fun deleteById(id: Long)
}
