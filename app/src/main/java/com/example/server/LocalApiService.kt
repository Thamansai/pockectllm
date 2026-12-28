package com.example.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.PocketLmApplication
import com.example.R
import com.example.data.model.ServerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LocalServerStatus(
    val isRunning: Boolean = false,
    val bindHost: String = "0.0.0.0",
    val displayUrl: String = "http://127.0.0.1:1234/v1",
    val port: Int = 1234,
    val startedAtMs: Long? = null,
    val requestCount: Int = 0,
    val errorMessage: String? = null
)

class LocalApiService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var httpServer: OpenAiHttpServer? = null
    @Volatile
    private var latestConfig: ServerConfig = ServerConfig()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopHttpServer()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> startHttpServer()
        }
        return START_STICKY
    }

    private fun startHttpServer() {
        val app = application as PocketLmApplication
        val container = app.container

        serviceScope.launch {
            latestConfig = container.preferencesRepository.currentConfig()
            val config = latestConfig
            val lanIp = container.deviceSpecsProvider.resolveLocalIpv4()
            val bindHost = config.bindHost()
            val displayUrl = config.displayBaseUrl(lanIp)

            startForegroundNotification(displayUrl)

            try {
                httpServer?.stop()
                val server = OpenAiHttpServer(
                    hostname = bindHost,
                    port = config.port,
                    configProvider = { latestConfig },
                    runtimeManager = container.runtimeManager,
                    modelDao = container.database.localModelDao(),
                    serverLogDao = container.database.serverLogDao(),
                    onRequestLogged = {
                        _serverStatus.value = _serverStatus.value.copy(
                            requestCount = _serverStatus.value.requestCount + 1
                        )
                    }
                )
                server.start(15_000, false)
                httpServer = server
                _serverStatus.value = LocalServerStatus(
                    isRunning = true,
                    bindHost = bindHost,
                    displayUrl = displayUrl,
                    port = config.port,
                    startedAtMs = System.currentTimeMillis(),
                    requestCount = _serverStatus.value.requestCount,
                    errorMessage = null
                )

                // Observe live config changes for auth/CORS toggles without restart
                container.preferencesRepository.serverConfig.collect { updated ->
                    latestConfig = updated
                }
            } catch (t: Throwable) {
                _serverStatus.value = LocalServerStatus(
                    isRunning = false,
                    bindHost = bindHost,
                    displayUrl = displayUrl,
                    port = config.port,
                    startedAtMs = null,
                    errorMessage = t.message ?: "Failed to bind port ${config.port}"
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun stopHttpServer() {
        runCatching { httpServer?.stop() }
        httpServer = null
        _serverStatus.value = _serverStatus.value.copy(
            isRunning = false,
            startedAtMs = null,
            errorMessage = null
        )
    }

    private fun startForegroundNotification(url: String) {
        val notification = buildNotification(url)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(url: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, LocalApiService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_server_title))
            .setContentText("Listening at $url")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notification_server_stop), stopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_server_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_server_desc)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        stopHttpServer()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "pocketlm_server_channel"
        const val NOTIFICATION_ID = 1234
        const val ACTION_START = "com.example.server.ACTION_START"
        const val ACTION_STOP = "com.example.server.ACTION_STOP"

        private val _serverStatus = MutableStateFlow(LocalServerStatus())
        val serverStatus: StateFlow<LocalServerStatus> = _serverStatus.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, LocalApiService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, LocalApiService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
