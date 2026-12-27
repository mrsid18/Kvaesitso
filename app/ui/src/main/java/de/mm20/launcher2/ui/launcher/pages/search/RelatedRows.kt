package de.mm20.launcher2.ui.launcher.pages.search

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.open
import de.mm20.launcher2.ui.launcher.pages.PageTone

/**
 * What is related to [typed] by meaning and isn't [onScreen] already. Nothing is asked while the page
 * isn't active.
 */
@Composable
internal fun rememberRelated(typed: String, isActive: Boolean, onScreen: List<SavableSearchable>): List<Related> {
    val vm = viewModel<RelatedVM>()
    val query = if (isActive) relatedQuery(typed) else null
    LaunchedEffect(vm, query) { vm.search(query) }
    // A note may be among the files too, which go by their names
    val names = onScreen.mapTo(HashSet()) { if (it is File) it.label else it.key }
    return shownRelated(vm.results(query), names) { it.nameOnScreen }
}

/** A heading and the rows for [related], the best at the bottom, nearest the field. */
@Composable
internal fun RelatedRows(related: List<Related>, tone: PageTone, appRow: @Composable (Application) -> Unit) {
    if (related.isEmpty()) return
    val context = LocalContext.current
    val failed = stringResource(R.string.minimal_plans_failed)
    // The space below sets these apart from the matches by name
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text(
            stringResource(R.string.minimal_search_related),
            color = tone.muted,
            style = searchStyle(16.sp, FontWeight.W400),
            modifier = Modifier.padding(vertical = 4.dp).semantics { heading() },
        )
        related.asReversed().forEach { item ->
            key(item.nameOnScreen) {
                when (item) {
                    is Related.App -> appRow(item.app)
                    is Related.Note -> NoteRow(item, tone) {
                        val intent = Intent(Intent.ACTION_VIEW, item.uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        // False without Obsidian
                        if (!context.open(intent)) Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteRow(note: Related.Note, tone: PageTone, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            note.title,
            color = tone.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = searchStyle(24.sp, FontWeight.W300),
        )
        if (note.snippet.isNotBlank()) Text(
            note.snippet,
            color = tone.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = searchStyle(16.sp, FontWeight.W400),
        )
    }
}
