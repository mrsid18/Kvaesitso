package de.mm20.launcher2.ui.launcher.widgets.notes

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.semantic.SemanticSearchService
import de.mm20.launcher2.ui.launcher.notes.DailyNotes
import de.mm20.launcher2.ui.launcher.notes.Jot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.LocalDateTime

internal class DailyNoteWidgetVM : ViewModel(), KoinComponent {
    private val context: Context by inject()
    private val dailyNotes = DailyNotes(context)
    private val semanticSearch: SemanticSearchService by inject()

    // Outlives the page, so that swiping away doesn't lose what was typed
    val field = TextFieldState()

    var hasVault by mutableStateOf(true)
        private set

    /** What was jotted today, empty while loading or if it can't be read. */
    var jots by mutableStateOf(emptyList<Jot>())
        private set

    private var saving = false

    private suspend fun read() {
        val (vault, found) = withContext(Dispatchers.IO) {
            dailyNotes.hasVault to dailyNotes.read(LocalDateTime.now())
        }
        hasVault = vault
        jots = found.orEmpty()
    }

    fun refresh() {
        viewModelScope.launch { read() }
    }

    /** Adds what is typed, which is only cleared once it is saved. False if that failed. */
    suspend fun add(): Boolean {
        val typed = field.text.toString()
        val text = typed.trim()
        if (text.isEmpty() || saving) return true
        saving = true
        // Goes on if the page is left meanwhile, so that nothing is added twice
        return viewModelScope.async {
            val at = LocalDateTime.now()
            val added = withContext(Dispatchers.IO) { dailyNotes.append(at, Jot(at.toLocalTime(), text)) }
            if (added && field.text.toString() == typed) field.clearText()
            saving = false
            read()
            added
        }.await()
    }

    suspend fun setVault(tree: Uri): Boolean {
        val isVault = withContext(Dispatchers.IO) { dailyNotes.setVault(tree) }
        if (isVault) semanticSearch.requestIndex()
        read()
        return isVault
    }

    suspend fun openUri(): Uri? = withContext(Dispatchers.IO) { dailyNotes.openUri(LocalDateTime.now()) }
}
