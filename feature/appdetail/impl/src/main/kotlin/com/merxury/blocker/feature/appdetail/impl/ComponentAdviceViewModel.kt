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

package com.merxury.blocker.feature.appdetail.impl

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.merxury.blocker.core.ai.config.AiProviderConfigStore
import com.merxury.blocker.core.ai.model.AdviceSource
import com.merxury.blocker.core.ai.model.AiProviderConfig
import com.merxury.blocker.core.ai.monitor.CrashGuardMonitor
import com.merxury.blocker.core.ai.monitor.CrashRecoveryAlert
import com.merxury.blocker.core.ai.model.ComponentAdvice
import com.merxury.blocker.core.ai.model.ComponentBriefInput
import com.merxury.blocker.core.ai.repository.ComponentAdviceRepository
import com.merxury.blocker.core.ui.component.ComponentRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Everything the component lists draw for the AI advice, in one value. */
@Immutable
data class AdviceUiState(
    val advice: Map<String, ComponentAdvice> = emptyMap(),
    val config: AiProviderConfig = AiProviderConfig(),
    val isAnalyzing: Boolean = false,
    val message: String? = null,
    val models: List<String> = emptyList(),
    val isFetchingModels: Boolean = false,
    val configError: String? = null,
)

/**
 * How far a running analysis has got. Kept in its own flow so a progress tick invalidates the bar
 * only, not the component list under it.
 */
@Immutable
data class AnalyzeProgress(val done: Int = 0, val total: Int = 0)

/**
 * The short Chinese explanation shown under each component row.
 *
 * The offline rule engine fills the local cache the first time an app's components are known, so the
 * banners are there without any network call. The online analysis is only started by the user, and
 * only covers the components the offline rules did not match.
 */
