package de.mm20.launcher2.ui.launcher.metro

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.search.common.SearchableItemVM
import de.mm20.launcher2.ui.launcher.search.listItemViewModel
import kotlinx.coroutines.launch

internal class MetroFinderComponent : ScaffoldComponent() {
    override val drawBackground = false
    override val hasDarkSurface = true
    override val showSearchBar = false
    override val isAtTop = mutableStateOf<Boolean?>(true)
    override val isAtBottom = mutableStateOf<Boolean?>(true)

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        val sky = metroSky()
        val ground = metroAnimatedColor(sky.ground)
        val scope = rememberCoroutineScope()
        val context = LocalActivity.current ?: LocalContext.current
        val launcher = listItemViewModel<SearchableItemVM>(key = "metro-launch")
        val model = viewModel<MetroApps>()
        val finder by model.finder.collectAsStateWithLifecycle(null, minActiveState = Lifecycle.State.RESUMED)
        val data = finder
        var query by remember { mutableStateOf("") }
        val results = remember(data, query) { findMetroApps(data?.names.orEmpty(), query, data?.weights.orEmpty()) }
        val matches = results.matches
        val solo = query.isNotEmpty() && matches.size == 1
        val reverse = query.isNotEmpty()
        val listState = rememberLazyListState()
        val atStart = !listState.canScrollBackward
        val atEnd = !listState.canScrollForward
        SideEffect {
            isAtTop.value = if (reverse) atEnd else atStart
            isAtBottom.value = if (reverse) atStart else atEnd
        }
        LaunchedEffect(query) { listState.requestScrollToItem(0) }

        val title = when {
            data == null -> stringResource(R.string.metro_loading_apps)
            query.isEmpty() -> stringResource(R.string.metro_all_apps)
            solo -> stringResource(R.string.metro_only_match)
            matches.isEmpty() -> stringResource(R.string.metro_no_matches)
            else -> pluralStringResource(R.plurals.metro_app_count, matches.size, matches.size)
        }
        val canUseFinder = state.isSettledOnSecondaryPage && !state.isLocked
        BoxWithConstraints(
            modifier.drawBehind { drawRect(ground.value) }.padding(insets)
                .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 12.dp),
        ) {
            val keyHeight = ((maxHeight - 130.dp) / 4).coerceIn(44.dp, 54.dp)
            Column(Modifier.fillMaxWidth()) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    state = listState,
                    reverseLayout = reverse,
                    userScrollEnabled = !state.isDragged,
                    verticalArrangement = Arrangement.spacedBy(MetroGap, Alignment.Bottom),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    itemsIndexed(matches, key = { _, app -> app.key }) { index, name ->
                        val app = data?.apps?.get(name.key) ?: return@itemsIndexed
                        val rowSize = if (solo) 88.dp else if (reverse) 60.dp else 48.dp
                        val labelSize = if (solo) 44 else if (reverse) 30 else 22
                        val skyRow = if (matches.size > 8) index * 8 / matches.size else index + 3
                        val color = sky.tileColor(skyRow)
                        val background = metroAnimatedColor(color)
                        val ink = metroInk(background)
                        val rowShape = RoundedCornerShape(14.dp)
                        Row(
                            Modifier.fillMaxWidth().height(rowSize)
                                .animateItem(fadeInSpec = null, placementSpec = metroLayoutTween(), fadeOutSpec = null)
                                .metroLaunchSource(app.name, rowShape, Color.White, enabled = canUseFinder) { bounds ->
                                    if (launcher.launch(context, app.app, bounds)) scope.launch { state.dismissFinder() }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Box(Modifier.size(rowSize).clip(rowShape).drawBehind { drawRect(background.value) },
                                contentAlignment = Alignment.Center,
                            ) { MetroAppIcon(app, 26.dp, ink, metroColor(color)) }
                            MetroText(app.name, labelSize, modifier = Modifier.padding(end = 12.dp))
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MetroText(title, 22, weight = FontWeight.SemiBold, lines = 2,
                        modifier = Modifier.weight(1f).semantics { heading(); liveRegion = LiveRegionMode.Polite },
                    )
                    if (data?.names?.any { it.isOther } == true) {
                        val otherEnabled = canUseFinder && query != MetroOtherQuery
                        FinderKey(
                            stringResource(R.string.metro_other_key), stringResource(R.string.metro_other_names),
                            modifier = Modifier.width(44.dp), height = 44.dp,
                            shape = RoundedCornerShape(6.dp), enabled = otherEnabled,
                            color = if (otherEnabled) MetroControl else MetroDisabled,
                            ink = if (otherEnabled) Color.White else MetroMuted,
                            fontSize = 20,
                        ) { query = MetroOtherQuery }
                    }
                    val start = stringResource(R.string.metro_start)
                    Box(
                        Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                            .metroPress(start, RoundedCornerShape(6.dp), enabled = canUseFinder) {
                                scope.launch { state.navigateBack() }
                            }.padding(horizontal = 4.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) { MetroText(start, 18) }
                }

                FinderKeys(sky, results.nextLetters, query, canUseFinder, keyHeight) { query = it }
            }
        }
    }
}

