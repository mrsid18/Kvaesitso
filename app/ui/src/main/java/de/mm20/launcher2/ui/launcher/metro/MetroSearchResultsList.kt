package de.mm20.launcher2.ui.launcher.metro

import androidx.activity.compose.LocalActivity
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.mm20.launcher2.profiles.Profile
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.Searchable
import de.mm20.launcher2.search.data.Calculator
import de.mm20.launcher2.search.data.UnitConverter
import de.mm20.launcher2.searchactions.actions.SearchAction
import de.mm20.launcher2.searchactions.actions.WebsearchAction
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.MissingPermissionBanner
import de.mm20.launcher2.ui.component.SearchActionIcon
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.calculator.CalculatorItem
import de.mm20.launcher2.ui.launcher.search.common.SearchableItemVM
import de.mm20.launcher2.ui.launcher.search.common.list.ListItem
import de.mm20.launcher2.ui.launcher.search.listItemViewModel
import de.mm20.launcher2.ui.launcher.search.unitconverter.UnitConverterItem
import de.mm20.launcher2.ui.locals.LocalGridSettings

@Composable
internal fun MetroSearchResultsList(
    modifier: Modifier,
    vm: SearchVM,
    sky: MetroSky,
    list: LazyListState,
    results: MetroSearchResults<Searchable>?,
    scrollEnabled: Boolean,
    onLaunch: () -> Unit,
) {
    val query by vm.searchQuery
    val filters by vm.filters
    var expandedKey by remember(query, filters) { mutableStateOf<String?>(null) }
    val profiles by vm.profiles.collectAsStateWithLifecycle(emptyList())
    val separateWork by vm.separateWorkProfile.collectAsStateWithLifecycle(true)
    val work = profiles.firstOrNull { it.type == Profile.Type.Work }?.userHandle?.takeIf { separateWork }
    val best = results?.bestMatch
    val web = results?.webSearch as? SearchAction
    val permissions = metroSearchPermissions(vm)

    LazyColumn(modifier, state = list, reverseLayout = true, userScrollEnabled = scrollEnabled) {
        item(key = "featured") {
            Column {
                if (results?.noMatches == true) {
                    MetroText(stringResource(R.string.metro_search_no_results), 18,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite })
                }
                if (web != null && web !== best) {
                    MetroSearchTheme(sky, row = 3) {
                        MetroResultTile(web, false, {}, Modifier.padding(bottom = MetroGap), webFallback = true)
                    }
                }
                if (best != null) {
                    val itemKey = best.resultKey()
                    key(itemKey) {
                        val grid = LocalGridSettings.current
                        MetroText(stringResource(R.string.metro_search_best_match), 16, weight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 12.dp, bottom = 4.dp).semantics { heading() })
                        MetroSearchTheme(sky, row = 3, featured = true) {
                            CompositionLocalProvider(LocalGridSettings provides grid.copy(iconSize = 56, showListIcons = true)) {
                                MetroResultTile(best, expandedKey == itemKey, { expandedKey = if (it) itemKey else null },
                                    featured = true, webFallback = best === web)
                            }
                        }
                        if (best is Application && !best.isPrivate && filters.shortcuts) {
                            MetroBestMatchShortcuts(best, vm, onLaunch)
                        }
                    }
                }
            }
        }

        // Reverse layout places index zero at the query; headings come after their rows in list order.
        results?.groupsFromQuery.orEmpty().forEachIndexed { rank, (group, rows) ->
            val colorRow = (2 - rank).coerceAtLeast(0)
            val visibleRows = if (web == null) rows else rows.filterNot { it === web }
            fun LazyListScope.addGroup(name: String, title: Int, items: List<Searchable>) {
                if (items.isEmpty()) return
                itemsIndexed(items, key = { index, item -> "$name-${item.resultKey(index)}" }, contentType = { _, _ -> group }) { index, item ->
                    val rowKey = "$name-${item.resultKey(index)}"
                    MetroSearchTheme(sky, colorRow) {
                        MetroResultTile(
                            item, expandedKey == rowKey, { expandedKey = if (it) rowKey else null },
                            modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = metroLayoutTween(), fadeOutSpec = null)
                                .padding(bottom = if (index == 0) 8.dp else MetroGap),
                            outerTop = index == items.lastIndex,
                            outerBottom = index == 0,
                        )
                    }
                }
                item(key = "$name-heading") {
                    MetroText(stringResource(title), 17, weight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp).semantics { heading() })
                }
            }

            if (group == MetroSearchGroup.Apps && work != null) {
                val (workRows, personal) = visibleRows.partition { (it as? Application)?.user == work }
                addGroup(group.name, group.title, personal)
                addGroup("work", R.string.metro_search_work_apps, workRows)
            } else {
                addGroup(group.name, group.title, visibleRows)
            }
        }
        for (permission in permissions) {
            item(key = "permission-${permission.text}") {
                MetroSearchTile(Modifier.padding(bottom = 8.dp)) {
                    MissingPermissionBanner(
                        modifier = Modifier.padding(8.dp),
                        text = if (permission.text == R.string.missing_permission_appshortcuts_search) {
                            stringResource(permission.text, stringResource(R.string.app_name))
                        } else stringResource(permission.text),
                        onClick = permission.request,
                        secondaryAction = {
                            OutlinedButton(onClick = permission.disable) { Text(stringResource(R.string.turn_off)) }
                        },
                    )
                }
            }
        }
    }
}

