package de.mm20.launcher2.preferences.search

import android.content.Context
import androidx.core.content.edit
import de.mm20.launcher2.preferences.LauncherDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Where text is turned into vectors. The index belongs to one [model]; vectors of another don't fit it.
 * @property apiKey sent as a bearer token, "" for none
 */
data class SemanticSearchConfig(
    val enabled: Boolean,
    val url: String,
    val model: String,
    val apiKey: String = "",
) {
    val isUsable: Boolean get() = enabled && url.isNotBlank() && model.isNotBlank()

    /** Without the key, so that it doesn't end up in a log. */
    override fun toString() = "SemanticSearchConfig(enabled=$enabled, url=$url, model=$model)"
}

class SemanticSearchSettings internal constructor(
    context: Context,
    private val launcherDataStore: LauncherDataStore,
) {
    // Apart from the other settings, which are exported with backups. Android's backup leaves out this file.
    private val prefs = context.getSharedPreferences("semantic_search_key", Context.MODE_PRIVATE)
    private val apiKey = MutableStateFlow(prefs.getString(API_KEY, null).orEmpty())

    val config: Flow<SemanticSearchConfig>
        get() = combine(launcherDataStore.data, apiKey) { it, key ->
            SemanticSearchConfig(it.semanticSearchEnabled, it.semanticSearchUrl, it.semanticSearchModel, key)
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

    fun setApiKey(key: String) {
        prefs.edit { putString(API_KEY, key.trim()) }
        apiKey.value = key.trim()
    }

    private companion object {
        const val API_KEY = "api_key"
    }
}
