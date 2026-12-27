package de.mm20.launcher2.preferences.search

import de.mm20.launcher2.preferences.LauncherDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Where text is turned into vectors. The index belongs to one [model]; vectors of another don't fit it. */
data class SemanticSearchConfig(val enabled: Boolean, val url: String, val model: String) {
    val isUsable: Boolean get() = enabled && url.isNotBlank() && model.isNotBlank()
}

class SemanticSearchSettings internal constructor(
    private val launcherDataStore: LauncherDataStore,
) {
    val config: Flow<SemanticSearchConfig>
        get() = launcherDataStore.data.map {
            SemanticSearchConfig(it.semanticSearchEnabled, it.semanticSearchUrl, it.semanticSearchModel)
        }.distinctUntilChanged()

    fun setEnabled(enabled: Boolean) {
        launcherDataStore.update { it.copy(semanticSearchEnabled = enabled) }
    }

    fun setUrl(url: String) {
        launcherDataStore.update { it.copy(semanticSearchUrl = url.trim()) }
    }

    fun setModel(model: String) {
        launcherDataStore.update { it.copy(semanticSearchModel = model.trim()) }
    }
}
