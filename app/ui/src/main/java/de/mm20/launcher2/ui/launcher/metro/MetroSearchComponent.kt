package de.mm20.launcher2.ui.launcher.metro

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.searchactions.actions.SearchAction
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.search.SearchColumn
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.common.SearchableItemVM
import de.mm20.launcher2.ui.launcher.search.filters.KeyboardFilterBar
import de.mm20.launcher2.ui.launcher.search.filters.SearchFilters
import de.mm20.launcher2.ui.launcher.search.listItemViewModel
import de.mm20.launcher2.ui.launcher.searchbar.SearchBarMenu
import de.mm20.launcher2.ui.launcher.sheets.LocalBottomSheetManager
import kotlinx.coroutines.launch

internal class MetroSearchComponent(
    private val vm: SearchVM,
    private val openKeyboard: Boolean,
) : ScaffoldComponent() {
    override val drawBackground = false
    override val hasDarkSurface = true
    override val showSearchBar = false
    override val hasIme = true
    override val reverseScrolling = true
    override val isAtTop = mutableStateOf<Boolean?>(true)
    override val isAtBottom = mutableStateOf<Boolean?>(true)
    override val isSticky: Boolean get() = vm.searchQuery.value.isNotEmpty()

    private var finderQuery = ""

    fun seedFromFinder(letters: String) {
        finderQuery = metroSearchQueryFromFinder(letters)
    }

    override fun onPreActivate(state: LauncherScaffoldState) {
        vm.beginMetroSearch(finderQuery)
        finderQuery = ""
    }

    override suspend fun onDismiss(state: LauncherScaffoldState) {
        vm.endMetroSearch()
        super.onDismiss(state)
    }

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        val query by vm.searchQuery
        val filters by vm.filters
        val showFilters by vm.showFilters
        val results = vm.metroResults
        val launchOnEnter by vm.launchOnEnter.collectAsStateWithLifecycle()
        val keyboardFilters by vm.filterBar.collectAsStateWithLifecycle(false)
        val keyboardFilterItems by vm.filterBarItems.collectAsStateWithLifecycle(emptyList())
        val focus = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        val focusManager = LocalFocusManager.current
        val context = LocalActivity.current ?: LocalContext.current
        val scope = rememberCoroutineScope()
        val launcher = listItemViewModel<SearchableItemVM>(key = "metro-launch")
        val list = rememberLazyListState()
        val isOpen = isActive && state.currentComponent === this && state.isSettledOnSecondaryPage
        val sky = metroSky(isOpen)
        val ground = metroAnimatedColor(sky.ground)

        LaunchedEffect(isOpen) {
            if (isOpen && openKeyboard) {
                focus.requestFocus()
                keyboard?.show()
            } else if (!isOpen && isActive) {
                focusManager.clearFocus()
                keyboard?.hide()
            }
        }
        DisposableEffect(this) {
            onDispose {
                keyboard?.hide()
                if (isActive) vm.endMetroSearch()
            }
        }
        LaunchedEffect(query, filters) { list.requestScrollToItem(0) }
        SideEffect {
            isAtTop.value = showFilters || !list.canScrollForward
            isAtBottom.value = showFilters || !list.canScrollBackward
        }

        Box(
            modifier.semantics { if (!isOpen) hideFromAccessibility() }
                .drawBehind { drawRect(ground.value) }.padding(insets).consumeWindowInsets(insets),
            contentAlignment = Alignment.TopCenter,
        ) {
            BoxWithConstraints(Modifier.widthIn(max = 916.dp).fillMaxWidth().padding(horizontal = 10.dp)) {
                val compact = maxHeight < 300.dp
                MetroSearchTheme(sky) {
                    Column(Modifier.fillMaxWidth()) {
                        val resultsModifier = Modifier.weight(1f).fillMaxWidth()
                        when {
                            showFilters -> Box(resultsModifier, contentAlignment = Alignment.BottomCenter) {
                                SearchFilters(
                                    filters, vm::setFilters,
                                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                                        .clip(MaterialTheme.shapes.medium).metroSearchFill()
                                        .padding(12.dp),
                                )
                            }
                            query.isEmpty() -> SearchColumn(
                                modifier = resultsModifier, state = list, reverse = true, userScrollEnabled = !state.isDragged,
                                onHideKeyboard = { keyboard?.hide() }, metroEmpty = true,
                            )
                            else -> MetroSearchResultsList(resultsModifier, vm, sky, list, results, !state.isDragged) {
                                scope.launch { state.reset() }
                            }
                        }

                        val bestApp = (results?.bestMatch as? Application)?.takeUnless { it.isPrivate }
                        MetroSearchField(
                            query = query,
                            appName = if (showFilters) null else bestApp?.let { it.labelOverride ?: it.label },
                            focusRequester = focus,
                            launchOnEnter = launchOnEnter,
                            compact = compact,
                            enabled = isOpen,
                            onQueryChange = { vm.search(it) },
                            onEnter = { input ->
                                if (isOpen && !vm.showFilters.value) {
                                    when (val target = vm.metroResults?.enterTarget(vm.launchOnEnter.value, results, input)) {
                                        is SavableSearchable -> if (launcher.launch(context, target, null)) {
                                            scope.launch { state.reset() }
                                        }
                                        is SearchAction -> target.start(context)
                                    }
                                }
                            },
                        )
                        MetroSearchControls(vm, onFinder = { scope.launch { state.finderFromSearch() } })
                        if (keyboardFilters && WindowInsets.isImeVisible) {
                            KeyboardFilterBar(filters, vm::setFilters, keyboardFilterItems)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetroSearchControls(vm: SearchVM, onFinder: () -> Unit) {
    val sheets = LocalBottomSheetManager.current
    val hiddenButton by vm.hiddenResultsButton.collectAsStateWithLifecycle(false)
    val showFilters by vm.showFilters
    val query by vm.searchQuery
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MetroGap),
        verticalAlignment = Alignment.CenterVertically) {
        val finder = stringResource(R.string.metro_letter_keys)
        val shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 6.dp, bottomEnd = 6.dp)
        Box(
            Modifier.weight(1f).heightIn(min = 44.dp).metroPress(finder, shape, onClick = onFinder)
                .background(MetroControl, shape).padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.CenterStart,
        ) { MetroText(finder, 16, lines = 2) }

        if (hiddenButton && !showFilters && vm.allAppsReady && vm.hiddenResults.isNotEmpty()) {
            IconButton(onClick = { sheets.showHiddenItemsSheet() }) {
                Icon(painterResource(R.drawable.visibility_off_24px), stringResource(R.string.metro_search_hidden_items))
            }
        }
        IconToggleButton(checked = showFilters, onCheckedChange = { vm.showFilters.value = it }) {
            Box {
                Icon(
                    painterResource(if (showFilters) R.drawable.filter_alt_24px_filled else R.drawable.filter_alt_24px),
                    stringResource(if (showFilters) R.string.menu_hide_filters else R.string.menu_show_filters),
                )
                if (!vm.filters.value.allCategoriesEnabled) Badge(Modifier.align(Alignment.BottomEnd))
            }
        }
        SearchBarMenu(query, onInputClear = vm::reset)
    }
}
