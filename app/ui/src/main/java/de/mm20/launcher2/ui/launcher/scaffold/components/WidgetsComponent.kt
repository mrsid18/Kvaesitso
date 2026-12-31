package de.mm20.launcher2.ui.launcher.scaffold.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.mm20.launcher2.preferences.WidgetScreenTarget
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.pages.IconBarHeight
import de.mm20.launcher2.ui.launcher.pages.PageFontFamily
import de.mm20.launcher2.ui.launcher.pages.PageLook
import de.mm20.launcher2.ui.launcher.pages.PageTheme
import de.mm20.launcher2.ui.launcher.pages.PageTone
import de.mm20.launcher2.ui.launcher.pages.search.SearchPage
import de.mm20.launcher2.ui.launcher.pages.search.SearchPrefix
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.widgets.WidgetColumn
import de.mm20.launcher2.ui.launcher.widgets.notes.LocalOnAsk
import de.mm20.launcher2.ui.launcher.widgets.people.LocalPagePresses
import de.mm20.launcher2.ui.launcher.widgets.people.LocalSearchContacts
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

internal class WidgetsComponent(
    private val target: WidgetScreenTarget,
    private val look: PageLook?,
) : ScaffoldComponent() {

    companion object {
        /**
         * Cache for widget component instances.
         * Components are created lazily only when needed.
         */
        private val componentCache = mutableMapOf<Pair<WidgetScreenTarget, PageLook?>, WidgetsComponent>()

        /**
         * Get or create a WidgetsComponent for the given target and look.
         * This ensures we reuse the same instance for each of them.
         */
        fun forTarget(target: WidgetScreenTarget, look: PageLook?): WidgetsComponent {
            return componentCache.getOrPut(target to look) {
                WidgetsComponent(target, look)
            }
        }
    }

    override val drawBackground = look == null
    override val showSearchBar = look == null
    override val reservesSearchBar = look == null
    override val darkSystemBarIcons: Boolean? get() = look?.let { !it.tone.isDark }
    override val backdrop: Modifier? get() = look?.backdrop

    private val scrollState = ScrollState(0)

    override val isAtTop: State<Boolean?> = derivedStateOf {
        !scrollState.canScrollBackward
    }

    override val isAtBottom: State<Boolean?> = derivedStateOf {
        !scrollState.canScrollForward
    }

    // In note widget
    override val hasIme: Boolean = true

    /** The user is away to choose the vault, and comes back to this page. */
    private var asking = false
    override val survivesPause: Boolean get() = asking

    @Composable
    override fun Component(
        modifier: Modifier,
        insets: PaddingValues,
        state: LauncherScaffoldState
    ) {
        val tone = look?.tone
        if (tone == null) Page(modifier, insets, state, null)
        else PageTheme(tone) { Page(modifier, insets, state, tone) }
    }

    @Composable
    private fun Page(
        modifier: Modifier,
        insets: PaddingValues,
        state: LauncherScaffoldState,
        tone: PageTone?,
    ) {
        var editMode by rememberSaveable { mutableStateOf(false) }

        val scope = rememberCoroutineScope()
        val topPadding by animateDpAsState(if (editMode) 64.dp else 0.dp)

        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            if (asking) scope.launch {
                delay(500) // the scaffold asks whether to stay after this
                asking = false
            }
        }

        val scrollConnection = remember(state) {
            object: NestedScrollConnection {
                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    val delta = consumed.y
                    if (!editMode) {
                        state.onComponentScroll(-delta)
                    }
                    return super.onPostScroll(consumed, available, source)
                }
            }
        }

        // For widgets that close something when the rest of the page is pressed
        val presses = remember { MutableSharedFlow<Offset>(extraBufferCapacity = 1) }
        val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
        val observed = modifier
            .onGloballyPositioned { coordinates.value = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    coordinates.value?.let { presses.tryEmit(it.localToRoot(down.position)) }
                }
            }

        val content = if (tone == null) {
            observed
                .nestedScroll(scrollConnection)
                .verticalScroll(scrollState)
                .padding(horizontal = 8.dp)
                .padding(top = topPadding)
                .padding(insets)
        } else {
            // Nothing is drawn behind the system bars and the row below, so the widgets stay clear of them
            observed
                .padding(insets)
                .padding(top = topPadding, bottom = if (editMode) 0.dp else IconBarHeight)
                .nestedScroll(scrollConnection)
                .verticalScroll(scrollState)
                // With the 16 dp inside the widgets, the same edge as on the other pages
                .padding(horizontal = 12.dp)
        }
        Column(
            modifier = content,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CompositionLocalProvider(
                LocalOnAsk provides { asking = true },
                LocalPagePresses provides presses,
                LocalSearchContacts provides {
                    SearchPage.startWith = SearchPrefix.Contact
                    scope.launch { state.onSearchBarTap() }
                },
            ) {
                WidgetColumn(
                    modifier = Modifier.widthIn(max = 900.dp).fillMaxHeight(),
                    editMode = editMode,
                    onEditModeChange = {
                        scope.launch { state.lock(hideSearchBar = true) }
                        editMode = it
                    },
                    parentId = target.id.toString(),
                )
            }
        }
        if (tone != null && !editMode) Box(
            modifier.padding(insets),
            contentAlignment = Alignment.BottomStart,
        ) {
            Box(
                Modifier
                    .height(IconBarHeight)
                    .clickable(role = Role.Button) { scope.launch { state.navigateBack() } }
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicText(
                    stringResource(R.string.minimal_home),
                    style = TextStyle(fontFamily = PageFontFamily, fontSize = 17.sp, fontWeight = FontWeight.W500, color = tone.ink),
                )
            }
        }
        if (editMode) {
            BackHandler {
                editMode = false
                scope.launch { state.unlock() }
            }
        }
        AnimatedVisibility(
            editMode,
            modifier = Modifier.zIndex(10f),
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        ) {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.menu_edit_widgets)) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            editMode = false
                            scope.launch { state.unlock() }
                        }
                    ) {
                        Icon(painterResource(R.drawable.arrow_back_24px), stringResource(R.string.action_done))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (tone == null) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent
                )
            )
        }
    }

    override suspend fun onDismiss(state: LauncherScaffoldState) {
        super.onDismiss(state)
        scrollState.scrollTo(0)
    }
}
