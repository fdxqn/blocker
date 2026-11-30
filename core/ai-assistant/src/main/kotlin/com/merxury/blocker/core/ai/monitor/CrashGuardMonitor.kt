package com.merxury.blocker.core.ai.monitor

import com.merxury.blocker.core.ai.db.CrashGuardDao
import com.merxury.blocker.core.ai.db.CrashGuardRecordEntity
import com.merxury.blocker.core.ai.db.RuntimeEventDao
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

data class CrashRecoveryAlert(
    val packageName: String,
    val suspectComponents: List<String>,
)

/**
 * 防崩保险丝与 7 天运行日志摘要生成器。
 * 禁用组件后 24 小时内若检测到该应用发生崩溃，发送恢复提示事件，由 UI 弹窗引导一键恢复。
 */
@Singleton
class CrashGuardMonitor @Inject constructor(
    private val crashGuardDao: CrashGuardDao,
    private val runtimeEventDao: RuntimeEventDao,
) {
    private val _recoveryAlerts = MutableSharedFlow<CrashRecoveryAlert>(extraBufferCapacity = 4)
    val recoveryAlerts: SharedFlow<CrashRecoveryAlert> = _recoveryAlerts.asSharedFlow()

    suspend fun recordRecentDisable(packageName: String, componentName: String) {
        crashGuardDao.insert(
            CrashGuardRecordEntity(
                packageName = packageName,
                componentName = componentName,
                disabledAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun markRestored(packageName: String, componentName: String) {
        crashGuardDao.markRestored(packageName, componentName)
    }

    suspend fun checkSuspectedCrash(packageName: String) {
        val windowStart = System.currentTimeMillis() - GUARD_WINDOW_MS
        val recentDisables = crashGuardDao.getRecentActiveDisables(packageName, windowStart)
        if (recentDisables.isNotEmpty()) {
            _recoveryAlerts.tryEmit(
                CrashRecoveryAlert(
                    packageName = packageName,
                    suspectComponents = recentDisables.map { it.componentName }.distinct(),
                ),
            )
        }
    }

    /**
     * 汇总最近 7 天脱敏统计，供 AI 生成个性化优化建议。
     */
    suspend fun buildSevenDayDigest(): String {
        val since = System.currentTimeMillis() - SEVEN_DAYS_MS
        val events = runtimeEventDao.getEventsSince(since)
        if (events.isEmpty()) return "近 7 天暂无记录到的应用运行事件。"

        val byPackage = events.groupBy { it.packageName }
        val lines = byPackage.entries
            .sortedByDescending { it.value.size }
            .take(15)
            .map { (pkg, list) ->
                val adCount = list.count { it.eventType == "AD_SUSPECT" }
                val crashCount = list.count { it.eventType == "CRASH_SUSPECT" }
                "- $pkg: 打开窗口 ${list.size} 次, 疑似广告页 $adCount 次, 疑似崩溃 $crashCount 次"
            }
        return "近 7 天应用运行脱敏摘要：\n" + lines.joinToString("\n")
    }

    companion object {
        private const val GUARD_WINDOW_MS = 24L * 60 * 60 * 1000
        private const val SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000
    }
}
