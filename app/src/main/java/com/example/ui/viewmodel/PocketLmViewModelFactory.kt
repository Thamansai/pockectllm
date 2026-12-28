package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.AppContainer

class PocketLmViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(ChatViewModel::class.java) -> {
                ChatViewModel(
                    chatRepository = container.chatRepository,
                    modelRepository = container.modelRepository,
                    runtimeManager = container.runtimeManager,
                    preferencesRepository = container.preferencesRepository,
                    deviceSpecsProvider = container.deviceSpecsProvider
                ) as T
            }
            modelClass.isAssignableFrom(ModelsViewModel::class.java) -> {
                ModelsViewModel(
                    modelRepository = container.modelRepository,
                    runtimeManager = container.runtimeManager,
                    preferencesRepository = container.preferencesRepository,
                    deviceSpecsProvider = container.deviceSpecsProvider
                ) as T
            }
            modelClass.isAssignableFrom(ServerViewModel::class.java) -> {
                ServerViewModel(
                    preferencesRepository = container.preferencesRepository,
                    runtimeManager = container.runtimeManager,
                    deviceSpecsProvider = container.deviceSpecsProvider,
                    serverLogDao = container.database.serverLogDao(),
                    okHttpClient = container.okHttpClient
                ) as T
            }
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> {
                SettingsViewModel(
                    preferencesRepository = container.preferencesRepository,
                    modelRepository = container.modelRepository,
                    deviceSpecsProvider = container.deviceSpecsProvider,
                    runtimeManager = container.runtimeManager
                ) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
