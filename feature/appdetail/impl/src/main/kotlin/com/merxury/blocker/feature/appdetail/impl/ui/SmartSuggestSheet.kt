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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.merxury.blocker.core.designsystem.component.BlockerButton
import com.merxury.blocker.core.designsystem.component.BlockerTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.merxury.blocker.core.ai.rules.SdkGroup
import com.merxury.blocker.core.ai.rules.SdkRecommender
import com.merxury.blocker.core.ai.rules.SdkStrategy

/**
 * 智能建议面板：给三个方案，每个方案直接标出会关掉多少个组件，选一个点应用。
 *
 * 不做自由输入，是因为用户真正需要的是“我现在该关哪些”，而不是“让我描述一下”。
 */
@Composable
fun SmartSuggestSheetContent(
    groups: List<SdkGroup>,
    onApply: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    onOpenGroups: () -> Unit = {},
) {
    var selected by remember { mutableStateOf(SdkStrategy.ADS_ONLY) }
    val plan = SdkRecommender.plan(selected, groups)
    val count = SdkRecommender.countToDisable(selected, groups)
    val breakdown = SdkRecommender.breakdown(selected, groups)

    Column(modifier = modifier.padding(horizontal = 20.dp)) {
        Text(
            text = "智能建议",
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = "按 SDK 类别批量处理。登录与支付组件在任何方案下都不会被改动。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )

        Spacer(Modifier.padding(top = 8.dp))

        SdkStrategy.entries.forEach { strategy ->
            val strategyCount = SdkRecommender.countToDisable(strategy, groups)
            StrategyCard(
                title = strategy.label,
                description = strategy.description,
                count = strategyCount,
                selected = selected == strategy,
                enabled = strategyCount > 0,
                onClick = { selected = strategy },
            )
        }

        Spacer(Modifier.padding(top = 4.dp))

        if (count > 0) {
            Text(
                text = "将关闭 $count 个组件：" +
                    breakdown.joinToString(" · ") { "${it.first} ${it.second}" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "涉及 ${plan.size} 组 SDK，可在列表页逐组「启用」撤回。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        } else {
            Text(
                text = if (groups.isEmpty()) {
                    "暂未识别到第三方 SDK。请先在「后台活动」授予权限并刷新组件列表；部分应用确实不含已知 SDK。"
                } else {
                    "该方案已经没有可关闭的组件了。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        BlockerButton(
            onClick = { onApply(plan.flatMap { it.classNames }) },
            enabled = count > 0,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
        ) {
            Text("应用建议")
        }
        BlockerTextButton(
            onClick = onOpenGroups,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("按 SDK 分组逐组处理")
        }
        Spacer(Modifier.padding(bottom = 16.dp))
    }
}

@Composable
private fun StrategyCard(
    title: String,
    description: String,
    count: Int,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(enabled = enabled, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = if (selected && enabled) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        border = if (selected && enabled) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (count > 0) "$count 个" else "无需处理",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
