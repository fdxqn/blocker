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

package com.merxury.blocker.feature.impl.settings.item

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.merxury.blocker.core.ui.BlockerSettingItem
import com.merxury.blocker.feature.settings.impl.R

/**
 * 与这个改版相关的对外链接。
 *
 * 留空的项在界面上不显示，避免出现点了没反应的入口。
 */
object ProjectLinks {

    /** 网盘下载入口（夸克网盘分享链接）。 */
    const val PAN = "https://pan.quark.cn/s/e3ccef77d4c2"

    /** 本改版仓库，包含组件 AI 解读等改动。 */
    const val FORK = "https://github.com/fdxqn/blocker"

    /** 上游原项目。 */
    const val UPSTREAM = "https://github.com/lihenggui/blocker"

    /** 作者酷安主页。 */
    const val COOLAPK = "https://www.coolapk.com/u/1721862"

    /** 公众号名称，二维码在 drawable-nodpi/wechat_qr.png。 */
    const val WECHAT_NAME = "有效玩机"
}

/**
 * 设置页底部的「关于与支持」，顺序即用户关心的顺序：
 * 下载最新版 → 本改版源码 → 原项目 → 关注渠道。
 */
@Composable
fun AboutAndSupportSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var showWeChatDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        if (ProjectLinks.PAN.isNotBlank()) {
            BlockerSettingItem(
                title = "网盘下载最新版",
                summary = "夸克网盘，下载不限速",
                onItemClick = { context.openUrl(ProjectLinks.PAN) },
                extraIconPadding = true,
            )
        }
        if (ProjectLinks.FORK.isNotBlank()) {
            BlockerSettingItem(
                title = "本项目仓库（含 AI 组件解读）",
                summary = "本改版的源码与更新记录",
                onItemClick = { context.openUrl(ProjectLinks.FORK) },
                extraIconPadding = true,
            )
        }
        if (ProjectLinks.UPSTREAM.isNotBlank()) {
            BlockerSettingItem(
                title = "原项目仓库（lihenggui/blocker）",
                summary = "未修改的官方开源版本",
                onItemClick = { context.openUrl(ProjectLinks.UPSTREAM) },
                extraIconPadding = true,
            )
        }
        if (ProjectLinks.COOLAPK.isNotBlank()) {
            BlockerSettingItem(
                title = "酷安关注",
                summary = "更新动态与问题反馈",
                onItemClick = { context.openUrl(ProjectLinks.COOLAPK) },
                extraIconPadding = true,
            )
        }
        BlockerSettingItem(
            title = "公众号关注（${ProjectLinks.WECHAT_NAME}）",
            summary = "软件推荐与玩机技巧",
            onItemClick = { showWeChatDialog = true },
            extraIconPadding = true,
        )
    }

    if (showWeChatDialog) {
        AlertDialog(
            onDismissRequest = { showWeChatDialog = false },
            title = { Text("关注「${ProjectLinks.WECHAT_NAME}」") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Image(
                        painter = painterResource(R.drawable.wechat_qr),
                        contentDescription = "公众号二维码",
                        modifier = Modifier.width(240.dp),
                    )
                    Text(
                        text = "微信扫一扫，或截图后在微信里识别二维码",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showWeChatDialog = false }) {
                    Text("关闭")
                }
            },
        )
    }
}

private fun Context.openUrl(url: String) {
    if (url.isBlank()) {
        Toast.makeText(this, "该入口尚未配置链接", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, "没有可打开该链接的应用", Toast.LENGTH_SHORT).show()
    }
}
