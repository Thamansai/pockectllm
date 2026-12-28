package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.DownloadStatus
import com.example.data.model.ModelSource

@Entity(tableName = "local_models")
data class LocalModelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val repoId: String,
    val filename: String,
    val downloadUrl: String,
    val quantization: String,
    val parameterLabel: String,
    val fileSizeBytes: Long,
    val estimatedRamBytes: Long,
    val contextLength: Int,
    val architecture: String,
    val source: ModelSource,
    val localPath: String? = null,
    val downloadStatus: DownloadStatus = DownloadStatus.AVAILABLE,
    val downloadedBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val lastLoadedAt: Long? = null
)

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val modelId: String?,
    val systemPrompt: String,
    val temperature: Float,
    val topP: Float,
    val topK: Int,
    val repeatPenalty: Float,
    val maxTokens: Int,
    val contextSize: Int,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String,
    val content: String,
    val thinkingContent: String? = null,
    val tokensGenerated: Int = 0,
    val tokensPerSecond: Float = 0f,
    val timeToFirstTokenMs: Long = 0L,
    val durationMs: Long = 0L,
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "prompt_presets")
data class PromptPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val systemPrompt: String,
    val temperature: Float,
    val topP: Float,
    val isBuiltIn: Boolean = false
)

@Entity(tableName = "server_logs")
data class ServerLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val method: String,
    val path: String,
    val clientIp: String,
    val modelId: String?,
    val statusCode: Int,
    val isStreaming: Boolean,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val latencyMs: Long = 0L,
    val errorSummary: String? = null
)
