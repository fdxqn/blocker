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

package com.merxury.blocker.core.privileged

import com.merxury.blocker.core.datastore.BlockerPreferencesDataSource
import com.merxury.blocker.core.di.ApplicationScope
import com.merxury.blocker.core.model.data.ControllerType
import com.merxury.blocker.core.model.privileged.CallFailure
import com.merxury.blocker.core.model.privileged.CallResult
import com.merxury.blocker.core.model.privileged.ChannelDiagnostics
import com.merxury.blocker.core.model.privileged.ChannelState
import com.merxury.blocker.core.model.privileged.TransportKind
import com.merxury.blocker.core.model.privileged.UnavailableReason
import com.merxury.blocker.core.privileged.root.RootTransport
import com.merxury.blocker.core.privileged.shizuku.ShizukuTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The channel for the controller type the user chose: the root transport for the types that work
 * through `su`, the Shizuku transport for Shizuku / Sui.
 *
 * A mismatch between the chosen controller and what the device actually provides used to leave
 * Blocker permanently without access: Magisk root with the Shizuku controller, or Sui with a root
 * controller, both have no working `su` or binder respectively. When the chosen transport cannot
 * connect, this class now probes the other one and serves calls through it. That fallback lives
 * only in this process; the preference in settings is left untouched, and changing it clears the
 * fallback.
 *
 * Every connection is also guarded. A third-party root implementation can throw from its binder
 * calls, and an exception escaping here used to crash the app right after the user granted access.
 */
