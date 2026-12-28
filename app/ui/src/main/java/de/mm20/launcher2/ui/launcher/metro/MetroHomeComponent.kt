package de.mm20.launcher2.ui.launcher.metro

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.preferences.MetroLook
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.pages.LineIcon
import de.mm20.launcher2.ui.launcher.pages.PageIcons
import de.mm20.launcher2.ui.launcher.pages.PageLauncher
import de.mm20.launcher2.ui.launcher.pages.badgeDescription
import de.mm20.launcher2.ui.launcher.pages.apps.AppsVM
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.today.openClock
import de.mm20.launcher2.ui.launcher.today.rememberGlance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private val Gap = 4.dp

/** Rows a held tile unfolds over */
private const val UnfoldRows = 4

/**
 * The home screen of the Metro layout: one sheet of flat tiles, colored by the look and row by row, with the
 * clock and the weather in its middle, and search under it. A hold unfolds an app over the sheet.
 */
internal object MetroHomeComponent : ScaffoldComponent() {

    override val drawBackground: Boolean = false
    override val showSearchBar: Boolean = false

    override val isAtTop: MutableState<Boolean?> = mutableStateOf(true)
    override val isAtBottom: MutableState<Boolean?> = mutableStateOf(true)

    override val darkSystemBarIcons: Boolean = false
    override val backdrop: Modifier get() = MetroThemes.backdrop
    override val showsWallpaper: Boolean
        get() = MetroThemes.look == MetroLook.Wallpaper

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        FollowMetroSky()
        val vm: MetroHomeVM = viewModel()
        viewModel<AppsVM>() // loads the app list before All apps opens
        val favorites: FavoritesService = koinInject()
        val context = LocalContext.current
        val density = LocalDensity.current
        val scope = rememberCoroutineScope()
        val launcher = remember { PageLauncher() }

        val apps by vm.apps.collectAsStateWithLifecycle()
        val badges by vm.badges.collectAsStateWithLifecycle()
        val glance = rememberGlance()

        val palette = MetroThemes.palette
        val steps = List(MetroSheetRows) { row ->
            animateColorAsState(palette.row(row), tween(MetroSkyMs), label = "sky").value
        }

        val placements = remember { metroPack(MetroSheetSizes) }
        val rows = metroRows(placements)

