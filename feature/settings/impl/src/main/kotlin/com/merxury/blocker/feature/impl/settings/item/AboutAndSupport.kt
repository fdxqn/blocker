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
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.merxury.blocker.core.designsystem.component.BlockerTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.merxury.blocker.core.model.privileged.ChannelDiagnostics
import com.merxury.blocker.core.model.privileged.ChannelState
import com.merxury.blocker.core.model.privileged.PrivilegedIdentity
import com.merxury.blocker.core.model.privileged.TransportKind
import com.merxury.blocker.core.model.privileged.UnavailableReason
import com.merxury.blocker.core.ui.BlockerSettingItem
import com.merxury.blocker.core.ui.LocalSnackbarHostState
import com.merxury.blocker.feature.settings.impl.R
import kotlinx.coroutines.launch
import timber.log.Timber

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

    /** 公众号名称，二维码在 drawable-nodpi/feature_settings_impl_wechat_qr.png。 */
    const val WECHAT_NAME = "有效玩机"
}

/**
 * 设置页底部的「关于与支持」，顺序即用户关心的顺序：
 * 下载最新版 → 本改版源码 → 原项目 → 关注渠道。
 */
@Composable
fun AboutAndSupportSection(
    modifier: Modifier = Modifier,
    onDiagnosisClick: () -> Unit = {},
) {
    val context = LocalContext.current
    var showWeChatDialog by remember { mutableStateOf(false) }
    var showDonateDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        BlockerSettingItem(
            title = "权限诊断 / 复制排查日志",
            summary = "一键复制 Root、Shizuku/Sui 通道状态与运行日志，可直接发给作者排查",
            onItemClick = onDiagnosisClick,
            extraIconPadding = true,
        )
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
        BlockerSettingItem(
            title = "赞助支持作者",
            summary = "微信 / 支付宝扫码，感谢你的支持",
            onItemClick = { showDonateDialog = true },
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
                        painter = painterResource(R.drawable.feature_settings_impl_wechat_qr),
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
                BlockerTextButton(onClick = { showWeChatDialog = false }) {
                    Text("关闭")
                }
            },
        )
    }

    if (showDonateDialog) {
        DonateDialog(onDismiss = { showDonateDialog = false })
    }
}

/**
 * 赞助弹窗：展示收款码，可以保存到相册后再用微信或支付宝识别。
 */
@Composable
private fun DonateDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val snackbarHostState = LocalSnackbarHostState.current
    val scope = rememberCoroutineScope()
    var saved by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("赞助支持作者") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Image(
                    painter = painterResource(R.drawable.feature_settings_impl_donate_qr),
                    contentDescription = "赞助二维码",
                    modifier = Modifier.width(240.dp),
                )
                Text(
                    text = if (saved) {
                        "已保存到相册，真心感谢你的支持！"
                    } else {
                        "微信或支付宝扫码；也可以保存到相册后再识别。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))
                BlockerTextButton(
                    onClick = {
                        if (saveQrToGallery(context)) {
                            saved = true
                            scope.launch {
                                snackbarHostState.showSnackbar("已保存到相册，谢谢你的支持！")
                            }
                        } else {
                            scope.launch {
                                snackbarHostState.showSnackbar("保存失败，请允许存储权限后再试")
                            }
                        }
                    },
                ) {
                    Text(if (saved) "再保存一次" else "保存到相册")
                }
            }
        },
        confirmButton = {
            BlockerTextButton(onClick = onDismiss) {
                Text("关闭")
            }
        },
    )
}

/** 把赞助二维码写进相册；Android 10 起不需要存储权限。 */
private fun saveQrToGallery(context: Context): Boolean = try {
    val bitmap = BitmapFactory.decodeResource(context.resources, R.drawable.feature_settings_impl_donate_qr)
    when {
        bitmap == null -> false
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "blocker_donate_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Blocker")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri == null) {
                false
            } else {
                resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            }
        }

        else -> {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.insertImage(context.contentResolver, bitmap, "blocker_donate", "Blocker support") != null
        }
    }
} catch (e: Exception) {
    Timber.e(e, "Cannot save the donation QR code")
    false
}

/** 可以整段复制出去的诊断文本，便于在拿不到 adb 的设备上反馈问题。 */
internal fun permissionDiagnosisText(diagnostics: ChannelDiagnostics): String = buildString {
    appendLine("──── 权限诊断 ────")
    appendLine("设置中的工作方式：${diagnostics.selectedKind.label()}")
    appendLine("实际可用通道：${diagnostics.activeKind.label()}")
    appendLine("Root(su)：${diagnostics.rootState.label()}")
    appendLine("Shizuku/Sui：${diagnostics.shizukuState.label()}")
    appendLine("连接尝试次数：${diagnostics.attempts}")
    appendLine("最后一次异常：${diagnostics.lastError ?: "无"}")
    appendLine("日志文件：${diagnostics.logPath.ifEmpty { "尚未生成" }}")
    appendLine()
    appendLine("排查建议：")
    appendLine("· Magisk / KernelSU / APatch：在 root 管理器给 Blocker 授权，设置里选 IFW / PM / IFW+PM。")
    appendLine("· Sui / Shizuku：先启动服务并给 Blocker 授权，设置里选 Shizuku。")
    appendLine("· 两条通道现在都会自动尝试，点「授予权限」可立即重试。")
    appendLine()
    appendLine("──── 运行日志 ────")
    append(diagnostics.logTail.ifEmpty { "（暂无记录，请先点一次「授予权限」）" })
}

private fun TransportKind?.label(): String = when (this) {
    TransportKind.ROOT -> "Root(su)"
    TransportKind.SHIZUKU -> "Shizuku/Sui"
    null -> "无"
}

private fun ChannelState.label(): String = when (this) {
    is ChannelState.Ready -> when (identity) {
        PrivilegedIdentity.ROOT -> "可用（Root）"
        PrivilegedIdentity.SYSTEM -> "可用（系统）"
        PrivilegedIdentity.SHELL -> "可用（Shell，功能受限）"
    }

    is ChannelState.Unavailable -> when (reason) {
        UnavailableReason.NOT_CHECKED -> "未检测"
        UnavailableReason.NOT_RUNNING -> "服务未运行"
        UnavailableReason.DENIED -> "未授权/被拒绝"
        UnavailableReason.UNSUPPORTED_VERSION -> "版本过低"
        UnavailableReason.TIMED_OUT -> "授权超时"
        UnavailableReason.FAILED -> "连接失败"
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
