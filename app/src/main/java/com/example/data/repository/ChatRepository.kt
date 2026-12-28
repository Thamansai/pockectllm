package com.example.data.repository

import com.example.data.db.ChatDao
import com.example.data.db.ChatMessageEntity
import com.example.data.db.ChatSessionEntity
import com.example.data.model.InferenceParams
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ChatRepository(private val chatDao: ChatDao) {

    fun observeSessions(): Flow<List<ChatSessionEntity>> = chatDao.observeSessions()

    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>> =
        chatDao.observeMessages(sessionId)

    suspend fun getSession(sessionId: String): ChatSessionEntity? = chatDao.getSessionById(sessionId)

    suspend fun getMessages(sessionId: String): List<ChatMessageEntity> = chatDao.getMessages(sessionId)

    suspend fun createSession(
        title: String = "New Chat",
        modelId: String? = null,
        params: InferenceParams = InferenceParams()
    ): ChatSessionEntity {
        val now = System.currentTimeMillis()
        val session = ChatSessionEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            modelId = modelId,
            systemPrompt = params.systemPrompt,
            temperature = params.temperature,
            topP = params.topP,
            topK = params.topK,
            repeatPenalty = params.repeatPenalty,
            maxTokens = params.maxTokens,
            contextSize = params.contextSize,
            createdAt = now,
            updatedAt = now
        )
        chatDao.upsertSession(session)
        return session
    }

    suspend fun updateSessionParams(session: ChatSessionEntity, params: InferenceParams) {
        chatDao.upsertSession(
            session.copy(
                systemPrompt = params.systemPrompt,
                temperature = params.temperature,
                topP = params.topP,
                topK = params.topK,
                repeatPenalty = params.repeatPenalty,
                maxTokens = params.maxTokens,
                contextSize = params.contextSize,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun addMessage(message: ChatMessageEntity) {
        chatDao.upsertMessage(message)
        chatDao.touchSession(message.sessionId, System.currentTimeMillis())
    }

    suspend fun renameSession(sessionId: String, newTitle: String) {
        chatDao.renameSession(sessionId, newTitle.trim().ifBlank { "Untitled Chat" }, System.currentTimeMillis())
    }

    suspend fun deleteSession(sessionId: String) = chatDao.deleteSession(sessionId)

    suspend fun clearMessages(sessionId: String) = chatDao.clearMessages(sessionId)

    fun exportAsMarkdown(session: ChatSessionEntity, messages: List<ChatMessageEntity>): String = buildString {
        appendLine("# ${session.title}")
        appendLine()
        if (session.systemPrompt.isNotBlank()) {
            appendLine("> **System:** ${session.systemPrompt}")
            appendLine()
        }
        messages.forEach { msg ->
            val heading = when (msg.role.lowercase()) {
                "user" -> "### User"
                "assistant" -> "### Assistant"
                else -> "### System"
            }
            appendLine(heading)
            appendLine()
            if (!msg.thinkingContent.isNullOrBlank()) {
                appendLine("<details><summary>Reasoning</summary>")
                appendLine()
                appendLine(msg.thinkingContent)
                appendLine("</details>")
                appendLine()
            }
            appendLine(msg.content)
            if (msg.tokensGenerated > 0) {
                appendLine()
                appendLine("*${msg.tokensGenerated} tokens • ${String.format("%.1f", msg.tokensPerSecond)} tok/s • TTFT ${msg.timeToFirstTokenMs} ms*")
            }
            appendLine()
        }
    }
}
