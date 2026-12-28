package com.example.engine

import com.example.data.db.LocalModelDao
import com.example.data.db.LocalModelEntity
import com.example.data.model.ChatTurn
import com.example.data.model.GenerationMetrics
import com.example.data.model.InferenceParams
import com.example.data.model.detectTemplateStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

sealed interface RuntimeState {
    data object Unloaded : RuntimeState
    data class Loading(val model: LocalModelEntity) : RuntimeState
    data class Loaded(
        val model: LocalModelEntity,
        val contextSize: Int,
        val threads: Int,
        val loadedAtMs: Long
    ) : RuntimeState
    data class Error(val modelName: String, val message: String) : RuntimeState
}

sealed interface GenerationActivity {
    data object Idle : GenerationActivity
    data class ChatGenerating(val sessionId: String) : GenerationActivity
    data class ServerGenerating(val clientIp: String, val path: String) : GenerationActivity
}

data class StreamChunk(
    val delta: String,
    val fullText: String,
    val metrics: GenerationMetrics,
    val isFinished: Boolean = false
)

class ModelRuntimeManager(
    private val engine: LlamaEngine,
    private val modelDao: LocalModelDao
) {
    private val mutex = Mutex()

    private val _runtimeState = MutableStateFlow<RuntimeState>(RuntimeState.Unloaded)
    val runtimeState: StateFlow<RuntimeState> = _runtimeState.asStateFlow()

    private val _activity = MutableStateFlow<GenerationActivity>(GenerationActivity.Idle)
    val activity: StateFlow<GenerationActivity> = _activity.asStateFlow()

    fun currentLoadedModel(): LocalModelEntity? {
        return (_runtimeState.value as? RuntimeState.Loaded)?.model
    }

    suspend fun loadModel(
        model: LocalModelEntity,
        contextSize: Int = 2048,
        threads: Int = 4,
        useMmap: Boolean = true
    ): Result<LocalModelEntity> = mutex.withLock {
        val localPath = model.localPath
        if (localPath.isNullOrBlank() || !File(localPath).exists()) {
            val err = IllegalStateException("Model weights are not downloaded on device.")
            _runtimeState.value = RuntimeState.Error(model.name, err.message ?: "Missing file")
            return Result.failure(err)
        }

        _runtimeState.value = RuntimeState.Loading(model)
        val loadResult = engine.loadModel(
            modelPath = localPath,
            contextSize = contextSize,
            threads = threads,
            useMmap = useMmap
        )

        return if (loadResult.isSuccess) {
            val now = System.currentTimeMillis()
            modelDao.markLoaded(model.id, now)
            val updated = model.copy(lastLoadedAt = now)
            _runtimeState.value = RuntimeState.Loaded(
                model = updated,
                contextSize = contextSize,
                threads = threads,
                loadedAtMs = now
            )
            Result.success(updated)
        } else {
            val msg = loadResult.exceptionOrNull()?.message ?: "Failed to initialize native llama.cpp runtime."
            _runtimeState.value = RuntimeState.Error(model.name, msg)
            Result.failure(loadResult.exceptionOrNull() ?: IllegalStateException(msg))
        }
    }

    suspend fun unloadModel() = mutex.withLock {
        engine.stopGeneration()
        engine.unloadModel()
        _activity.value = GenerationActivity.Idle
        _runtimeState.value = RuntimeState.Unloaded
    }

    suspend fun stopActiveGeneration() {
        engine.stopGeneration()
    }

    fun streamChat(
        turns: List<ChatTurn>,
        params: InferenceParams,
        source: GenerationActivity
    ): Flow<StreamChunk> = flow {
        val loaded = _runtimeState.value as? RuntimeState.Loaded
            ?: throw IllegalStateException("No model loaded. Download and load a GGUF model first.")

        val style = detectTemplateStyle(
            modelName = loaded.model.name,
            repoId = loaded.model.repoId,
            architecture = loaded.model.architecture
        )
        val prompt = ChatTemplateFormatter.format(
            style = style,
            systemPrompt = params.systemPrompt,
            turns = turns
        )

        mutex.withLock {
            _activity.value = source
            val startNs = System.nanoTime()
            var firstTokenMs = 0L
            var tokenCount = 0
            val accumulated = StringBuilder()

            try {
                engine.generateStream(
                    prompt = prompt,
                    maxTokens = params.maxTokens.coerceIn(16, 4096)
                ).collect { rawDelta ->
                    if (rawDelta.isEmpty()) return@collect
                    val nowMs = (System.nanoTime() - startNs) / 1_000_000L
                    if (tokenCount == 0) {
                        firstTokenMs = nowMs
                    }
                    tokenCount++
                    accumulated.append(rawDelta)

                    val rawFull = accumulated.toString()
                    val trimmed = ChatTemplateFormatter.trimStopTokens(rawFull, style)
                    val hitStop = trimmed.length < rawFull.length
                    val elapsedSec = (nowMs / 1000f).coerceAtLeast(0.05f)
                    val metrics = GenerationMetrics(
                        tokensGenerated = tokenCount,
                        tokensPerSecond = tokenCount / elapsedSec,
                        timeToFirstTokenMs = firstTokenMs,
                        durationMs = nowMs
                    )

                    if (hitStop) {
                        val safeDelta = rawDelta.take((rawDelta.length - (rawFull.length - trimmed.length)).coerceAtLeast(0))
                        emit(StreamChunk(safeDelta, trimmed, metrics, isFinished = true))
                        engine.stopGeneration()
                        throw CancellationException("Stop token encountered")
                    } else {
                        emit(StreamChunk(rawDelta, trimmed, metrics, isFinished = false))
                    }
                }

                val totalMs = (System.nanoTime() - startNs) / 1_000_000L
                val elapsedSec = (totalMs / 1000f).coerceAtLeast(0.05f)
                emit(
                    StreamChunk(
                        delta = "",
                        fullText = ChatTemplateFormatter.trimStopTokens(accumulated.toString(), style),
                        metrics = GenerationMetrics(
                            tokensGenerated = tokenCount,
                            tokensPerSecond = tokenCount / elapsedSec,
                            timeToFirstTokenMs = firstTokenMs,
                            durationMs = totalMs
                        ),
                        isFinished = true
                    )
                )
            } catch (ce: CancellationException) {
                if (ce.message != "Stop token encountered") throw ce
            } finally {
                _activity.value = GenerationActivity.Idle
            }
        }
    }

    fun streamCompletion(
        prompt: String,
        maxTokens: Int,
        source: GenerationActivity
    ): Flow<StreamChunk> = flow {
        val loaded = _runtimeState.value as? RuntimeState.Loaded
            ?: throw IllegalStateException("No model loaded.")

        mutex.withLock {
            _activity.value = source
            val startNs = System.nanoTime()
            var firstTokenMs = 0L
            var tokenCount = 0
            val accumulated = StringBuilder()

            try {
                engine.generateStream(prompt = prompt, maxTokens = maxTokens.coerceIn(16, 4096))
                    .collect { delta ->
                        if (delta.isEmpty()) return@collect
                        val nowMs = (System.nanoTime() - startNs) / 1_000_000L
                        if (tokenCount == 0) firstTokenMs = nowMs
                        tokenCount++
                        accumulated.append(delta)
                        val elapsedSec = (nowMs / 1000f).coerceAtLeast(0.05f)
                        emit(
                            StreamChunk(
                                delta = delta,
                                fullText = accumulated.toString(),
                                metrics = GenerationMetrics(
                                    tokensGenerated = tokenCount,
                                    tokensPerSecond = tokenCount / elapsedSec,
                                    timeToFirstTokenMs = firstTokenMs,
                                    durationMs = nowMs
                                )
                            )
                        )
                    }
                val totalMs = (System.nanoTime() - startNs) / 1_000_000L
                val elapsedSec = (totalMs / 1000f).coerceAtLeast(0.05f)
                emit(
                    StreamChunk(
                        delta = "",
                        fullText = accumulated.toString(),
                        metrics = GenerationMetrics(
                            tokensGenerated = tokenCount,
                            tokensPerSecond = tokenCount / elapsedSec,
                            timeToFirstTokenMs = firstTokenMs,
                            durationMs = totalMs
                        ),
                        isFinished = true
                    )
                )
            } finally {
                _activity.value = GenerationActivity.Idle
                // Keep loaded reference alive
                loaded
            }
        }
    }
}
