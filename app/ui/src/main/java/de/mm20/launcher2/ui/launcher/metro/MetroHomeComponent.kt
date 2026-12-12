package de.mm20.launcher2.ui.launcher.metro

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateBounds
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.preferences.MetroTileConfig
import de.mm20.launcher2.preferences.MetroTileKind
import de.mm20.launcher2.preferences.MetroTileSize
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.search.common.SearchableItemVM
import de.mm20.launcher2.ui.launcher.search.listItemViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal class MetroHomeComponent : ScaffoldComponent() {
    override val drawBackground = false
    override val hasDarkSurface = true
    override val showSearchBar = false
    override val isAtTop = mutableStateOf<Boolean?>(true)
    override val isAtBottom = mutableStateOf<Boolean?>(true)

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        val apps = viewModel<MetroApps>()
        val home by apps.home.collectAsStateWithLifecycle(null, minActiveState = Lifecycle.State.RESUMED)
        val owner = LocalLifecycleOwner.current
        val visible = !state.isSettledOnSecondaryPage
        val canInteract = state.currentComponent == null && !state.isLocked
        val homeState = home
        LaunchedEffect(homeState, owner, visible) {
            if (visible && homeState != null && homeState.tiles == null) {
                owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { apps.setUp(homeState.apps) }
            }
        }

        val sky = metroSky(visible)
        val ground = metroAnimatedColor(sky.ground)
        val scope = rememberCoroutineScope()
        val context = LocalActivity.current ?: LocalContext.current
        val launcher = listItemViewModel<SearchableItemVM>(key = "metro-launch")
        val tiles = remember(homeState) {
            homeState?.tiles.orEmpty().mapNotNull { config ->
                when (config.kind) {
                    MetroTileKind.Weather -> SheetTile(config, null)
                    MetroTileKind.App -> homeState?.apps?.get(config.key)?.let { SheetTile(config, it) }
                    MetroTileKind.Unknown -> null
                }
            }
        }
        val slots = remember(tiles) { packTiles(tiles.map { it.config.size }) }
        val rows = remember(slots) { slots.maxOfOrNull { it.bottom } ?: 0 }
        val scroll = rememberScrollState()
        val atTop = rows == 0 || !scroll.canScrollBackward
        val atBottom = rows == 0 || !scroll.canScrollForward
        SideEffect {
            isAtTop.value = atTop
            isAtBottom.value = atBottom
        }

        Column(
            modifier.semantics { if (!visible) hideFromAccessibility() }
                .drawBehind { drawRect(ground.value) }.padding(insets)
                .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                val rowHeight = ((maxHeight - MetroGap * 7) / 8).coerceIn(72.dp, 88.dp)
                if (rows == 0) {
                    MetroText(
                        stringResource(if (homeState?.tiles == null) R.string.metro_loading_apps else R.string.metro_no_apps),
                        18, modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    MetroSheet(
                        tiles, slots, rows, rowHeight, sky, canInteract,
                        Modifier.fillMaxWidth().verticalScroll(scroll, enabled = !state.isDragged),
                    ) { app, bounds -> launcher.launch(context, app.app, bounds) }
                }
            }

            val find = stringResource(R.string.metro_find_app)
            val shape = RoundedCornerShape(28.dp)
            Box(
                Modifier.fillMaxWidth().height(56.dp)
                    .metroPress(find, shape, enabled = canInteract) { scope.launch { state.openFinder() } }
                    .clip(shape).background(MetroControl)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart,
            ) { MetroText(find, 18) }
        }
    }
}

private data class SheetTile(val config: MetroTileConfig, val app: MetroApp?)

@Composable
private fun MetroSheet(
    tiles: List<SheetTile>,
    slots: List<TileSlot>,
    rows: Int,
    rowHeight: Dp,
    sky: MetroSky,
    enabled: Boolean,
    modifier: Modifier,
    onLaunch: (MetroApp, IntRect?) -> Unit,
) {
    LookaheadScope {
        Layout(
            modifier = modifier,
            content = {
                tiles.forEachIndexed { index, tile ->
                    key(tile.config.id) {
                        val slot = slots[index]
                        MetroTile(
                            tile, tileCorners(slot, rows), sky.tileColor(slot.row), enabled,
                            Modifier.animateBounds(this@LookaheadScope, boundsTransform = { _, _ -> metroLayoutTween() }),
                            onLaunch,
                        )
                    }
                }
            },
        ) { measurables, constraints ->
            val gap = MetroGap.toPx()
            val columnPitch = (constraints.maxWidth + gap) / 4f
            val rowPitch = rowHeight.toPx() + gap
            val places = measurables.mapIndexed { i, measurable ->
                val slot = slots[i]
                val x = (slot.column * columnPitch).roundToInt()
                val y = (slot.row * rowPitch).roundToInt()
                val width = ((slot.column + slot.width) * columnPitch - gap).roundToInt() - x
                val height = (slot.bottom * rowPitch - gap).roundToInt() - y
                Triple(measurable.measure(Constraints.fixed(width.coerceAtLeast(0), height)), x, y)
            }
            layout(constraints.maxWidth, (rows * rowPitch - gap).roundToInt()) {
                places.forEach { (placeable, x, y) -> placeable.place(x, y) }
            }
        }
    }
}

@Composable
private fun MetroTile(
    tile: SheetTile,
    corners: MetroCorners,
    rgb: Int,
    enabled: Boolean,
    modifier: Modifier,
    onLaunch: (MetroApp, IntRect?) -> Unit,
) {
    val app = tile.app
    val name = app?.name ?: stringResource(R.string.metro_weather)
    val shape = AbsoluteRoundedCornerShape(
        topLeft = corners.topLeft.dp,
        topRight = corners.topRight.dp,
        bottomRight = corners.bottomRight.dp,
        bottomLeft = corners.bottomLeft.dp,
    )
    val background = metroAnimatedColor(rgb)
    val ink = metroInk(background)
    val small = tile.config.size == MetroTileSize.Small
    val input = if (app != null) {
        Modifier.metroLaunchSource(name, shape, ink, enabled) { onLaunch(app, it) }
    } else {
        Modifier.semantics(mergeDescendants = true) { contentDescription = name }
    }
    Box(
        modifier.then(input).clip(shape).drawBehind { drawRect(background.value) },
        contentAlignment = Alignment.Center,
    ) {
        val iconPosition = if (small) Modifier else Modifier.align(Alignment.Center).padding(bottom = 18.dp)
        if (app != null) {
            MetroAppIcon(app, if (small) 34.dp else 40.dp, ink, metroColor(rgb), iconPosition)
        } else {
            Icon(painterResource(R.drawable.light_mode_24px), null, iconPosition.size(40.dp), tint = ink)
        }
        if (!small) {
            MetroText(name, 16, ink, Modifier.align(AbsoluteAlignment.BottomLeft).absolutePadding(left = 14.dp, right = 12.dp, bottom = 12.dp), lines = 2)
        }
    }
}
