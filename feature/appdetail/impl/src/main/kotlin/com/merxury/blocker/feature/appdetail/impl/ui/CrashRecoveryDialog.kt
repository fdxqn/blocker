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
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.merxury.blocker.core.designsystem.component.BlockerTextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 关闭组件后 24 小时内检测到该应用崩溃时弹出的恢复提示。
 *
 * 只列组件简名，并给出「全部恢复」与「保留现状」两个出口：恢复走的是同一套批量通道，
 * 保留则把这几条记录标记为已处理，不再反复打扰。
 */
@Composable
fun CrashRecoveryDialog(
    appLabel: String,
    suspectComponents: List<String>,
    onRestore: () -> Unit,
    onKeep: () -> Unit,
) {
    val simpleNames = suspectComponents.map { it.substringAfterLast('.') }
    val shown = simpleNames.take(4)

    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text("「$appLabel」似乎出了问题") },
        text = {
            Column {
                Text(
                    text = "关闭组件后检测到该应用出现异常。以下 ${suspectComponents.size} 个组件是最近关掉的，" +
                        "可能与应用功能相关：",
                    style = MaterialTheme.typography.bodyMedium,
                )
                shown.forEach { name ->
                    Text(
                        text = "· $name",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (simpleNames.size > shown.size) {
                    Text(
                        text = "… 等 ${simpleNames.size} 个",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Text(
                    text = "不确定的话建议先恢复，再逐组排查。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            BlockerTextButton(onClick = onRestore) {
                Text("全部恢复")
            }
        },
        dismissButton = {
            BlockerTextButton(onClick = onKeep) {
                Text("保留现状")
            }
        },
    )
}
