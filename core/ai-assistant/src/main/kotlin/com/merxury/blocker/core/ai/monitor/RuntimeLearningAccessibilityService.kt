package com.merxury.blocker.core.ai.monitor

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.merxury.blocker.core.ai.db.RuntimeEventDao
import com.merxury.blocker.core.ai.db.RuntimeEventEntity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 隐私优先的运行日志学习无障碍服务：
 * - 仅监听 TYPE_WINDOW_STATE_CHANGED 事件的包名与窗口类名；
 * - 绝不读取屏幕文本、输入框或通知正文；
 * - 自动清理 7 天前的历史记录，并识别疑似高频广告页与异常跳出。
 */
@AndroidEntryPoint
class RuntimeLearningAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var runtimeEventDao: RuntimeEventDao

    @Inject
    lateinit var crashGuardMonitor: CrashGuardMonitor

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastPackageName: String = ""
    private var lastTimestamp: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return
        val cls = event.className?.toString().orEmpty()
        val now = System.currentTimeMillis()

        // 防抖：1 秒内同一窗口不重复记录
        if (pkg == lastPackageName && now - lastTimestamp < 1_000L) return

        val isAdSuspect = AD_WINDOW_KEYWORDS.any { cls.contains(it, ignoreCase = true) }
        val isCrashDialog = cls.contains("AppErrorDialog", ignoreCase = true) ||
            cls.contains("Crash", ignoreCase = true)

        val eventType = when {
            isCrashDialog -> "CRASH_SUSPECT"
            isAdSuspect -> "AD_SUSPECT"
            else -> "WINDOW_OPEN"
        }

        val previousPkg = lastPackageName
        lastPackageName = pkg
        lastTimestamp = now

        serviceScope.launch {
            runtimeEventDao.insert(
                RuntimeEventEntity(
                    packageName = pkg,
                    className = cls,
                    eventType = eventType,
                    timestamp = now,
                ),
            )
            // 若检测到系统崩溃弹窗，检查前一个活跃应用是否刚禁用过组件
            if (isCrashDialog && previousPkg.isNotBlank()) {
                crashGuardMonitor.checkSuspectedCrash(previousPkg)
            }
            // 定期裁剪超过 7 天的数据
            val sevenDaysAgo = now - SEVEN_DAYS_MS
            runtimeEventDao.pruneBefore(sevenDaysAgo)
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000
        private val AD_WINDOW_KEYWORDS = listOf(
            "SplashAd",
            "AdActivity",
            "RewardVideo",
            "FullScreenVideo",
            "Interstitial",
            "openadsdk",
            "mobads",
        )
    }
}
