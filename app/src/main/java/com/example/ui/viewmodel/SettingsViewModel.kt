package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.device.DeviceSpecsProvider
import com.example.data.model.DeviceCapabilities
import com.example.data.model.ServerConfig
import com.example.data.prefs.PreferencesRepository
import com.example.data.repository.ModelRepository
import com.example.engine.ModelRuntimeManager
import com.example.engine.RuntimeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val modelRepository: ModelRepository,
    private val deviceSpecsProvider: DeviceSpecsProvider,
    private val runtimeManager: ModelRuntimeManager
) : ViewModel() {

    val config: StateFlow<ServerConfig> = preferencesRepository.serverConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ServerConfig())

    val runtimeState: StateFlow<RuntimeState> = runtimeManager.runtimeState

    private val _deviceCapabilities = MutableStateFlow(deviceSpecsProvider.snapshot())
    val deviceCapabilities: StateFlow<DeviceCapabilities> = _deviceCapabilities.asStateFlow()

    private val _modelsDiskBytes = MutableStateFlow(modelRepository.totalModelsDiskBytes())
    val modelsDiskBytes: StateFlow<Long> = _modelsDiskBytes.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    fun refresh() {
        _deviceCapabilities.value = deviceSpecsProvider.snapshot()
        _modelsDiskBytes.value = modelRepository.totalModelsDiskBytes()
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun updateDefaultThreads(threads: Int) {
        viewModelScope.launch {
            preferencesRepository.updateDefaultThreads(threads)
        }
    }

    fun updateDefaultContextSize(ctx: Int) {
        viewModelScope.launch {
            preferencesRepository.updateDefaultContextSize(ctx)
        }
    }

    fun updateKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateKeepScreenOn(enabled)
        }
    }

    fun updateHapticOnComplete(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.updateHapticOnComplete(enabled)
        }
    }

    fun clearPartialDownloads() {
        viewModelScope.launch {
            val count = modelRepository.clearPartialDownloads()
            refresh()
            _toastMessage.value = if (count > 0) "Removed $count partial file(s)" else "No partial downloads found"
        }
    }

    fun unloadModel() {
        viewModelScope.launch {
            runtimeManager.unloadModel()
            refresh()
            _toastMessage.value = "Released model memory"
        }
    }
}
