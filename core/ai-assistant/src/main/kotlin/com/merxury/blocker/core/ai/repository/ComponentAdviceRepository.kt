package com.merxury.blocker.core.ai.repository

import com.merxury.blocker.core.ai.db.ComponentAdviceDao
import com.merxury.blocker.core.ai.db.ComponentAdviceEntity
import com.merxury.blocker.core.ai.model.AdviceSource
import com.merxury.blocker.core.ai.model.AiProviderConfig
import com.merxury.blocker.core.ai.model.ComponentAdvice
import com.merxury.blocker.core.ai.model.ComponentBriefInput
import com.merxury.blocker.core.ai.network.ModelCatalogClient
import com.merxury.blocker.core.ai.network.OpenAiBatchAnalyzer
import com.merxury.blocker.core.ai.rules.OfflineComponentRuleEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class BatchAnalyzeReport(
    val offlineMatchedCount: Int,
    val cachedCount: Int,
    val aiAnalyzedCount: Int,
)

/**
 * 组件说明统一仓库：
 * 1. 打开页面时自动用离线规则库 + 本地 Room 缓存秒级回显；
 * 2. 点击“一键解析”时仅将未命中的未知组件批量提交给 AI 并落盘缓存。
 */
@Singleton
class ComponentAdviceRepository @Inject constructor(
    private val adviceDao: ComponentAdviceDao,
    private val offlineRuleEngine: OfflineComponentRuleEngine,
    private val aiBatchAnalyzer: OpenAiBatchAnalyzer,
    private val modelCatalogClient: ModelCatalogClient,
) {
    fun observeAppAdvice(packageName: String): Flow<Map<String, ComponentAdvice>> =
        adviceDao.observeByPackage(packageName).map { entities ->
            entities.associate { it.componentName to it.toDomain() }
        }

    /** The models the configured endpoint offers; used by the settings screen. */
    suspend fun listModels(config: AiProviderConfig): Result<List<String>> =
        modelCatalogClient.listModels(config)

    /**
     * 进入应用详情页时调用：先用离线规则补全本地尚无记录的组件，零网络开销。
     */
    suspend fun populateOfflineRules(inputs: List<ComponentBriefInput>): Int {
        if (inputs.isEmpty()) return 0
        val packageName = inputs.first().packageName
        val existingNames = adviceDao.getByPackage(packageName).map { it.componentName }.toSet()

        val matchedEntities = inputs
            .filterNot { it.componentName in existingNames }
            .map { offlineRuleEngine.matchOrInfer(it) }
            .map { ComponentAdviceEntity.fromDomain(it) }

        if (matchedEntities.isNotEmpty()) {
            adviceDao.upsertAll(matchedEntities)
        }
        return matchedEntities.size
    }

    /**
     * 点击顶部“一键解析”按钮时调用：
     * 优先跑离线规则 -> 跳过已有缓存 -> 仅对剩余未知组件调用 AI 批量解析 -> 写回本地数据库。
     */
    suspend fun analyzeUnknownWithAi(
        inputs: List<ComponentBriefInput>,
        config: AiProviderConfig,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Result<BatchAnalyzeReport> {
        if (inputs.isEmpty()) {
            return Result.success(BatchAnalyzeReport(0, 0, 0))
        }
        val offlineAdded = populateOfflineRules(inputs)
        val packageName = inputs.first().packageName
        val knownNames = adviceDao.getByPackage(packageName)
            .filterNot { it.source == AdviceSource.INFERRED.name }
            .map { it.componentName }
            .toSet()
        val cachedNames = adviceDao.getByPackage(packageName).map { it.componentName }.toSet()

        // 推断出来的不算已解析，仍然交给模型，成功后覆盖同一条记录
        val unknownInputs = inputs.filterNot { it.componentName in knownNames }
        if (unknownInputs.isEmpty()) {
            return Result.success(
                BatchAnalyzeReport(
                    offlineMatchedCount = offlineAdded,
                    cachedCount = cachedNames.size,
                    aiAnalyzedCount = 0,
                ),
            )
        }

        val aiResult = aiBatchAnalyzer.analyzeBatch(config, unknownInputs, onProgress)
        return aiResult.map { generatedList ->
            if (generatedList.isNotEmpty()) {
                adviceDao.upsertAll(generatedList.map { ComponentAdviceEntity.fromDomain(it) })
            }
            BatchAnalyzeReport(
                offlineMatchedCount = offlineAdded,
                cachedCount = cachedNames.size,
                aiAnalyzedCount = generatedList.size,
            )
        }
    }
}
