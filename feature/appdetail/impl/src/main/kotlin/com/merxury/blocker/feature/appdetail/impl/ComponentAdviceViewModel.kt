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

package com.merxury.blocker.feature.appdetail.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.merxury.blocker.core.ai.model.ComponentAdvice
import com.merxury.blocker.core.ai.model.ComponentBriefInput
import com.merxury.blocker.core.ai.repository.ComponentAdviceRepository
import com.merxury.blocker.core.ui.component.ComponentRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The short Chinese explanation shown under each component row.
 *
 * The offline rule engine fills the local cache the first time an app's components are known, so the
 * banners are there without any network call; the cache is observed afterwards.
 */
@HiltViewModel
class ComponentAdviceViewModel @Inject constructor(
    private val repository: ComponentAdviceRepository,
) : ViewModel() {

    private val _advice = MutableStateFlow<Map<String, ComponentAdvice>>(emptyMap())

    /** The advice of the app on screen, keyed by component class name. */
    val advice: StateFlow<Map<String, ComponentAdvice>> = _advice.asStateFlow()

    private var observedPackageName: String? = null
    private var offlinePopulatedFor: String? = null
    private var observeJob: Job? = null

    /**
     * Called whenever the component lists of [packageName] are loaded. Switches the observed app on
     * first call and runs the offline rules once per app, so scrolling and tab switches stay cheap.
     */
    fun onComponentsLoaded(
        appName: String,
        packageName: String,
        components: AppComponents,
    ) {
        if (packageName.isBlank()) return
        observe(packageName)
        if (offlinePopulatedFor == packageName) return
        val rows = components.allRows()
        if (rows.isEmpty()) return
        offlinePopulatedFor = packageName
        viewModelScope.launch {
            repository.populateOfflineRules(rows.map { it.toBriefInput(appName, packageName) })
        }
    }

    private fun observe(packageName: String) {
        if (observedPackageName == packageName) return
        observedPackageName = packageName
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            repository.observeAppAdvice(packageName).collect { _advice.value = it }
        }
    }
}

private fun AppComponents.allRows(): List<ComponentRow> = buildList {
    addAll(receivers)
    addAll(services)
    addAll(activities)
    addAll(providers)
}

private fun ComponentRow.toBriefInput(
    appName: String,
    packageName: String,
): ComponentBriefInput = ComponentBriefInput(
    appName = appName,
    packageName = packageName,
    componentName = id.className,
    componentType = type.name,
)
