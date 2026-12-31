package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatMessageDao {
    @Query(
        "SELECT * FROM (SELECT * FROM chat_messages ORDER BY timestamp DESC, id DESC LIMIT :limit) " +
            "ORDER BY timestamp ASC, id ASC"
    )
    fun observeMessages(limit: Int = 100): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun getRecentMessages(limit: Int): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET detailJson = :detailJson WHERE id = :id")
    suspend fun updateDetail(id: Long, detailJson: String)

    @Query(
        "DELETE FROM chat_messages WHERE id NOT IN " +
            "(SELECT id FROM chat_messages ORDER BY timestamp DESC, id DESC LIMIT :keepCount)"
    )
    suspend fun pruneOldMessages(keepCount: Int)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routines ORDER BY enabled DESC, createdAt DESC")
    fun observeRoutines(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routines ORDER BY createdAt DESC")
    suspend fun getAll(): List<RoutineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(routine: RoutineEntity): Long

    @Update
    suspend fun update(routine: RoutineEntity)

    @Delete
    suspend fun delete(routine: RoutineEntity)

    @Query("UPDATE routines SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE routines SET lastRunAt = :timestamp WHERE id = :id")
    suspend fun markRun(id: Long, timestamp: Long)
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY confirmed DESC, updatedAt DESC LIMIT 120")
    fun observeMemories(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE confirmed = 1 ORDER BY updatedAt DESC LIMIT 30")
    suspend fun getConfirmedMemories(): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(memory: MemoryEntity): Long

    @Update
    suspend fun update(memory: MemoryEntity)

    @Delete
    suspend fun delete(memory: MemoryEntity)

    @Query("UPDATE memories SET confirmed = :confirmed, updatedAt = :timestamp WHERE id = :id")
    suspend fun setConfirmed(id: Long, confirmed: Boolean, timestamp: Long = System.currentTimeMillis())
}
