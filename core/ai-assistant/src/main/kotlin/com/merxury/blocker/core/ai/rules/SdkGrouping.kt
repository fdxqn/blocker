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
 * 一个 SDK 在某个应用里的全部组件。
 *
 * @property enabledCount 其中仍处于启用状态的数量；等于 [classNames] 的大小时表示整组都开着
 */
data class SdkGroup(
    val entry: SdkEntry,
    val classNames: List<String>,
    val enabledCount: Int,
) {
    val isFullyDisabled: Boolean get() = enabledCount == 0
    val isFullyEnabled: Boolean get() = enabledCount == classNames.size
}

/**
 * 把组件的类名按 SDK 目录聚合成组。
 *
 * 未命中目录的组件不参与分组 —— 逐个猜“这个类是不是广告”然后批量关掉，风险远大于收益。
 */
object SdkGrouping {

    fun group(components: List<SdkComponent>): List<SdkGroup> {
        val matched = components.mapNotNull { component ->
            SdkCatalog.match(component.className)?.let { entry -> entry.id to component }
        }
        return matched
            .groupBy({ it.first }, { it.second })
            .mapNotNull { (id, members) ->
                val entry = SdkCatalog.byId(id) ?: return@mapNotNull null
                SdkGroup(
                    entry = entry,
                    classNames = members.map { it.className },
                    enabledCount = members.count { it.enabled },
                )
            }
            .sortedWith(
                compareBy({ it.entry.category.ordinal }, { -it.classNames.size }),
            )
    }
}

/** 分组只需要类名与开关状态，不依赖 UI 层的行模型。 */
data class SdkComponent(val className: String, val enabled: Boolean)
