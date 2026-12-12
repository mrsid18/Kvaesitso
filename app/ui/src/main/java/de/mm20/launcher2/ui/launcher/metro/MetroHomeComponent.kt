package de.mm20.launcher2.ui.launcher.metro

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.animateBounds
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.MetroTileConfig
import de.mm20.launcher2.preferences.MetroTileKind
import de.mm20.launcher2.preferences.MetroTileSize
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.search.common.SearchableItemVM
import de.mm20.launcher2.ui.launcher.search.listItemViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.currentKoinScope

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
        val activity = LocalActivity.current as? AppCompatActivity
        val context = activity ?: LocalContext.current
        val koin = currentKoinScope()
        val launcher = listItemViewModel<SearchableItemVM>(key = "metro-launch")
        var editor by remember(state) { mutableStateOf<MetroEditor?>(null) }
        var contactPickerDraft by remember(state) { mutableStateOf<MetroEditor?>(null) }
        var contactsPermissionDraft by remember(state) { mutableStateOf<MetroEditor?>(null) }
        var requestedContacts by rememberSaveable { mutableStateOf(false) }

        fun enterEdit(draft: MetroEditor = MetroEditor()) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) { state.lock() }
            editor = draft
        }

        fun exitEdit(discardHandoff: Boolean = true): Boolean {
            val handled = editor != null || contactPickerDraft != null || contactsPermissionDraft != null
            if (discardHandoff) {
                contactPickerDraft = null
                contactsPermissionDraft = null
            }
            if (editor != null) {
                editor?.drag = null
                editor = null
                scope.launch(start = CoroutineStart.UNDISPATCHED) { state.unlock() }
            }
            return handled
        }

        DisposableEffect(state, owner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE) exitEdit(discardHandoff = false)
                if (event == Lifecycle.Event.ON_RESUME && contactsPermissionDraft != null) {
                    val draft = contactsPermissionDraft
                    scope.launch {
                        if (draft != null && contactsPermissionDraft === draft && state.currentComponent == null &&
                            owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            contactsPermissionDraft = null
                            enterEdit(draft)
                        }
                    }
                }
            }
            owner.lifecycle.addObserver(observer)
            state.leaveMetroEditor = { exitEdit() }
            onDispose {
                owner.lifecycle.removeObserver(observer)
                state.leaveMetroEditor = null
                exitEdit()
            }
        }

        val edit = editor
        BackHandler(enabled = edit != null && visible) {
            if (edit?.picker == true) {
                contactsPermissionDraft = null
                edit.closePicker()
            } else exitEdit()
        }

        val pickContact = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
            val draft = contactPickerDraft ?: return@rememberLauncherForActivityResult
            scope.launch {
                owner.lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                val person = uri?.let { withContext(Dispatchers.IO) { readMetroPerson(context, it) } }
                owner.lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                if (contactPickerDraft === draft && state.currentComponent == null) {
                    contactPickerDraft = null
                    person?.let {
                        val tile = metroSpecialTile(MetroTileKind.Person, it.uri.toString())
                        if (apps.tiles.value.orEmpty().none { pinned -> pinned.sameTile(tile) }) draft.choosePerson(tile)
                    }
                    enterEdit(draft)
                }
            }
        }

        val saved = homeState?.tiles.orEmpty()
        val picker = edit?.picker == true
        val live = metroLiveTiles(visible, picker, saved + edit?.personChoices.orEmpty())
        val order = edit?.drag?.order ?: saved
        val tiles = remember(homeState?.apps, order) {
            order.mapNotNull { config ->
                when (config.kind) {
                    MetroTileKind.App -> homeState?.apps?.get(config.key)?.let { SheetTile(config, it) }
                    MetroTileKind.Unknown -> null
                    else -> SheetTile(config, null)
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
            if (picker) {
                MetroAddPicker(sky, live, saved, edit.draft, edit.personChoices, apps, edit::toggle,
                    onChoosePerson = {
                        if (!live.contactsAllowed) {
                            activity?.let {
                                contactsPermissionDraft = edit
                                if (requestedContacts && !it.shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)) {
                                    if (!it.tryStartActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            "package:${it.packageName}".toUri()))) contactsPermissionDraft = null
                                } else {
                                    requestedContacts = true
                                    koin.get<PermissionsManager>().requestPermission(it, PermissionGroup.Contacts)
                                }
                            }
                        } else {
                            contactPickerDraft = edit
                            try {
                                pickContact.launch(null)
                            } catch (_: ActivityNotFoundException) {
                                contactPickerDraft = null
                            }
                        }
                    },
                    onDone = {
                        val candidates = edit.draft.filter { tile ->
                            tile.kind != MetroTileKind.App || homeState?.apps?.containsKey(tile.key) == true
                        }
                        val before = apps.tiles.value.orEmpty()
                        val result = apps.editTiles { it.addTiles(candidates) }
                        edit.reveal = result.drop(before.size).mapTo(mutableSetOf()) { it.id }
                        if (edit.reveal.isNotEmpty()) edit.undo = null
                        contactsPermissionDraft = null
                        edit.closePicker()
                    },
                )
            } else {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                    val rowHeight = ((maxHeight - MetroGap * 7) / 8).coerceIn(72.dp, 88.dp)
                    if (rows == 0) {
                        MetroText(
                            stringResource(if (homeState?.tiles == null) R.string.metro_loading_apps else R.string.metro_no_apps),
                            18, modifier = Modifier.align(Alignment.Center),
                        )
                    } else {
                        val density = LocalDensity.current
                        val grid = remember(constraints.maxWidth, rowHeight, density) {
                            with(density) { MetroGrid(constraints.maxWidth, rowHeight.toPx(), MetroGap.toPx()) }
                        }
                        val targets = remember(tiles, slots, grid) {
                            tiles.zip(slots) { tile, slot -> tile.config.id to grid.bounds(slot) }
                        }
                        Box(Modifier.fillMaxSize().metroDragTiles(edit, saved, targets, scroll, constraints.maxHeight.toFloat()) { ids ->
                            edit?.undo = null
                            apps.editTiles { it.reorderTiles(ids) }
                        }) {
                            val reveal = edit?.reveal
                            val revealId = if (reveal.isNullOrEmpty()) null else tiles.indices
                                .filter { tiles[it].config.id in reveal }.maxByOrNull { slots[it].bottom }?.let { tiles[it].config.id }
                            MetroSheet(
                                tiles, slots, grid, rows, rowHeight, sky, live, canInteract, edit, revealId,
                                Modifier.fillMaxWidth().verticalScroll(scroll, enabled = !state.isDragged && edit?.drag == null),
                                onReveal = { edit?.reveal = emptySet() },
                                onEdit = { tile, name, action ->
                                    if (edit != null) applyMetroEdit(edit, apps, tiles, tile, name, action)
                                },
                                onLaunch = { tile, bounds ->
                                    val app = tile.app
                                    if (app != null) launcher.launch(context, app.app, bounds)
                                    else openMetroSpecial(context, tile.config, live)
                                },
                                scroll = { scroll.value },
                            )
                        }
                    }
                }

                val undo = edit?.undo
                val primary = when {
                    edit == null -> stringResource(R.string.metro_find_app)
                    undo != null -> stringResource(R.string.metro_undo_unpin, undo.second)
                    else -> stringResource(R.string.metro_add_tile)
                }
                MetroBar(primary, stringResource(if (edit == null) R.string.metro_edit else R.string.metro_done),
                    enabled = (canInteract || edit != null) && edit?.drag == null,
                    trailingEnabled = homeState?.tiles != null,
                    onPrimary = {
                        when {
                            edit == null -> scope.launch { state.openFinder() }
                            undo != null -> {
                                apps.editTiles(undo.first::restore)
                                edit.selected = undo.first.tile.id
                                edit.undo = null
                                edit.reveal = setOf(undo.first.tile.id)
                            }
                            else -> edit.picker = true
                        }
                    },
                    onTrailing = { if (edit == null) enterEdit() else exitEdit() },
                )
            }
        }
    }
}