@Composable
private fun FinderKeys(
    sky: MetroSky,
    next: Set<Char>,
    query: String,
    active: Boolean,
    keyHeight: Dp,
    onQuery: (String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gridWidth = maxWidth.coerceAtLeast(44.dp * 7 + MetroGap * 6)
        Column(
            Modifier.horizontalScroll(rememberScrollState()).width(gridWidth),
            verticalArrangement = Arrangement.spacedBy(MetroGap),
        ) {
            repeat(4) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MetroGap)) {
                    repeat(7) { column ->
                        val index = row * 7 + column
                        val letter = ('a' + index).takeIf { index < 26 }
                        val back = index == 26
                        val label = letter?.uppercaseChar()?.toString() ?: stringResource(if (back) R.string.metro_back else R.string.metro_all)
                        val description = if (back) stringResource(R.string.metro_delete_letter)
                        else if (letter == null) stringResource(R.string.metro_all_apps) else label
                        val enabled = active && if (letter == null) query.isNotEmpty() else letter in next
                        val rgb = sky.tileColor(4 + row)
                        val keyColor = metroAnimatedColor(rgb)
                        val keyInk = metroInk(keyColor)
                        val lit = animateFloatAsState(if (enabled && letter != null) 1f else 0f, tween(200), label = "Metro key")
                        FinderKey(
                            label, description,
                            modifier = Modifier.weight(1f), height = keyHeight,
                            shape = tileCorners(TileSlot(column, row, 1, 1), rows = 4, columns = 7, radius = 24).shape(),
                            enabled = enabled,
                            color = if (letter == null) MetroControl else MetroDisabled,
                            tileColor = if (letter != null) ({ lerp(MetroDisabled, keyColor.value, lit.value) }) else null,
                            ink = if (!enabled) MetroMuted else if (letter == null) Color.White else keyInk,
                            fontSize = if (letter == null) 15 else 20,
                        ) {
                            onQuery(when {
                                letter != null -> query + letter
                                back -> query.dropLast(1)
                                else -> ""
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FinderKey(
    label: String,
    description: String,
    modifier: Modifier,
    height: Dp,
    shape: RoundedCornerShape,
    enabled: Boolean,
    color: Color,
    tileColor: (() -> Color)? = null,
    ink: Color,
    fontSize: Int,
    onClick: () -> Unit,
) {
    Box(
        modifier.height(height)
            .metroPress(description, shape, ink, enabled, onClick)
            .clip(shape)
            .then(if (tileColor == null) Modifier.background(color) else Modifier.drawBehind { drawRect(tileColor()) }),
        contentAlignment = Alignment.Center,
    ) { MetroText(label, fontSize, ink, weight = FontWeight.SemiBold) }
}
