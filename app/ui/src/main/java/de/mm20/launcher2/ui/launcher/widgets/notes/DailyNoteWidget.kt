package de.mm20.launcher2.ui.launcher.widgets.notes

import android.content.Intent
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.open
import de.mm20.launcher2.ui.launcher.pages.LocalPageTone
import de.mm20.launcher2.ui.locals.LocalSnackbarHostState
import de.mm20.launcher2.widgets.NotesWidget
import kotlinx.coroutines.launch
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
        if (!vm.hasVault) {
            Button(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                onClick = {
                    onAsk()
                    vaultPicker.launch(null)
                },
            ) {
                Text(stringResource(R.string.minimal_plans_choose_vault))
            }
            return@Column
        }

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

        // As on the other pages: only a line, and the text at the edge
        val onPage = LocalPageTone.current != null
        val colors = if (!onPage) OutlinedTextFieldDefaults.colors() else OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent,
        )
        val ink = MaterialTheme.colorScheme.onSurface
        OutlinedTextField(
            state = vm.field,
            modifier = if (!onPage) Modifier.fillMaxWidth() else Modifier
                .fillMaxWidth()
                .drawBehind { drawRect(ink, size = Size(size.width, 2.dp.toPx())) },
            colors = colors,
            contentPadding = if (onPage) PaddingValues(vertical = 16.dp) else OutlinedTextFieldDefaults.contentPadding(),
            placeholder = { Text(stringResource(R.string.minimal_plans_field_note)) },
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            // Doesn't call the default action, which would close the keyboard: often more follows
            onKeyboardAction = KeyboardActionHandler {
                scope.launch { if (!vm.add()) say(R.string.minimal_plans_failed) }
            },
        )
    }
}
