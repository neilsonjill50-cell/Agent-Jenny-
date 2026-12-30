package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user", "assistant", "step", "system", "risk", "handoff"
    val content: String,
    val detailJson: String = "", // optional metadata: tool name, args, risk level, durationMs, status
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val prompt: String,
    val triggerType: String, // "TIME", "LOCATION", "NOTIFICATION", "DEVICE", "MANUAL"
    val triggerValue: String,
    val enabled: Boolean = true,
    val lastRunAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String = "Preference", // "Preference", "Profile", "Contact", "Habit", "Note"
    val confirmed: Boolean = true,
    val source: String = "manual", // "manual", "auto"
    val updatedAt: Long = System.currentTimeMillis()
)
