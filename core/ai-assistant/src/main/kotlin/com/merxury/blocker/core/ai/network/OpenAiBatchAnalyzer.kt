package com.merxury.blocker.core.ai.network

import com.merxury.blocker.core.ai.model.AdviceLevel
import com.merxury.blocker.core.ai.model.AdviceSource
import com.merxury.blocker.core.ai.model.AiProviderConfig
import com.merxury.blocker.core.ai.model.ComponentAdvice
import com.merxury.blocker.core.ai.model.ComponentBriefInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
internal data class ChatCompletionRequest(
    val model: String,
    val temperature: Double = 0.1,
    val messages: List<ChatMessage>,
    @SerialName("reasoning_effort") val reasoningEffort: String? = null,
    val thinking: ThinkingSwitch? = null,
    @SerialName("enable_thinking") val enableThinking: Boolean? = null,
    @SerialName("thinking_budget") val thinkingBudget: Int? = null,
    val reasoning: NestedReasoning? = null,
)

/** Kimi / DeepSeek 一类用 `thinking: {type}` 开关思考。 */
@Serializable
internal data class ThinkingSwitch(val type: String)

/** OpenRouter 一类把等级放进 `reasoning: {effort}`。 */
@Serializable
internal data class NestedReasoning(val effort: String)

@Serializable
internal data class ChatMessage(
    val role: String,
    val content: String,
)

@Serializable
private data class ChatCompletionResponse(
    val choices: List<Choice> = emptyList(),
) {
    @Serializable
    data class Choice(
        val message: ChatMessage,
    )
}

@Serializable
private data class AiComponentResultItem(
    @SerialName("componentName") val componentName: String,
    @SerialName("purposeShort") val purposeShort: String,
    @SerialName("disableImpactShort") val disableImpactShort: String,
    @SerialName("level") val level: String,
)

/**
 * 通用 OpenAI 兼容批量解析客户端。
 * 强制约束简短、准确的中文输出，按每批最多 15 个组件打包调用，大幅节省 Token 与等待时间。
 */
