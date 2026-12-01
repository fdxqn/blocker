/*
 * Copyright 2025 Blocker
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

package com.merxury.blocker.core.data.util

import com.merxury.blocker.core.model.privileged.ChannelDiagnostics
import com.merxury.blocker.core.model.privileged.UnavailableReason
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Utility for reporting permission status
 */

interface PermissionMonitor {
    val permissionStatus: Flow<PermissionStatus>

    /**
     * 没有权限时的具体原因，用于给出可执行的提示。
     *
     * 默认实现返回 null（不区分），只有在能读到通道状态的实现里才有值。
     */
    val unavailableReason: Flow<UnavailableReason?>
        get() = flowOf(null)

    /** 两条特权通道的实测结果。测试用的假实现返回空快照。 */
    val accessDiagnostics: Flow<ChannelDiagnostics>
        get() = flowOf(ChannelDiagnostics.EMPTY)
}
