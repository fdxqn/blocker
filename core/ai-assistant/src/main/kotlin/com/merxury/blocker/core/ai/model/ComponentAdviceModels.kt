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

    /** 关键词与组件类型推断出来的结果，仍算“未知”，可继续交给在线解析。 */
    INFERRED("智能推断"),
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
 * 思考（推理）等级。各厂商的写法不同，由请求层按供应商分发：
 * OpenAI / xAI / 自定义用 `reasoning_effort`，DeepSeek 用 `thinking` + `reasoning_effort`，
 * 百炼 / 硅基流动用 `enable_thinking` + `thinking_budget`，Kimi 用 `thinking`。
 *
 * @property wire 该等级对应的线上取值
 * @property budget 支持预算的厂商使用的 token 预算
 */
@Serializable
enum class ReasoningLevel(val label: String, val wire: String, val budget: Int?) {
    DEFAULT("默认", "", null),
    OFF("关闭", "none", null),
    LOW("低", "low", 1_024),
    MEDIUM("中", "medium", 4_096),
    HIGH("高", "high", 8_192),
    MAX("最高", "max", 16_384),
    ;

    val isEnabled: Boolean get() = this != OFF
}

/**
 * 通用 OpenAI 兼容模型配置。
 * 用户可配置 DeepSeek、通义千问、智谱 GLM、Gemini 兼容端点或本地 Ollama 等。
 */
@Serializable
data class AiProviderConfig(
    val providerId: String = ProviderPresets.CUSTOM,
    val baseUrl: String = "https://api.openai.com/v1",
    val apiKey: String = "",
    val model: String = "gpt-4o-mini",
    val reasoning: ReasoningLevel = ReasoningLevel.DEFAULT,
    val maxBatchSize: Int = 15,
    val timeoutSeconds: Long = 45,
) {
    fun isReady(): Boolean =
        baseUrl.isNotBlank() && model.isNotBlank() && (apiKey.isNotBlank() || isKeyOptional())

    /** Ollama 这类本地服务不校验 Key。 */
    fun isKeyOptional(): Boolean = providerId == ProviderPresets.OLLAMA
}
