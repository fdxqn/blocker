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

import android.content.Context
import com.merxury.blocker.core.dispatchers.BlockerDispatchers.IO
import com.merxury.blocker.core.dispatchers.Dispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A small, always-on ring buffer of the privileged channel's decisions, mirrored to files under
 * `tmp/` so the log can be pulled off a device that is not attached to a computer.
 *
 * Two copies are written: the app-private `filesDir/tmp/` (always available) and the external
 * app-specific `Android/data/<package>/files/tmp/` (reachable from most file managers). The
 * diagnosis dialog shows the path and lets the user copy the whole tail in one tap.
 */
@Singleton
class DiagnosisLogger @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(IO) ioDispatcher: CoroutineDispatcher,
) {
    private val lock = Any()
    private val writeScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val formatter = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private val lines = ArrayDeque<String>()

    private val internalFile = File(context.filesDir, "tmp/$LOG_NAME")
    private val externalFile = context.getExternalFilesDir(null)?.let { File(it, "tmp/$LOG_NAME") }
    private val targets: List<File> = listOfNotNull(externalFile, internalFile)

    /** The path a file manager can open, or the private one when external storage is missing. */
    val path: String = (externalFile ?: internalFile).absolutePath

    fun log(event: String) {
        val snapshot = synchronized(lock) {
            val line = "${formatter.format(Date())}  $event"
            lines.addLast(line)
            while (lines.size > MAX_LINES) lines.removeFirst()
            lines.joinToString("\n")
        }
        lastSnapshot = snapshot
        // File IO stays off the caller's thread: permission probing also runs on the app scope.
        writeScope.launch {
            val text = "$snapshot\n"
            synchronized(lock) {
                runCatching {
                    targets.forEach { file ->
                        file.parentFile?.mkdirs()
                        file.writeText(text)
                    }
                }
            }
        }
    }

    /** The in-memory tail, even when writing the files failed. */
    @Volatile
    private var lastSnapshot: String = ""

    fun tail(maxLines: Int = 80): String = synchronized(lock) {
        lines.toList().takeLast(maxLines).joinToString("\n")
    }.ifEmpty { lastSnapshot }

    private companion object {
        const val LOG_NAME = "blocker_diagnosis.log"
        const val MAX_LINES = 300
    }
}
