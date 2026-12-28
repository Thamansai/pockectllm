package com.example.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ServerConfig
import com.example.data.model.ServerHostMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom

private val Context.dataStore by preferencesDataStore(name = "pocketlm_settings")

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val HOST_MODE = stringPreferencesKey("host_mode")
        val PORT = intPreferencesKey("port")
        val REQUIRE_API_KEY = booleanPreferencesKey("require_api_key")
        val API_KEY = stringPreferencesKey("api_key")
        val ENABLE_CORS = booleanPreferencesKey("enable_cors")
        val AUTO_LOAD_MODEL_ID = stringPreferencesKey("auto_load_model_id")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val DEFAULT_THREADS = intPreferencesKey("default_threads")
        val DEFAULT_CONTEXT_SIZE = intPreferencesKey("default_context_size")
        val HAPTIC_ON_COMPLETE = booleanPreferencesKey("haptic_on_complete")
    }

    val serverConfig: Flow<ServerConfig> = context.dataStore.data.map { prefs ->
        val optimalThreads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 6)
        val rawMode = prefs[Keys.HOST_MODE]
        val hostMode = runCatching {
            if (rawMode != null) ServerHostMode.valueOf(rawMode) else ServerHostMode.LAN
        }.getOrDefault(ServerHostMode.LAN)

        ServerConfig(
            hostMode = hostMode,
            port = (prefs[Keys.PORT] ?: 1234).coerceIn(1024, 65535),
            requireApiKey = prefs[Keys.REQUIRE_API_KEY] ?: false,
            apiKey = prefs[Keys.API_KEY] ?: "",
            enableCors = prefs[Keys.ENABLE_CORS] ?: true,
            autoLoadModelId = prefs[Keys.AUTO_LOAD_MODEL_ID]?.ifBlank { null },
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            defaultThreads = (prefs[Keys.DEFAULT_THREADS] ?: optimalThreads).coerceIn(1, 12),
            defaultContextSize = (prefs[Keys.DEFAULT_CONTEXT_SIZE] ?: 2048).coerceIn(512, 8192),
            hapticOnComplete = prefs[Keys.HAPTIC_ON_COMPLETE] ?: true
        )
    }

    suspend fun currentConfig(): ServerConfig = serverConfig.first()

    suspend fun updateHostMode(mode: ServerHostMode) {
        context.dataStore.edit { it[Keys.HOST_MODE] = mode.name }
    }

    suspend fun updatePort(port: Int) {
        context.dataStore.edit { it[Keys.PORT] = port.coerceIn(1024, 65535) }
    }

    suspend fun updateRequireApiKey(required: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REQUIRE_API_KEY] = required
            if (required && prefs[Keys.API_KEY].isNullOrBlank()) {
                prefs[Keys.API_KEY] = generateApiKey()
            }
        }
    }

    suspend fun regenerateApiKey(): String {
        val newKey = generateApiKey()
        context.dataStore.edit { it[Keys.API_KEY] = newKey }
        return newKey
    }

    suspend fun updateEnableCors(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ENABLE_CORS] = enabled }
    }

    suspend fun updateAutoLoadModelId(modelId: String?) {
        context.dataStore.edit { it[Keys.AUTO_LOAD_MODEL_ID] = modelId ?: "" }
    }

    suspend fun updateKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun updateDefaultThreads(threads: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_THREADS] = threads.coerceIn(1, 12) }
    }

    suspend fun updateDefaultContextSize(ctx: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_CONTEXT_SIZE] = ctx.coerceIn(512, 8192) }
    }

    suspend fun updateHapticOnComplete(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTIC_ON_COMPLETE] = enabled }
    }

    companion object {
        private const val KEY_CHARS = "abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val random = SecureRandom()

        fun generateApiKey(): String {
            val suffix = buildString(24) {
                repeat(24) {
                    append(KEY_CHARS[random.nextInt(KEY_CHARS.length)])
                }
            }
            return "plm-$suffix"
        }
    }
}
