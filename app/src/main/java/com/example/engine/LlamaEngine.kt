package com.example.engine

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.nehuatl.llamacpp.LlamaHelper
import java.io.File

interface LlamaEngine {
    suspend fun loadModel(
        modelPath: String,
        contextSize: Int,
        threads: Int,
        useMmap: Boolean
    ): Result<Unit>

    fun generateStream(
        prompt: String,
        maxTokens: Int
    ): Flow<String>

    suspend fun stopGeneration()

    suspend fun unloadModel()
}

class LlamaCppEngine(
    private val context: Context
) : LlamaEngine {

    private val engineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val eventFlow = MutableSharedFlow<LlamaHelper.LLMEvent>(
        replay = 0,
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private var helper: LlamaHelper? = null

    override suspend fun loadModel(
        modelPath: String,
        contextSize: Int,
        threads: Int,
        useMmap: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val file = File(modelPath)
        if (!file.exists() || !file.canRead()) {
            return@withContext Result.failure(IllegalStateException("Model file not found at $modelPath"))
        }
        if (file.length() < 1024L) {
            return@withContext Result.failure(IllegalStateException("Model file appears corrupted or incomplete."))
        }

        try {
            unloadModel()
            val instance = LlamaHelper(
                contentResolver = context.contentResolver,
                scope = engineScope,
                sharedFlow = eventFlow
            )
            helper = instance

            val loadDeferred = CompletableDeferred<Result<Unit>>()
            val collectorJob = engineScope.launch {
                eventFlow.collect { event ->
                    when (event) {
                        is LlamaHelper.LLMEvent.Loaded -> {
                            if (!loadDeferred.isCompleted) loadDeferred.complete(Result.success(Unit))
                        }
                        is LlamaHelper.LLMEvent.Error -> {
                            if (!loadDeferred.isCompleted) {
                                loadDeferred.complete(Result.failure(IllegalStateException(event.message)))
                            }
                        }
                        else -> Unit
                    }
                }
            }

            val fileUri = Uri.fromFile(file)
            instance.load(
                path = fileUri.toString(),
                contextLength = contextSize.coerceIn(512, 8192),
                useMmap = useMmap,
                loaded = {
                    if (!loadDeferred.isCompleted) {
                        loadDeferred.complete(Result.success(Unit))
                    }
                },
                failed = { err ->
                    if (!loadDeferred.isCompleted) {
                        loadDeferred.complete(Result.failure(IllegalStateException(err)))
                    }
                }
            )

            val result = withTimeoutOrNull(90_000L) {
                loadDeferred.await()
            } ?: Result.failure(IllegalStateException("Timed out loading model into native memory."))

            collectorJob.cancel()
            if (result.isFailure) {
                runCatching { instance.release() }
                helper = null
            }
            result
        } catch (t: Throwable) {
            runCatching { helper?.release() }
            helper = null
            Result.failure(t)
        }
    }

    override fun generateStream(
        prompt: String,
        maxTokens: Int
    ): Flow<String> = channelFlow {
        val instance = helper ?: throw IllegalStateException("No model is currently loaded.")
        val done = CompletableDeferred<Throwable?>()
        var emittedChunks = 0

        val collectorJob = launch {
            eventFlow.collect { event ->
                when (event) {
                    is LlamaHelper.LLMEvent.Ongoing -> {
                        emittedChunks++
                        trySend(event.word)
                        if (emittedChunks >= maxTokens) {
                            if (!done.isCompleted) done.complete(null)
                            runCatching { instance.abort() }
                        }
                    }
                    is LlamaHelper.LLMEvent.Done -> {
                        if (!done.isCompleted) done.complete(null)
                    }
                    is LlamaHelper.LLMEvent.Error -> {
                        if (!done.isCompleted) done.complete(IllegalStateException(event.message))
                    }
                    else -> Unit
                }
            }
        }

        launch(Dispatchers.IO) {
            try {
                instance.predict(prompt)
            } catch (t: Throwable) {
                if (!done.isCompleted) done.complete(t)
            }
        }

        try {
            val error = done.await()
            if (error != null) throw error
        } finally {
            runCatching { instance.abort() }
            collectorJob.cancel()
        }
    }

    override suspend fun stopGeneration() = withContext(Dispatchers.IO) {
        runCatching { helper?.abort() }
        Unit
    }

    override suspend fun unloadModel() = withContext(Dispatchers.IO) {
        val current = helper
        helper = null
        if (current != null) {
            runCatching { current.abort() }
            runCatching { current.release() }
        }
        Unit
    }
}
