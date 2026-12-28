package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.LocalModelEntity
import com.example.data.device.DeviceSpecsProvider
import com.example.data.model.DeviceCapabilities
import com.example.data.model.DownloadProgress
import com.example.data.model.HfModelSummary
import com.example.data.model.HfRepoFile
import com.example.data.prefs.PreferencesRepository
import com.example.data.repository.ModelRepository
import com.example.engine.ModelRuntimeManager
import com.example.engine.RuntimeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface HfSearchState {
    data object Idle : HfSearchState
    data object Loading : HfSearchState
    data class Success(val items: List<HfModelSummary>) : HfSearchState
    data class Error(val message: String) : HfSearchState
}

sealed interface RepoFilesState {
    data object Idle : RepoFilesState
    data class Loading(val repoId: String) : RepoFilesState
    data class Success(val repoId: String, val files: List<HfRepoFile>) : RepoFilesState
    data class Error(val repoId: String, val message: String) : RepoFilesState
}

class ModelsViewModel(
    private val modelRepository: ModelRepository,
    private val runtimeManager: ModelRuntimeManager,
    private val preferencesRepository: PreferencesRepository,
    private val deviceSpecsProvider: DeviceSpecsProvider
) : ViewModel() {

    val allModels: StateFlow<List<LocalModelEntity>> = modelRepository.observeAllModels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<Map<String, DownloadProgress>> = modelRepository.downloads
    val runtimeState: StateFlow<RuntimeState> = runtimeManager.runtimeState

    private val _deviceCapabilities = MutableStateFlow(deviceSpecsProvider.snapshot())
    val deviceCapabilities: StateFlow<DeviceCapabilities> = _deviceCapabilities.asStateFlow()

    private val _hfQuery = MutableStateFlow("")
    val hfQuery: StateFlow<String> = _hfQuery.asStateFlow()

    private val _hfSearchState = MutableStateFlow<HfSearchState>(HfSearchState.Idle)
    val hfSearchState: StateFlow<HfSearchState> = _hfSearchState.asStateFlow()

    private val _repoFilesState = MutableStateFlow<RepoFilesState>(RepoFilesState.Idle)
    val repoFilesState: StateFlow<RepoFilesState> = _repoFilesState.asStateFlow()

    private val _importProgress = MutableStateFlow<Float?>(null)
    val importProgress: StateFlow<Float?> = _importProgress.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var searchJob: Job? = null

    fun refreshDeviceStats() {
        _deviceCapabilities.value = deviceSpecsProvider.snapshot()
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun updateHfQuery(query: String) {
        _hfQuery.value = query
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(400)
            runHfSearch(query)
        }
    }

    fun triggerHfSearch() {
        searchJob?.cancel()
        viewModelScope.launch {
            runHfSearch(_hfQuery.value)
        }
    }

    private suspend fun runHfSearch(query: String) {
        _hfSearchState.value = HfSearchState.Loading
        val result = modelRepository.searchHuggingFace(query)
        _hfSearchState.value = result.fold(
            onSuccess = { HfSearchState.Success(it) },
            onFailure = { HfSearchState.Error(it.message ?: "Unable to reach Hugging Face API.") }
        )
    }

    fun loadRepoFiles(repoId: String) {
        val current = _repoFilesState.value
        if (current is RepoFilesState.Success && current.repoId == repoId) {
            _repoFilesState.value = RepoFilesState.Idle
            return
        }
        viewModelScope.launch {
            _repoFilesState.value = RepoFilesState.Loading(repoId)
            val result = modelRepository.listRepoFiles(repoId)
            _repoFilesState.value = result.fold(
                onSuccess = { RepoFilesState.Success(repoId, it) },
                onFailure = { RepoFilesState.Error(repoId, it.message ?: "Failed to load files") }
            )
        }
    }

    fun dismissRepoFiles() {
        _repoFilesState.value = RepoFilesState.Idle
    }

    fun downloadCurated(model: LocalModelEntity) {
        modelRepository.startDownload(model)
        _toastMessage.value = "Downloading ${model.name}…"
    }

    fun downloadHfFile(repoId: String, file: HfRepoFile) {
        viewModelScope.launch {
            val entity = modelRepository.queueHuggingFaceDownload(repoId, file)
            _toastMessage.value = "Queued ${entity.filename}"
        }
    }

    fun cancelDownload(modelId: String) {
        modelRepository.cancelDownload(modelId)
    }

    fun deleteModel(model: LocalModelEntity) {
        viewModelScope.launch {
            val loaded = runtimeManager.currentLoadedModel()
            if (loaded?.id == model.id) {
                runtimeManager.unloadModel()
            }
            modelRepository.deleteModel(model)
            _toastMessage.value = "Removed ${model.name}"
            refreshDeviceStats()
        }
    }

    fun loadModel(model: LocalModelEntity, onLoaded: () -> Unit = {}) {
        viewModelScope.launch {
            val cfg = preferencesRepository.currentConfig()
            val result = runtimeManager.loadModel(
                model = model,
                contextSize = cfg.defaultContextSize,
                threads = cfg.defaultThreads,
                useMmap = true
            )
            if (result.isSuccess) {
                preferencesRepository.updateAutoLoadModelId(model.id)
                _toastMessage.value = "Loaded ${model.name}"
                onLoaded()
            } else {
                _toastMessage.value = result.exceptionOrNull()?.message ?: "Could not load model."
            }
            refreshDeviceStats()
        }
    }

    fun unloadModel() {
        viewModelScope.launch {
            runtimeManager.unloadModel()
            _toastMessage.value = "Model unloaded"
            refreshDeviceStats()
        }
    }

    fun importLocalFile(uri: Uri) {
        viewModelScope.launch {
            _importProgress.value = 0f
            val result = modelRepository.importLocalGguf(uri) { progress ->
                _importProgress.value = progress
            }
            _importProgress.value = null
            result.fold(
                onSuccess = { imported ->
                    _toastMessage.value = "Imported ${imported.name}"
                },
                onFailure = { err ->
                    _toastMessage.value = err.message ?: "Import failed"
                }
            )
            refreshDeviceStats()
        }
    }
}
