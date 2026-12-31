package de.mm20.launcher2.ui.settings.notes

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import de.mm20.launcher2.semantic.SemanticSearchService
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.SmallMessage
import de.mm20.launcher2.ui.component.preferences.Preference
import de.mm20.launcher2.ui.component.preferences.PreferenceCategory
import de.mm20.launcher2.ui.component.preferences.PreferenceScreen
import de.mm20.launcher2.ui.launcher.notes.DailyNotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

@Serializable
data object NotesSettingsRoute : NavKey

@Composable
fun NotesSettingsScreen() {
    val model = viewModel<NotesSettingsVM>()
    val name = rememberVaultName(model)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        if (it != null) model.setVault(it)
    }
    PreferenceScreen(title = stringResource(R.string.preference_notes_integration)) {
        item {
            PreferenceCategory {
                Preference(
                    title = stringResource(R.string.note_widget_daily_note),
                    summary = name ?: stringResource(R.string.minimal_plans_choose_vault),
                    onClick = { picker.launch(null) },
                    enabled = !model.saving,
                )
            }
        }
        if (model.invalidVault) {
            item {
                SmallMessage(
                    icon = R.drawable.error_24px,
                    text = stringResource(R.string.minimal_plans_not_vault),
                )
            }
        }
    }
}

@Composable
internal fun rememberVaultName(model: NotesSettingsVM): String? {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.refresh() }
    return model.name
}

internal class NotesSettingsVM : ViewModel(), KoinComponent {
    private val context: Context by inject()
    private val notes = DailyNotes(context)
    private val semanticSearch: SemanticSearchService by inject()

    var name by mutableStateOf<String?>(null)
        private set
    var invalidVault by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set

    private var reading: Job? = null

    fun refresh() {
        if (saving) return
        reading?.cancel()
        reading = viewModelScope.launch {
            name = withContext(Dispatchers.IO) { notes.vaultName() }
        }
    }

    fun setVault(tree: Uri) {
        invalidVault = false
        saving = true
        viewModelScope.launch {
            invalidVault = !withContext(Dispatchers.IO) {
                notes.setVault(tree).also { if (it) semanticSearch.requestIndex() }
            }
            saving = false
            refresh()
        }
    }
}
