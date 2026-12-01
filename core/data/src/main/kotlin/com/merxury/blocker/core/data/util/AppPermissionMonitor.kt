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

import com.merxury.blocker.core.data.repository.userdata.UserDataRepository
import com.merxury.blocker.core.di.ApplicationScope
import com.merxury.blocker.core.model.data.ControllerType.SHIZUKU
import com.merxury.blocker.core.model.privileged.ChannelDiagnostics
import com.merxury.blocker.core.model.privileged.ChannelState
import com.merxury.blocker.core.model.privileged.PrivilegedIdentity
import com.merxury.blocker.core.model.privileged.UnavailableReason
import com.merxury.blocker.core.privileged.PrivilegedChannel
import com.merxury.blocker.core.privileged.requestAccess
import com.merxury.blocker.core.privileged.shizuku.ShizukuInitializer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/** Shizuku / Sui sends its binder shortly after our process starts. */
private val BINDER_WAIT = 8.seconds

/** Requests access when a screen first observes [permissionStatus]. Background work uses the
 * channel's separate connection check, which only uses a previously granted permission.
 */
@Singleton
class AppPermissionMonitor @Inject constructor(
    userDataRepository: UserDataRepository,
    private val shizukuInitializer: ShizukuInitializer,
    private val channel: PrivilegedChannel,
    @ApplicationScope appScope: CoroutineScope,
) : PermissionMonitor {

    @OptIn(ExperimentalCoroutinesApi::class)
    override val permissionStatus: Flow<PermissionStatus> = userDataRepository.userData
        .map { it.controllerType }
        .distinctUntilChanged()
        .transformLatest { type ->
            if (type == SHIZUKU) {
                // Waiting without a bound used to leave this flow suspended forever when Shizuku
                // was not running, so no later state change could ever reach the UI.
                try {
                    withTimeoutOrNull(BINDER_WAIT) { shizukuInitializer.awaitBinder() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Waiting for the Shizuku/Sui binder failed")
                }
            }
            // requestAccess never throws for a broken third-party root channel, and the active
            // channel probes the other transport itself when the chosen one is unavailable.
            emit(channel.requestAccess().toPermissionStatus())
            emitAll(channel.state.map { it.toPermissionStatus() })
        }
        .distinctUntilChanged()
        .shareIn(appScope, SharingStarted.Lazily, replay = 1)

    /** 把通道状态里的失败原因透出来，界面据此给出可执行的提示。 */
    override val unavailableReason: Flow<UnavailableReason?> = channel.state
        .map { state -> (state as? ChannelState.Unavailable)?.reason }
        .distinctUntilChanged()
        .shareIn(appScope, SharingStarted.Lazily, replay = 1)

    /** 两条特权通道的实测结果，供「权限诊断」对话框展示。 */
    override val accessDiagnostics: Flow<ChannelDiagnostics> = channel.diagnostics

    private fun ChannelState.toPermissionStatus(): PermissionStatus = when (this) {
        is ChannelState.Unavailable -> PermissionStatus.NO_PERMISSION

        is ChannelState.Ready -> when (identity) {
            PrivilegedIdentity.ROOT -> PermissionStatus.ROOT_USER
            PrivilegedIdentity.SYSTEM -> PermissionStatus.SYSTEM_USER
            PrivilegedIdentity.SHELL -> PermissionStatus.SHELL_USER
        }
    }
}