@Singleton
class OpenAiBatchAnalyzer @Inject constructor(
    private val baseClient: OkHttpClient,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun analyzeBatch(
        config: AiProviderConfig,
        inputs: List<ComponentBriefInput>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Result<List<ComponentAdvice>> = withContext(Dispatchers.IO) {
        if (!config.isReady()) {
            return@withContext Result.failure(IllegalStateException("请先在设置中配置 AI 模型地址、API Key 和模型名称"))
        }
        if (inputs.isEmpty()) {
            return@withContext Result.success(emptyList())
        }

        val client = baseClient.newBuilder()
            .connectTimeout(config.timeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(config.timeoutSeconds, TimeUnit.SECONDS)
            .writeTimeout(config.timeoutSeconds, TimeUnit.SECONDS)
            .build()

        val allResults = mutableListOf<ComponentAdvice>()
        val chunks = inputs.chunked(config.maxBatchSize.coerceIn(1, 20))
        val total = inputs.size
        onProgress(0, total)

        var processed = 0
        for (chunk in chunks) {
            val responseText = runCatching {
                callChatCompletion(
                    client = client,
                    config = config,
                    systemPrompt = COMPONENT_SYSTEM_PROMPT,
                    userPrompt = json.encodeToString(chunk),
                )
            }.getOrElse { err ->
                return@withContext Result.failure(err)
            }

            val parsedItems = parseStrictJsonArray(responseText)
            val packageName = chunk.first().packageName
            parsedItems.forEach { item ->
                val level = when (item.level.uppercase()) {
                    "SUGGEST_DISABLE" -> AdviceLevel.SUGGEST_DISABLE
                    "KEEP_ENABLED" -> AdviceLevel.KEEP_ENABLED
                    else -> AdviceLevel.OPTIONAL
                }
                allResults += ComponentAdvice(
                    packageName = packageName,
                    componentName = item.componentName,
                    purposeShort = item.purposeShort.trim().take(24),
                    disableImpactShort = item.disableImpactShort.trim().take(28),
                    level = level,
                    source = AdviceSource.AI_GENERATED,
                )
            }
            processed += chunk.size
            onProgress(processed.coerceAtMost(total), total)
        }

        Result.success(allResults)
    }

    /**
     * 基于本地 7 天运行日志脱敏摘要，生成简短中文优化建议。
     */
    suspend fun generateOptimizationSummary(
        config: AiProviderConfig,
        summaryPayload: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!config.isReady()) {
            return@withContext Result.failure(IllegalStateException("请先配置 AI 模型接口"))
        }
        val client = baseClient.newBuilder()
            .connectTimeout(config.timeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(config.timeoutSeconds, TimeUnit.SECONDS)
            .build()

        runCatching {
            callChatCompletion(
                client = client,
                config = config,
                systemPrompt = LOG_OPTIMIZATION_PROMPT,
                userPrompt = summaryPayload,
            ).trim()
        }
    }

    private fun callChatCompletion(
        client: OkHttpClient,
        config: AiProviderConfig,
        systemPrompt: String,
        userPrompt: String,
    ): String {
        val endpoint = config.baseUrl.trimEnd('/') + "/chat/completions"
        val payload = ProviderReasoning.apply(
            config = config,
            request = ChatCompletionRequest(
                model = config.model,
                messages = listOf(
                    ChatMessage(role = "system", content = systemPrompt),
                    ChatMessage(role = "user", content = userPrompt),
                ),
            ),
        )
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(json.encodeToString(payload).toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("AI 接口返回异常 (${response.code}): ${bodyStr.take(200)}")
            }
            val parsed = json.decodeFromString<ChatCompletionResponse>(bodyStr)
            return parsed.choices.firstOrNull()?.message?.content
                ?: throw IOException("AI 返回内容为空")
        }
    }

    private fun parseStrictJsonArray(raw: String): List<AiComponentResultItem> {
        val cleaned = raw
            .replace("```json", "")
            .replace("```", "")
            .trim()
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        if (start == -1 || end <= start) return emptyList()
        val jsonSlice = cleaned.substring(start, end + 1)
        return runCatching {
            json.decodeFromString<List<AiComponentResultItem>>(jsonSlice)
        }.getOrDefault(emptyList())
    }

    companion object {
        private val COMPONENT_SYSTEM_PROMPT = """
你是面向普通安卓用户的组件精简顾问。根据输入的组件列表（JSON数组），为每个组件生成简短、准确的中文说明。
严格要求：
1. 必须仅输出合法 JSON 数组，不要输出任何额外解释、寒暄或 Markdown 以外的文字。
2. 每个元素包含字段：
   - "componentName": 原样返回输入的 componentName
   - "purposeShort": 用通俗中文说明作用，禁止堆砌英文术语，控制在 8~18 个汉字
   - "disableImpactShort": 说明关闭后可能的影响，控制在 8~20 个汉字
   - "level": 只能取 "SUGGEST_DISABLE"（广告/埋点/开机自启等）、"OPTIONAL"（推送/定位/分享等按需功能）、"KEEP_ENABLED"（登录/支付/核心页面/FileProvider等）
3. 若组件名高度混淆无法确定，请如实写“内部业务组件，用途未知”，并将 level 设为 "OPTIONAL"，切勿胡乱猜测。
        """.trimIndent()

        private val LOG_OPTIMIZATION_PROMPT = """
你是安卓省电与组件精简助手。根据用户设备近 7 天的应用窗口与后台唤醒脱敏统计，给出 3~5 条简短、可执行的中文优化建议。
每条建议控制在 35 字以内，直接指出具体应用和建议动作（如关闭开屏广告组件、限制后台自启或保持现状）。
        """.trimIndent()
    }
}
