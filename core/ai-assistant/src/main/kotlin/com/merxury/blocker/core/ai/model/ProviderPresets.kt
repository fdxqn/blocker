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

package com.merxury.blocker.core.ai.model

/**
 * 一家 OpenAI 兼容服务商。选预设即填好接口地址，用户只需要补一个 Key。
 *
 * @property style 该厂商思考参数的写法，请求层据此组装 body
 * @property defaultModel 拉取不到模型列表时的兜底值
 */
data class ProviderPreset(
    val id: String,
    val name: String,
    val baseUrl: String,
    val defaultModel: String,
    val style: ReasoningStyle,
    val keyHint: String,
    val keyOptional: Boolean = false,
)

/** 思考参数在请求体里的落点，按厂商分发。 */
enum class ReasoningStyle {
    /** `reasoning_effort: low|medium|high|none` */
    EFFORT,

    /** `thinking: {type: enabled|disabled}` + `reasoning_effort` */
    DEEPSEEK,

    /** `enable_thinking: bool` + `thinking_budget` */
    TOGGLE_BUDGET,

    /** `thinking: {type: enabled}` */
    TOGGLE,

    /** `reasoning: {effort}` */
    NESTED_EFFORT,
}

/**
 * 内置预设。接口地址以「能直接拼 `/chat/completions` 和 `/models`」为准，所以统一带上 `/v1`
 * 一类的版本段。
 */
object ProviderPresets {

    const val CUSTOM = "custom"
    const val OLLAMA = "ollama"

    val all: List<ProviderPreset> = listOf(
        ProviderPreset(
            id = "deepseek",
            name = "DeepSeek",
            baseUrl = "https://api.deepseek.com/v1",
            defaultModel = "deepseek-chat",
            style = ReasoningStyle.DEEPSEEK,
            keyHint = "platform.deepseek.com",
        ),
        ProviderPreset(
            id = "bailian",
            name = "阿里百炼",
            baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            defaultModel = "qwen-plus",
            style = ReasoningStyle.TOGGLE_BUDGET,
            keyHint = "bailian.console.aliyun.com",
        ),
        ProviderPreset(
            id = "moonshot",
            name = "Kimi",
            baseUrl = "https://api.moonshot.cn/v1",
            defaultModel = "moonshot-v1-8k",
            style = ReasoningStyle.TOGGLE,
            keyHint = "platform.moonshot.cn",
        ),
        ProviderPreset(
            id = "zhipu",
            name = "智谱 GLM",
            baseUrl = "https://open.bigmodel.cn/api/paas/v4",
            defaultModel = "glm-4-flash",
            style = ReasoningStyle.EFFORT,
            keyHint = "bigmodel.cn",
        ),
        ProviderPreset(
            id = "siliconflow",
            name = "硅基流动",
            baseUrl = "https://api.siliconflow.cn/v1",
            defaultModel = "Qwen/Qwen2.5-7B-Instruct",
            style = ReasoningStyle.TOGGLE_BUDGET,
            keyHint = "cloud.siliconflow.cn",
        ),
        ProviderPreset(
            id = "openai",
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4o-mini",
            style = ReasoningStyle.EFFORT,
            keyHint = "platform.openai.com",
        ),
        ProviderPreset(
            id = "openrouter",
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            defaultModel = "openai/gpt-4o-mini",
            style = ReasoningStyle.NESTED_EFFORT,
            keyHint = "openrouter.ai/keys",
        ),
        ProviderPreset(
            id = "xai",
            name = "xAI Grok",
            baseUrl = "https://api.x.ai/v1",
            defaultModel = "grok-2-latest",
            style = ReasoningStyle.EFFORT,
            keyHint = "console.x.ai",
        ),
        ProviderPreset(
            id = "mimo",
            name = "小米 MiMo",
            baseUrl = "https://api.xiaomimimo.com/v1",
            defaultModel = "mimo-7b-rl",
            style = ReasoningStyle.TOGGLE,
            keyHint = "xiaomimimo.com",
        ),
        ProviderPreset(
            id = "minimax",
            name = "MiniMax",
            baseUrl = "https://api.minimaxi.com/v1",
            defaultModel = "MiniMax-Text-01",
            style = ReasoningStyle.EFFORT,
            keyHint = "platform.minimaxi.com",
        ),
        ProviderPreset(
            id = "stepfun",
            name = "阶跃星辰",
            baseUrl = "https://api.stepfun.com/v1",
            defaultModel = "step-1-8k",
            style = ReasoningStyle.EFFORT,
            keyHint = "platform.stepfun.com",
        ),
        ProviderPreset(
            id = OLLAMA,
            name = "本地 Ollama",
            baseUrl = "http://127.0.0.1:11434/v1",
            defaultModel = "qwen2.5:7b",
            style = ReasoningStyle.TOGGLE,
            keyHint = "无需 Key",
            keyOptional = true,
        ),
        ProviderPreset(
            id = CUSTOM,
            name = "自定义",
            baseUrl = "",
            defaultModel = "",
            style = ReasoningStyle.EFFORT,
            keyHint = "任意 OpenAI 兼容服务",
        ),
    )

    fun byId(id: String?): ProviderPreset = all.firstOrNull { it.id == id } ?: all.last()

    /** 按接口地址反查预设，用户直接贴地址时也能对上思考参数的写法。 */
    fun byBaseUrl(baseUrl: String): ProviderPreset? {
        val host = runCatching { java.net.URI(baseUrl.trim()).host }.getOrNull() ?: return null
        return all.firstOrNull { preset ->
            preset.baseUrl.isNotBlank() &&
                runCatching { java.net.URI(preset.baseUrl).host }.getOrNull() == host
        }
    }
}