private fun Searchable.resultKey(index: Int = 0) = when (this) {
    is SavableSearchable -> key
    is SearchAction -> "${javaClass.name}-$label-$index"
    else -> index.toString()
}

private val MetroSearchGroup.title get() = when (this) {
    MetroSearchGroup.Apps -> R.string.metro_search_apps
    MetroSearchGroup.Shortcuts -> R.string.metro_search_shortcuts
    MetroSearchGroup.Calendar -> R.string.metro_search_calendar
    MetroSearchGroup.Places -> R.string.metro_search_places
    MetroSearchGroup.Contacts -> R.string.metro_search_contacts
    MetroSearchGroup.Wikipedia -> R.string.metro_search_wikipedia
    MetroSearchGroup.Websites -> R.string.metro_search_websites
    MetroSearchGroup.Files -> R.string.metro_search_files
    MetroSearchGroup.Calculator -> R.string.metro_search_calculator
    MetroSearchGroup.UnitConverter -> R.string.metro_search_unit_converter
    MetroSearchGroup.Actions -> R.string.metro_search_actions
}

@Composable
private fun MetroResultTile(
    item: Searchable,
    expanded: Boolean,
    onExpanded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    outerTop: Boolean = true,
    outerBottom: Boolean = true,
    featured: Boolean = false,
    webFallback: Boolean = false,
) {
    val height = if (featured) 88.dp else 48.dp
    val interaction = if (item is SavableSearchable) remember { MutableInteractionSource() } else null
    val press = if (interaction == null) modifier else modifier.metroPressScale(interaction)
    MetroSearchTile(press.heightIn(min = height), outerTop, outerBottom) {
        when (item) {
            is SavableSearchable -> Box(Modifier.fillMaxWidth().heightIn(min = height), contentAlignment = Alignment.CenterStart) {
                ListItem(item = item, showDetails = expanded, interactionSource = interaction, onShowDetails = onExpanded)
            }
            is Calculator -> CalculatorItem(item)
            is UnitConverter -> UnitConverterItem(item)
            is SearchAction -> {
                val context = LocalContext.current
                val ink = MaterialTheme.colorScheme.onSurface
                val label = when {
                    !webFallback -> item.label
                    item is WebsearchAction -> stringResource(R.string.metro_search_web)
                    else -> stringResource(R.string.metro_search_web_with, item.label)
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = height)
                        .metroPress(label, MaterialTheme.shapes.medium, ink) { item.start(context) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SearchActionIcon(item, size = 24.dp)
                    MetroText(label, if (featured) 24 else 18, ink, lines = 2)
                }
            }
        }
    }
}

@Composable
private fun MetroBestMatchShortcuts(app: Application, vm: SearchVM, onLaunch: () -> Unit) {
    val context = LocalContext.current
    val launcher = listItemViewModel<SearchableItemVM>(key = "metro-launch")
    val hidden = vm.filters.value.hiddenItems
    val flow = remember(app, hidden, context) { vm.metroShortcutChips(context.applicationContext, app, hidden) }
    key(app.key, hidden) {
        val shortcuts by flow.collectAsStateWithLifecycle(emptyList())
        if (shortcuts.isNotEmpty()) {
            LazyRow(Modifier.fillMaxWidth().padding(top = MetroGap), horizontalArrangement = Arrangement.spacedBy(MetroGap)) {
                items(shortcuts, key = { it.key }) { shortcut ->
                    val label = shortcut.labelOverride ?: shortcut.label
                    val shape = RoundedCornerShape(6.dp)
                    Box(
                        Modifier.widthIn(min = 44.dp, max = 220.dp).heightIn(min = 44.dp)
                            .metroPress(label, shape) { if (launcher.launch(context, shortcut, null)) onLaunch() }
                            .background(MetroControl, shape).padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) { MetroText(label, 16) }
                }
            }
        }
    }
}

private data class MetroSearchPermission(val text: Int, val request: () -> Unit, val disable: () -> Unit)

@Composable
private fun metroSearchPermissions(vm: SearchVM): List<MetroSearchPermission> {
    val activity = LocalActivity.current as? AppCompatActivity ?: return emptyList()
    val calendar by vm.missingCalendarPermission.collectAsStateWithLifecycle(false)
    val contacts by vm.missingContactsPermission.collectAsStateWithLifecycle(false)
    val location by vm.missingLocationPermission.collectAsStateWithLifecycle(false)
    val files by vm.missingFilesPermission.collectAsStateWithLifecycle(false)
    val shortcuts by vm.missingAppShortcutPermission.collectAsStateWithLifecycle(false)
    val filters by vm.filters
    return listOfNotNull(
        if (calendar && filters.events) MetroSearchPermission(R.string.missing_permission_calendar_search,
            { vm.requestCalendarPermission(activity) }, vm::disableCalendarSearch) else null,
        if (contacts && filters.contacts) MetroSearchPermission(R.string.missing_permission_contact_search,
            { vm.requestContactsPermission(activity) }, vm::disableContactsSearch) else null,
        if (location && filters.places) MetroSearchPermission(R.string.missing_permission_location_search,
            { vm.requestLocationPermission(activity) }, vm::disableLocationSearch) else null,
        if (files && filters.files) MetroSearchPermission(R.string.missing_permission_files_search,
            { vm.requestFilesPermission(activity) }, vm::disableFilesSearch) else null,
        if (shortcuts && filters.shortcuts) MetroSearchPermission(R.string.missing_permission_appshortcuts_search,
            { vm.requestAppShortcutPermission(activity) }, vm::disableAppShortcutSearch) else null,
    )
}
