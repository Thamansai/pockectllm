package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.ServerLogDao
import com.example.data.db.ServerLogEntity
import com.example.data.device.DeviceSpecsProvider
import com.example.data.model.ServerConfig
import com.example.data.model.ServerHostMode
import com.example.data.prefs.PreferencesRepository
import com.example.engine.ModelRuntimeManager
import com.example.engine.RuntimeState
import com.example.server.LocalApiService
import com.example.server.LocalServerStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class ServerViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val runtimeManager: ModelRuntimeManager,
    private val deviceSpecsProvider: DeviceSpecsProvider,
    private val serverLogDao: ServerLogDao,
    private val okHttpClient: OkHttpClient
) : ViewModel() {

    val serverConfig: StateFlow<ServerConfig> = preferencesRepository.serverConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ServerConfig())

    val serverStatus: StateFlow<LocalServerStatus> = LocalApiService.serverStatus
    val runtimeState: StateFlow<RuntimeState> = runtimeManager.runtimeState

    val logs: StateFlow<List<ServerLogEntity>> = serverLogDao.observeRecentLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _lanIp = MutableStateFlow(deviceSpecsProvider.resolveLocalIpv4())
    val lanIp: StateFlow<String?> = _lanIp.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _pingResult = MutableStateFlow<String?>(null)
    val pingResult: StateFlow<String?> = _pingResult.asStateFlow()

    fun refreshLanIp() {
        _lanIp.value = deviceSpecsProvider.resolveLocalIpv4()
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun toggleServer(context: Context) {
        if (serverStatus.value.isRunning) {
            LocalApiService.stop(context)
            _toastMessage.value = "Local API server stopped"
        } else {
            refreshLanIp()
            LocalApiService.start(context)
        }
    }

    fun setHostMode(mode: ServerHostMode) {
        viewModelScope.launch {
            preferencesRepository.updateHostMode(mode)
            if (serverStatus.value.isRunning) {
                _toastMessage.value = "Restart server to apply bind interface"
            }
        }
    }

    fun setPort(portText: String) {
        val parsed = portText.toIntOrNull()
        if (parsed == null || parsed !in 1024..65535) {
            _toastMessage.value = "Port must be between 1024 and 65535"
            return
        }
        viewModelScope.launch {
            preferencesRepository.updatePort(parsed)
            if (serverStatus.value.isRunning) {
                _toastMessage.value = "Restart server to bind port $parsed"
            } else {
                _toastMessage.value = "Port updated to $parsed"
            }
        }
    }

    fun setRequireApiKey(required: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateRequireApiKey(required)
        }
    }

    fun regenerateApiKey() {
        viewModelScope.launch {
            preferencesRepository.regenerateApiKey()
            _toastMessage.value = "Generated new Bearer API key"
        }
    }

    fun setEnableCors(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateEnableCors(enabled)
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            serverLogDao.clearAll()
            _toastMessage.value = "Request logs cleared"
        }
    }

    fun sendHealthPing() {
        val cfg = serverConfig.value
        val url = "http://127.0.0.1:${cfg.port}/health"
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val req = Request.Builder().url(url).get().build()
                    okHttpClient.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        "HTTP ${resp.code} • ${body.take(120)}"
                    }
                } catch (t: Throwable) {
                    "Offline • ${t.message ?: "Connection refused"}"
                }
            }
            _pingResult.value = result
        }
    }

    fun buildCurlSnippet(config: ServerConfig, modelId: String): String {
        val base = config.displayBaseUrl(_lanIp.value)
        val auth = if (config.requireApiKey && config.apiKey.isNotBlank()) {
            " \\\n  -H \"Authorization: Bearer ${config.apiKey}\""
        } else ""
        return """curl $base/chat/completions \
  -H "Content-Type: application/json"$auth \
  -d '{
    "model": "$modelId",
    "messages": [{"role": "user", "content": "Hello from LAN!"}],
    "stream": true
  }'"""
    }

    fun buildPythonSnippet(config: ServerConfig, modelId: String): String {
        val base = config.displayBaseUrl(_lanIp.value)
        val key = if (config.requireApiKey && config.apiKey.isNotBlank()) config.apiKey else "not-needed"
        return """from openai import OpenAI

client = OpenAI(base_url="$base", api_key="$key")
stream = client.chat.completions.create(
    model="$modelId",
    messages=[{"role": "user", "content": "Explain mmap briefly."}],
    stream=True,
)
for chunk in stream:
    print(chunk.choices[0].delta.content or "", end="")"""
    }

    fun buildJsSnippet(config: ServerConfig, modelId: String): String {
        val base = config.displayBaseUrl(_lanIp.value)
        val authHeader = if (config.requireApiKey && config.apiKey.isNotBlank()) {
            "\n    \"Authorization\": \"Bearer ${config.apiKey}\","
        } else ""
        return """const res = await fetch("$base/chat/completions", {
  method: "POST",
  headers: {
    "Content-Type": "application/json",$authHeader
  },
  body: JSON.stringify({
    model: "$modelId",
    messages: [{ role: "user", content: "Hi!" }],
    stream: false
  })
});
console.log(await res.json());"""
    }
}
