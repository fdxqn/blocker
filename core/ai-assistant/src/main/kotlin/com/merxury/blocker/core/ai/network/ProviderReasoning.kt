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
import com.merxury.blocker.core.ai.model.ProviderPresets
import com.merxury.blocker.core.ai.model.ReasoningLevel
import com.merxury.blocker.core.ai.model.ReasoningStyle

/**
 * Puts the chosen reasoning level into the place the selected provider reads it from.
 *
 * There is no single field for this across vendors: OpenAI and most compatible services take
 * `reasoning_effort`, DeepSeek reads a `thinking` switch and then the effort, Qwen on DashScope and
 * SiliconFlow take a boolean plus a token budget, Kimi only takes the switch, and OpenRouter nests
 * the effort under `reasoning`.
 */
internal object ProviderReasoning {

    fun apply(config: AiProviderConfig, request: ChatCompletionRequest): ChatCompletionRequest {
        val level = config.reasoning
        if (level == ReasoningLevel.DEFAULT) return request
        return when (styleOf(config)) {
            ReasoningStyle.EFFORT -> request.copy(reasoningEffort = level.wire)

            ReasoningStyle.DEEPSEEK -> request.copy(
                thinking = ThinkingSwitch(type = if (level.isEnabled) "enabled" else "disabled"),
                reasoningEffort = level.wire.takeIf { level.isEnabled },
            )

            ReasoningStyle.TOGGLE_BUDGET -> request.copy(
                enableThinking = level.isEnabled,
                thinkingBudget = level.budget,
            )

            ReasoningStyle.TOGGLE -> request.copy(
                thinking = ThinkingSwitch(type = if (level.isEnabled) "enabled" else "disabled"),
            )

            ReasoningStyle.NESTED_EFFORT -> request.copy(
                reasoning = NestedReasoning(effort = level.wire),
            )
        }
    }

    /** The preset decides the style; a hand-typed endpoint falls back to its host. */
    private fun styleOf(config: AiProviderConfig): ReasoningStyle {
        if (config.providerId != ProviderPresets.CUSTOM) {
            return ProviderPresets.byId(config.providerId).style
        }
        return ProviderPresets.byBaseUrl(config.baseUrl)?.style ?: ReasoningStyle.EFFORT
    }
}
