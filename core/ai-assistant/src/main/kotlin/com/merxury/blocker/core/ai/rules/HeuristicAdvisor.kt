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

package com.merxury.blocker.core.ai.rules

import com.merxury.blocker.core.ai.model.AdviceLevel
import com.merxury.blocker.core.ai.model.AdviceSource
import com.merxury.blocker.core.ai.model.ComponentAdvice
import com.merxury.blocker.core.ai.model.ComponentBriefInput
import java.util.Locale

/**
 * 离线规则没命中时的兜底推断。
 *
 * 只做“这一类组件大概干什么”，不冒充精确结论：结果标记为 [AdviceSource.INFERRED]，
 * 界面上显示为「智能推断」，也仍然算作“未知”，可以继续交给在线解析。
 *
 * 依据只有两条：类名里的关键词，以及组件类型（广播 / 服务 / 活动 / 提供商）。
 */
object HeuristicAdvisor {

    private class Signal(
        val keywords: List<String>,
        val purpose: String,
        val impact: String,
        val level: AdviceLevel,
    )

    private val signals: List<Signal> = listOf(
        Signal(
            keywords = listOf("splash", "welcome", "guide", "intro", "loading"),
            purpose = "启动引导与开屏页面",
            impact = "可能少一次启动过渡，无功能影响",
            level = AdviceLevel.SUGGEST_DISABLE,
        ),
        Signal(
            keywords = listOf("advert", "adsdk", "adhost", "adview", "banner", "interstitial", "reward", "promote", "promotion"),
            purpose = "广告展示相关组件",
            impact = "减少广告弹窗，奖励类功能可能失效",
            level = AdviceLevel.SUGGEST_DISABLE,
        ),
        Signal(
            keywords = listOf("push", "keepalive", "keep_alive", "daemon", "watchdog", "alive", "heartbeat", "wakeup"),
            purpose = "推送与后台保活组件",
            impact = "减少后台唤醒，消息可能延迟",
            level = AdviceLevel.OPTIONAL,
        ),
        Signal(
            keywords = listOf("stat", "analytic", "track", "beacon", "report", "collect", "monitor", "sensor"),
            purpose = "统计与行为埋点组件",
            impact = "停止数据上报，功能不受影响",
            level = AdviceLevel.SUGGEST_DISABLE,
        ),
        Signal(
            keywords = listOf("pay", "billing", "wallet", "purchase", "cashier"),
            purpose = "支付与账单相关组件",
            impact = "关闭后可能无法完成付款",
            level = AdviceLevel.KEEP_ENABLED,
        ),
        Signal(
            keywords = listOf("login", "auth", "oauth", "sso", "signin", "account", "token"),
            purpose = "登录与账号授权组件",
            impact = "关闭后可能无法登录或掉登录",
            level = AdviceLevel.KEEP_ENABLED,
        ),
        Signal(
            keywords = listOf("update", "upgrade", "version", "patch", "install"),
            purpose = "应用更新与升级组件",
            impact = "不影响使用，仅停止自动更新",
            level = AdviceLevel.SUGGEST_DISABLE,
        ),
        Signal(
            keywords = listOf("share", "wxapi", "social", "weibo"),
            purpose = "分享与第三方回调组件",
            impact = "分享可能失效，其余正常",
            level = AdviceLevel.OPTIONAL,
        ),
        Signal(
            keywords = listOf("location", "geo", "gps", "lbs", "map"),
            purpose = "定位与位置服务组件",
            impact = "自动定位可能失效，可手动选择",
            level = AdviceLevel.OPTIONAL,
        ),
        Signal(
            keywords = listOf("crash", "anr", "exception", "bug"),
            purpose = "崩溃捕获与上报组件",
            impact = "仅停止上报，功能不受影响",
            level = AdviceLevel.SUGGEST_DISABLE,
        ),
        Signal(
            keywords = listOf("notify", "notification", "message", "im_"),
            purpose = "消息通知组件",
            impact = "可能收不到通知，按需保留",
            level = AdviceLevel.OPTIONAL,
        ),
        Signal(
            keywords = listOf("sync", "upload", "download", "http", "net_", "request"),
            purpose = "数据同步与网络组件",
            impact = "同步可能变慢或改为手动触发",
            level = AdviceLevel.OPTIONAL,
        ),
        Signal(
            keywords = listOf("permission", "risk", "secure", "guard", "cheat", "detect", "verify"),
            purpose = "安全校验与风控组件",
            impact = "关闭可能触发风控或校验失败",
            level = AdviceLevel.KEEP_ENABLED,
        ),
        Signal(
            keywords = listOf("player", "media", "video", "audio", "camera", "codec"),
            purpose = "音视频与播放组件",
            impact = "播放或录制功能可能不可用",
            level = AdviceLevel.OPTIONAL,
        ),
    )

    fun infer(input: ComponentBriefInput): ComponentAdvice {
        val name = input.componentName.lowercase(Locale.ROOT)
        val signal = signals.firstOrNull { candidate -> candidate.keywords.any { name.contains(it) } }
        val (purpose, impact, level) = if (signal != null) {
            Triple(signal.purpose, signal.impact, signal.level)
        } else {
            byComponentType(input.componentType)
        }
        return ComponentAdvice(
            packageName = input.packageName,
            componentName = input.componentName,
            purposeShort = purpose,
            disableImpactShort = impact,
            level = level,
            source = AdviceSource.INFERRED,
        )
    }

    private fun byComponentType(type: String): Triple<String, String, AdviceLevel> =
        when (type.uppercase(Locale.ROOT)) {
            "SERVICE" -> Triple(
                "后台服务组件，作用未识别",
                "可能影响后台任务，建议先观察",
                AdviceLevel.OPTIONAL,
            )
            "RECEIVER" -> Triple(
                "广播接收器，作用未识别",
                "可能影响自启动或状态同步",
                AdviceLevel.OPTIONAL,
            )
            "ACTIVITY" -> Triple(
                "应用内页面组件，作用未识别",
                "通常由应用内部调用，按需处理",
                AdviceLevel.OPTIONAL,
            )
            "PROVIDER" -> Triple(
                "数据共享组件，作用未识别",
                "关闭可能影响跨应用数据读取",
                AdviceLevel.OPTIONAL,
            )
            else -> Triple(
                "组件作用未识别",
                "建议先保持现状，或用在线解析",
                AdviceLevel.OPTIONAL,
            )
        }
}
