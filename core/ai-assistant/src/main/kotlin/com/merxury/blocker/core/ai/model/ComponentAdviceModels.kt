package com.merxury.blocker.core.ai.model

import kotlinx.serialization.Serializable

/**
 * 面向普通用户的三级开关建议。
 */
@Serializable
enum class AdviceLevel(val labelZh: String) {
    SUGGEST_DISABLE("建议关闭"),
    OPTIONAL("按需开关"),
    KEEP_ENABLED("切勿关闭"),
}

/**
 * 组件说明的数据来源。
 */
@Serializable
enum class AdviceSource(val labelZh: String) {
    OFFLINE_RULE("离线规则"),
    AI_GENERATED("AI 解析"),
}

/**
 * 展示在每个组件下方的精简中文说明模型。
 *
 * @property purposeShort 简短中文作用描述（建议 <= 18 字）
 * @property disableImpactShort 关闭后的可能影响（建议 <= 20 字）
 */
@Serializable
data class ComponentAdvice(
    val packageName: String,
    val componentName: String,
    val purposeShort: String,
    val disableImpactShort: String,
    val level: AdviceLevel,
    val source: AdviceSource,
    val updatedAt: Long = System.currentTimeMillis(),
)

/**
 * 送入离线规则引擎或 AI 批量解析器的组件上下文。
 */
@Serializable
data class ComponentBriefInput(
    val appName: String,
    val packageName: String,
    val componentName: String,
    val componentType: String, // SERVICE / RECEIVER / ACTIVITY / PROVIDER
    val exported: Boolean = false,
    val intentActions: List<String> = emptyList(),
)

/**
 * 通用 OpenAI 兼容模型配置。
 * 用户可配置 DeepSeek、通义千问、智谱 GLM、Gemini 兼容端点或本地 Ollama。
 */
@Serializable
data class AiProviderConfig(
    val baseUrl: String = "https://api.openai.com/v1",
    val apiKey: String = "",
    val model: String = "gpt-4o-mini",
    val maxBatchSize: Int = 15,
    val timeoutSeconds: Long = 45,
) {
    fun isReady(): Boolean = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()
}
