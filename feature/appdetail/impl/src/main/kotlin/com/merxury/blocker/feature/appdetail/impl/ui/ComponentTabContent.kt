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

package com.merxury.blocker.feature.appdetail.impl.ui

import androidx.compose.foundation.gestures.Orientation.Vertical
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.merxury.blocker.core.ai.model.AiProviderConfig
import com.merxury.blocker.core.ai.rules.SdkComponent
import com.merxury.blocker.core.ai.rules.SdkGrouping
import com.merxury.blocker.core.ai.ui.ComponentAdviceBanner
import com.merxury.blocker.core.ai.ui.OneClickAnalyzeBar
import com.merxury.blocker.core.designsystem.component.scrollbar.DraggableScrollbar
import com.merxury.blocker.core.designsystem.component.scrollbar.rememberDraggableScroller
import com.merxury.blocker.core.designsystem.component.scrollbar.scrollbarState
import com.merxury.blocker.core.model.component.ComponentId
import com.merxury.blocker.core.ui.TrackScrollJank
import com.merxury.blocker.core.ui.component.ComponentRow
import com.merxury.blocker.core.ui.component.NoComponentScreen
import com.merxury.blocker.feature.appdetail.impl.AdviceUiState
import com.merxury.blocker.feature.appdetail.impl.AnalyzeProgress
import kotlinx.coroutines.flow.StateFlow

/**
 * The rows of one component tab. Pulling down refreshes the app; the rows shown meanwhile are the
 * cached ones.
 *
 * When the offline rules do not explain every row, the bar on top offers to send the rest to the
 * configured model; the settings of that model open from the same bar.
 */
@OptIn(ExperimentalMaterialApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ComponentTabContent(
    rows: List<ComponentRow>,
    inFlight: Set<ComponentId>,
    isRefreshing: Boolean,
    actions: ComponentRowActions,
    modifier: Modifier = Modifier,
    isSelectionMode: Boolean = false,
    selected: Set<ComponentId> = emptySet(),
    adviceState: AdviceUiState = AdviceUiState(),
    onAnalyze: () -> Unit = {},
    onSaveConfig: (AiProviderConfig) -> Unit = {},
    onFetchModels: (AiProviderConfig) -> Unit = {},
    progressFlow: StateFlow<AnalyzeProgress>? = null,
    onDisableComponents: (List<ComponentId>) -> Unit = {},
    onEnableComponents: (List<ComponentId>) -> Unit = {},
    onRefresh: () -> Unit = {},
) {
    var showAiSettings by rememberSaveable { mutableStateOf(false) }
    var showSdkSheet by rememberSaveable { mutableStateOf(false) }
    var showSuggestSheet by rememberSaveable { mutableStateOf(false) }
    val sdkGroups = remember(rows) {
        SdkGrouping.group(rows.map { SdkComponent(it.id.className, it.enabled) })
    }
    val packageName = rows.firstOrNull()?.id?.packageName.orEmpty()
    val refreshState = rememberPullRefreshState(refreshing = isRefreshing, onRefresh = onRefresh)
    val advice = adviceState.advice
    val unknownCount = remember(rows, advice) { rows.count { it.id.className !in advice } }

    Column(modifier = modifier.fillMaxSize()) {
        if (unknownCount > 0 || adviceState.isAnalyzing) {
            AnalyzeBarHost(
                unknownCount = unknownCount,
                isAnalyzing = adviceState.isAnalyzing,
                progressFlow = progressFlow,
                onAnalyze = onAnalyze,
                onOpenSettings = { showAiSettings = true },
            )
        }
        if (sdkGroups.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "已识别 ${sdkGroups.size} 组第三方 SDK",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showSuggestSheet = true }) {
                    Text("智能建议")
                }
                TextButton(onClick = { showSdkSheet = true }) {
                    Text("批量处理")
                }
            }
        }
        adviceState.message?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth().pullRefresh(refreshState)) {
            if (rows.isEmpty()) {
                NoComponentScreen()
            } else {
                ComponentRows(
                    rows = rows,
                    inFlight = inFlight,
                    actions = actions,
                    isSelectionMode = isSelectionMode,
                    selected = selected,
                    adviceState = adviceState,
                )
            }
            PullRefreshIndicator(
                refreshing = isRefreshing,
                state = refreshState,
                modifier = Modifier.align(Alignment.TopCenter),
                scale = true,
            )
        }
    }

    if (showSuggestSheet) {
        ModalBottomSheet(onDismissRequest = { showSuggestSheet = false }) {
            SmartSuggestSheetContent(
                groups = sdkGroups,
                onApply = { names ->
                    showSuggestSheet = false
                    onDisableComponents(names.map { ComponentId(packageName, it) })
                },
            )
        }
    }

    if (showSdkSheet) {
        ModalBottomSheet(onDismissRequest = { showSdkSheet = false }) {
            SdkBatchSheetContent(
                groups = sdkGroups,
                onDisable = { names ->
                    onDisableComponents(names.map { ComponentId(packageName, it) })
                },
                onEnable = { names ->
                    onEnableComponents(names.map { ComponentId(packageName, it) })
                },
            )
        }
    }

    if (showAiSettings) {
        AiProviderConfigDialog(
            initial = adviceState.config,
            models = adviceState.models,
            isFetchingModels = adviceState.isFetchingModels,
            error = adviceState.configError,
            onFetchModels = onFetchModels,
            onDismiss = { showAiSettings = false },
            onSave = { config ->
                onSaveConfig(config)
                showAiSettings = false
            },
        )
    }
}

