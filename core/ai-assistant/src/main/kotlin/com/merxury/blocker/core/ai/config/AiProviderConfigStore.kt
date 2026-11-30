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

package com.merxury.blocker.core.ai.config

import android.content.Context
import com.merxury.blocker.core.ai.model.AiProviderConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the OpenAI-compatible endpoint settings of the AI analysis in the private storage of the
 * app, so the key survives restarts but leaves with the app when it is uninstalled.
 *
 * The file lives in `filesDir` rather than `cacheDir`: the system is free to clear the cache
 * whenever storage runs low, which would silently drop a key the user has just entered.
 */
@Singleton
class AiProviderConfigStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val file: File
        get() = File(context.filesDir, FILE_NAME)

    /** The saved settings, or the defaults when nothing has been saved yet. */
    fun load(): AiProviderConfig = runCatching {
        if (file.exists()) {
            json.decodeFromString(AiProviderConfig.serializer(), file.readText())
        } else {
            AiProviderConfig()
        }
    }.getOrDefault(AiProviderConfig())

    fun save(config: AiProviderConfig) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(AiProviderConfig.serializer(), config))
        }
    }

    private companion object {
        const val FILE_NAME = "ai_provider_config.json"
    }
}
