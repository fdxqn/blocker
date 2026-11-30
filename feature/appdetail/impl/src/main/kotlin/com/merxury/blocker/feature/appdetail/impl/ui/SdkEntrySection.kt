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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.merxury.blocker.core.ai.rules.SdkComponent
import com.merxury.blocker.core.ai.rules.SdkGrouping
import com.merxury.blocker.core.model.component.ComponentId
import com.merxury.blocker.core.ui.component.ComponentRow
import com.merxury.blocker.feature.appdetail.impl.AppComponents

/**
 * 详情页顶部的 SDK 汇总条与两个处理面板。
 *
 * 放在标签页之上，是因为它统计的是这个应用**全部**的组件（广播、服务、活动、提供商），
 * 而不是当前标签页那一部分；放在标签页里面会让用户以为只处理眼前这些。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SdkEntrySection(
    components: AppComponents?,
    onDisableComponents: (List<ComponentId>) -> Unit,
    onEnableComponents: (List<ComponentId>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows: List<ComponentRow> = remember(components) {
        if (components == null) {
            emptyList()
        } else {
            components.receivers + components.services + components.activities + components.providers
        }
    }
    val groups = remember(rows) {
        SdkGrouping.group(rows.map { SdkComponent(it.id.className, it.enabled) })
    }
    val packageName = rows.firstOrNull()?.id?.packageName.orEmpty()

    var showSuggestSheet by rememberSaveable { mutableStateOf(false) }
    var showGroupSheet by rememberSaveable { mutableStateOf(false) }

    if (rows.isEmpty()) return

    Column(modifier = modifier) {
        if (groups.isEmpty()) {
            Text(
                text = "未识别到常见第三方 SDK，可在组件页逐个处理",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "已识别 ${groups.size} 组第三方 SDK",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showSuggestSheet = true }) {
                    Text("智能建议")
                }
                TextButton(onClick = { showGroupSheet = true }) {
                    Text("分组")
                }
            }
        }
    }

    if (showSuggestSheet) {
        ModalBottomSheet(onDismissRequest = { showSuggestSheet = false }) {
            SmartSuggestSheetContent(
                groups = groups,
                onApply = { names ->
                    showSuggestSheet = false
                    onDisableComponents(names.map { ComponentId(packageName, it) })
                },
            )
        }
    }

    if (showGroupSheet) {
        ModalBottomSheet(onDismissRequest = { showGroupSheet = false }) {
            SdkBatchSheetContent(
                groups = groups,
                onDisable = { names -> onDisableComponents(names.map { ComponentId(packageName, it) }) },
                onEnable = { names -> onEnableComponents(names.map { ComponentId(packageName, it) }) },
            )
        }
    }
}
