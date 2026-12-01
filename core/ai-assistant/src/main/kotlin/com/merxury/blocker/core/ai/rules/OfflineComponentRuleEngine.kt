package com.merxury.blocker.core.ai.rules

import com.merxury.blocker.core.ai.model.AdviceLevel
import com.merxury.blocker.core.ai.model.AdviceSource
import com.merxury.blocker.core.ai.model.ComponentAdvice
import com.merxury.blocker.core.ai.model.ComponentBriefInput
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class OfflineRuleItem(
    val keyword: String,
    val purposeShort: String,
    val disableImpactShort: String,
    val level: AdviceLevel,
)

/**
 * 默认离线规则匹配引擎：
 * 0 延迟、0 流量、0 费用，优先覆盖高频广告、推送、统计、定位、支付与核心登录组件。
 */
@Singleton
class OfflineComponentRuleEngine @Inject constructor() {

    private val json = Json { ignoreUnknownKeys = true }
    private val customRules = mutableListOf<OfflineRuleItem>()

    /** 目录里的每个前缀都展开成一条规则，界面文案与分组共用同一份来源。 */
    private val catalogRules: List<OfflineRuleItem> = SdkCatalog.entries.flatMap { entry ->
        entry.prefixes.map { prefix ->
            OfflineRuleItem(
                keyword = prefix,
                purposeShort = entry.purpose,
                disableImpactShort = entry.impact,
                level = entry.level,
            )
        }
    }

    private val builtInRules: List<OfflineRuleItem> = catalogRules + listOf(
        // 广告 SDK
        OfflineRuleItem("com.bytedance.sdk.openadsdk", "穿山甲开屏与信息流广告组件", "减少广告弹出，不影响核心功能", AdviceLevel.SUGGEST_DISABLE),
        OfflineRuleItem("com.qq.e.ads", "腾讯优量汇广告加载组件", "减少开屏和横幅广告，不影响主功能", AdviceLevel.SUGGEST_DISABLE),
        OfflineRuleItem("com.kwad.sdk", "快手联盟广告展示组件", "减少推广广告，不影响正常使用", AdviceLevel.SUGGEST_DISABLE),
        OfflineRuleItem("com.baidu.mobads", "百度联盟广告投放组件", "减少应用内广告，不影响主要功能", AdviceLevel.SUGGEST_DISABLE),
        OfflineRuleItem("com.google.android.gms.ads", "Google AdMob 广告组件", "拦截谷歌广告，不影响基础功能", AdviceLevel.SUGGEST_DISABLE),
        OfflineRuleItem("com.mbridge.msdk", "Mintegral 第三方广告组件", "减少插屏广告，不影响日常使用", AdviceLevel.SUGGEST_DISABLE),
        OfflineRuleItem("com.sigmob.sdk", "Sigmob 激励与插屏广告组件", "减少广告弹出，激励视频可能不可用", AdviceLevel.SUGGEST_DISABLE),
        OfflineRuleItem("com.beizi.fusion", "倍孜聚合广告分发组件", "减少开屏摇一摇广告，无明显副作用", AdviceLevel.SUGGEST_DISABLE),

        // 统计与埋点
        OfflineRuleItem("com.umeng.analytics", "友盟行为统计与埋点服务", "停止数据上报，不影响应用功能", AdviceLevel.SUGGEST_DISABLE),
        OfflineRuleItem("com.umeng.commonsdk", "友盟基础采集与设备识别组件", "减少后台采集，不影响核心使用", AdviceLevel.SUGGEST_DISABLE),
        OfflineRuleItem("com.tencent.bugly", "腾讯 Bugly 崩溃日志上报组件", "仅停止上报崩溃，不影响正常使用", AdviceLevel.SUGGEST_DISABLE),
        OfflineRuleItem("com.sensorsdata.analytics", "神策用户行为埋点统计组件", "减少行为追踪，不影响主功能", AdviceLevel.SUGGEST_DISABLE),
        OfflineRuleItem("com.google.firebase.analytics", "Firebase 使用数据统计组件", "停止统计上报，不影响核心功能", AdviceLevel.SUGGEST_DISABLE),
        OfflineRuleItem("com.flurry.android", "Flurry 统计与广告分析组件", "减少后台统计，不影响使用", AdviceLevel.SUGGEST_DISABLE),

        // 推送与后台保活
        OfflineRuleItem("cn.jpush.android", "极光第三方推送与保活服务", "减少后台唤醒，可能延迟收到推送", AdviceLevel.OPTIONAL),
        OfflineRuleItem("com.igexin.sdk", "个推消息推送与链式唤醒组件", "大幅减少后台自启，可能漏收通知", AdviceLevel.OPTIONAL),
        OfflineRuleItem("com.xiaomi.mipush", "小米系统级推送通道服务", "影响小米手机离线消息通知", AdviceLevel.OPTIONAL),
        OfflineRuleItem("com.huawei.hms.push", "华为 HMS 消息推送服务", "影响华为设备及时收到通知", AdviceLevel.OPTIONAL),
        OfflineRuleItem("com.heytap.msp.push", "OPPO/一加系统推送通道", "影响离线推送通知接收", AdviceLevel.OPTIONAL),
        OfflineRuleItem("com.vivo.push", "vivo 系统推送通道服务", "影响离线推送通知接收", AdviceLevel.OPTIONAL),
        OfflineRuleItem("com.taobao.accs", "阿里系长连接与保活通道", "减少后台耗电，消息推送可能变慢", AdviceLevel.OPTIONAL),
        OfflineRuleItem("org.android.agoo", "阿里系后台消息拉活组件", "减少自启唤醒，离线通知可能延迟", AdviceLevel.OPTIONAL),

        // 定位与地图
        OfflineRuleItem("com.amap.api.location", "高德后台定位服务", "无法自动获取位置，可手动选城市", AdviceLevel.OPTIONAL),
        OfflineRuleItem("com.baidu.location", "百度定位后台服务", "自动定位失效，不影响手动操作", AdviceLevel.OPTIONAL),
        OfflineRuleItem("com.tencent.map.geolocation", "腾讯定位服务组件", "附近推荐与定位失效，其余正常", AdviceLevel.OPTIONAL),

        // 核心支付与登录（高风险）
        OfflineRuleItem("com.alipay.sdk", "支付宝快捷支付核心组件", "关闭后无法调起支付宝付款", AdviceLevel.KEEP_ENABLED),
        OfflineRuleItem("WXPayEntryActivity", "微信支付结果回调入口", "关闭后微信支付可能卡死或失败", AdviceLevel.KEEP_ENABLED),
        OfflineRuleItem("WXEntryActivity", "微信登录与分享回调入口", "关闭后无法使用微信快捷登录", AdviceLevel.KEEP_ENABLED),
        OfflineRuleItem("com.tencent.tauth.AuthActivity", "QQ 快捷登录授权入口", "关闭后无法用 QQ 登录账号", AdviceLevel.KEEP_ENABLED),
        OfflineRuleItem("androidx.core.content.FileProvider", "系统安全文件共享组件", "关闭会导致安装更新或分享图片崩溃", AdviceLevel.KEEP_ENABLED),
    )

