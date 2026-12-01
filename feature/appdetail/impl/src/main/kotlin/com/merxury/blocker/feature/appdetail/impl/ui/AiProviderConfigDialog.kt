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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.merxury.blocker.core.ai.model.AiProviderConfig
import com.merxury.blocker.core.designsystem.component.BlockerFilterChip
import com.merxury.blocker.core.designsystem.component.BlockerOutlinedButton
import com.merxury.blocker.core.designsystem.component.BlockerTextButton
import com.merxury.blocker.core.ai.model.ProviderPresets
import com.merxury.blocker.core.ai.model.ReasoningLevel

/**
 * The settings of the OpenAI-compatible endpoint used by “一键解析”.
 *
 * The provider chips fill the endpoint so nobody has to look a URL up; the model list is read from
 * the endpoint itself; the reasoning level is applied per provider by the request layer.
 */
@Composable
fun AiProviderConfigDialog(
    initial: AiProviderConfig,
    models: List<String>,
    isFetchingModels: Boolean,
    error: String?,
    onFetchModels: (AiProviderConfig) -> Unit,
    onDismiss: () -> Unit,
    onSave: (AiProviderConfig) -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    var keyVisible by remember { mutableStateOf(false) }
    var modelListOpen by remember { mutableStateOf(false) }

    val preset = ProviderPresets.byId(draft.providerId)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI 模型配置") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(text = "服务商", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items = ProviderPresets.all, key = { it.id }) { item ->
                        BlockerFilterChip(
                            selected = draft.providerId == item.id,
                            onSelectedChange = {
                                draft = draft.copy(
                                    providerId = item.id,
                                    baseUrl = item.baseUrl.ifBlank { draft.baseUrl },
                                    model = item.defaultModel.ifBlank { draft.model },
                                )
                                modelListOpen = false
                            },
                            label = { Text(item.name) },
                        )
                    }
                }

                OutlinedTextField(
                    value = draft.baseUrl,
                    onValueChange = {
                        draft = draft.copy(baseUrl = it, providerId = ProviderPresets.CUSTOM)
                    },
                    label = { Text("接口地址") },
                    singleLine = true,
                    supportingText = {
                        Text(
                            if (preset.baseUrl.isBlank()) {
                                "填到 /v1 为止，例如 https://api.deepseek.com/v1"
                            } else {
                                "${preset.name} 的地址，填到 /v1 为止"
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = draft.apiKey,
                    onValueChange = { draft = draft.copy(apiKey = it) },
                    label = { Text(if (preset.keyOptional) "API Key（可不填）" else "API Key") },
                    singleLine = true,
                    visualTransformation = if (keyVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        BlockerTextButton(onClick = { keyVisible = !keyVisible }) {
                            Text(if (keyVisible) "隐藏" else "显示")
                        }
                    },
                    supportingText = { Text("在 ${preset.keyHint} 获取") },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft.model,
                        onValueChange = { draft = draft.copy(model = it) },
                        label = { Text("模型名称") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    BlockerOutlinedButton(
                        onClick = {
                            modelListOpen = true
                            onFetchModels(draft)
                        },
                        enabled = !isFetchingModels && draft.baseUrl.isNotBlank(),
                    ) {
                        if (isFetchingModels) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text("拉取")
                        }
                    }
                }

                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (modelListOpen && models.isNotEmpty()) {
                    Text(
                        text = "共 ${models.size} 个模型，点击选择",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 176.dp)) {
                        items(items = models, key = { it }) { name ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        draft = draft.copy(model = name)
                                        modelListOpen = false
                                    }
                                    .padding(vertical = 2.dp),
                            ) {
                                RadioButton(
                                    selected = draft.model == name,
                                    onClick = {
                                        draft = draft.copy(model = name)
                                        modelListOpen = false
                                    },
                                )
                                Text(text = name, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(text = "思考等级", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items = ReasoningLevel.entries, key = { it.name }) { level ->
                        BlockerFilterChip(
                            selected = draft.reasoning == level,
                            onSelectedChange = { draft = draft.copy(reasoning = level) },
                            label = { Text(level.label) },
                        )
                    }
                }
                Text(
                    text = "等级越高越慢、越贵。DeepSeek、百炼、硅基流动按各自参数下发，其余按 " +
                        "reasoning_effort 下发；模型不支持时由接口忽略。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Key 只保存在本机应用私有目录，卸载应用即清除。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            BlockerTextButton(
                onClick = {
                    onSave(
                        draft.copy(
                            baseUrl = draft.baseUrl.trim(),
                            apiKey = draft.apiKey.trim(),
                            model = draft.model.trim(),
                        ),
                    )
                },
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            BlockerTextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