        // The tile that is unfolded, or folding back
        var held by remember { mutableStateOf<Int?>(null) }
        val unfold = remember { Animatable(0f) }
        val move = tween<Float>(MetroMoveMs, easing = MetroEasing)
        fun open(i: Int) = scope.launch {
            unfold.snapTo(0f)
            held = i
            unfold.animateTo(1f, move)
        }
        fun close() = scope.launch {
            unfold.animateTo(0f, move)
            held = null
        }
        BackHandler(isActive && held != null) { close() }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            scope.launch { unfold.snapTo(0f) }
            held = null
        }

        Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(insets)
                .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 12.dp)
        ) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
                val sheetWidth = maxWidth
                val unit = (sheetWidth - Gap * (MetroColumns - 1)) / MetroColumns
                val pitch = metroRowPitch(maxHeight.value, rows, Gap.value).dp
                val sheetHeight = pitch * rows - Gap
                val numeral = with(density) { (80.dp * (pitch / 92.dp)).toSp() }
                fun width(units: Int): Dp = unit * units + Gap * (units - 1)

                val scroll = rememberScrollState()
                LaunchedEffect(scroll) { snapshotFlow { !scroll.canScrollBackward }.collect { isAtTop.value = it } }
                LaunchedEffect(scroll) { snapshotFlow { !scroll.canScrollForward }.collect { isAtBottom.value = it } }

                Box(Modifier.fillMaxWidth().heightIn(max = maxHeight).verticalScroll(scroll, enabled = held == null)) {
                    Box(Modifier.fillMaxWidth().height(sheetHeight)) {
                        val openRow = held?.let { metroUnfoldRow(placements[it].y, UnfoldRows, rows) }
                        placements.forEachIndexed { i, p ->
                            val corners = p.sheetCorners(rows)
                            val isHeld = held == i
                            val step = steps[p.y.coerceAtMost(MetroSheetRows - 1)]
                            // Other tiles lie under a held one, so they must not show through it
                            val fill = if (isHeld) metroSolid(step) else step
                            val ink = metroInk(fill)
                            val progress = if (isHeld) unfold.value else 0f
                            val covered = openRow != null && !isHeld &&
                                p.y >= openRow && p.bottom <= openRow + UnfoldRows
                            val fade by animateFloatAsState(if (covered) 0f else 1f, tween(200), label = "fade")

                            fun radius(outer: Boolean) = lerp(if (outer) 28.dp else 6.dp, 28.dp, progress)
                            val shape = RoundedCornerShape(
                                topStart = radius(corners.topStart),
                                topEnd = radius(corners.topEnd),
                                bottomEnd = radius(corners.bottomEnd),
                                bottomStart = radius(corners.bottomStart),
                            )
                            val x = lerp((unit + Gap) * p.x, 0.dp, progress)
                            val y = lerp(pitch * p.y, pitch * (openRow ?: 0), progress)
                            val w = lerp(width(p.size.width), sheetWidth, progress)
                            val h = lerp(pitch * p.size.height - Gap, pitch * UnfoldRows - Gap, progress)
                            val tileModifier = Modifier
                                // Screen readers pass over the tiles under a held one
                                .then(if (covered) Modifier.clearAndSetSemantics { } else Modifier)
                                .zIndex(if (isHeld) 1f else 0f)
                                .offset(x, y)
                                .size(w, h)
                                .graphicsLayer { alpha = fade }

                            if (i == MetroClockSlot) {
                                MetroClockTile(
                                    alarm = glance.glance.alarm,
                                    fill = fill,
                                    shape = shape,
                                    ink = ink,
                                    numeral = numeral,
                                    onClick = { if (held != null) close() else openClock(context) },
                                    modifier = tileModifier,
                                )
                                return@forEachIndexed
                            }
                            if (i == MetroWeatherSlot) {
                                val weather = glance.glance.weather
                                MetroTileSurface(
                                    fill = fill,
                                    shape = shape,
                                    label = listOfNotNull(
                                        stringResource(R.string.widget_name_weather), weather?.temperature, weather?.detail,
                                    ).joinToString(". "),
                                    onClick = { if (held != null) close() else glance.openWeather(context) },
                                    modifier = tileModifier,
                                ) { MetroWeatherFace(weather, fill, ink, numeral) }
                                return@forEachIndexed
                            }
                            val app = metroAppPlace(i)?.let { apps?.getOrNull(it) }
                            if (app == null) {
                                // Keeps the sheet whole while there are fewer apps than tiles
                                Box(tileModifier.background(fill, shape))
                                return@forEachIndexed
                            }
                            key(app.app.key) {
                                val badge = badges[app.app.key]
                                MetroTileSurface(
                                    fill = fill,
                                    shape = shape,
                                    label = if (badge == null) app.label else "${app.label}, ${badgeDescription(badge)}",
                                    onClick = {
                                        when {
                                            isHeld -> {}
                                            held != null -> close()
                                            else -> launcher.launch(context, app.app)
                                        }
                                    },
                                    holdLabel = stringResource(R.string.minimal_show_shortcuts),
                                    onHold = { if (held == null) open(i) },
                                    modifier = tileModifier,
                                    panel = if (!isHeld) null else { ->
                                        MetroUnfolded(
                                            app = app,
                                            fill = fill,
                                            rows = (((pitch * UnfoldRows - Gap) - 140.dp) / 60.dp).toInt().coerceIn(0, 4),
                                            loadShortcuts = { launcher.shortcuts(app.app) },
                                            loadPinned = { favorites.isPinned(app.app).first() },
                                            onOpenShortcut = { close(); launcher.launch(context, it) },
                                            onOpenInfo = { close(); app.app.openAppDetails(context) },
                                            onTogglePin = { pinned ->
                                                // Pinned apps move to the front, so only once folded
                                                // back, or the panel would change to another app
                                                scope.launch {
                                                    close()
                                                    snapshotFlow { held }.first { it == null }
                                                    if (pinned) favorites.unpinItem(app.app)
                                                    else favorites.pinItem(app.app)
                                                }
                                            },
                                            onClose = { close() },
                                            modifier = Modifier
                                                .size(sheetWidth, pitch * UnfoldRows - Gap)
                                                .graphicsLayer { alpha = (progress * 2f - 1f).coerceIn(0f, 1f) },
                                        )
                                    },
                                ) {
                                    if (progress < 1f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - progress * 2f }) {
                                        MetroAppFace(app, p.size, badge, ink, numeral)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            MetroBar(
                onSearch = {
                    if (held != null) close()
                    scope.launch { state.onSearchBarTap() }
                },
                onAllApps = {
                    if (held != null) close()
                    scope.launch { state.openApps() }
                },
            )
        }
        }
    }
}

/** Under the sheet: search, and all apps at its end. */
@Composable
private fun MetroBar(onSearch: () -> Unit, onAllApps: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MetroThemes.palette.control)
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable(role = Role.Button, onClick = onSearch)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                stringResource(R.string.search_bar_placeholder),
                color = Color.White,
                style = TextStyle(fontFamily = MetroFontFamily, fontWeight = FontWeight.W500, fontSize = 18.sp),
                maxLines = 1,
            )
        }
        val allApps = stringResource(R.string.minimal_all_apps)
        Box(
            Modifier
                .width(64.dp)
                .fillMaxHeight()
                .clickable(role = Role.Button, onClick = onAllApps)
                .semantics { contentDescription = allApps },
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(PageIcons.AllApps, Color.White, 2.25f)
        }
    }
}
