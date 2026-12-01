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

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import com.merxury.blocker.core.model.component.UserId
import com.merxury.blocker.core.model.privileged.ChannelState
import com.merxury.blocker.core.model.system.DeviceUser
import com.merxury.blocker.core.system.LocalPlatformPackages
import com.merxury.blocker.core.system.PlatformPackages
import com.merxury.blocker.core.system.UserNotReachableException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** Reads packages through the app's own PackageManager without waiting for privileged access. */
suspend fun <T> withLocalPackageReads(block: suspend () -> T): T = withContext(LocalPackageReads) { block() }

private object LocalPackageReads : AbstractCoroutineContextElement(Key) {
    object Key : CoroutineContext.Key<LocalPackageReads>
}

/**
 * The [PlatformPackages] the app reads through: [privileged] while the privileged channel is
 * [ChannelState.Ready], which reaches every user, and [local] otherwise, which reaches only the
 * user Blocker runs in. When a privileged read fails with a system/hidden-API error (or returns
 * an empty app list on ROMs like HyperOS), falls back to [local] so the current user's app list
 * stays available while keeping Root ready for IFW/PM component control.
 */
internal class ChannelPlatformPackages(
    private val channel: PrivilegedExecutor,
    private val privileged: PlatformPackages,
    private val local: PlatformPackages,
) : PlatformPackages {

    @Inject constructor(
        channel: PrivilegedExecutor,
        privileged: PrivilegedPlatformPackages,
        local: LocalPlatformPackages,
    ) : this(channel, privileged as PlatformPackages, local as PlatformPackages)

    private suspend fun usePrivileged(): Boolean =
        currentCoroutineContext()[LocalPackageReads.Key] == null &&
            channel.checkedState() is ChannelState.Ready

    private suspend inline fun <T> readWithFallback(
        operation: String,
        crossinline read: suspend PlatformPackages.() -> T,
    ): T {
        if (!usePrivileged()) return local.read()
        return try {
            privileged.read()
        } catch (error: IllegalStateException) {
            Timber.w(error, "Privileged %s failed, falling back to local PackageManager", operation)
            try {
                local.read()
            } catch (_: UserNotReachableException) {
                throw error
            }
        }
    }

    override suspend fun users(): List<DeviceUser> = readWithFallback("users") { users() }

    override suspend fun installedPackages(user: UserId): List<PackageInfo> {
        if (!usePrivileged()) return local.installedPackages(user)
        return try {
            val fromPrivileged = privileged.installedPackages(user)
            if (fromPrivileged.isNotEmpty()) {
                fromPrivileged
            } else {
                Timber.w("Privileged installedPackages(%s) returned empty, falling back to local", user.value)
                try {
                    local.installedPackages(user)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    fromPrivileged
                }
            }
        } catch (error: IllegalStateException) {
            Timber.w(error, "Privileged installedPackages(%s) failed, falling back to local", user.value)
            try {
                local.installedPackages(user)
            } catch (_: UserNotReachableException) {
                throw error
            }
        }
    }

    override suspend fun packageInfo(packageName: String, flags: Int, user: UserId): PackageInfo =
        readWithFallback("packageInfo($packageName)") { packageInfo(packageName, flags, user) }

    override fun archiveInfo(apkPath: String, flags: Int): PackageInfo? = local.archiveInfo(apkPath, flags)

    override suspend fun applicationEnabledSettings(packageNames: List<String>, user: UserId): List<Int?> =
        readWithFallback("applicationEnabledSettings") { applicationEnabledSettings(packageNames, user) }

    override suspend fun componentEnabledSettings(packageName: String, classNames: List<String>, user: UserId): List<Int?> =
        readWithFallback("componentEnabledSettings($packageName)") {
            componentEnabledSettings(packageName, classNames, user)
        }

    override fun label(application: ApplicationInfo): String = local.label(application)
}