@Immutable
private data class SheetTile(val config: MetroTileConfig, val app: MetroApp?)

private enum class MetroEditAction { Earlier, Later, Resize, Unpin }

private fun applyMetroEdit(
    editor: MetroEditor, apps: MetroApps, visibleTiles: List<SheetTile>, tile: SheetTile, name: String, action: MetroEditAction,
) {
    if (editor.drag != null) return
    val id = tile.config.id
    val before = apps.tiles.value.orEmpty()
    val storedIndex = before.indexOfFirst { it.id == id }
    val stored = before.getOrNull(storedIndex) ?: return
    val index = visibleTiles.indexOf(tile)
    val target = when (action) {
        MetroEditAction.Earlier -> visibleTiles.getOrNull(index - 1)?.config?.id
        MetroEditAction.Later -> visibleTiles.getOrNull(index + 1)?.config?.id
        else -> null
    }
    val after = when (action) {
        MetroEditAction.Earlier, MetroEditAction.Later -> target?.let { apps.editTiles { list -> list.moveTile(id, it) } } ?: before
        MetroEditAction.Resize -> apps.editTiles { it.resizeTile(id, stored.size.nextSize()) }
        MetroEditAction.Unpin -> apps.editTiles { it.unpinTile(id) }
    }
    if (before == after) return
    editor.undo = if (action == MetroEditAction.Unpin) UnpinnedTile(stored, storedIndex) to name else null
    editor.selected = if (action == MetroEditAction.Unpin) null else id
}

