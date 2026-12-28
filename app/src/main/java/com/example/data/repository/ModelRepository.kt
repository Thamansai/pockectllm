package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.CuratedCatalog
import com.example.data.db.LocalModelDao
import com.example.data.db.LocalModelEntity
import com.example.data.db.PresetDao
import com.example.data.model.DownloadProgress
import com.example.data.model.DownloadStatus
import com.example.data.model.HfModelSummary
import com.example.data.model.HfRepoFile
import com.example.data.model.ModelSource
import com.example.data.model.estimateRuntimeRamBytes
import com.example.data.model.extractQuantizationTag
import com.example.data.remote.HuggingFaceClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.UUID

class ModelRepository(
    private val context: Context,
    private val modelDao: LocalModelDao,
    private val presetDao: PresetDao,
    private val hfClient: HuggingFaceClient,
    private val okHttpClient: OkHttpClient
) {
    private val downloadScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val activeJobs = mutableMapOf<String, Job>()

    private val _downloads = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadProgress>> = _downloads.asStateFlow()

    val modelsDir: File by lazy {
        File(context.filesDir, "models").apply { mkdirs() }
    }

    fun observeAllModels(): Flow<List<LocalModelEntity>> = modelDao.observeAllModels()
    fun observeReadyModels(): Flow<List<LocalModelEntity>> = modelDao.observeReadyModels()
    fun observePresets() = presetDao.observePresets()

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        modelDao.insertAllIgnore(CuratedCatalog.starterModels())
        presetDao.insertAllIgnore(CuratedCatalog.starterPresets())
    }

    suspend fun searchHuggingFace(query: String): Result<List<HfModelSummary>> =
        hfClient.searchGgufModels(query)

    suspend fun listRepoFiles(repoId: String): Result<List<HfRepoFile>> =
        hfClient.listGgufFiles(repoId)

    suspend fun queueHuggingFaceDownload(repoId: String, file: HfRepoFile): LocalModelEntity {
        val modelId = "hf_${repoId.replace("/", "_")}_${file.filename.replace("/", "_")}"
        val existing = modelDao.getModelById(modelId)
        val displayName = repoId.substringAfter("/").replace("-GGUF", "", ignoreCase = true)
            .replace("_", " ")
        val entity = existing ?: LocalModelEntity(
            id = modelId,
            name = "$displayName (${file.quantization})",
            description = "Downloaded from Hugging Face ($repoId)",
            repoId = repoId,
            filename = file.filename,
            downloadUrl = file.downloadUrl,
            quantization = file.quantization,
            parameterLabel = inferParameterLabel(repoId),
            fileSizeBytes = file.sizeBytes,
            estimatedRamBytes = estimateRuntimeRamBytes(file.sizeBytes, 2048),
            contextLength = 4096,
            architecture = inferArchitecture(repoId),
            source = ModelSource.HUGGING_FACE,
            downloadStatus = DownloadStatus.AVAILABLE
        )
        modelDao.upsert(entity)
        startDownload(entity)
        return entity
    }

    fun startDownload(model: LocalModelEntity) {
        if (activeJobs[model.id]?.isActive == true) return
        val job = downloadScope.launch {
            performResumableDownload(model)
        }
        activeJobs[model.id] = job
    }

    fun cancelDownload(modelId: String) {
        activeJobs[modelId]?.cancel()
        activeJobs.remove(modelId)
        downloadScope.launch {
            val partFile = File(modelsDir, "$modelId.gguf.part")
            val bytes = if (partFile.exists()) partFile.length() else 0L
            modelDao.updateDownloadState(
                id = modelId,
                status = if (bytes > 0L) DownloadStatus.PAUSED else DownloadStatus.AVAILABLE,
                downloadedBytes = bytes,
                localPath = null
            )
            _downloads.update { current -> current - modelId }
        }
    }

    suspend fun deleteModel(model: LocalModelEntity) = withContext(Dispatchers.IO) {
        activeJobs[model.id]?.cancel()
        activeJobs.remove(model.id)
        model.localPath?.let { path -> runCatching { File(path).delete() } }
        File(modelsDir, "${model.id}.gguf").delete()
        File(modelsDir, "${model.id}.gguf.part").delete()
        _downloads.update { it - model.id }

        if (model.source == ModelSource.CURATED) {
            modelDao.updateDownloadState(model.id, DownloadStatus.AVAILABLE, 0L, null)
        } else {
            modelDao.deleteById(model.id)
        }
    }

    suspend fun clearPartialDownloads(): Int = withContext(Dispatchers.IO) {
        val parts = modelsDir.listFiles { f -> f.name.endsWith(".part") } ?: emptyArray()
        var removed = 0
        for (part in parts) {
            if (part.delete()) removed++
        }
        removed
    }

    fun totalModelsDiskBytes(): Long {
        return modelsDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    suspend fun importLocalGguf(uri: Uri, onProgress: (Float) -> Unit): Result<LocalModelEntity> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val displayName = queryDisplayName(uri) ?: "imported_model.gguf"
                if (!displayName.endsWith(".gguf", ignoreCase = true)) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Please select a valid .gguf model file.")
                    )
                }
                val expectedSize = queryFileSize(uri)
                val modelId = "import_${UUID.randomUUID().toString().take(8)}"
                val destFile = File(modelsDir, "$modelId.gguf")

                resolver.openInputStream(uri)?.use { input ->
                    // Validate 4-byte GGUF magic header: 'G' 'G' 'U' 'F'
                    val magic = ByteArray(4)
                    val readMagic = input.read(magic)
                    if (readMagic != 4 || String(magic, Charsets.US_ASCII) != "GGUF") {
                        return@withContext Result.failure(
                            IllegalArgumentException("File header is not a valid GGUF binary (missing GGUF magic bytes).")
                        )
                    }

                    FileOutputStream(destFile).use { output ->
                        output.write(magic)
                        val buffer = ByteArray(1024 * 64)
                        var copied = 4L
                        var n = input.read(buffer)
                        while (n >= 0) {
                            output.write(buffer, 0, n)
                            copied += n
                            if (expectedSize > 0L) {
                                onProgress((copied.toFloat() / expectedSize.toFloat()).coerceIn(0f, 1f))
                            }
                            n = input.read(buffer)
                        }
                        output.flush()
                    }
                } ?: return@withContext Result.failure(IOException("Unable to open selected file."))

                val size = destFile.length()
                val quant = extractQuantizationTag(displayName)
                val cleanName = displayName.removeSuffix(".gguf").removeSuffix(".GGUF")
                    .replace("_", " ").replace("-", " ").trim()
                val entity = LocalModelEntity(
                    id = modelId,
                    name = cleanName.ifBlank { "Imported Model" },
                    description = "Imported from device storage ($displayName)",
                    repoId = "local/import",
                    filename = displayName,
                    downloadUrl = "",
                    quantization = quant,
                    parameterLabel = inferParameterLabel(displayName),
                    fileSizeBytes = size,
                    estimatedRamBytes = estimateRuntimeRamBytes(size, 2048),
                    contextLength = 4096,
                    architecture = inferArchitecture(displayName),
                    source = ModelSource.IMPORTED,
                    localPath = destFile.absolutePath,
                    downloadStatus = DownloadStatus.READY,
                    downloadedBytes = size
                )
                modelDao.upsert(entity)
                Result.success(entity)
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    private suspend fun performResumableDownload(model: LocalModelEntity) {
        val partFile = File(modelsDir, "${model.id}.gguf.part")
        val finalFile = File(modelsDir, "${model.id}.gguf")

        var downloadUrl = model.downloadUrl
        var expectedSize = model.fileSizeBytes
        var filename = model.filename

        try {
            // Dynamically verify curated filename against live HF tree if direct URL is stale
            if (model.source == ModelSource.CURATED && !partFile.exists()) {
                val liveFiles = hfClient.listGgufFiles(model.repoId).getOrNull()
                if (!liveFiles.isNullOrEmpty()) {
                    val matched = liveFiles.firstOrNull { it.filename.equals(model.filename, ignoreCase = true) }
                        ?: liveFiles.firstOrNull { it.quantization.equals(model.quantization, ignoreCase = true) }
                        ?: liveFiles.firstOrNull { it.quantization.contains("Q4_K", ignoreCase = true) }
                    if (matched != null) {
                        downloadUrl = matched.downloadUrl
                        filename = matched.filename
                        if (matched.sizeBytes > 0L) {
                            expectedSize = matched.sizeBytes
                        }
                        modelDao.updateRemoteFileInfo(
                            id = model.id,
                            filename = filename,
                            downloadUrl = downloadUrl,
                            fileSizeBytes = expectedSize,
                            estimatedRamBytes = estimateRuntimeRamBytes(expectedSize, 2048)
                        )
                    }
                }
            }

            var existingBytes = if (partFile.exists()) partFile.length() else 0L
            modelDao.updateDownloadState(model.id, DownloadStatus.DOWNLOADING, existingBytes, null)
            emitProgress(model.id, existingBytes, expectedSize, 0L, DownloadStatus.DOWNLOADING)

            val requestBuilder = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "PocketLM-Android/1.0")
            if (existingBytes > 0L) {
                requestBuilder.header("Range", "bytes=$existingBytes-")
            }

            okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (response.code == 416) {
                    // Range already complete
                    if (partFile.exists()) partFile.renameTo(finalFile)
                    finalizeDownload(model.id, finalFile)
                    return
                }
                if (!response.isSuccessful && response.code != 206) {
                    throw IOException("Download failed (HTTP ${response.code})")
                }
                val isResumed = response.code == 206
                if (!isResumed && existingBytes > 0L) {
                    existingBytes = 0L
                    partFile.delete()
                }
                val body = response.body ?: throw IOException("Empty response body")
                val contentLength = body.contentLength()
                val totalBytes = when {
                    contentLength > 0L -> existingBytes + contentLength
                    expectedSize > 0L -> expectedSize
                    else -> 0L
                }

                RandomAccessFile(partFile, "rw").use { raf ->
                    raf.seek(existingBytes)
                    body.byteStream().use { input ->
                        val buffer = ByteArray(1024 * 64)
                        var downloaded = existingBytes
                        var lastUiTime = System.currentTimeMillis()
                        var bytesSinceLastUi = 0L

                        var read = input.read(buffer)
                        while (read >= 0) {
                            if (activeJobs[model.id]?.isCancelled == true) {
                                throw CancellationException()
                            }
                            raf.write(buffer, 0, read)
                            downloaded += read
                            bytesSinceLastUi += read

                            val now = System.currentTimeMillis()
                            val deltaMs = now - lastUiTime
                            if (deltaMs >= 350L) {
                                val bps = (bytesSinceLastUi * 1000L) / deltaMs.coerceAtLeast(1L)
                                emitProgress(model.id, downloaded, totalBytes, bps, DownloadStatus.DOWNLOADING)
                                modelDao.updateDownloadState(model.id, DownloadStatus.DOWNLOADING, downloaded, null)
                                lastUiTime = now
                                bytesSinceLastUi = 0L
                            }
                            read = input.read(buffer)
                        }
                    }
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            finalizeDownload(model.id, finalFile)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val currentBytes = if (partFile.exists()) partFile.length() else 0L
            modelDao.updateDownloadState(model.id, DownloadStatus.FAILED, currentBytes, null)
            _downloads.update { map ->
                map + (model.id to DownloadProgress(
                    modelId = model.id,
                    downloadedBytes = currentBytes,
                    totalBytes = expectedSize,
                    bytesPerSecond = 0L,
                    etaSeconds = null,
                    status = DownloadStatus.FAILED,
                    errorMessage = t.message ?: "Download failed"
                ))
            }
        } finally {
            activeJobs.remove(model.id)
        }
    }

    private suspend fun finalizeDownload(modelId: String, finalFile: File) {
        val size = finalFile.length()
        modelDao.updateDownloadState(modelId, DownloadStatus.READY, size, finalFile.absolutePath)
        _downloads.update { it - modelId }
    }

    private fun emitProgress(
        modelId: String,
        downloaded: Long,
        total: Long,
        bps: Long,
        status: DownloadStatus
    ) {
        val remaining = (total - downloaded).coerceAtLeast(0L)
        val eta = if (bps > 0L && total > 0L) remaining / bps else null
        _downloads.update { map ->
            map + (modelId to DownloadProgress(
                modelId = modelId,
                downloadedBytes = downloaded,
                totalBytes = total,
                bytesPerSecond = bps,
                etaSeconds = eta,
                status = status
            ))
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: uri.lastPathSegment
    }

    private fun queryFileSize(uri: Uri): Long {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else 0L
            } ?: 0L
    }

    private fun inferParameterLabel(text: String): String {
        val regex = Regex("""(?i)(\d+(?:\.\d+)?[BM])""")
        return regex.find(text)?.value?.uppercase() ?: "LLM"
    }

    private fun inferArchitecture(text: String): String {
        val lower = text.lowercase()
        return when {
            "gemma" in lower -> "gemma"
            "qwen" in lower -> "qwen2"
            "phi" in lower -> "phi"
            "deepseek" in lower -> "qwen2"
            else -> "llama"
        }
    }
}
