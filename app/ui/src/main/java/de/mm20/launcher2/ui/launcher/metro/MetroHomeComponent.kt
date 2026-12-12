package de.mm20.launcher2.ui.launcher.metro

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.animateBounds
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import de.mm20.launcher2.notifications.Notification
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.preferences.MetroTileConfig
import de.mm20.launcher2.preferences.MetroTileKind
import de.mm20.launcher2.preferences.MetroTileSize
import de.mm20.launcher2.search.AppShortcut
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
    private companion object {
        var sheetAppeared = false
    }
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
        val canInteract = visible && !state.isLocked && !state.isDragged &&
            (state.currentComponent == null || state.isMetroPage(state.currentComponent))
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
        var unfolded by remember(state) { mutableStateOf<MetroUnfolded?>(null) }
        var runningPanel by remember(state) { mutableStateOf(false) }
        var contactPickerDraft by remember(state) { mutableStateOf<MetroEditor?>(null) }
        var contactsPermissionDraft by remember(state) { mutableStateOf<MetroEditor?>(null) }
        var requestedContacts by rememberSaveable { mutableStateOf(false) }

        fun closeOverlay(): Boolean {
            if (unfolded == null && !runningPanel) return false
            unfolded = null
            runningPanel = false
            scope.launch(start = CoroutineStart.UNDISPATCHED) { state.unlock() }
            return true
        }

        fun openTile(id: String, mode: MetroUnfoldMode) {
            if (!canInteract) return
            scope.launch(start = CoroutineStart.UNDISPATCHED) { state.lock() }
            unfolded = MetroUnfolded(id, mode)
        }

        fun enterEdit(draft: MetroEditor = MetroEditor()) {
            closeOverlay()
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
                if (event == Lifecycle.Event.ON_PAUSE) {
                    closeOverlay()
                    exitEdit(discardHandoff = false)
                }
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
            state.leaveMetroOverlay = { closeOverlay() || exitEdit() }
            onDispose {
                owner.lifecycle.removeObserver(observer)
                state.leaveMetroOverlay = null
                closeOverlay()
                exitEdit()
            }
        }

        BackHandler(enabled = visible && (unfolded != null || runningPanel)) { closeOverlay() }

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
        val personalPackages = remember(tiles) { tiles.mapNotNull { tile ->
            tile.app?.takeUnless { it.work || it.privateSpace || it.app.isPrivate }?.app?.componentName?.packageName
        }.toSet() }
        val providers = metroProviders(visible && !picker, personalPackages)
        val live = metroLiveTiles(visible, picker, saved + edit?.personChoices.orEmpty(),
            weatherAppPinned = providers.weatherPackages.isNotEmpty())
        val notifications = metroNotifications(visible && !picker)
        val music = metroMusic(visible && !picker)
        val byApp = remember(notifications.notifications) { notifications.notifications.groupBy { it.packageName to it.user } }
        val slots = remember(tiles) { packTiles(tiles.map { it.config.size }) }
        val rows = remember(slots) { slots.maxOfOrNull { it.bottom } ?: 0 }
        val activeUnfold = unfolded?.takeIf { open -> tiles.any { it.config.id == open.id } }
        LaunchedEffect(visible, unfolded, activeUnfold) {
            if (!visible || unfolded != null && activeUnfold == null) closeOverlay()
        }
        val scroll = rememberScrollState()
        val atTop = rows == 0 || !scroll.canScrollBackward
        val atBottom = rows == 0 || !scroll.canScrollForward
        SideEffect {
            isAtTop.value = atTop
            isAtBottom.value = atBottom
        }

        Box(
            modifier.semantics { if (!visible) hideFromAccessibility() }
                .drawBehind { drawRect(ground.value) }.padding(insets).consumeWindowInsets(insets)
                .then(if (activeUnfold?.mode == MetroUnfoldMode.Inbox) Modifier.imePadding() else Modifier),
        ) {
            if (activeUnfold != null || runningPanel) Box(Modifier.matchParentSize().metroOutsideTap { closeOverlay() })
            Box(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 12.dp)) {
                Column(Modifier.fillMaxSize(),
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
                            }
                            if (rows > 0 || edit?.departing?.isNotEmpty() == true) {
                                val density = LocalDensity.current
                                val grid = remember(constraints.maxWidth, rowHeight, density) {
                                    with(density) { MetroGrid(constraints.maxWidth, rowHeight.toPx(), MetroGap.toPx()) }
                                }
                                val targets = remember(tiles, slots, grid) {
                                    tiles.zip(slots) { tile, slot -> tile.config.id to grid.bounds(slot) }
                                }
                                val viewportHeight = constraints.maxHeight
                                LaunchedEffect(activeUnfold, grid, viewportHeight) {
                                    val index = tiles.indexOfFirst { it.config.id == activeUnfold?.id }
                                    if (index >= 0) {
                                        val rect = grid.bounds(metroUnfoldedSlot(slots[index], metroSheetRows(rows)))
                                        withFrameNanos { }
                                        val top = rect.top.toInt()
                                        val bottom = rect.bottom.toInt()
                                        val desired = when {
                                            top < scroll.value || bottom - top > viewportHeight -> top
                                            bottom > scroll.value + viewportHeight -> bottom - viewportHeight
                                            else -> scroll.value
                                        }
                                        if (desired != scroll.value) scroll.animateScrollTo(desired, MetroMotion.layout())
                                    }
                                }
                                Box(Modifier.fillMaxSize().metroDragTiles(edit, saved, targets, scroll, constraints.maxHeight.toFloat()) { ids ->
                                    edit?.undo = null
                                    apps.editTiles { it.reorderTiles(ids) }
                                }) {
                                    val reveal = edit?.reveal
                                    val revealId = if (reveal.isNullOrEmpty()) null else tiles.indices
                                        .filter { tiles[it].config.id in reveal }.maxByOrNull { slots[it].bottom }?.let { tiles[it].config.id }
                                    val firstAppearance = !sheetAppeared && visible && rows > 0
                                    if (firstAppearance) SideEffect { sheetAppeared = true }
                                    MetroSheet(
                                        tiles, slots, grid, rows, rowHeight, sky, live, canInteract, visible, edit, revealId, firstAppearance,
                                        providers, notifications, byApp, music, activeUnfold, runningPanel, context,
                                        Modifier.fillMaxWidth().verticalScroll(scroll, enabled = !state.isDragged && edit?.drag == null),
                                        onReveal = { edit?.reveal = emptySet() },
                                        onEdit = { tile, name, action -> edit != null && applyMetroEdit(edit, apps, tiles, tile, name, action) },
                                        onLaunch = { tile, bounds ->
                                            val app = tile.app
                                            if (unfolded != null) closeOverlay()
                                            if (app != null) launcher.launch(context, app.app, bounds)
                                            else openMetroSpecial(context, tile.config, live, bounds)
                                        },
                                        onOpen = ::openTile,
                                        onClose = { closeOverlay() },
                                        onMove = { tile -> enterEdit(MetroEditor().apply { selected = tile.config.id }) },
                                        onShortcut = { launcher.launch(context, it, null) },
                                        onPermission = { group -> activity?.let { koin.get<PermissionsManager>().requestPermission(it, group) } },
                                        scroll = { scroll.value },
                                    )
                                }
                            }
                        }

                        if (edit == null) Spacer(Modifier.height(56.dp)) else {
                            val undo = edit.undo
                            val primary = if (undo == null) stringResource(R.string.metro_add_tile)
                            else stringResource(R.string.metro_undo_unpin, undo.second)
                            MetroBar(primary, stringResource(R.string.metro_done),
                                enabled = edit.drag == null,
                                trailingEnabled = homeState?.tiles != null,
                                onPrimary = {
                                    if (undo != null) {
                                        apps.editTiles(undo.first::restore)
                                        edit.departing -= undo.first.tile.id
                                        edit.selected = undo.first.tile.id
                                        edit.undo = null
                                        edit.reveal = setOf(undo.first.tile.id)
                                    } else edit.picker = true
                                },
                                onTrailing = { exitEdit() },
                            )
                        }
                    }
                }
                if (edit == null) {
                    if (runningPanel) Box(Modifier.matchParentSize().metroOutsideTap { closeOverlay() })
                    MetroRunningBar(
                        visible = visible, enabled = visible && (canInteract || runningPanel || activeUnfold != null),
                        panel = runningPanel, onPanelChange = { show ->
                            if (!show || unfolded != null) closeOverlay()
                            else if (canInteract && !state.isDragged) {
                                scope.launch(start = CoroutineStart.UNDISPATCHED) { state.lock() }
                                runningPanel = true
                            }
                        },
                        notifications = notifications.notifications, media = music,
                        onFind = { if (unfolded != null) closeOverlay() else {
                            closeOverlay()
                            scope.launch { state.openFinder() }
                        } },
                        onEdit = { if (unfolded != null) closeOverlay() else enterEdit() }, editEnabled = homeState?.tiles != null,
                        onOpenApp = { notification ->
                            val app = homeState?.apps?.values?.firstOrNull {
                                it.app.user == notification.user && it.app.componentName.packageName == notification.packageName &&
                                    !it.privateSpace && !it.app.isPrivate
                            }
                            if (app == null || !launcher.launch(context, app.app, null)) {
                                Toast.makeText(context, R.string.metro_action_failed, Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }
        }
    }
}

@Immutable
internal data class SheetTile(val config: MetroTileConfig, val app: MetroApp?)

private enum class MetroEditAction { Earlier, Later, Resize, Unpin }

private fun Modifier.metroOutsideTap(onClose: () -> Unit) =
    clearAndSetSemantics { hideFromAccessibility() }.clickable(interactionSource = null, indication = null, onClick = onClose)

private fun applyMetroEdit(
    editor: MetroEditor, apps: MetroApps, visibleTiles: List<SheetTile>, tile: SheetTile, name: String, action: MetroEditAction,
): Boolean {
    if (editor.drag != null) return false
    val id = tile.config.id
    val before = apps.tiles.value.orEmpty()
    val storedIndex = before.indexOfFirst { it.id == id }
    val stored = before.getOrNull(storedIndex) ?: return false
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
    if (before == after) return false
    editor.undo = if (action == MetroEditAction.Unpin) UnpinnedTile(stored, storedIndex) to name else null
    editor.selected = if (action == MetroEditAction.Unpin) null else id
    return true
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
    visible: Boolean,
    editor: MetroEditor?,
    revealId: String?,
    firstAppearance: Boolean,
    providers: MetroProviders,
    notifications: MetroNotificationState,
    byApp: Map<Pair<String, UserHandle?>, List<Notification>>,
    music: MetroMusic,
    unfolded: MetroUnfolded?,
    runningPanel: Boolean,
    context: Context,
    modifier: Modifier,
    onReveal: () -> Unit,
    onEdit: (SheetTile, String, MetroEditAction) -> Boolean,
    onLaunch: (SheetTile, IntRect?) -> Unit,
    onOpen: (String, MetroUnfoldMode) -> Unit,
    onClose: () -> Unit,
    onMove: (SheetTile) -> Unit,
    onShortcut: (AppShortcut) -> Boolean,
    onPermission: (PermissionGroup) -> Unit,
    scroll: () -> Int,
) {
    val drag = editor?.drag
    val ids = remember(tiles) { tiles.map { it.config.id } }
    val ghosts = editor?.departing.orEmpty().filterKeys { it !in ids }.values.toList()
    val drawTiles = tiles + ghosts.map { it.tile }
    val drawSlots = slots + ghosts.map { it.slot }
    val openIndex = if (unfolded == null) -1 else tiles.indexOfFirst { it.config.id == unfolded.id }
    val (reservePanelSpace) = rememberMetroReveal(unfolded?.id, MetroMotion.unfoldTimeline)
    val sheetRows = maxOf(if (reservePanelSpace == null) rows else metroSheetRows(rows), ghosts.maxOfOrNull { it.slot.bottom } ?: 0)
    val openSlot = slots.getOrNull(openIndex)?.let { metroUnfoldedSlot(it, sheetRows) }
    val modal = openSlot != null || runningPanel
    LookaheadScope {
        Layout(
            modifier = modifier,
            content = {
                drawTiles.forEachIndexed { index, tile ->
                    key(tile.config.id) {
                        val slot = drawSlots[index]
                        val retiring = index >= tiles.size
                        val id = tile.config.id
                        val mode = unfolded?.mode?.takeIf { index == openIndex }
                        val (panel, unfolding) = rememberMetroReveal(mode, MetroMotion.unfoldTimeline)
                        val covered = mode == null && openSlot?.fullyCovers(slot) == true
                        val lifted = drag?.takeIf { it.id == id }
                        val drop = editor?.drop?.takeIf { it.id == id }
                        val selected = editor?.selected == id
                        val liftScale = animateFloatAsState(when {
                            lifted != null -> MetroMotion.LiftScale
                            editor != null && !selected && !retiring -> MetroMotion.EditScale
                            else -> 1f
                        }, MetroMotion.finger(.001f), label = "Metro edit scale")
                        val fade = animateFloatAsState(if (covered) 0f else 1f, MetroMotion.layout(), label = "Metro covered tile")
                        val bounds = grid.bounds(slot)
                        LaunchedEffect(drop, bounds) {
                            if (drop != null) {
                                drop.offset.animateTo(Offset(bounds.left, bounds.top), MetroMotion.finger(Offset(1f, 1f)), drop.velocity)
                                if (editor.drop === drop) editor.drop = null
                            }
                        }
                        val revealOrder = editor?.reveal.orEmpty()
                        val motion = metroAnimationScale()
                        val entrySpec = remember {
                            if (firstAppearance && metroMotionEnabled(motion())) MetroMotion.entry(slot.row, rows) else null
                        }
                        var entryTarget by remember { mutableStateOf(if (entrySpec == null) 1f else 0f) }
                        val entry = animateFloatAsState(entryTarget, entrySpec ?: MetroMotion.layout(), label = "Metro first sheet")
                        val addSpec = remember {
                            revealOrder.indexOf(id).takeIf { it >= 0 }?.let { MetroMotion.add(it, revealOrder.size) }
                        }
                        var arriving by remember { mutableStateOf(addSpec != null && metroMotionEnabled(motion())) }
                        var presenceTarget by remember { mutableStateOf(if (arriving) 0f else 1f) }
                        val presence = animateFloatAsState(presenceTarget,
                            if (arriving && addSpec != null) addSpec else MetroMotion.reversible,
                            label = "Metro tile presence",
                        ) { if (it == 1f) arriving = false }
                        LaunchedEffect(retiring) {
                            if (retiring && editor != null) {
                                snapshotFlow { presence.value }.first { it == 0f }
                                editor.departing -= id
                            }
                        }
                        SideEffect {
                            entryTarget = 1f
                            presenceTarget = if (retiring) 0f else 1f
                            if (retiring) arriving = false
                        }
                        val requester = remember { BringIntoViewRequester() }
                        var placed by remember { mutableStateOf(false) }
                        val reveal = revealId == tile.config.id
                        LaunchedEffect(reveal, placed) {
                            if (reveal && placed) {
                                requester.bringIntoView()
                                onReveal()
                            }
                        }
                        val positioned = if (lifted == null && drop == null && !retiring) {
                            Modifier.animateBounds(this@LookaheadScope, boundsTransform = { _, _ -> MetroMotion.layout() })
                        } else Modifier
                        val app = tile.app?.app
                        val content = metroTileContent(tile, live, providers, notifications,
                            if (app == null) emptyList() else byApp[app.componentName.packageName to app.user].orEmpty(), music)
                        MetroTile(
                            tile, tileCorners(slot, ghosts.getOrNull(index - tiles.size)?.rows ?: rows), sky.tileColor(slot.row),
                            if (tile.app == null) live else null, content, mode, panel, unfolding, bounds,
                            panel?.let { grid.bounds(metroUnfoldedSlot(slot, metroSheetRows(rows))) }, enabled && !modal && !retiring,
                            returnTarget = visible && !retiring,
                            modifier = Modifier.zIndex(when {
                                mode != null -> 5f
                                panel != null -> 4f
                                lifted != null || retiring || drop != null -> 2f
                                selected -> 1f
                                else -> 0f
                            })
                                .then(positioned).bringIntoViewRequester(requester).onPlaced { placed = true }.graphicsLayer {
                                    val shown = presence.value.coerceIn(0f, 1f)
                                    scaleX = liftScale.value * shown
                                    scaleY = scaleX
                                    alpha = fade.value.coerceIn(0f, 1f) * shown * entry.value
                                    if (lifted != null) {
                                        translationX = lifted.pointer.x - lifted.grab.x - bounds.left
                                        translationY = lifted.pointer.y - lifted.grab.y + scroll() - bounds.top
                                    } else if (drop != null && metroMotionEnabled(motion())) {
                                        translationX = drop.offset.value.x - bounds.left
                                        translationY = drop.offset.value.y - bounds.top
                                    }
                                }.semantics { if (modal && mode == null || retiring) hideFromAccessibility() },
                            context = context,
                            editing = editor != null && !retiring,
                            showButtons = selected && drag == null,
                            shortfall = if (slot.height == 1) (88.dp - rowHeight).coerceAtLeast(0.dp) else 0.dp,
                            topRow = slot.row == 0,
                            canMoveEarlier = index != 0,
                            canMoveLater = index != tiles.lastIndex,
                            onSelect = { if (drag == null) editor?.selected = tile.config.id },
                            onEdit = { name, action ->
                                if (onEdit(tile, name, action) && action == MetroEditAction.Unpin && editor != null) {
                                    editor.departing += id to MetroDepartingTile(tile, slot, rows)
                                }
                            },
                            onLaunch = { onLaunch(tile, it) },
                            onUnfold = { onOpen(tile.config.id, it) },
                            onClose = onClose,
                            onMove = { onMove(tile) },
                            onShortcut = onShortcut,
                            onPermission = onPermission,
                        )
                    }
                }
                if (openSlot != null) Box(Modifier.zIndex(3f).metroOutsideTap(onClose))
            },
        ) { measurables, constraints ->
            val height = grid.bounds(TileSlot(0, 0, 4, sheetRows)).bottom.toInt()
            val places = measurables.mapIndexed { index, measurable ->
                if (index == drawSlots.size) return@mapIndexed Triple(measurable.measure(Constraints.fixed(constraints.maxWidth, height)), 0, 0)
                val bounds = grid.bounds(drawSlots[index])
                val width = (bounds.right - bounds.left).toInt().coerceAtLeast(0)
                val height = (bounds.bottom - bounds.top).toInt()
                Triple(measurable.measure(Constraints.fixed(width, height)), bounds.left.toInt(), bounds.top.toInt())
            }
            layout(constraints.maxWidth, height) {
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
    content: MetroTileContent,
    mode: MetroUnfoldMode?,
    panel: MetroUnfoldMode?,
    unfolding: State<Float>,
    bounds: MetroTileRect,
    panelBounds: MetroTileRect?,
    enabled: Boolean,
    returnTarget: Boolean,
    modifier: Modifier,
    context: Context,
    editing: Boolean,
    showButtons: Boolean,
    shortfall: Dp,
    topRow: Boolean,
    canMoveEarlier: Boolean,
    canMoveLater: Boolean,
    onSelect: () -> Unit,
    onEdit: (String, MetroEditAction) -> Unit,
    onLaunch: (IntRect?) -> Unit,
    onUnfold: (MetroUnfoldMode) -> Unit,
    onClose: () -> Unit,
    onMove: () -> Unit,
    onShortcut: (AppShortcut) -> Boolean,
    onPermission: (PermissionGroup) -> Unit,
) {
    val app = tile.app
    val reading = live?.let { metroReading(tile.config, it) }
    val name = app?.name ?: reading?.name.orEmpty()
    val background = metroAnimatedColor(rgb)
    val ink = metroInk(background)
    val small = tile.config.size == MetroTileSize.Small
    val spoken = when {
        small -> name
        content.face != null -> listOfNotNull(content.face.number, content.face.first, content.face.second).fold(name) { label, info ->
            stringResource(R.string.metro_tile_details, label, info)
        }
        else -> reading?.description() ?: name
    }
    val label = stringResource(when (tile.config.size) {
        MetroTileSize.Small -> R.string.metro_small_tile
        MetroTileSize.Medium -> R.string.metro_medium_tile
        MetroTileSize.Wide -> R.string.metro_wide_tile
    }, spoken)

    val source = remember { MetroLaunchBounds() }
    val motion = metroAnimationScale()
    Box(modifier, propagateMinConstraints = true) {
        val shape = AbsoluteRoundedCornerShape(corners.topLeft.dp, corners.topRight.dp, corners.bottomRight.dp, corners.bottomLeft.dp)
        val input = if (editing) {
            val earlier = stringResource(R.string.metro_move_earlier)
            val later = stringResource(R.string.metro_move_later)
            val resize = stringResource(R.string.metro_resize)
            val unpin = stringResource(R.string.metro_unpin)
            Modifier.metroPress(label, shape, ink, tilt = true, onClick = onSelect).semantics {
                selected = showButtons
                customActions = buildList {
                    if (canMoveEarlier) add(CustomAccessibilityAction(earlier) { onEdit(name, MetroEditAction.Earlier); true })
                    if (canMoveLater) add(CustomAccessibilityAction(later) { onEdit(name, MetroEditAction.Later); true })
                    add(CustomAccessibilityAction(resize) { onEdit(name, MetroEditAction.Resize); true })
                    add(CustomAccessibilityAction(unpin) { onEdit(name, MetroEditAction.Unpin); true })
                }
            }
        } else {
            val hold = stringResource(R.string.metro_app_actions)
            val details = content.details?.takeUnless { small }
            Modifier.metroLaunchSource(label, shape, ink, enabled, holdLabel = hold,
                onHold = { onUnfold(MetroUnfoldMode.Hold) },
                tilt = true, bounds = source,
                clickLabel = if (details == null) null else stringResource(R.string.metro_unfold_tile)) { bounds ->
                if (details != null) onUnfold(details.mode()) else onLaunch(bounds)
            }.semantics {
                if (enabled) customActions = listOf(CustomAccessibilityAction(hold) { onUnfold(MetroUnfoldMode.Hold); true })
            }
        }

        MetroTileMorph(bounds, panelBounds, corners, unfolding, background, mode != null, face = {
            Box(Modifier.fillMaxSize().metroReturnTarget(app, returnTarget, source).then(input).clip(shape)
                .drawBehind { drawRect(background.value) }
                .then(if (mode != null) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (content.face != null && !small) {
                    MetroFaceContent(content, app, ink, metroColor(rgb), reading?.icon, showButtons)
                } else if (app != null) {
                    val iconPosition = if (showButtons && small) Modifier.align(Alignment.CenterStart).padding(start = 8.dp)
                        else if (small) Modifier else Modifier.align(Alignment.Center).padding(bottom = 18.dp)
                    MetroAppIcon(app, if (small) 34.dp else 40.dp, ink, metroColor(rgb), iconPosition)
                    if (!small) {
                        MetroText(name, 16, ink, Modifier.align(AbsoluteAlignment.BottomLeft)
                            .absolutePadding(left = 14.dp, right = if (showButtons) 48.dp else 12.dp, bottom = 12.dp), lines = 2)
                    }
                } else if (reading != null) {
                    MetroReadingContent(if (small) reading.copy(value = null, supporting = null, compactValue = null) else reading,
                        ink, small, editingCorners = showButtons)
                }
            }
        }, panel = {
            if (panel != null) CompositionLocalProvider(LocalMetroPanelInteractive provides (mode != null)) {
                MetroUnfold(tile, name, panel, content, ink, metroColor(rgb), context, onClose,
                    { onLaunch(source.window()?.takeIf { metroMotionEnabled(motion()) }) }, onMove, onShortcut, onPermission)
            }
        })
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
