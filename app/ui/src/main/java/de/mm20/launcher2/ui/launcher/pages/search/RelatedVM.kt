package de.mm20.launcher2.ui.launcher.pages.search

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.preferences.search.SemanticSearchSettings
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SearchService
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.semantic.SemanticSearchService
import de.mm20.launcher2.ui.launcher.notes.VaultSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Something found by meaning. */
internal sealed interface Related {
    /** What it goes by among the normal matches: the key of an app, or the file name of a note. */
    val nameOnScreen: String

    class App(val app: Application) : Related {
        override val nameOnScreen get() = app.key
    }

    class Note(override val nameOnScreen: String, val title: String, val snippet: String, val uri: Uri) : Related
}

internal class RelatedVM : ViewModel(), KoinComponent {
    private val semanticSearch: SemanticSearchService by inject()
    private val settings: SemanticSearchSettings by inject()
    private val searchService: SearchService by inject()
    private val searchableRepository: SavableSearchableRepository by inject()
    private val vault: VaultSource by inject()

    private var asked: String? = null
    private var found by mutableStateOf<Pair<String, List<Related>>?>(null)
    private var job: Job? = null

    /** What was found for [query]; never what was found for another one. */
    fun results(query: String?): List<Related> = found?.takeIf { it.first == query }?.second.orEmpty()

    fun search(query: String?) {
        if (query == asked) return
        asked = query
        job?.cancel()
        found = null
        if (query == null) return
        job = viewModelScope.launch {
            delay(RelatedDelayMs)
            if (!settings.config.first().isUsable) return@launch
            val matches = semanticSearch.search(query, RelatedAsked)
            if (matches.isEmpty()) return@launch
            val notes = withContext(Dispatchers.IO) {
                matches.filter { it.source == "notes" }.mapNotNull { match ->
                    val uri = vault.openUri(match.id) ?: return@mapNotNull null
                    match.id to Related.Note(match.id.substringAfterLast('/'), match.title, match.snippet, uri)
                }.toMap()
            }
            // Again when apps are hidden or removed
            combine(
                searchService.getAllApps(),
                searchableRepository.getKeys(maxVisibility = VisibilityLevel.Hidden),
            ) { all, hidden -> all.standardProfileApps.filter { it.key !in hidden }.associateBy { it.key } }
                .collect { apps ->
                    ensureActive()
                    found = query to resolveRelated(matches, { id -> apps[id]?.let(Related::App) }, { notes[it.id] })
                }
        }
    }
}
