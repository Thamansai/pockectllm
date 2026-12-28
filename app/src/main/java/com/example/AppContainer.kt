package com.example

import android.content.Context
import com.example.data.db.PocketLmDatabase
import com.example.data.device.DeviceSpecsProvider
import com.example.data.prefs.PreferencesRepository
import com.example.data.remote.HuggingFaceClient
import com.example.data.repository.ChatRepository
import com.example.data.repository.ModelRepository
import com.example.engine.LlamaCppEngine
import com.example.engine.ModelRuntimeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    val database: PocketLmDatabase = PocketLmDatabase.getInstance(appContext)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(appContext)
    val deviceSpecsProvider: DeviceSpecsProvider = DeviceSpecsProvider(appContext)

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val huggingFaceClient: HuggingFaceClient = HuggingFaceClient(okHttpClient)

    val modelRepository: ModelRepository = ModelRepository(
        context = appContext,
        modelDao = database.localModelDao(),
        presetDao = database.presetDao(),
        hfClient = huggingFaceClient,
        okHttpClient = okHttpClient
    )

    val chatRepository: ChatRepository = ChatRepository(database.chatDao())

    private val llamaEngine = LlamaCppEngine(appContext)
    val runtimeManager: ModelRuntimeManager = ModelRuntimeManager(
        engine = llamaEngine,
        modelDao = database.localModelDao()
    )

    init {
        appScope.launch {
            modelRepository.ensureSeeded()
        }
    }
}
