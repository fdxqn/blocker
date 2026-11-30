/*
 * Copyright 2026 Blocker
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.merxury.blocker.core.ai.network

import com.merxury.blocker.core.ai.model.AiProviderConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** The model list every OpenAI-compatible service exposes on `GET {baseUrl}/models`. */
@Serializable
private data class ModelListResponse(
    val data: List<ModelItem> = emptyList(),
)

@Serializable
private data class ModelItem(
    val id: String = "",
)

/**
 * Reads the models the endpoint offers, so the user picks from what the key can actually call
 * instead of typing a model name from memory.
 */
@Singleton
class ModelCatalogClient @Inject constructor(
    private val client: OkHttpClient,
) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun listModels(config: AiProviderConfig): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = config.baseUrl.trimEnd('/') + "/models"
            val request = Request.Builder()
                .url(url)
                .get()
                .apply {
                    if (config.apiKey.isNotBlank()) {
                        addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
                    }
                }
                .build()

            val httpClient = client.newBuilder()
                .callTimeout(config.timeoutSeconds, TimeUnit.SECONDS)
                .build()

            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("获取模型列表失败 (${response.code})：${body.take(160)}")
                }
                json.decodeFromString<ModelListResponse>(body)
                    .data
                    .map { it.id }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
            }
        }
    }
}
