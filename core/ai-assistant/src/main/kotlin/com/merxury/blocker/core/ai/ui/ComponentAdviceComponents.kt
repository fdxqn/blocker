package com.merxury.blocker.core.ai.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.merxury.blocker.core.ai.model.AdviceLevel
import com.merxury.blocker.core.ai.model.AdviceSource
import com.merxury.blocker.core.designsystem.component.BlockerButton
import com.merxury.blocker.core.designsystem.component.BlockerOutlinedButton
import com.merxury.blocker.core.designsystem.component.BlockerTextButton
import com.merxury.blocker.core.ai.model.ComponentAdvice

/** 徽章配色预先算好，避免每次重组都构造颜色对象。 */
private object BadgeColors {
    val Disable = Badge(Color(0xFFE6F4EA), Color(0xFF137333))
    val Optional = Badge(Color(0xFFFEF7E0), Color(0xFFB06000))
    val Keep = Badge(Color(0xFFFCE8E6), Color(0xFFC5221F))
}

private class Badge(val background: Color, val foreground: Color)

/**
 * 挂载在 Blocker 每个组件列表项下方的简短中文说明区。
 * 格式：建议标签 + 作用（<=18字） + 关闭影响（<=20字）。
 */
@Composable
fun ComponentAdviceBanner(
    advice: ComponentAdvice,
    modifier: Modifier = Modifier,
    showPurpose: Boolean = true,
    isAnalyzing: Boolean = false,
    onAnalyzeSingle: (() -> Unit)? = null,
) {
    val badge = when (advice.level) {
        AdviceLevel.SUGGEST_DISABLE -> BadgeColors.Disable
        AdviceLevel.OPTIONAL -> BadgeColors.Optional
        AdviceLevel.KEEP_ENABLED -> BadgeColors.Keep
    }
    val badgeBg = badge.background
    val badgeFg = badge.foreground

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = advice.level.labelZh,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeFg,
                    modifier = Modifier
                        .background(badgeBg, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                if (showPurpose) {
                    Text(
                        text = "作用：${advice.purposeShort}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                if (advice.source == AdviceSource.INFERRED && onAnalyzeSingle != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.clickable(enabled = !isAnalyzing, onClick = onAnalyzeSingle),
                    ) {
                        Text(
                            text = if (isAnalyzing) "解析中" else "AI 解读",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = advice.source.labelZh,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "关闭影响：${advice.disableImpactShort}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 组件列表顶部的“一键解析未知组件”操作条。
 */
@Composable
fun OneClickAnalyzeBar(
    unknownCount: Int,
    isAnalyzing: Boolean,
    onAnalyzeClick: () -> Unit,
    onOpenAiSettings: () -> Unit,
    modifier: Modifier = Modifier,
    progressDone: Int = 0,
    progressTotal: Int = 0,
    selectedCount: Int = 0,
    selectedUnknownCount: Int = 0,
) {
    val hasSelection = selectedCount > 0
    val canAnalyze = !isAnalyzing && if (hasSelection) selectedUnknownCount > 0 else unknownCount > 0
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(
                text = when {
                    isAnalyzing && progressTotal > 0 ->
                        "正在解析 $progressDone / $progressTotal 个组件"
                    hasSelection && selectedUnknownCount > 0 ->
                        "已选 $selectedCount 个组件（$selectedUnknownCount 个待解读）"
                    hasSelection ->
                        "已选 $selectedCount 个组件均已解读"
                    unknownCount > 0 ->
                        "还有 $unknownCount 个未知组件待解读"
                    else ->
                        "当前列表组件已全部解读"
                },
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = when {
                    isAnalyzing -> "逐批提交，完成的结果会立刻写回本地缓存"
                    hasSelection -> "点击右侧仅解读所选的未知组件"
                    else -> "离线规则优先，每次最多解析 60 个，也可单点或长按多选解读"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (isAnalyzing && progressTotal > 0) {
                LinearProgressIndicator(
                    progress = { progressDone.toFloat() / progressTotal },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                BlockerOutlinedButton(onClick = onOpenAiSettings) {
                    Text("模型")
                }
                Spacer(modifier = Modifier.width(8.dp))
                BlockerButton(
                    onClick = onAnalyzeClick,
                    enabled = canAnalyze,
                ) {
                    if (isAnalyzing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("解析中")
                    } else {
                        Text(if (hasSelection) "解读选中" else "一键解析")
                    }
                }
            }
        }
    }
}

/**
 * Android 13–17 侧载应用“受限设置”分步解锁引导弹窗。
 */
@Composable
fun RestrictedSettingsGuideDialog(
    context: Context,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("解锁无障碍受限设置（Android 13–17）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("侧载安装的 APK 默认被系统限制开启无障碍，按以下 3 步即可解锁：")
                Text("1. 点击下方「打开应用信息」")
                Text("2. 点击页面右上角「⋮ 更多」→ 选择「允许受限设置」并验证密码")
                Text("3. 返回点击「打开无障碍设置」，启用「组件运行日志学习助手」")
            }
        },
        confirmButton = {
            BlockerButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                },
            ) {
                Text("打开无障碍设置")
            }
        },
        dismissButton = {
            Row {
                BlockerTextButton(
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                    },
                ) {
                    Text("打开应用信息")
                }
                BlockerTextButton(onClick = onDismiss) {
                    Text("稍后再说")
                }
            }
        },
    )
}
