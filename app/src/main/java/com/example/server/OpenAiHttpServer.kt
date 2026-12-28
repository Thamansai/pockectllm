package com.example.server

import com.example.data.db.LocalModelDao
import com.example.data.db.ServerLogDao
import com.example.data.db.ServerLogEntity
import com.example.data.model.ChatTurn
import com.example.data.model.InferenceParams
import com.example.data.model.ServerConfig
import com.example.engine.GenerationActivity
import com.example.engine.ModelRuntimeManager
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID

class OpenAiHttpServer(
    hostname: String,
    port: Int,
    private val configProvider: () -> ServerConfig,
    private val runtimeManager: ModelRuntimeManager,
    private val modelDao: LocalModelDao,
    private val serverLogDao: ServerLogDao,
    private val onRequestLogged: () -> Unit = {}
) : NanoHTTPD(hostname, port) {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun serve(session: IHTTPSession): Response {
        val startMs = System.currentTimeMillis()
        val method = session.method
        val path = session.uri ?: "/"
        val clientIp = session.remoteIpAddress ?: "unknown"
        val config = configProvider()

        if (method == Method.OPTIONS) {
            val resp = newFixedLengthResponse(Response.Status.NO_CONTENT, MIME_PLAINTEXT, "")
            return applyCors(resp, config)
        }

        // Health endpoint stays open for quick probes
        if (path == "/health" && method == Method.GET) {
            val loaded = runtimeManager.currentLoadedModel()
            val body = JSONObject().apply {
                put("status", "ok")
                put("model_loaded", loaded != null)
                put("model", loaded?.id ?: JSONObject.NULL)
                put("model_name", loaded?.name ?: JSONObject.NULL)
            }
            logAsync(method.name, path, clientIp, loaded?.id, 200, false, 0, 0, System.currentTimeMillis() - startMs, null)
            return jsonResponse(Response.Status.OK, body, config)
        }

        // Optional Bearer API key authentication
        if (config.requireApiKey && config.apiKey.isNotBlank()) {
            val authHeader = session.headers["authorization"] ?: session.headers["Authorization"]
            val expected = "Bearer ${config.apiKey}"
            if (authHeader != expected) {
                logAsync(method.name, path, clientIp, null, 401, false, 0, 0, System.currentTimeMillis() - startMs, "Invalid API key")
                return errorResponse(Response.Status.UNAUTHORIZED, "Invalid or missing Bearer API key.", "invalid_api_key", config)
            }
        }

        return when {
            path == "/v1/models" && method == Method.GET -> handleListModels(clientIp, startMs, config)
            path == "/v1/chat/completions" && method == Method.POST -> handleChatCompletions(session, clientIp, startMs, config)
            path == "/v1/completions" && method == Method.POST -> handleCompletions(session, clientIp, startMs, config)
            else -> {
                logAsync(method.name, path, clientIp, null, 404, false, 0, 0, System.currentTimeMillis() - startMs, "Route not found")
                errorResponse(Response.Status.NOT_FOUND, "Unknown endpoint: $path", "not_found", config)
            }
        }
    }

    private fun handleListModels(clientIp: String, startMs: Long, config: ServerConfig): Response {
        val loaded = runtimeManager.currentLoadedModel()
        val readyModels = runBlocking(Dispatchers.IO) { modelDao.getReadyModels() }
        val dataArray = JSONArray()
        readyModels.forEach { m ->
            dataArray.put(JSONObject().apply {
                put("id", m.id)
                put("object", "model")
                put("created", m.createdAt / 1000L)
                put("owned_by", "pocketlm-local")
                put("name", m.name)
                put("quantization", m.quantization)
                put("active", m.id == loaded?.id)
            })
        }
        val body = JSONObject().apply {
            put("object", "list")
            put("data", dataArray)
        }
        logAsync("GET", "/v1/models", clientIp, loaded?.id, 200, false, 0, 0, System.currentTimeMillis() - startMs, null)
        return jsonResponse(Response.Status.OK, body, config)
    }

    private fun handleChatCompletions(
        session: IHTTPSession,
        clientIp: String,
        startMs: Long,
        config: ServerConfig
    ): Response {
        val loaded = runtimeManager.currentLoadedModel()
        if (loaded == null) {
            logAsync("POST", "/v1/chat/completions", clientIp, null, 503, false, 0, 0, System.currentTimeMillis() - startMs, "No model loaded")
            return errorResponse(Response.Status.SERVICE_UNAVAILABLE, "No GGUF model is loaded in PocketLM.", "model_not_loaded", config)
        }

        val payload = readJsonBody(session) ?: run {
            logAsync("POST", "/v1/chat/completions", clientIp, loaded.id, 400, false, 0, 0, System.currentTimeMillis() - startMs, "Invalid JSON")
            return errorResponse(Response.Status.BAD_REQUEST, "Invalid JSON request body.", "invalid_request_error", config)
        }

        val messagesArr = payload.optJSONArray("messages")
        if (messagesArr == null || messagesArr.length() == 0) {
            return errorResponse(Response.Status.BAD_REQUEST, "'messages' array is required.", "invalid_request_error", config)
        }

        var systemPrompt = ""
        val turns = mutableListOf<ChatTurn>()
        for (i in 0 until messagesArr.length()) {
            val msg = messagesArr.optJSONObject(i) ?: continue
            val role = msg.optString("role", "user")
            val content = msg.optString("content", "")
            if (role == "system" && systemPrompt.isEmpty()) {
                systemPrompt = content
            } else {
                turns.add(ChatTurn(role, content))
            }
        }

        val maxTokens = payload.optInt("max_tokens", 512).coerceIn(16, 4096)
        val temperature = payload.optDouble("temperature", 0.7).toFloat().coerceIn(0f, 2f)
        val topP = payload.optDouble("top_p", 0.9).toFloat().coerceIn(0.05f, 1f)
        val stream = payload.optBoolean("stream", false)
        val completionId = "chatcmpl-${UUID.randomUUID().toString().take(12)}"
        val createdSec = System.currentTimeMillis() / 1000L
        val approxPromptTokens = (systemPrompt.length + turns.sumOf { it.content.length }) / 4

        val params = InferenceParams(
            systemPrompt = systemPrompt,
            temperature = temperature,
            topP = topP,
            maxTokens = maxTokens,
            contextSize = config.defaultContextSize,
            threads = config.defaultThreads
        )

        if (stream) {
            val pipedIn = PipedInputStream(16 * 1024)
            val pipedOut = PipedOutputStream(pipedIn)

            scope.launch {
                var completionTokens = 0
                var errorMsg: String? = null
                try {
                    runtimeManager.streamChat(
                        turns = turns,
                        params = params,
                        source = GenerationActivity.ServerGenerating(clientIp, "/v1/chat/completions")
                    ).collect { chunk ->
                        completionTokens = chunk.metrics.tokensGenerated
                        if (chunk.delta.isNotEmpty()) {
                            val event = JSONObject().apply {
                                put("id", completionId)
                                put("object", "chat.completion.chunk")
                                put("created", createdSec)
                                put("model", loaded.id)
                                put("choices", JSONArray().put(JSONObject().apply {
                                    put("index", 0)
                                    put("delta", JSONObject().put("content", chunk.delta))
                                    put("finish_reason", JSONObject.NULL)
                                }))
                            }
                            pipedOut.write("data: $event\n\n".toByteArray(StandardCharsets.UTF_8))
                            pipedOut.flush()
                        }
                    }

                    val doneEvent = JSONObject().apply {
                        put("id", completionId)
                        put("object", "chat.completion.chunk")
                        put("created", createdSec)
                        put("model", loaded.id)
                        put("choices", JSONArray().put(JSONObject().apply {
                            put("index", 0)
                            put("delta", JSONObject())
                            put("finish_reason", "stop")
                        }))
                    }
                    pipedOut.write("data: $doneEvent\n\n".toByteArray(StandardCharsets.UTF_8))
                    pipedOut.write("data: [DONE]\n\n".toByteArray(StandardCharsets.UTF_8))
                    pipedOut.flush()
                } catch (t: Throwable) {
                    errorMsg = t.message ?: "Streaming error"
                } finally {
                    runCatching { pipedOut.close() }
                    logAsync(
                        method = "POST",
                        path = "/v1/chat/completions",
                        clientIp = clientIp,
                        modelId = loaded.id,
                        statusCode = if (errorMsg == null) 200 else 500,
                        isStreaming = true,
                        promptTokens = approxPromptTokens,
                        completionTokens = completionTokens,
                        latencyMs = System.currentTimeMillis() - startMs,
                        errorSummary = errorMsg
                    )
                }
            }

            val resp = newChunkedResponse(Response.Status.OK, "text/event-stream", pipedIn)
            resp.addHeader("Cache-Control", "no-cache")
            resp.addHeader("Connection", "keep-alive")
            return applyCors(resp, config)
        } else {
            return try {
                val finalChunk = runBlocking(Dispatchers.IO) {
                    runtimeManager.streamChat(
                        turns = turns,
                        params = params,
                        source = GenerationActivity.ServerGenerating(clientIp, "/v1/chat/completions")
                    ).last()
                }
                val body = JSONObject().apply {
                    put("id", completionId)
                    put("object", "chat.completion")
                    put("created", createdSec)
                    put("model", loaded.id)
                    put("choices", JSONArray().put(JSONObject().apply {
                        put("index", 0)
                        put("message", JSONObject().apply {
                            put("role", "assistant")
                            put("content", finalChunk.fullText)
                        })
                        put("finish_reason", "stop")
                    }))
                    put("usage", JSONObject().apply {
                        put("prompt_tokens", approxPromptTokens)
                        put("completion_tokens", finalChunk.metrics.tokensGenerated)
                        put("total_tokens", approxPromptTokens + finalChunk.metrics.tokensGenerated)
                    })
                }
                logAsync(
                    "POST", "/v1/chat/completions", clientIp, loaded.id, 200, false,
                    approxPromptTokens, finalChunk.metrics.tokensGenerated, System.currentTimeMillis() - startMs, null
                )
                jsonResponse(Response.Status.OK, body, config)
            } catch (t: Throwable) {
                logAsync("POST", "/v1/chat/completions", clientIp, loaded.id, 500, false, approxPromptTokens, 0, System.currentTimeMillis() - startMs, t.message)
                errorResponse(Response.Status.INTERNAL_ERROR, t.message ?: "Inference error", "server_error", config)
            }
        }
    }

    private fun handleCompletions(
        session: IHTTPSession,
        clientIp: String,
        startMs: Long,
        config: ServerConfig
    ): Response {
        val loaded = runtimeManager.currentLoadedModel()
            ?: return errorResponse(Response.Status.SERVICE_UNAVAILABLE, "No GGUF model loaded.", "model_not_loaded", config)

        val payload = readJsonBody(session)
            ?: return errorResponse(Response.Status.BAD_REQUEST, "Invalid JSON body.", "invalid_request_error", config)

        val prompt = payload.optString("prompt", "")
        if (prompt.isBlank()) {
            return errorResponse(Response.Status.BAD_REQUEST, "'prompt' is required.", "invalid_request_error", config)
        }
        val maxTokens = payload.optInt("max_tokens", 256).coerceIn(16, 4096)
        val stream = payload.optBoolean("stream", false)
        val completionId = "cmpl-${UUID.randomUUID().toString().take(12)}"
        val createdSec = System.currentTimeMillis() / 1000L
        val approxPromptTokens = prompt.length / 4

        if (stream) {
            val pipedIn = PipedInputStream(16 * 1024)
            val pipedOut = PipedOutputStream(pipedIn)
            scope.launch {
                var completionTokens = 0
                var errorMsg: String? = null
                try {
                    runtimeManager.streamCompletion(
                        prompt = prompt,
                        maxTokens = maxTokens,
                        source = GenerationActivity.ServerGenerating(clientIp, "/v1/completions")
                    ).collect { chunk ->
                        completionTokens = chunk.metrics.tokensGenerated
                        if (chunk.delta.isNotEmpty()) {
                            val event = JSONObject().apply {
                                put("id", completionId)
                                put("object", "text_completion")
                                put("created", createdSec)
                                put("model", loaded.id)
                                put("choices", JSONArray().put(JSONObject().apply {
                                    put("index", 0)
                                    put("text", chunk.delta)
                                    put("finish_reason", JSONObject.NULL)
                                }))
                            }
                            pipedOut.write("data: $event\n\n".toByteArray(StandardCharsets.UTF_8))
                            pipedOut.flush()
                        }
                    }
                    pipedOut.write("data: [DONE]\n\n".toByteArray(StandardCharsets.UTF_8))
                    pipedOut.flush()
                } catch (t: Throwable) {
                    errorMsg = t.message
                } finally {
                    runCatching { pipedOut.close() }
                    logAsync(
                        "POST", "/v1/completions", clientIp, loaded.id,
                        if (errorMsg == null) 200 else 500, true,
                        approxPromptTokens, completionTokens, System.currentTimeMillis() - startMs, errorMsg
                    )
                }
            }
            val resp = newChunkedResponse(Response.Status.OK, "text/event-stream", pipedIn)
            resp.addHeader("Cache-Control", "no-cache")
            return applyCors(resp, config)
        }

        return try {
            val finalChunk = runBlocking(Dispatchers.IO) {
                runtimeManager.streamCompletion(
                    prompt = prompt,
                    maxTokens = maxTokens,
                    source = GenerationActivity.ServerGenerating(clientIp, "/v1/completions")
                ).last()
            }
            val body = JSONObject().apply {
                put("id", completionId)
                put("object", "text_completion")
                put("created", createdSec)
                put("model", loaded.id)
                put("choices", JSONArray().put(JSONObject().apply {
                    put("index", 0)
                    put("text", finalChunk.fullText)
                    put("finish_reason", "stop")
                }))
                put("usage", JSONObject().apply {
                    put("prompt_tokens", approxPromptTokens)
                    put("completion_tokens", finalChunk.metrics.tokensGenerated)
                    put("total_tokens", approxPromptTokens + finalChunk.metrics.tokensGenerated)
                })
            }
            logAsync("POST", "/v1/completions", clientIp, loaded.id, 200, false, approxPromptTokens, finalChunk.metrics.tokensGenerated, System.currentTimeMillis() - startMs, null)
            jsonResponse(Response.Status.OK, body, config)
        } catch (t: Throwable) {
            logAsync("POST", "/v1/completions", clientIp, loaded.id, 500, false, approxPromptTokens, 0, System.currentTimeMillis() - startMs, t.message)
            errorResponse(Response.Status.INTERNAL_ERROR, t.message ?: "Inference error", "server_error", config)
        }
    }

    private fun readJsonBody(session: IHTTPSession): JSONObject? {
        return try {
            val files = mutableMapOf<String, String>()
            session.parseBody(files)
            val raw = files["postData"] ?: return null
            JSONObject(raw)
        } catch (_: Exception) {
            null
        }
    }

    private fun jsonResponse(status: Response.Status, body: JSONObject, config: ServerConfig): Response {
        val resp = newFixedLengthResponse(status, "application/json", body.toString())
        return applyCors(resp, config)
    }

    private fun errorResponse(status: Response.Status, message: String, code: String, config: ServerConfig): Response {
        val err = JSONObject().put("error", JSONObject().apply {
            put("message", message)
            put("type", "invalid_request_error")
            put("code", code)
        })
        return jsonResponse(status, err, config)
    }

    private fun applyCors(response: Response, config: ServerConfig): Response {
        if (config.enableCors) {
            response.addHeader("Access-Control-Allow-Origin", "*")
            response.addHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
            response.addHeader("Access-Control-Allow-Headers", "Content-Type, Authorization")
        }
        return response
    }

    private fun logAsync(
        method: String,
        path: String,
        clientIp: String,
        modelId: String?,
        statusCode: Int,
        isStreaming: Boolean,
        promptTokens: Int,
        completionTokens: Int,
        latencyMs: Long,
        errorSummary: String?
    ) {
        scope.launch {
            runCatching {
                serverLogDao.insert(
                    ServerLogEntity(
                        method = method,
                        path = path,
                        clientIp = clientIp,
                        modelId = modelId,
                        statusCode = statusCode,
                        isStreaming = isStreaming,
                        promptTokens = promptTokens,
                        completionTokens = completionTokens,
                        latencyMs = latencyMs,
                        errorSummary = errorSummary
                    )
                )
                serverLogDao.trimOldLogs()
                onRequestLogged()
            }
        }
    }
}
