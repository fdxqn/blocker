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
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.merxury.blocker.core.ui.BlockerSettingItem

/**
 * 与这个改版相关的对外链接。
 *
 * 留空的项在界面上不显示，避免出现点了没反应的入口。填好后重新编译即可生效。
 */
object ProjectLinks {

    /** 上游原项目。 */
    const val UPSTREAM = "https://github.com/lihenggui/blocker"

    /** 本改版仓库，包含组件 AI 解读等改动。 */
    const val FORK = "https://github.com/fdxqn/blocker"

    /** 网盘下载入口（夸克网盘分享链接）。 */
    const val PAN = ""

    /** 作者酷安主页。 */
    const val COOLAPK = ""

    /** 公众号名称与微信号，用于复制后到微信里搜索关注。 */
    const val WECHAT_NAME = ""
    const val WECHAT_ID = ""
}

/**
 * 设置页底部的「关于与支持」：原项目、本项目、网盘下载、关注作者。
 */
@Composable
fun AboutAndSupportSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var showFollowDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        BlockerSettingItem(
            title = "原项目仓库（lihenggui/blocker）",
            summary = "未修改的官方开源版本",
            onItemClick = { context.openUrl(ProjectLinks.UPSTREAM) },
            extraIconPadding = true,
        )
        BlockerSettingItem(
            title = "本项目仓库（含 AI 组件解读）",
            summary = "本改版的源码与更新",
            onItemClick = { context.openUrl(ProjectLinks.FORK) },
            extraIconPadding = true,
        )
        if (ProjectLinks.PAN.isNotBlank()) {
            BlockerSettingItem(
                title = "网盘下载最新版",
                summary = "夸克网盘",
                onItemClick = { context.openUrl(ProjectLinks.PAN) },
                extraIconPadding = true,
            )
        }
        BlockerSettingItem(
            title = "关注作者",
            summary = "酷安 / 公众号",
            onItemClick = { showFollowDialog = true },
            extraIconPadding = true,
        )
    }

    if (showFollowDialog) {
        AlertDialog(
            onDismissRequest = { showFollowDialog = false },
            title = { Text("关注作者") },
            text = {
                Column {
                    Text(
                        text = "酷安：获取更新与反馈问题\n公众号：软件推荐与玩机技巧",
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    if (ProjectLinks.COOLAPK.isNotBlank()) {
                        HorizontalDivider()
                        BlockerSettingItem(
                            title = "酷安关注",
                            onItemClick = {
                                context.openUrl(ProjectLinks.COOLAPK)
                                showFollowDialog = false
                            },
                        )
                    }
                    if (ProjectLinks.WECHAT_ID.isNotBlank()) {
                        HorizontalDivider()
                        BlockerSettingItem(
                            title = "公众号关注",
                            summary = "复制「${ProjectLinks.WECHAT_NAME}」后到微信搜索",
                            onItemClick = {
                                context.copyText(ProjectLinks.WECHAT_ID)
                                showFollowDialog = false
                            },
                        )
                    }
                    if (ProjectLinks.COOLAPK.isBlank() && ProjectLinks.WECHAT_ID.isBlank()) {
                        Text("尚未配置作者账号，请在 ProjectLinks 中填写后重新编译。")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFollowDialog = false }) {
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

private fun Context.copyText(text: String) {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("wechat", text))
    Toast.makeText(this, "已复制「$text」，请到微信搜索关注", Toast.LENGTH_LONG).show()
}
