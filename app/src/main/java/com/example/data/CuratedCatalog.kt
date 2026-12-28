package com.example.data

import com.example.data.db.LocalModelEntity
import com.example.data.db.PromptPresetEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.ModelSource
import com.example.data.model.estimateRuntimeRamBytes

object CuratedCatalog {
    fun starterModels(): List<LocalModelEntity> = listOf(
        LocalModelEntity(
            id = "curated_smollm2_360m",
            name = "SmolLM2 360M Instruct",
            description = "Ultra-light mobile starter. Fast token speed on virtually any Android phone.",
            repoId = "bartowski/SmolLM2-360M-Instruct-GGUF",
            filename = "SmolLM2-360M-Instruct-Q4_K_M.gguf",
            downloadUrl = "https://huggingface.co/bartowski/SmolLM2-360M-Instruct-GGUF/resolve/main/SmolLM2-360M-Instruct-Q4_K_M.gguf",
            quantization = "Q4_K_M",
            parameterLabel = "360M",
            fileSizeBytes = 271_000_000L,
            estimatedRamBytes = estimateRuntimeRamBytes(271_000_000L, 2048),
            contextLength = 8192,
            architecture = "llama",
            source = ModelSource.CURATED,
            downloadStatus = DownloadStatus.AVAILABLE
        ),
        LocalModelEntity(
            id = "curated_qwen25_05b",
            name = "Qwen2.5 0.5B Instruct",
            description = "Compact multilingual assistant with strong instruction following and JSON formatting.",
            repoId = "Qwen/Qwen2.5-0.5B-Instruct-GGUF",
            filename = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
            quantization = "Q4_K_M",
            parameterLabel = "0.5B",
            fileSizeBytes = 491_000_000L,
            estimatedRamBytes = estimateRuntimeRamBytes(491_000_000L, 2048),
            contextLength = 32768,
            architecture = "qwen2",
            source = ModelSource.CURATED,
            downloadStatus = DownloadStatus.AVAILABLE
        ),
        LocalModelEntity(
            id = "curated_gemma3_1b",
            name = "Gemma 3 1B IT",
            description = "Google's compact on-device instruction model tuned for mobile efficiency.",
            repoId = "bartowski/google_gemma-3-1b-it-GGUF",
            filename = "google_gemma-3-1b-it-Q4_K_M.gguf",
            downloadUrl = "https://huggingface.co/bartowski/google_gemma-3-1b-it-GGUF/resolve/main/google_gemma-3-1b-it-Q4_K_M.gguf",
            quantization = "Q4_K_M",
            parameterLabel = "1B",
            fileSizeBytes = 806_000_000L,
            estimatedRamBytes = estimateRuntimeRamBytes(806_000_000L, 2048),
            contextLength = 32768,
            architecture = "gemma3",
            source = ModelSource.CURATED,
            downloadStatus = DownloadStatus.AVAILABLE
        ),
        LocalModelEntity(
            id = "curated_llama32_1b",
            name = "Llama 3.2 1B Instruct",
            description = "Reliable everyday dialogue, summarization, and rewriting in a tight RAM footprint.",
            repoId = "bartowski/Llama-3.2-1B-Instruct-GGUF",
            filename = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            downloadUrl = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
            quantization = "Q4_K_M",
            parameterLabel = "1B",
            fileSizeBytes = 808_000_000L,
            estimatedRamBytes = estimateRuntimeRamBytes(808_000_000L, 2048),
            contextLength = 131072,
            architecture = "llama",
            source = ModelSource.CURATED,
            downloadStatus = DownloadStatus.AVAILABLE
        ),
        LocalModelEntity(
            id = "curated_qwen25_15b",
            name = "Qwen2.5 1.5B Instruct",
            description = "High-punch 1.5B generalist ideal for 6 GB+ RAM devices and local API serving.",
            repoId = "Qwen/Qwen2.5-1.5B-Instruct-GGUF",
            filename = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
            quantization = "Q4_K_M",
            parameterLabel = "1.5B",
            fileSizeBytes = 1_120_000_000L,
            estimatedRamBytes = estimateRuntimeRamBytes(1_120_000_000L, 2048),
            contextLength = 32768,
            architecture = "qwen2",
            source = ModelSource.CURATED,
            downloadStatus = DownloadStatus.AVAILABLE
        ),
        LocalModelEntity(
            id = "curated_qwen25_coder_15b",
            name = "Qwen2.5 Coder 1.5B",
            description = "Specialized local coding assistant for Kotlin, Python, JS, and shell snippets.",
            repoId = "Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF",
            filename = "qwen2.5-coder-1.5b-instruct-q4_k_m.gguf",
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF/resolve/main/qwen2.5-coder-1.5b-instruct-q4_k_m.gguf",
            quantization = "Q4_K_M",
            parameterLabel = "1.5B",
            fileSizeBytes = 1_120_000_000L,
            estimatedRamBytes = estimateRuntimeRamBytes(1_120_000_000L, 2048),
            contextLength = 32768,
            architecture = "qwen2",
            source = ModelSource.CURATED,
            downloadStatus = DownloadStatus.AVAILABLE
        ),
        LocalModelEntity(
            id = "curated_deepseek_r1_15b",
            name = "DeepSeek R1 Distill 1.5B",
            description = "Compact reasoning model that emits collapsible <think> chains before answering.",
            repoId = "bartowski/DeepSeek-R1-Distill-Qwen-1.5B-GGUF",
            filename = "DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf",
            downloadUrl = "https://huggingface.co/bartowski/DeepSeek-R1-Distill-Qwen-1.5B-GGUF/resolve/main/DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf",
            quantization = "Q4_K_M",
            parameterLabel = "1.5B",
            fileSizeBytes = 1_120_000_000L,
            estimatedRamBytes = estimateRuntimeRamBytes(1_120_000_000L, 2048),
            contextLength = 131072,
            architecture = "qwen2",
            source = ModelSource.CURATED,
            downloadStatus = DownloadStatus.AVAILABLE
        ),
        LocalModelEntity(
            id = "curated_smollm2_17b",
            name = "SmolLM2 1.7B Instruct",
            description = "Well-rounded offline writer and summarizer tuned for low-latency mobile CPUs.",
            repoId = "bartowski/SmolLM2-1.7B-Instruct-GGUF",
            filename = "SmolLM2-1.7B-Instruct-Q4_K_M.gguf",
            downloadUrl = "https://huggingface.co/bartowski/SmolLM2-1.7B-Instruct-GGUF/resolve/main/SmolLM2-1.7B-Instruct-Q4_K_M.gguf",
            quantization = "Q4_K_M",
            parameterLabel = "1.7B",
            fileSizeBytes = 1_060_000_000L,
            estimatedRamBytes = estimateRuntimeRamBytes(1_060_000_000L, 2048),
            contextLength = 8192,
            architecture = "llama",
            source = ModelSource.CURATED,
            downloadStatus = DownloadStatus.AVAILABLE
        )
    )

