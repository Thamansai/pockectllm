package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.DownloadStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalModelDao {
    @Query("SELECT * FROM local_models ORDER BY CASE downloadStatus WHEN 'READY' THEN 0 WHEN 'DOWNLOADING' THEN 1 WHEN 'PAUSED' THEN 2 ELSE 3 END, lastLoadedAt DESC, fileSizeBytes ASC")
    fun observeAllModels(): Flow<List<LocalModelEntity>>

    @Query("SELECT * FROM local_models WHERE downloadStatus = 'READY' ORDER BY lastLoadedAt DESC, name ASC")
    fun observeReadyModels(): Flow<List<LocalModelEntity>>

    @Query("SELECT * FROM local_models WHERE id = :id LIMIT 1")
    suspend fun getModelById(id: String): LocalModelEntity?

    @Query("SELECT * FROM local_models WHERE downloadStatus = 'READY'")
    suspend fun getReadyModels(): List<LocalModelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(model: LocalModelEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(models: List<LocalModelEntity>)

    @Query("UPDATE local_models SET downloadStatus = :status, downloadedBytes = :downloadedBytes, localPath = :localPath WHERE id = :id")
    suspend fun updateDownloadState(id: String, status: DownloadStatus, downloadedBytes: Long, localPath: String?)

    @Query("UPDATE local_models SET filename = :filename, downloadUrl = :downloadUrl, fileSizeBytes = :fileSizeBytes, estimatedRamBytes = :estimatedRamBytes WHERE id = :id")
    suspend fun updateRemoteFileInfo(id: String, filename: String, downloadUrl: String, fileSizeBytes: Long, estimatedRamBytes: Long)

    @Query("UPDATE local_models SET lastLoadedAt = :timestamp WHERE id = :id")
    suspend fun markLoaded(id: String, timestamp: Long)

    @Query("DELETE FROM local_models WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): ChatSessionEntity?

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    suspend fun getMessages(sessionId: String): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: ChatSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ChatMessageEntity)

    @Query("UPDATE chat_sessions SET title = :title, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun renameSession(sessionId: String, title: String, updatedAt: Long)

    @Query("UPDATE chat_sessions SET updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun touchSession(sessionId: String, updatedAt: Long)

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun clearMessages(sessionId: String)
}

@Dao
interface PresetDao {
    @Query("SELECT * FROM prompt_presets ORDER BY isBuiltIn DESC, name ASC")
    fun observePresets(): Flow<List<PromptPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(presets: List<PromptPresetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preset: PromptPresetEntity)

    @Query("DELETE FROM prompt_presets WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ServerLogDao {
    @Query("SELECT * FROM server_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeRecentLogs(): Flow<List<ServerLogEntity>>

    @Insert
    suspend fun insert(log: ServerLogEntity)

    @Query("DELETE FROM server_logs WHERE id NOT IN (SELECT id FROM server_logs ORDER BY timestamp DESC LIMIT 200)")
    suspend fun trimOldLogs()

    @Query("DELETE FROM server_logs")
    suspend fun clearAll()
}
