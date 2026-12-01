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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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

    private val retryTrigger = MutableStateFlow(0L)
    private val _lastErrorDetail = MutableStateFlow<String?>(null)

    override val lastErrorDetail: Flow<String?> = _lastErrorDetail.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    override val permissionStatus: Flow<PermissionStatus> = combine(
        userDataRepository.userData.map { it.controllerType }.distinctUntilChanged(),
        retryTrigger,
    ) { type, _ -> type }
        .transformLatest { type ->
            var state = connectSafely()
            if (type == SHIZUKU && state == ChannelState.Unavailable(UnavailableReason.NOT_RUNNING)) {
                emit(PermissionStatus.NO_PERMISSION)
                // Bounded single wait: if Shizuku/Sui is not installed or not started, exit cleanly
                // to emitAll(channel.state) and let ON_RESUME / Retry reconnect later.
                val arrived = try {
                    withTimeoutOrNull(BINDER_WAIT) { shizukuInitializer.awaitBinder() } != null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Waiting for the Shizuku/Sui binder failed")
                    false
                }
                if (arrived) {
                    state = connectSafely()
                }
            }
            emitAll(channel.state.map { it.toPermissionStatus() })
        }
        .distinctUntilChanged()
        .shareIn(appScope, SharingStarted.Lazily, replay = 1)

    override fun retryConnect() {
        retryTrigger.value += 1
    }

    /**
     * 连接特权通道时不把异常放出去，同时记录完整日志并暴露简短错误摘要，
     * 避免第三方 Root 方案（如 Sui / KernelSU / APatch）异常时闪退或无从排查。
     */
    private suspend fun connectSafely(): ChannelState = try {
        _lastErrorDetail.value = null
        channel.requestAccess().also { result ->
            if (result is ChannelState.Ready) {
                _lastErrorDetail.value = null
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (error: Throwable) {
        Timber.e(error, "Failed to connect privileged channel")
        val detail = listOfNotNull(
            error::class.simpleName,
            error.message?.takeIf { it.isNotBlank() }?.take(120),
        ).joinToString(": ")
        _lastErrorDetail.value = detail.ifBlank { null }
        ChannelState.Unavailable(UnavailableReason.FAILED)
    }

    /** 把通道状态里的失败原因透出来，界面据此给出可执行的提示。 */
    override val unavailableReason: Flow<UnavailableReason?> = channel.state
        .map { state -> (state as? ChannelState.Unavailable)?.reason }
        .distinctUntilChanged()
        .shareIn(appScope, SharingStarted.Lazily, replay = 1)

    /** 两条特权通道的实测结果与诊断日志，设置页「权限诊断」用它一键复制排查信息。 */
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
