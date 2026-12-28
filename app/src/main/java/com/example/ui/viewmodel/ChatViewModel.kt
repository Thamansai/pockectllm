package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.ChatMessageEntity
import com.example.data.db.ChatSessionEntity
import com.example.data.db.LocalModelEntity
import com.example.data.db.PromptPresetEntity
import com.example.data.device.DeviceSpecsProvider
import com.example.data.model.ChatTurn
import com.example.data.model.DeviceCapabilities
import com.example.data.model.GenerationMetrics
import com.example.data.model.InferenceParams
import com.example.data.prefs.PreferencesRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.ModelRepository
import com.example.engine.ChatTemplateFormatter
import com.example.engine.GenerationActivity
import com.example.engine.ModelRuntimeManager
import com.example.engine.RuntimeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class StreamingDraft(
    val content: String = "",
    val thinkingContent: String? = null,
    val metrics: GenerationMetrics = GenerationMetrics()
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val chatRepository: ChatRepository,
    private val modelRepository: ModelRepository,
    private val runtimeManager: ModelRuntimeManager,
    private val preferencesRepository: PreferencesRepository,
    private val deviceSpecsProvider: DeviceSpecsProvider
) : ViewModel() {

    val runtimeState: StateFlow<RuntimeState> = runtimeManager.runtimeState
    val generationActivity: StateFlow<GenerationActivity> = runtimeManager.activity

    val sessions: StateFlow<List<ChatSessionEntity>> = chatRepository.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val readyModels: StateFlow<List<LocalModelEntity>> = modelRepository.observeReadyModels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val presets: StateFlow<List<PromptPresetEntity>> = modelRepository.observePresets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentSessionId = MutableStateFlow<String?>(null)
    val currentSessionId: StateFlow<String?> = _currentSessionId.asStateFlow()

    val messages: StateFlow<List<ChatMessageEntity>> = _currentSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else chatRepository.observeMessages(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _params = MutableStateFlow(InferenceParams())
    val params: StateFlow<InferenceParams> = _params.asStateFlow()

    private val _streamingDraft = MutableStateFlow<StreamingDraft?>(null)
    val streamingDraft: StateFlow<StreamingDraft?> = _streamingDraft.asStateFlow()

    private val _deviceCapabilities = MutableStateFlow(deviceSpecsProvider.snapshot())
    val deviceCapabilities: StateFlow<DeviceCapabilities> = _deviceCapabilities.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var generationJob: Job? = null

    init {
        viewModelScope.launch {
            val cfg = preferencesRepository.currentConfig()
            _params.value = _params.value.copy(
                threads = cfg.defaultThreads,
                contextSize = cfg.defaultContextSize
            )
            // Select most recent thread if available
            sessions.collect { list ->
                if (_currentSessionId.value == null && list.isNotEmpty()) {
                    selectSession(list.first().id)
                }
            }
        }
    }

    fun refreshDeviceStats() {
        _deviceCapabilities.value = deviceSpecsProvider.snapshot()
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun selectSession(sessionId: String) {
        _currentSessionId.value = sessionId
        viewModelScope.launch {
            val session = chatRepository.getSession(sessionId) ?: return@launch
            val cfg = preferencesRepository.currentConfig()
            _params.value = InferenceParams(
                systemPrompt = session.systemPrompt,
                temperature = session.temperature,
                topP = session.topP,
                topK = session.topK,
                repeatPenalty = session.repeatPenalty,
                maxTokens = session.maxTokens,
                contextSize = session.contextSize,
                threads = cfg.defaultThreads
            )
        }
    }

    fun startNewChat() {
        viewModelScope.launch {
            val loadedModel = runtimeManager.currentLoadedModel()
            val session = chatRepository.createSession(
                title = "New Chat",
                modelId = loadedModel?.id,
                params = _params.value
            )
            _currentSessionId.value = session.id
        }
    }

    fun renameSession(sessionId: String, newTitle: String) {
        viewModelScope.launch {
            chatRepository.renameSession(sessionId, newTitle)
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            chatRepository.deleteSession(sessionId)
            if (_currentSessionId.value == sessionId) {
                val next = sessions.value.firstOrNull { it.id != sessionId }
                _currentSessionId.value = next?.id
            }
        }
    }

    fun clearCurrentThread() {
        val sid = _currentSessionId.value ?: return
        viewModelScope.launch {
            chatRepository.clearMessages(sid)
            _toastMessage.value = "Thread cleared"
        }
    }

    fun updateParams(newParams: InferenceParams) {
        _params.value = newParams
        val sid = _currentSessionId.value ?: return
        viewModelScope.launch {
            val session = chatRepository.getSession(sid) ?: return@launch
            chatRepository.updateSessionParams(session, newParams)
        }
    }

    fun applyPreset(preset: PromptPresetEntity) {
        updateParams(
            _params.value.copy(
                systemPrompt = preset.systemPrompt,
                temperature = preset.temperature,
                topP = preset.topP
            )
        )
        _toastMessage.value = "Applied '${preset.name}' preset"
    }

    fun loadModelQuick(model: LocalModelEntity) {
        viewModelScope.launch {
            val p = _params.value
            val result = runtimeManager.loadModel(
                model = model,
                contextSize = p.contextSize,
                threads = p.threads,
                useMmap = p.useMmap
            )
            if (result.isSuccess) {
                preferencesRepository.updateAutoLoadModelId(model.id)
                _toastMessage.value = "Loaded ${model.name}"
            } else {
                _toastMessage.value = result.exceptionOrNull()?.message ?: "Failed to load model"
            }
            refreshDeviceStats()
        }
    }

    fun unloadModel() {
        viewModelScope.launch {
            runtimeManager.unloadModel()
            _toastMessage.value = "Model unloaded from memory"
            refreshDeviceStats()
        }
    }

    fun sendMessage(rawText: String, onCompletedHaptic: () -> Unit = {}) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        if (generationJob?.isActive == true) return

        val loaded = runtimeManager.currentLoadedModel()
        if (loaded == null) {
            _toastMessage.value = "Load a local GGUF model first from Models."
            return
        }

        generationJob = viewModelScope.launch {
            var sessionId = _currentSessionId.value
            if (sessionId == null) {
                val created = chatRepository.createSession(
                    title = text.take(40),
                    modelId = loaded.id,
                    params = _params.value
                )
                sessionId = created.id
                _currentSessionId.value = sessionId
            } else {
                val existing = chatRepository.getSession(sessionId)
                if (existing != null && existing.title == "New Chat") {
                    chatRepository.renameSession(sessionId, text.take(40))
                }
            }

            val userMsg = ChatMessageEntity(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                role = "user",
                content = text,
                createdAt = System.currentTimeMillis()
            )
            chatRepository.addMessage(userMsg)

            val history = chatRepository.getMessages(sessionId)
                .filter { !it.isError }
                .takeLast(16)
                .map { ChatTurn(it.role, it.content) }

            _streamingDraft.value = StreamingDraft()

            try {
                var finalContent = ""
                var finalThinking: String? = null
                var finalMetrics = GenerationMetrics()

                runtimeManager.streamChat(
                    turns = history,
                    params = _params.value,
                    source = GenerationActivity.ChatGenerating(sessionId)
                ).collect { chunk ->
                    val (thinking, body) = ChatTemplateFormatter.splitThinking(chunk.fullText)
                    finalContent = body
                    finalThinking = thinking
                    finalMetrics = chunk.metrics
                    _streamingDraft.value = StreamingDraft(
                        content = body,
                        thinkingContent = thinking,
                        metrics = chunk.metrics
                    )
                }

                if (finalContent.isNotBlank() || !finalThinking.isNullOrBlank()) {
                    chatRepository.addMessage(
                        ChatMessageEntity(
                            id = UUID.randomUUID().toString(),
                            sessionId = sessionId,
                            role = "assistant",
                            content = finalContent.ifBlank { finalThinking.orEmpty() },
                            thinkingContent = finalThinking,
                            tokensGenerated = finalMetrics.tokensGenerated,
                            tokensPerSecond = finalMetrics.tokensPerSecond,
                            timeToFirstTokenMs = finalMetrics.timeToFirstTokenMs,
                            durationMs = finalMetrics.durationMs,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                    val cfg = preferencesRepository.currentConfig()
                    if (cfg.hapticOnComplete) onCompletedHaptic()
                }
            } catch (_: CancellationException) {
                val draft = _streamingDraft.value
                if (draft != null && draft.content.isNotBlank()) {
                    chatRepository.addMessage(
                        ChatMessageEntity(
                            id = UUID.randomUUID().toString(),
                            sessionId = sessionId,
                            role = "assistant",
                            content = draft.content,
                            thinkingContent = draft.thinkingContent,
                            tokensGenerated = draft.metrics.tokensGenerated,
                            tokensPerSecond = draft.metrics.tokensPerSecond,
                            timeToFirstTokenMs = draft.metrics.timeToFirstTokenMs,
                            durationMs = draft.metrics.durationMs,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
            } catch (t: Throwable) {
                chatRepository.addMessage(
                    ChatMessageEntity(
                        id = UUID.randomUUID().toString(),
                        sessionId = sessionId,
                        role = "assistant",
                        content = t.message ?: "Local inference error occurred.",
                        isError = true,
                        createdAt = System.currentTimeMillis()
                    )
                )
            } finally {
                _streamingDraft.value = null
                refreshDeviceStats()
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        viewModelScope.launch {
            runtimeManager.stopActiveGeneration()
        }
    }

    suspend fun buildExportMarkdown(): String? {
        val sid = _currentSessionId.value ?: return null
        val session = chatRepository.getSession(sid) ?: return null
        val msgs = chatRepository.getMessages(sid)
        return chatRepository.exportAsMarkdown(session, msgs)
    }
}