    /**
     * 支持动态导入外部扩展规则（如基于 LibChecker/Blocker 导出的中文精简规则 JSON）。
     */
    fun loadExtraRulesJson(rawJson: String) {
        runCatching {
            val parsed = json.decodeFromString<List<OfflineRuleItem>>(rawJson)
            customRules.clear()
            customRules.addAll(parsed)
        }
    }

    /** 规则命中就用规则，没命中就退回关键词推断，保证每个组件都有说明。 */
    fun matchOrInfer(input: ComponentBriefInput): ComponentAdvice =
        match(input) ?: HeuristicAdvisor.infer(input)

    fun match(input: ComponentBriefInput): ComponentAdvice? {
        val fullName = input.componentName
        val allRules = customRules + builtInRules
        val matched = allRules.firstOrNull { rule ->
            fullName.contains(rule.keyword, ignoreCase = true)
        }
        if (matched != null) {
            return ComponentAdvice(
                packageName = input.packageName,
                componentName = input.componentName,
                purposeShort = matched.purposeShort,
                disableImpactShort = matched.disableImpactShort,
                level = matched.level,
                source = AdviceSource.OFFLINE_RULE,
            )
        }

        // 兜底启发式：基于 Intent Action 与常见命名模式给出基础判断
        val actions = input.intentActions
        return when {
            actions.any { it.endsWith("BOOT_COMPLETED") || it.endsWith("LOCKED_BOOT_COMPLETED") } ->
                ComponentAdvice(
                    packageName = input.packageName,
                    componentName = input.componentName,
                    purposeShort = "开机自动启动接收器",
                    disableImpactShort = "阻止开机自启，不影响手动打开",
                    level = AdviceLevel.SUGGEST_DISABLE,
                    source = AdviceSource.OFFLINE_RULE,
                )

            fullName.contains("SplashAd", ignoreCase = true) ||
                fullName.contains("AdActivity", ignoreCase = true) ||
                fullName.contains("AdService", ignoreCase = true) ->
                ComponentAdvice(
                    packageName = input.packageName,
                    componentName = input.componentName,
                    purposeShort = "疑似应用内广告展示组件",
                    disableImpactShort = "减少广告弹窗，少数应用可能跳页失败",
                    level = AdviceLevel.SUGGEST_DISABLE,
                    source = AdviceSource.OFFLINE_RULE,
                )

            actions.any { it == "android.intent.action.MAIN" } ->
                ComponentAdvice(
                    packageName = input.packageName,
                    componentName = input.componentName,
                    purposeShort = "应用主桌面启动入口",
                    disableImpactShort = "关闭后桌面图标消失且无法打开",
                    level = AdviceLevel.KEEP_ENABLED,
                    source = AdviceSource.OFFLINE_RULE,
                )

            else -> null
        }
    }
}
