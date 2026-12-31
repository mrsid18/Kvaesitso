package de.mm20.launcher2.ui.launcher.widgets.notes

import android.content.ActivityNotFoundException
import android.content.Intent
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.calendar.TasksAccess
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.open
import de.mm20.launcher2.ui.launcher.pages.LineIcon
import de.mm20.launcher2.ui.launcher.pages.LocalPageTone
import de.mm20.launcher2.ui.launcher.pages.PageIcons
import de.mm20.launcher2.ui.launcher.widgets.WidgetLine
import de.mm20.launcher2.ui.locals.LocalSnackbarHostState
import de.mm20.launcher2.widgets.NotesWidget
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** To call before leaving for something that comes back to the widgets, so that they stay open meanwhile. */
internal val LocalOnAsk = compositionLocalOf<() -> Unit> { {} }

private const val MAX_LINES = 5

/** The notes widget as today's note in the Obsidian vault. */
@Composable
internal fun DailyNoteWidget(widget: NotesWidget) {
    val vm: DailyNoteWidgetVM = viewModel(key = "daily-note-widget-${widget.id}")
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = LocalSnackbarHostState.current
    val onAsk = LocalOnAsk.current

    fun say(text: Int) {
        scope.launch { snackbarHostState.showSnackbar(context.getString(text)) }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    val vaultPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) scope.launch { if (!vm.setVault(tree)) say(R.string.minimal_plans_not_vault) }
    }

    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        fun chooseVault() {
            onAsk()
            try {
                vaultPicker.launch(null)
            } catch (e: ActivityNotFoundException) {
                say(R.string.minimal_plans_failed)
            }
        }
        if (!vm.hasVault) WidgetLine(stringResource(R.string.minimal_plans_choose_vault)) { chooseVault() }

        val lines = vm.jots.takeLast(MAX_LINES)
        if (lines.isNotEmpty()) {
            val locale = Locale.getDefault()
            val time = DateTimeFormatter.ofPattern(
                DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hm"), locale,
            )
            Column(
                Modifier.fillMaxWidth().clickable(role = Role.Button) {
                    scope.launch {
                        val uri = vm.openUri()
                        val intent = uri?.let { Intent(Intent.ACTION_VIEW, it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        if (intent == null || !context.open(intent)) say(R.string.minimal_plans_failed)
                    }
                },
            ) {
                for (jot in lines) {
                    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            time.format(jot.time),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text(
                            jot.text,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        val tasksAccess by vm.tasksAccess.collectAsStateWithLifecycle()
        val canTodo = tasksAccess == TasksAccess.Ready || tasksAccess == TasksAccess.NeedsPermission
        val asTodo = vm.asTodo && canTodo
        fun askTasks() {
            val activity = context as? AppCompatActivity ?: return
            onAsk()
            vm.requestTasks(activity)
        }

        val locale = Locale.getDefault()
        val todayWord = stringResource(R.string.minimal_plans_word_today)
        val tomorrowWord = stringResource(R.string.minimal_plans_word_tomorrow)
        fun nameOf(today: LocalDate, offset: Int) = when (offset) {
            0 -> todayWord
            1 -> tomorrowWord
            else -> DateTimeFormatter.ofPattern("EEEE", locale).format(today.plusDays(offset.toLong()))
        }
        fun draft(typed: String, today: LocalDate) =
            parseDraft(typed, dayWords(today, locale, todayWord, tomorrowWord), locale)

        val placeholder = if (!asTodo) stringResource(R.string.minimal_plans_field_note) else {
            val day = remember(vm.field.text.toString(), vm.today, locale) { draft(vm.field.text.toString(), vm.today).day }
            stringResource(R.string.minimal_plans_field_todo, nameOf(vm.today, day ?: 0))
        }

        fun save() {
            if (asTodo) {
                if (tasksAccess == TasksAccess.NeedsPermission) return askTasks()
                val typed = vm.field.text.toString()
                val today = LocalDate.now()
                val draft = draft(typed, today)
                val offset = draft.day ?: 0
                scope.launch {
                    if (!vm.addTodo(typed, draft.todo, today.plusDays(offset.toLong()))) say(R.string.minimal_plans_failed)
                    else if (draft.todo.isNotEmpty()) snackbarHostState.showSnackbar(
                        context.getString(R.string.minimal_plans_saved_todo, nameOf(today, offset))
                    )
                }
            } else if (!vm.hasVault) {
                chooseVault()
            } else {
                scope.launch { if (!vm.addNote()) say(R.string.minimal_plans_failed) }
            }
        }

        val label = stringResource(R.string.minimal_plans_field)
        val switch = stringResource(if (asTodo) R.string.minimal_plans_to_note else R.string.minimal_plans_to_todo)

        // As on the other pages: only a line, and the text at the edge
        val onPage = LocalPageTone.current != null
        val colors = if (!onPage) OutlinedTextFieldDefaults.colors() else OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent,
        )
        val ink = MaterialTheme.colorScheme.onSurface
        OutlinedTextField(
            state = vm.field,
            modifier = if (!onPage) Modifier.fillMaxWidth().semantics { contentDescription = label } else Modifier
                .fillMaxWidth()
                .semantics { contentDescription = label }
                .drawBehind { drawRect(ink, size = Size(size.width, 2.dp.toPx())) },
            colors = colors,
            contentPadding = if (onPage) PaddingValues(vertical = 16.dp) else OutlinedTextFieldDefaults.contentPadding(),
            placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = if (!canTodo) null else ({
                IconButton(
                    onClick = {
                        vm.asTodo = !asTodo
                        if (!asTodo && tasksAccess == TasksAccess.NeedsPermission) askTasks()
                    },
                    modifier = Modifier.semantics { contentDescription = switch },
                ) {
                    LineIcon(if (asTodo) PageIcons.Ticked else PageIcons.Note, ink, 2f)
                }
            }),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            // Doesn't call the default action, which would close the keyboard: often more follows
            onKeyboardAction = KeyboardActionHandler { save() },
        )
    }
}