/**
 * 只让这一小块订阅解析进度：进度每跳一次仅重组这里，下面的组件列表不受影响。
 */
@Composable
private fun AnalyzeBarHost(
    unknownCount: Int,
    isAnalyzing: Boolean,
    progressFlow: StateFlow<AnalyzeProgress>?,
    onAnalyze: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val progress by if (progressFlow != null) {
        progressFlow.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(AnalyzeProgress()) }
    }
    OneClickAnalyzeBar(
        unknownCount = unknownCount,
        isAnalyzing = isAnalyzing,
        onAnalyzeClick = onAnalyze,
        onOpenAiSettings = onOpenSettings,
        progressDone = progress.done,
        progressTotal = progress.total,
    )
}

@Composable
private fun ComponentRows(
    rows: List<ComponentRow>,
    inFlight: Set<ComponentId>,
    actions: ComponentRowActions,
    isSelectionMode: Boolean,
    selected: Set<ComponentId>,
    adviceState: AdviceUiState,
) {
    val listState = rememberLazyListState()
    val itemCount = rows.size
    val scrollbarState = listState.scrollbarState(itemsAvailable = itemCount)
    TrackScrollJank(scrollableState = listState, stateName = "component:list")
    Box(Modifier.fillMaxSize()) {
        LazyColumn(modifier = Modifier.testTag("component:list"), state = listState) {
            items(items = rows, key = { it.id.className }) { row ->
                val componentAdvice = adviceState.advice[row.id.className]
                if (componentAdvice == null) {
                    ComponentRowItem(
                        row = row,
                        inFlight = row.id in inFlight,
                        actions = actions,
                        isSelectionMode = isSelectionMode,
                        isSelected = row.id in selected,
                    )
                } else {
                    Column {
                        ComponentRowItem(
                            row = row,
                            inFlight = row.id in inFlight,
                            actions = actions,
                            isSelectionMode = isSelectionMode,
                            isSelected = row.id in selected,
                            advicePurpose = componentAdvice.purposeShort,
                        )
                        ComponentAdviceBanner(
                            advice = componentAdvice,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            // The purpose already took the description slot of the row above.
                            showPurpose = false,
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
            }
        }
        listState.DraggableScrollbar(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 2.dp)
                .align(Alignment.CenterEnd),
            state = scrollbarState,
            orientation = Vertical,
            onThumbMove = listState.rememberDraggableScroller(itemsAvailable = itemCount),
        )
    }
}
