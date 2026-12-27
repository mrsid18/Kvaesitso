package de.mm20.launcher2.ui.settings.semantic

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.preferences.search.SemanticSearchSettings
import de.mm20.launcher2.semantic.AppDescriptions
import de.mm20.launcher2.semantic.SemanticError
import de.mm20.launcher2.semantic.SemanticIndexStatus
import de.mm20.launcher2.semantic.SemanticSearchService
import de.mm20.launcher2.ui.launcher.notes.VaultSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.IOException

internal sealed interface ConnectionTest {
    data object Running : ConnectionTest
    data class Done(val error: SemanticError?) : ConnectionTest
}

internal class SemanticSearchSettingsScreenVM : ViewModel(), KoinComponent {
    private val context: Context by inject()
    private val settings: SemanticSearchSettings by inject()
    private val semanticSearch: SemanticSearchService by inject()
    private val descriptions: AppDescriptions by inject()
    private val vault: VaultSource by inject()

    val config = settings.config
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    val status = semanticSearch.status
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), SemanticIndexStatus())

    val hasVault = flow { emit(vault.hasVault) }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), true)

    /** How the last test went, null before one and once the address or model changed. */
    var test by mutableStateOf<ConnectionTest?>(null)
        private set
    private var testJob: Job? = null

    /** How many descriptions the last import took, or why it took none. */
    var imported by mutableStateOf<Result<Int>?>(null)
        private set

    init {
        // Index right after a change that asks for it, which is saved by the time it shows up here
        viewModelScope.launch {
            settings.config.drop(1).filter { it.isUsable }.collect { requestIndex() }
        }
    }

    fun setEnabled(enabled: Boolean) = settings.setEnabled(enabled)

    fun setUrl(url: String) {
        forgetTest()
        settings.setUrl(url)
    }

    fun setModel(model: String) {
        forgetTest()
        settings.setModel(model)
    }

    fun setApiKey(key: String) {
        forgetTest()
        settings.setApiKey(key)
    }

    private fun forgetTest() {
        testJob?.cancel()
        test = null
    }

    fun testConnection() {
        testJob?.cancel()
        test = ConnectionTest.Running
        testJob = viewModelScope.launch {
            test = ConnectionTest.Done(semanticSearch.testConnection())
        }
    }

    fun requestIndex() = semanticSearch.requestIndex()

    fun importDescriptions(uri: Uri) {
        viewModelScope.launch {
            imported = try {
                val count = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { descriptions.import(it) }
                        ?: throw IOException("Can't read")
                }
                requestIndex()
                Result.success(count)
            } catch (e: IllegalArgumentException) {
                Result.failure(e)
            } catch (e: IOException) {
                Result.failure(e)
            } catch (e: SecurityException) {
                Result.failure(e)
            }
        }
    }

    fun deleteIndex() {
        viewModelScope.launch { semanticSearch.clear() }
    }
}
