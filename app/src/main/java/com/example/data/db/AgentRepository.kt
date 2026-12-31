package com.example.data.db

import kotlinx.coroutines.flow.Flow

class AgentRepository(
    private val db: AppDatabase,
    visibleMessageLimit: Int = 100
) {
    val messages: Flow<List<ChatMessageEntity>> =
        db.chatMessageDao().observeMessages(visibleMessageLimit)
    val routines: Flow<List<RoutineEntity>> = db.routineDao().observeRoutines()
    val memories: Flow<List<MemoryEntity>> = db.memoryDao().observeMemories()

    suspend fun addMessage(
        role: String,
        content: String,
        detailJson: String = ""
    ): Long = db.chatMessageDao().insert(
        ChatMessageEntity(
            role = role,
            content = content,
            detailJson = detailJson,
            timestamp = System.currentTimeMillis()
        )
    )

    suspend fun updateMessageDetail(id: Long, detailJson: String) =
        db.chatMessageDao().updateDetail(id, detailJson)

    suspend fun getRecentMessages(limit: Int = 16): List<ChatMessageEntity> =
        db.chatMessageDao().getRecentMessages(limit).reversed()

    suspend fun pruneOldMessages(keepCount: Int) =
        db.chatMessageDao().pruneOldMessages(keepCount)

    suspend fun clearMessages() = db.chatMessageDao().clearAll()

    suspend fun addRoutine(
        name: String,
        prompt: String,
        triggerType: String,
        triggerValue: String,
        enabled: Boolean = true
    ): Long = db.routineDao().insert(
        RoutineEntity(
            name = name.trim(),
            prompt = prompt.trim(),
            triggerType = triggerType,
            triggerValue = triggerValue.trim(),
            enabled = enabled
        )
    )

    suspend fun updateRoutine(routine: RoutineEntity) = db.routineDao().update(routine)
    suspend fun deleteRoutine(routine: RoutineEntity) = db.routineDao().delete(routine)
    suspend fun setRoutineEnabled(id: Long, enabled: Boolean) = db.routineDao().setEnabled(id, enabled)
    suspend fun markRoutineRun(id: Long) = db.routineDao().markRun(id, System.currentTimeMillis())

    suspend fun getConfirmedMemories(): List<MemoryEntity> = db.memoryDao().getConfirmedMemories()
    suspend fun getAllRoutines(): List<RoutineEntity> = db.routineDao().getAll()

    suspend fun addMemory(
        title: String,
        content: String,
        category: String = "Preference",
        confirmed: Boolean = true,
        source: String = "manual"
    ): Long = db.memoryDao().insert(
        MemoryEntity(
            title = title.trim(),
            content = content.trim(),
            category = category,
            confirmed = confirmed,
            source = source
        )
    )

    suspend fun updateMemory(memory: MemoryEntity) =
        db.memoryDao().update(memory.copy(updatedAt = System.currentTimeMillis()))

    suspend fun deleteMemory(memory: MemoryEntity) = db.memoryDao().delete(memory)

    suspend fun setMemoryConfirmed(id: Long, confirmed: Boolean) =
        db.memoryDao().setConfirmed(id, confirmed)
}
