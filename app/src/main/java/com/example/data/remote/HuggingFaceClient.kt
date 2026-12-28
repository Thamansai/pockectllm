package com.example.data.remote

import com.example.data.model.HfModelSummary
import com.example.data.model.HfRepoFile
import com.example.data.model.extractQuantizationTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException

class HuggingFaceClient(
    private val okHttpClient: OkHttpClient
) {
    suspend fun searchGgufModels(query: String, limit: Int = 20): Result<List<HfModelSummary>> =
        withContext(Dispatchers.IO) {
            try {
                val urlBuilder = "https://huggingface.co/api/models".toHttpUrl().newBuilder()
                    .addQueryParameter("filter", "gguf")
                    .addQueryParameter("sort", "downloads")
                    .addQueryParameter("direction", "-1")
                    .addQueryParameter("limit", limit.toString())

                val trimmed = query.trim()
                if (trimmed.isNotEmpty()) {
                    urlBuilder.addQueryParameter("search", trimmed)
                }

                val request = Request.Builder()
                    .url(urlBuilder.build())
                    .header("Accept", "application/json")
                    .header("User-Agent", "PocketLM-Android/1.0")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IOException("Hugging Face API returned HTTP ${response.code}")
                        )
                    }
                    val body = response.body?.string().orEmpty()
                    val json = JSONArray(body)
                    val results = buildList {
                        for (i in 0 until json.length()) {
                            val obj = json.optJSONObject(i) ?: continue
                            val id = obj.optString("id")
                            if (id.isBlank()) continue
                            val parts = id.split("/")
                            val author = parts.getOrNull(0) ?: "community"
                            val modelName = parts.getOrNull(1) ?: id
                            val tagsArr = obj.optJSONArray("tags")
                            val tags = buildList {
                                if (tagsArr != null) {
                                    for (t in 0 until minOf(tagsArr.length(), 6)) {
                                        val tag = tagsArr.optString(t)
                                        if (tag.isNotBlank() && !tag.startsWith("base_model:")) {
                                            add(tag)
                                        }
                                    }
                                }
                            }
                            add(
                                HfModelSummary(
                                    repoId = id,
                                    author = author,
                                    modelName = modelName,
                                    downloads = obj.optLong("downloads", 0L),
                                    likes = obj.optLong("likes", 0L),
                                    tags = tags,
                                    lastModified = obj.optString("lastModified", "")
                                )
                            )
                        }
                    }
                    Result.success(results)
                }
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    suspend fun listGgufFiles(repoId: String): Result<List<HfRepoFile>> =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://huggingface.co/api/models/$repoId/tree/main"
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("User-Agent", "PocketLM-Android/1.0")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IOException("Could not list repository files (HTTP ${response.code})")
                        )
                    }
                    val body = response.body?.string().orEmpty()
                    val json = JSONArray(body)
                    val files = buildList {
                        for (i in 0 until json.length()) {
                            val obj = json.optJSONObject(i) ?: continue
                            val path = obj.optString("path")
                            if (!path.endsWith(".gguf", ignoreCase = true)) continue
                            if (path.contains("mmproj", ignoreCase = true)) continue
                            val lfsSize = obj.optJSONObject("lfs")?.optLong("size", 0L) ?: 0L
                            val rawSize = obj.optLong("size", 0L)
                            val size = if (lfsSize > 0L) lfsSize else rawSize
                            val encodedPath = path.split("/").joinToString("/") { it }
                            add(
                                HfRepoFile(
                                    repoId = repoId,
                                    filename = path,
                                    sizeBytes = size,
                                    quantization = extractQuantizationTag(path),
                                    downloadUrl = "https://huggingface.co/$repoId/resolve/main/$encodedPath"
                                )
                            )
                        }
                    }.sortedBy { it.sizeBytes }
                    Result.success(files)
                }
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
}
