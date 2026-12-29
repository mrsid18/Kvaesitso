package de.mm20.launcher2.ui.launcher.search

import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.preferences.AppListStyle
import de.mm20.launcher2.search.AppShortcut
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.Website
import de.mm20.launcher2.ui.launcher.search.apps.AppResults
import de.mm20.launcher2.ui.launcher.search.calculator.CalculatorResults
import de.mm20.launcher2.ui.launcher.search.calendar.CalendarResults
import de.mm20.launcher2.ui.launcher.search.contacts.ContactResults
import de.mm20.launcher2.ui.launcher.search.files.FileResults
import de.mm20.launcher2.ui.launcher.search.shortcut.ShortcutResults
import de.mm20.launcher2.ui.launcher.search.unitconverter.UnitConverterResults
import de.mm20.launcher2.ui.launcher.search.website.WebsiteResults
import de.mm20.launcher2.ui.locals.LocalGridSettings

@Composable
fun SearchColumn(
    modifier: Modifier = Modifier,
    paddingValues: PaddingValues = PaddingValues(0.dp),
    state: LazyListState = rememberLazyListState(),
    userScrollEnabled: Boolean = true,
) {

    val columns = LocalGridSettings.current.columnCount
    val showList = LocalGridSettings.current.appListStyle != AppListStyle.Grid
    val context = LocalContext.current

    val viewModel: SearchVM = viewModel()

    val apps = viewModel.appResults
    val appShortcuts = viewModel.appShortcutResults
    val contacts = viewModel.contactResults
    val files = viewModel.fileResults
    val events = viewModel.calendarResults
    val unitConverter = viewModel.unitConverterResults
    val calculator = viewModel.calculatorResults
    val website = viewModel.websiteResults

    val bestMatch by viewModel.bestMatch

    val query by viewModel.searchQuery
    val isSearchEmpty by viewModel.isSearchEmpty

    val missingCalendarPermission by viewModel.missingCalendarPermission.collectAsState(false)
    val missingShortcutsPermission by viewModel.missingAppShortcutPermission.collectAsState(false)
    val missingContactsPermission by viewModel.missingContactsPermission.collectAsState(false)
    val missingFilesPermission by viewModel.missingFilesPermission.collectAsState(false)

    val expandedCategory: SearchCategory? by viewModel.expandedCategory

    var selectedAppIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedContactIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedFileIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedCalendarIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedShortcutIndex: Int by remember(query) { mutableIntStateOf(-1) }
    var selectedWebsiteIndex: Int by remember(query) { mutableIntStateOf(-1) }

    LazyColumn(
        modifier = modifier.padding(horizontal = 8.dp),
        state = state,
        userScrollEnabled = userScrollEnabled,
        contentPadding = paddingValues,
    ) {
        // Keeps the list at the top when results arrive above the ones already shown
        item(key = "top") {}

        if (!isSearchEmpty) {
            AppResults(
                apps = apps,
                highlightedItem = bestMatch as? Application,
                columns = columns,
                showList = showList,
                selectedIndex = selectedAppIndex,
                onSelect = { selectedAppIndex = it },
            )

            ShortcutResults(
                shortcuts = appShortcuts,
                missingPermission = missingShortcutsPermission,
                onPermissionRequest = {
                    viewModel.requestAppShortcutPermission(context as AppCompatActivity)
                },
                onPermissionRequestRejected = {
                    viewModel.disableAppShortcutSearch()
                },
                selectedIndex = selectedShortcutIndex,
                onSelect = { selectedShortcutIndex = it },
                highlightedItem = bestMatch as? AppShortcut,
                truncate = expandedCategory != SearchCategory.Shortcuts,
                onShowAll = {
                    viewModel.expandCategory(SearchCategory.Shortcuts)
                },
            )

            UnitConverterResults(
                converters = unitConverter,
                truncate = expandedCategory != SearchCategory.UnitConverter,
                onShowAll = {
                    viewModel.expandCategory(SearchCategory.UnitConverter)
                }
            )

            CalculatorResults(calculator)

            CalendarResults(
                events = events,
                missingPermission = missingCalendarPermission,
                onPermissionRequest = {
                    viewModel.requestCalendarPermission(context as AppCompatActivity)
                },
                onPermissionRequestRejected = {
                    viewModel.disableCalendarSearch()
                },
                selectedIndex = selectedCalendarIndex,
                onSelect = { selectedCalendarIndex = it },
                highlightedItem = bestMatch as? CalendarEvent,
                truncate = expandedCategory != SearchCategory.Calendar,
                onShowAll = {
                    viewModel.expandCategory(SearchCategory.Calendar)
                }
            )

            ContactResults(
                contacts = contacts,
                missingPermission = missingContactsPermission,
                onPermissionRequest = {
                    viewModel.requestContactsPermission(context as AppCompatActivity)
                },
                onPermissionRequestRejected = {
                    viewModel.disableContactsSearch()
                },
                selectedIndex = selectedContactIndex,
                onSelect = { selectedContactIndex = it },
                highlightedItem = bestMatch as? Contact,
                truncate = expandedCategory != SearchCategory.Contacts,
                onShowAll = {
                    viewModel.expandCategory(SearchCategory.Contacts)
                },
            )

            WebsiteResults(
                websites = website,
                selectedIndex = selectedWebsiteIndex,
                onSelect = { selectedWebsiteIndex = it },
                highlightedItem = bestMatch as? Website,
            )
            FileResults(
                files = files,
                onPermissionRequest = {
                    viewModel.requestFilesPermission(context as AppCompatActivity)
                },
                onPermissionRequestRejected = {
                    viewModel.disableFilesSearch()
                },
                highlightedItem = bestMatch as? File,
                missingPermission = missingFilesPermission,
                selectedIndex = selectedFileIndex,
                onSelect = {
                    selectedFileIndex = it
                },
                truncate = expandedCategory != SearchCategory.Files,
                onShowAll = {
                    viewModel.expandCategory(SearchCategory.Files)
                }
            )
        }
    }
}