@HiltViewModel
class ComponentAdviceViewModel @Inject constructor(
    private val repository: ComponentAdviceRepository,
    private val configStore: AiProviderConfigStore,
    private val crashGuard: CrashGuardMonitor,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdviceUiState(config = configStore.load()))
    val uiState: StateFlow<AdviceUiState> = _uiState.asStateFlow()

    private val _progress = MutableStateFlow(AnalyzeProgress())
    val progress: StateFlow<AnalyzeProgress> = _progress.asStateFlow()

    /** 关完组件后如果检测到崩溃，这里给出可恢复的组件清单。 */
    private val _recovery = MutableStateFlow<CrashRecoveryAlert?>(null)
    val recovery: StateFlow<CrashRecoveryAlert?> = _recovery.asStateFlow()

    private var observedPackageName: String? = null
    private var offlinePopulatedFor: String? = null
    private var observeJob: Job? = null
    private var messageJob: Job? = null
    private var pendingInputs: List<ComponentBriefInput> = emptyList()

    /**
     * Called whenever the component lists of [packageName] are loaded. Switches the observed app on
     * first call and runs the offline rules once per app, so scrolling and tab switches stay cheap.
     */
    fun onComponentsLoaded(
        appName: String,
        packageName: String,
        components: AppComponents,
    ) {
        if (packageName.isBlank()) return
        observe(packageName)
        val inputs = components.allRows().map { it.toBriefInput(appName, packageName) }
        if (inputs.isEmpty()) return
        pendingInputs = inputs
        if (offlinePopulatedFor == packageName) return
        offlinePopulatedFor = packageName
        viewModelScope.launch {
            repository.populateOfflineRules(inputs)
        }
    }

    init {
        viewModelScope.launch {
            crashGuard.recoveryAlerts.collect { alert -> _recovery.value = alert }
        }
    }

    /** 批量关闭前登记，24 小时内该应用崩溃才会被提示恢复。 */
    fun recordDisables(packageName: String, classNames: List<String>) {
        if (packageName.isBlank() || classNames.isEmpty()) return
        viewModelScope.launch {
            classNames.forEach { crashGuard.recordRecentDisable(packageName, it) }
        }
    }

    /** 关掉提示；[restored] 为 true 表示这些组件已被恢复，不再参与后续判断。 */
    fun dismissRecovery(packageName: String, classNames: List<String>, restored: Boolean) {
        _recovery.value = null
        if (!restored) return
        viewModelScope.launch {
            classNames.forEach { crashGuard.markRestored(packageName, it) }
        }
    }

    fun saveConfig(config: AiProviderConfig) {
        configStore.save(config)
        _uiState.update { it.copy(config = config, configError = null) }
    }

    /**
     * Reads the models the draft endpoint offers, so the dialog can list them instead of asking the
     * user to type a name from memory. Uses the draft, not the saved config: the user is still
     * editing.
     */
    fun fetchModels(draft: AiProviderConfig) {
        if (_uiState.value.isFetchingModels) return
        _uiState.update { it.copy(isFetchingModels = true, configError = null, models = emptyList()) }
        viewModelScope.launch {
            repository.listModels(draft).fold(
                onSuccess = { models ->
                    _uiState.update {
                        it.copy(
                            isFetchingModels = false,
                            models = models,
                            configError = if (models.isEmpty()) "接口没有返回任何模型" else null,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isFetchingModels = false,
                            configError = error.message ?: "拉取模型列表失败",
                        )
                    }
                },
            )
        }
    }

    fun clearConfigError() {
        _uiState.update { it.copy(configError = null) }
    }

    /**
     * Runs the offline rules again and sends whatever is still unknown to the configured model, in
     * batches. Capped so one tap cannot turn into hundreds of requests.
     */
    fun analyze(targetClassNames: List<String> = emptyList()) {
        val state = _uiState.value
        if (state.isAnalyzing) return
        if (!state.config.isReady()) {
            showMessage("请先填写接口地址与 API Key")
            return
        }
        val currentAdvice = state.advice
        val candidates = if (targetClassNames.isNotEmpty()) {
            val byName = pendingInputs.associateBy { it.componentName }
            targetClassNames.distinct().mapNotNull { byName[it] }
        } else {
            pendingInputs
        }
        val unknownCandidates = candidates.filter { input ->
            val existing = currentAdvice[input.componentName]
            existing == null || existing.source == AdviceSource.INFERRED
        }
        val inputs = unknownCandidates.take(MAX_COMPONENTS_PER_RUN)
        if (inputs.isEmpty()) {
            showMessage("当前没有待解读的未知组件")
            return
        }
        val remainingAfterRun = (unknownCandidates.size - inputs.size).coerceAtLeast(0)
        _uiState.update { it.copy(isAnalyzing = true) }
        _progress.value = AnalyzeProgress(done = 0, total = inputs.size)
        viewModelScope.launch {
            val result = repository.analyzeUnknownWithAi(inputs, state.config) { done, total ->
                _progress.value = AnalyzeProgress(done = done, total = total)
            }
            _uiState.update { it.copy(isAnalyzing = false) }
            _progress.value = AnalyzeProgress()
            result.fold(
                onSuccess = { report ->
                    showMessage(
                        when {
                            report.aiAnalyzedCount == 0 ->
                                "离线规则已覆盖，无需调用模型"
                            remainingAfterRun > 0 ->
                                "已解析 ${report.aiAnalyzedCount} 个组件，剩余 $remainingAfterRun 个可继续点击解析"
                            else ->
                                "已解析 ${report.aiAnalyzedCount} 个组件"
                        },
                    )
                },
                onFailure = { error ->
                    showMessage(error.message ?: "解析失败，请检查模型配置")
                },
            )
        }
    }

    private fun observe(packageName: String) {
        if (observedPackageName == packageName) return
        observedPackageName = packageName
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            repository.observeAppAdvice(packageName).collect { advice ->
                _uiState.update { it.copy(advice = advice) }
            }
        }
    }

    private fun showMessage(text: String) {
        messageJob?.cancel()
        _uiState.update { it.copy(message = text) }
        messageJob = viewModelScope.launch {
            delay(MESSAGE_DURATION_MS)
            _uiState.update { it.copy(message = null) }
        }
    }

    companion object {
        /** One tap covers at most this many components, so the token cost stays predictable. */
        const val MAX_COMPONENTS_PER_RUN = 60
        private const val MESSAGE_DURATION_MS = 4_000L
    }
}

private fun AppComponents.allRows(): List<ComponentRow> = buildList {
    addAll(receivers)
    addAll(services)
    addAll(activities)
    addAll(providers)
}

private fun ComponentRow.toBriefInput(
    appName: String,
    packageName: String,
): ComponentBriefInput = ComponentBriefInput(
    appName = appName,
    packageName = packageName,
    componentName = id.className,
    componentType = type.name,
)