@Singleton
internal class ActivePrivilegedChannel(
    private val controllerTypes: Flow<ControllerType>,
    private val root: PrivilegedTransport,
    private val shizuku: PrivilegedTransport,
    private val scope: CoroutineScope,
    private val logger: DiagnosisLogger,
) : PrivilegedChannel,
    PrivilegedExecutor {

    @Inject constructor(
        preferences: BlockerPreferencesDataSource,
        root: RootTransport,
        shizuku: ShizukuTransport,
        @ApplicationScope scope: CoroutineScope,
        logger: DiagnosisLogger,
    ) : this(preferences.userData.map { it.controllerType }, root, shizuku, scope, logger)

    /** Set when the chosen transport fails but the other one works. */
    private val fallback = MutableStateFlow<PrivilegedTransport?>(null)

    private val mutableDiagnostics = MutableStateFlow(ChannelDiagnostics.EMPTY)
    override val diagnostics: StateFlow<ChannelDiagnostics> = mutableDiagnostics.asStateFlow()

    private val transports: Flow<PrivilegedTransport> = controllerTypes.map(::transportFor).distinctUntilChanged()

    private val selected: StateFlow<PrivilegedTransport?> = combine(
        // A new controller choice wins over any fallback from the previous one.
        transports.onEach { fallback.value = null },
        fallback,
    ) { chosen, overridden -> overridden ?: chosen }
        .catch { Timber.e(it, "Cannot read the controller type") }
        .stateIn(scope, SharingStarted.Eagerly, null)

    @OptIn(ExperimentalCoroutinesApi::class)
    override val state: StateFlow<ChannelState> = selected
        .flatMapLatest { it?.state ?: flowOf(NOT_CHECKED) }
        .stateIn(scope, SharingStarted.Eagerly, NOT_CHECKED)

    init {
        logEvent("进程启动；日志文件：${logger.path}")
        // At process start, and whenever the selection changes, quietly acquire the channel and
        // look for a working fallback if the chosen one is unavailable.
        scope.launch { selected.filterNotNull().collectLatest { connectIfGranted() } }
        scope.launch {
            var previousRoot: ChannelState? = null
            var previousShizuku: ChannelState? = null
            combine(root.state, shizuku.state) { rootState, shizukuState -> rootState to shizukuState }
                .collect { (rootState, shizukuState) ->
                    if (rootState != previousRoot) {
                        logEvent("Root(su) 通道状态 → ${describe(rootState)}")
                        previousRoot = rootState
                    }
                    if (shizukuState != previousShizuku) {
                        logEvent("Shizuku/Sui 通道状态 → ${describe(shizukuState)}")
                        previousShizuku = shizukuState
                    }
                    updateDiagnostics {
                        it.copy(rootState = rootState, shizukuState = shizukuState)
                    }
                }
        }
        scope.launch {
            controllerTypes.collect { type ->
                logEvent("设置中的工作方式 → ${type.name}（${describe(kindOf(type))}）")
                updateDiagnostics { it.copy(selectedKind = kindOf(type)) }
            }
        }
    }

    override suspend fun connect(): ChannelState = connectInternal(promptsAllowed = true)

    override suspend fun connectIfGranted(): ChannelState = connectInternal(promptsAllowed = false)

    private suspend fun connectInternal(promptsAllowed: Boolean): ChannelState {
        val chosen = current() ?: return unavailable(UnavailableReason.FAILED)
        val chosenName = describe(kindOf(chosen))
        logEvent("开始获取权限（${if (promptsAllowed) "用户点击/前台" else "静默"}），首选 ${chosenName}")
        updateDiagnostics { it.copy(attempts = it.attempts + 1, lastError = null) }

        val readyNow = (chosen.state.value as? ChannelState.Ready)?.takeIf { chosen.isConnectionCurrent() }
        if (readyNow != null) {
            logEvent("首选 ${chosenName} 已有可用连接：${describe(readyNow)}")
            updateDiagnostics { it.copy(activeKind = kindOf(chosen)) }
            return readyNow
        }

        val primary = connectSafely(chosen, promptsAllowed)
        logEvent("首选 ${chosenName} 结果：${describe(primary)}")
        if (primary is ChannelState.Ready) {
            updateDiagnostics { it.copy(activeKind = kindOf(chosen)) }
            return primary
        }

        // The chosen controller cannot serve calls. Try the other service so a device with only
        // Magisk/KernelSU root, or only Sui/Shizuku, still works without changing any setting.
        val other = if (chosen === root) shizuku else root
        val otherName = describe(kindOf(other))
        val alternate = connectSafely(other, promptsAllowed)
        logEvent("备用 ${otherName} 结果：${describe(alternate)}")
        if (alternate is ChannelState.Ready) {
            logEvent("已自动切换到 ${otherName}（不修改设置中的工作方式）")
            fallback.value = other
            updateDiagnostics { it.copy(activeKind = kindOf(other)) }
            return alternate
        }

        logEvent("两条通道都不可用，界面保持「需要权限」；请查看上方原因")
        updateDiagnostics { it.copy(activeKind = null) }
        return primary
    }

    /** Never lets a broken root implementation escape into a ViewModel coroutine. */
    private suspend fun connectSafely(transport: PrivilegedTransport, promptsAllowed: Boolean): ChannelState = try {
        if (promptsAllowed) transport.connect() else transport.connectIfGranted()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        recordFailure(transport, e)
        unavailable(UnavailableReason.FAILED)
    }

    private fun recordFailure(transport: PrivilegedTransport, error: Throwable) {
        Timber.w(error, "A privileged transport threw while connecting")
        val message = "${error.javaClass.simpleName}: ${error.message?.take(180) ?: "no message"}"
        logEvent("${describe(kindOf(transport))} 抛出异常：$message\n${error.stackTrace.take(6).joinToString("\n") { "    at $it" }}")
        val failed = unavailable(UnavailableReason.FAILED)
        updateDiagnostics { snapshot ->
            snapshot.copy(
                lastError = message,
                rootState = if (transport === root) failed else snapshot.rootState,
                shizukuState = if (transport === shizuku) failed else snapshot.shizukuState,
            )
        }
    }

    override suspend fun <R> execute(call: PrivilegedCall<R>): CallResult<R> = try {
        current()?.execute(call) ?: CallResult.Failure(CallFailure.ChannelUnavailable)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Timber.w(e, "A privileged call threw")
        CallResult.Failure(CallFailure.ChannelUnavailable)
    }

    override suspend fun <R> executeIfReady(call: PrivilegedCall<R>): CallResult<R> = try {
        current()?.executeIfReady(call) ?: CallResult.Failure(CallFailure.ChannelUnavailable)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Timber.w(e, "A privileged call threw")
        CallResult.Failure(CallFailure.ChannelUnavailable)
    }

    override suspend fun checkedState(): ChannelState = try {
        current()?.checkedState() ?: unavailable(UnavailableReason.FAILED)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Timber.w(e, "Checking the privileged channel threw")
        unavailable(UnavailableReason.FAILED)
    }

    /** The chosen transport, waiting for the first read of the choice. Null when it cannot be read. */
    private suspend fun current(): PrivilegedTransport? = selected.value ?: readTransport()

    private suspend fun readTransport(): PrivilegedTransport? = try {
        transports.first()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.e(e, "Cannot read the controller type")
        null
    }

    private fun kindOf(transport: PrivilegedTransport?): TransportKind? = when (transport) {
        root -> TransportKind.ROOT
        shizuku -> TransportKind.SHIZUKU
        else -> null
    }

    private fun kindOf(type: ControllerType): TransportKind = when (type) {
        ControllerType.SHIZUKU -> TransportKind.SHIZUKU
        else -> TransportKind.ROOT
    }

    private fun transportFor(type: ControllerType): PrivilegedTransport = when (type) {
        ControllerType.PM, ControllerType.IFW, ControllerType.IFW_PLUS_PM -> root
        ControllerType.SHIZUKU -> shizuku
    }

    private fun updateDiagnostics(transform: (ChannelDiagnostics) -> ChannelDiagnostics) {
        mutableDiagnostics.update(transform)
    }

    private fun logEvent(message: String) {
        logger.log(message)
        updateDiagnostics { it.copy(logTail = logger.tail(80), logPath = logger.path) }
    }

    private fun describe(state: ChannelState): String = when (state) {
        is ChannelState.Ready -> "可用（${state.identity.name}）"
        is ChannelState.Unavailable -> when (state.reason) {
            UnavailableReason.NOT_CHECKED -> "未检测"
            UnavailableReason.NOT_RUNNING -> "服务未运行"
            UnavailableReason.DENIED -> "未授权/被拒绝"
            UnavailableReason.UNSUPPORTED_VERSION -> "版本过低"
            UnavailableReason.TIMED_OUT -> "授权超时"
            UnavailableReason.FAILED -> "连接失败"
        }
    }

    private fun describe(kind: TransportKind?): String = when (kind) {
        TransportKind.ROOT -> "Root(su)"
        TransportKind.SHIZUKU -> "Shizuku/Sui"
        null -> "未知通道"
    }

    private fun unavailable(reason: UnavailableReason) = ChannelState.Unavailable(reason)

    private companion object {
        val NOT_CHECKED = ChannelState.Unavailable(UnavailableReason.NOT_CHECKED)
    }
}