@Composable
private fun MetroSheet(
    tiles: List<SheetTile>,
    slots: List<TileSlot>,
    grid: MetroGrid,
    rows: Int,
    rowHeight: Dp,
    sky: MetroSky,
    live: MetroLive,
    enabled: Boolean,
    editor: MetroEditor?,
    revealId: String?,
    modifier: Modifier,
    onReveal: () -> Unit,
    onEdit: (SheetTile, String, MetroEditAction) -> Unit,
    onLaunch: (SheetTile, IntRect?) -> Unit,
    scroll: () -> Int,
) {
    val drag = editor?.drag
    LookaheadScope {
        Layout(
            modifier = modifier,
            content = {
                tiles.forEachIndexed { index, tile ->
                    key(tile.config.id) {
                        val slot = slots[index]
                        val lifted = drag?.takeIf { it.id == tile.config.id }
                        val selected = editor?.selected == tile.config.id
                        val liftScale = animateFloatAsState(if (lifted != null) 1.04f else if (editor != null && !selected) 0.95f else 1f,
                            tween(150), label = "Metro edit scale")
                        val bounds = grid.bounds(slot)
                        val requester = remember { BringIntoViewRequester() }
                        var placed by remember { mutableStateOf(false) }
                        val reveal = revealId == tile.config.id
                        LaunchedEffect(reveal, placed) {
                            if (reveal && placed) {
                                requester.bringIntoView()
                                onReveal()
                            }
                        }
                        val positioned = if (lifted == null) {
                            Modifier.animateBounds(this@LookaheadScope, boundsTransform = { _, _ -> metroLayoutTween() })
                        } else Modifier
                        MetroTile(
                            tile, tileCorners(slot, rows), sky.tileColor(slot.row), if (tile.app == null) live else null, enabled,
                            modifier = Modifier.zIndex(if (lifted != null) 2f else if (selected) 1f else 0f)
                                .then(positioned).bringIntoViewRequester(requester).onPlaced { placed = true }.graphicsLayer {
                                    scaleX = liftScale.value
                                    scaleY = liftScale.value
                                    if (lifted != null) {
                                        translationX = lifted.pointer.x - lifted.grab.x - bounds.left
                                        translationY = lifted.pointer.y - lifted.grab.y + scroll() - bounds.top
                                    }
                                },
                            editing = editor != null,
                            showButtons = selected && drag == null,
                            shortfall = if (slot.height == 1) (88.dp - rowHeight).coerceAtLeast(0.dp) else 0.dp,
                            topRow = slot.row == 0,
                            canMoveEarlier = index != 0,
                            canMoveLater = index != tiles.lastIndex,
                            onSelect = { if (drag == null) editor?.selected = tile.config.id },
                            onEdit = { name, action -> onEdit(tile, name, action) },
                            onLaunch = { onLaunch(tile, it) },
                        )
                    }
                }
            },
        ) { measurables, constraints ->
            val places = measurables.mapIndexed { index, measurable ->
                val bounds = grid.bounds(slots[index])
                val width = (bounds.right - bounds.left).toInt().coerceAtLeast(0)
                val height = (bounds.bottom - bounds.top).toInt()
                Triple(measurable.measure(Constraints.fixed(width, height)), bounds.left.toInt(), bounds.top.toInt())
            }
            layout(constraints.maxWidth, grid.bounds(TileSlot(0, 0, 4, rows)).bottom.toInt()) {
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
    live: MetroLive?,
    enabled: Boolean,
    modifier: Modifier,
    editing: Boolean,
    showButtons: Boolean,
    shortfall: Dp,
    topRow: Boolean,
    canMoveEarlier: Boolean,
    canMoveLater: Boolean,
    onSelect: () -> Unit,
    onEdit: (String, MetroEditAction) -> Unit,
    onLaunch: (IntRect?) -> Unit,
) {
    val app = tile.app
    val reading = live?.let { metroReading(tile.config, it) }
    val name = app?.name ?: reading?.name.orEmpty()
    val spoken = reading?.description() ?: name
    val shape = AbsoluteRoundedCornerShape(corners.topLeft.dp, corners.topRight.dp, corners.bottomRight.dp, corners.bottomLeft.dp)
    val background = metroAnimatedColor(rgb)
    val ink = metroInk(background)
    val small = tile.config.size == MetroTileSize.Small
    val input = if (editing) {
        val label = stringResource(when (tile.config.size) {
            MetroTileSize.Small -> R.string.metro_small_tile
            MetroTileSize.Medium -> R.string.metro_medium_tile
            MetroTileSize.Wide -> R.string.metro_wide_tile
        }, spoken)
        val earlier = stringResource(R.string.metro_move_earlier)
        val later = stringResource(R.string.metro_move_later)
        val resize = stringResource(R.string.metro_resize)
        val unpin = stringResource(R.string.metro_unpin)
        Modifier.metroPress(label, shape, ink, onClick = onSelect).semantics {
            selected = showButtons
            customActions = buildList {
                if (canMoveEarlier) add(CustomAccessibilityAction(earlier) { onEdit(name, MetroEditAction.Earlier); true })
                if (canMoveLater) add(CustomAccessibilityAction(later) { onEdit(name, MetroEditAction.Later); true })
                add(CustomAccessibilityAction(resize) { onEdit(name, MetroEditAction.Resize); true })
                add(CustomAccessibilityAction(unpin) { onEdit(name, MetroEditAction.Unpin); true })
            }
        }
    } else if (app != null || tile.config.kind == MetroTileKind.Weather ||
        tile.config.kind == MetroTileKind.NextAlarm && live?.alarm?.show != null ||
        tile.config.kind == MetroTileKind.Person && reading?.person != null
    ) {
        Modifier.metroLaunchSource(spoken, shape, ink, enabled, onClick = onLaunch)
    } else {
        Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }
    }

    Box(modifier) {
        Box(Modifier.matchParentSize().then(input).clip(shape).drawBehind { drawRect(background.value) },
            contentAlignment = Alignment.Center,
        ) {
            if (app != null) {
                val iconPosition = if (showButtons && small) Modifier.align(Alignment.CenterStart).padding(start = 8.dp)
                    else if (small) Modifier else Modifier.align(Alignment.Center).padding(bottom = 18.dp)
                MetroAppIcon(app, if (small) 34.dp else 40.dp, ink, metroColor(rgb), iconPosition)
                if (!small) {
                    MetroText(name, 16, ink, Modifier.align(AbsoluteAlignment.BottomLeft)
                        .absolutePadding(left = 14.dp, right = if (showButtons) 48.dp else 12.dp, bottom = 12.dp), lines = 2)
                }
            } else if (reading != null) {
                MetroReadingContent(reading, ink, small, editingCorners = showButtons)
            }
        }
        if (showButtons) {
            Box(Modifier.matchParentSize().then(if (shortfall == 0.dp) Modifier.clip(shape) else Modifier)) {
                MetroTileEditButtons(shortfall, topRow,
                    onUnpin = { onEdit(name, MetroEditAction.Unpin) },
                    onResize = { onEdit(name, MetroEditAction.Resize) },
                )
            }
        }
    }
}
