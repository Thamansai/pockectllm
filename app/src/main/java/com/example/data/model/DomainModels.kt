package com.example.data.model

import java.util.Locale
import kotlin.math.pow

enum class ModelSource {
    CURATED,
    HUGGING_FACE,
    IMPORTED
}

enum class DownloadStatus {
    AVAILABLE,
    DOWNLOADING,
    PAUSED,
    READY,
    FAILED
}

enum class FitLevel {
    OPTIMAL,
    TIGHT_FIT,
    TOO_LARGE
}

enum class ServerHostMode {
    LOCALHOST,
    LAN
}

enum class ChatTemplateStyle {
    CHATML,
    LLAMA3,
    GEMMA,
    GENERIC
}

data class DeviceCapabilities(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val totalStorageBytes: Long,
    val freeStorageBytes: Long,
    val cpuCores: Int,
    val supportedAbis: List<String>,
    val thermalStatusLabel: String,
    val deviceModel: String,
    val recommendedMaxModelBytes: Long,
    val localIpv4Address: String?
)

data class InferenceParams(
    val systemPrompt: String = "You are a helpful, concise, privacy-first AI assistant running completely offline on the user's phone.",
    val temperature: Float = 0.7f,
    val topP: Float = 0.9f,
    val topK: Int = 40,
    val repeatPenalty: Float = 1.1f,
    val maxTokens: Int = 512,
    val contextSize: Int = 2048,
    val threads: Int = 4,
    val useMmap: Boolean = true
)

data class ServerConfig(
    val hostMode: ServerHostMode = ServerHostMode.LAN,
    val port: Int = 1234,
    val requireApiKey: Boolean = false,
    val apiKey: String = "",
    val enableCors: Boolean = true,
    val autoLoadModelId: String? = null,
    val keepScreenOn: Boolean = true,
    val defaultThreads: Int = 4,
    val defaultContextSize: Int = 2048,
    val hapticOnComplete: Boolean = true
) {
    fun bindHost(): String = when (hostMode) {
        ServerHostMode.LOCALHOST -> "127.0.0.1"
        ServerHostMode.LAN -> "0.0.0.0"
    }

    fun displayBaseUrl(lanIp: String?): String {
        val host = when (hostMode) {
            ServerHostMode.LOCALHOST -> "127.0.0.1"
            ServerHostMode.LAN -> lanIp ?: "127.0.0.1"
        }
        return "http://$host:$port/v1"
    }
}

data class DownloadProgress(
    val modelId: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val bytesPerSecond: Long,
    val etaSeconds: Long?,
    val status: DownloadStatus,
    val errorMessage: String? = null
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class GenerationMetrics(
    val tokensGenerated: Int = 0,
    val tokensPerSecond: Float = 0f,
    val timeToFirstTokenMs: Long = 0L,
    val durationMs: Long = 0L
)

data class HfModelSummary(
    val repoId: String,
    val author: String,
    val modelName: String,
    val downloads: Long,
    val likes: Long,
    val tags: List<String>,
    val lastModified: String
)

data class HfRepoFile(
    val repoId: String,
    val filename: String,
    val sizeBytes: Long,
    val quantization: String,
    val downloadUrl: String
)

data class ChatTurn(
    val role: String,
    val content: String
)

fun estimateRuntimeRamBytes(fileSizeBytes: Long, contextSize: Int = 2048): Long {
    // Model weights + mmap/compute overhead (~1.25x) + KV cache estimate
    val kvEstimateBytes = contextSize.toLong() * 140_000L // ~280 MB for 2048 ctx
    return (fileSizeBytes * 1.25).toLong() + kvEstimateBytes
}

fun evaluateFit(estimatedRamBytes: Long, device: DeviceCapabilities): FitLevel {
    val total = device.totalRamBytes.coerceAtLeast(1L)
    val safeCeiling = (total * 0.55).toLong()
    val hardCeiling = (total * 0.72).toLong()
    return when {
        estimatedRamBytes <= safeCeiling -> FitLevel.OPTIMAL
        estimatedRamBytes <= hardCeiling -> FitLevel.TIGHT_FIT
        else -> FitLevel.TOO_LARGE
    }
}

fun extractQuantizationTag(filename: String): String {
    val regex = Regex("""(?i)(IQ[1-4]_[A-Z0-9_]+|Q[2-8]_[A-Z0-9_]+|Q[2-8]_0|F16|BF16|F32)""")
    return regex.find(filename)?.value?.uppercase(Locale.US) ?: "GGUF"
}

fun detectTemplateStyle(modelName: String, repoId: String, architecture: String): ChatTemplateStyle {
    val key = "$modelName $repoId $architecture".lowercase(Locale.US)
    return when {
        "llama-3" in key || "llama3" in key -> ChatTemplateStyle.LLAMA3
        "gemma" in key -> ChatTemplateStyle.GEMMA
        "qwen" in key || "smollm" in key || "deepseek" in key || "phi" in key -> ChatTemplateStyle.CHATML
        else -> ChatTemplateStyle.CHATML
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
    val value = bytes / 1024.0.pow(digitGroups.toDouble())
    return if (digitGroups >= 3) {
        String.format(Locale.US, "%.2f %s", value, units[digitGroups])
    } else if (digitGroups >= 1) {
        String.format(Locale.US, "%.0f %s", value, units[digitGroups])
    } else {
        "$bytes B"
    }
}

fun formatEta(seconds: Long?): String {
    if (seconds == null || seconds < 0L) return "—"
    return when {
        seconds < 60L -> "${seconds}s"
        seconds < 3600L -> "${seconds / 60L}m ${seconds % 60L}s"
        else -> "${seconds / 3600L}h ${(seconds % 3600L) / 60L}m"
    }
}

fun formatCompactCount(count: Long): String {
    return when {
        count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
        count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000.0)
        else -> count.toString()
    }
}
