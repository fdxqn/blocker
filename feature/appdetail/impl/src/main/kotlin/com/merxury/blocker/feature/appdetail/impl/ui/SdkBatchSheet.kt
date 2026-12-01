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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.merxury.blocker.core.designsystem.component.BlockerTextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.merxury.blocker.core.ai.rules.SdkCategory
import com.merxury.blocker.core.ai.rules.SdkGroup

/**
 * 按 SDK 分组的批量处理面板。
 *
 * 每一组给出「厂商 · 类别 · 组件数」，点一下整组关闭；已经全关的组反过来提供启用，让误操作有退路。
 */
@Composable
fun SdkBatchSheetContent(
    groups: List<SdkGroup>,
    onDisable: (List<String>) -> Unit,
    onEnable: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = groups.sumOf { it.classNames.size }
    val adGroups = groups.filter { it.entry.category == SdkCategory.AD }

    Column(modifier = modifier.padding(horizontal = 20.dp)) {
        Text(
            text = "按 SDK 批量处理",
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = "识别到 ${groups.size} 组第三方 SDK，共 $total 个组件",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )

        if (adGroups.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BlockerTextButton(onClick = { onDisable(adGroups.flatMap { it.classNames }) }) {
                    Text("关闭全部广告 SDK")
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
            items(items = groups, key = { it.entry.id }) { group ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${group.entry.name} · ${group.classNames.size} 个组件",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = "${group.entry.vendor} · ${group.entry.category.label}" +
                                if (group.isFullyDisabled) {
                                    " · 已全部关闭"
                                } else {
                                    " · ${group.enabledCount} 个仍启用"
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (group.isFullyDisabled) {
                        BlockerTextButton(onClick = { onEnable(group.classNames) }) {
                            Text("启用")
                        }
                    } else {
                        BlockerTextButton(onClick = { onDisable(group.classNames) }) {
                            Text("关闭")
                        }
                    }
                }
            }
        }
        Spacer(Modifier.padding(bottom = 16.dp))
    }
}
