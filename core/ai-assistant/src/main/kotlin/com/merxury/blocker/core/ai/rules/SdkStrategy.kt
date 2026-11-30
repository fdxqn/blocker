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

/**
 * 一键方案。按 SDK 的类别决定关哪些，而不是逐个组件猜——猜错的代价是应用直接不可用。
 *
 * 支付与登录（[SdkCategory.PAYMENT] / [SdkCategory.LOGIN]）在任何方案下都不会被选中，这是硬约束。
 */
enum class SdkStrategy(
    val label: String,
    val description: String,
) {
    ADS_ONLY(
        label = "只去广告",
        description = "关闭广告与归因 SDK，保留推送、统计与登录支付",
    ),
    LEAN_BACKGROUND(
        label = "极简后台",
        description = "广告、归因、统计、推送全部关闭，保留定位与登录支付",
    ),
    CORE_ONLY(
        label = "只留核心",
        description = "除定位、登录、支付外全部关闭，最激进，可能影响消息通知",
    ),
}

object SdkRecommender {

    /** 任何方案都不会碰的类别。 */
    private val protected = setOf(SdkCategory.PAYMENT, SdkCategory.LOGIN)

    fun categoriesFor(strategy: SdkStrategy): Set<SdkCategory> = when (strategy) {
        SdkStrategy.ADS_ONLY -> setOf(SdkCategory.AD, SdkCategory.ATTRIBUTION)
        SdkStrategy.LEAN_BACKGROUND -> setOf(
            SdkCategory.AD,
            SdkCategory.ATTRIBUTION,
            SdkCategory.ANALYTICS,
            SdkCategory.PUSH,
        )
        SdkStrategy.CORE_ONLY -> SdkCategory.entries.toSet() - protected
    }

    /** 该方案会命中的组。只返回还有启用组件的组，避免界面上出现“关闭 0 个”。 */
    fun plan(strategy: SdkStrategy, groups: List<SdkGroup>): List<SdkGroup> {
        val categories = categoriesFor(strategy)
        return groups.filter { it.entry.category in categories && it.enabledCount > 0 }
    }

    /** 该方案会关闭的组件个数，用于在方案卡片上直接给出代价。 */
    fun countToDisable(strategy: SdkStrategy, groups: List<SdkGroup>): Int =
        plan(strategy, groups).sumOf { it.enabledCount }

    /** 该方案涉及的类别统计，用来展示“广告 18 · 归因 3 · 统计 2”。 */
    fun breakdown(strategy: SdkStrategy, groups: List<SdkGroup>): List<Pair<String, Int>> =
        plan(strategy, groups)
            .groupBy { it.entry.category }
            .map { (category, list) -> category.label to list.sumOf { it.enabledCount } }
            .sortedByDescending { it.second }
}
