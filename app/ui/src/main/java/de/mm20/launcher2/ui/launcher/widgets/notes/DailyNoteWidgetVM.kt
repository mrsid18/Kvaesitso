package de.mm20.launcher2.ui.launcher.widgets.notes

import android.content.Context
import android.net.Uri
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.calendar.TasksAccess
import de.mm20.launcher2.calendar.TasksEditor
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.semantic.SemanticSearchService
import de.mm20.launcher2.ui.launcher.notes.DailyNotes
import de.mm20.launcher2.ui.launcher.notes.Jot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.LocalDate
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

    private val permissionsManager: PermissionsManager by inject()
    private val tasksEditor: TasksEditor by inject()

    val tasksAccess = permissionsManager.hasPermission(PermissionGroup.Tasks).map { tasksEditor.access() }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), TasksAccess.NotInstalled)

    /** Whether what is typed is to be saved as a to-do. */
    var asTodo by mutableStateOf(false)

    var today by mutableStateOf(LocalDate.now())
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
        today = LocalDate.now()
        viewModelScope.launch { read() }
    }

    fun requestTasks(activity: AppCompatActivity) {
        permissionsManager.requestPermission(activity, PermissionGroup.Tasks)
    }

    /** Adds what is typed to the note of today. False if that failed. */
    suspend fun addNote(): Boolean {
        val typed = field.text.toString()
        val text = typed.trim()
        if (text.isEmpty()) return true
        return save(typed) {
            val at = LocalDateTime.now()
            withContext(Dispatchers.IO) { dailyNotes.append(at, Jot(at.toLocalTime(), text)) }
        }
    }

    /** Saves [typed], which is in the field, as a to-do. False if that failed. */
    suspend fun addTodo(typed: String, title: String, due: LocalDate): Boolean {
        if (title.isEmpty()) return true
        return save(typed) { tasksEditor.create(title, due).also { if (it) asTodo = false } }
    }

    /** The field is only cleared once [write] saved what was typed. */
    private suspend fun save(typed: String, write: suspend () -> Boolean): Boolean {
        if (saving) return true
        saving = true
        // Goes on if the page is left meanwhile, so that nothing is added twice
        return viewModelScope.async {
            val added = write()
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