    fun starterPresets(): List<PromptPresetEntity> = listOf(
        PromptPresetEntity(
            id = "preset_general",
            name = "General",
            description = "Balanced offline assistant",
            systemPrompt = "You are a helpful, concise, privacy-first AI assistant running completely offline on the user's phone.",
            temperature = 0.7f,
            topP = 0.9f,
            isBuiltIn = true
        ),
        PromptPresetEntity(
            id = "preset_coding",
            name = "Coding",
            description = "Precise code & debugging",
            systemPrompt = "You are an expert software engineer. Provide clean, minimal, working code blocks with brief technical explanations.",
            temperature = 0.2f,
            topP = 0.85f,
            isBuiltIn = true
        ),
        PromptPresetEntity(
            id = "preset_concise",
            name = "Concise",
            description = "Short, direct answers",
            systemPrompt = "Respond directly and concisely in 2-4 crisp bullet points or sentences. No filler or preamble.",
            temperature = 0.4f,
            topP = 0.85f,
            isBuiltIn = true
        ),
        PromptPresetEntity(
            id = "preset_json",
            name = "JSON",
            description = "Structured machine output",
            systemPrompt = "Always respond with valid, strictly formatted JSON only. Do not include markdown fences or commentary.",
            temperature = 0.1f,
            topP = 0.75f,
            isBuiltIn = true
        )
    )
}
