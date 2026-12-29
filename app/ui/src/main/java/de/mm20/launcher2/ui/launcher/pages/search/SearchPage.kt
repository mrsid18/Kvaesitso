@file:OptIn(ExperimentalLayoutApi::class)

package de.mm20.launcher2.ui.launcher.pages.search

import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.ktx.getApplicationInfoOrNull
import de.mm20.launcher2.preferences.search.ContactSearchSettings
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.Website
import de.mm20.launcher2.searchactions.actions.PrivateSpaceLockAction
import de.mm20.launcher2.searchactions.actions.WebsearchAction
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.DismissableBottomSheet
import de.mm20.launcher2.ui.component.SearchActionIcon
import de.mm20.launcher2.ui.launcher.isLocking
import de.mm20.launcher2.ui.launcher.pages.LaunchUsage
import de.mm20.launcher2.ui.launcher.pages.PageFontFamily
import de.mm20.launcher2.ui.launcher.pages.PageLauncher
import de.mm20.launcher2.ui.launcher.pages.PageLook
import de.mm20.launcher2.ui.launcher.pages.PageMotion
import de.mm20.launcher2.ui.launcher.pages.PageTone
import de.mm20.launcher2.ui.launcher.pages.apps.AppEntry
import de.mm20.launcher2.ui.launcher.pages.apps.AppHold
import de.mm20.launcher2.ui.launcher.pages.apps.HiddenRow
import de.mm20.launcher2.ui.launcher.pages.apps.HoldArea
import de.mm20.launcher2.ui.launcher.pages.apps.appHold
import de.mm20.launcher2.ui.launcher.pages.apps.rememberAppHold
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.search.RankedResult
import de.mm20.launcher2.ui.launcher.search.SearchCategory
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.common.list.ListItem
import de.mm20.launcher2.ui.settings.SettingsActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.koinInject
import java.util.concurrent.atomic.AtomicLong

private val SidePadding = 28.dp
private const val MaxMatches = 8

/** Typed matches and people go in one column, so they stay short; favourites wrap and may be more. */
private const val MaxListed = 8

/** Rows under "All results", weak matches included. */
private const val MaxExpanded = 50

/** Stands in for the name while the translated note is formatted, to find where the name lands. */
private const val NameMark = "@@name@@"

/** Results this long after the last keystroke or result change count as belonging to the query. */
private const val SettleMs = 150L

/** Actions like web search arrive before apps do, so they have to wait longer to win. */
private const val ActionSettleMs = 500L

/** Enter gives up when there are still no results to act on after this long. */
private const val EnterTimeoutMs = 2000L

/**
 * Search with one big text field, on top of Kvaesitso's search. Everything sits above the keyboard.
 * Enter opens the best match; "All results" lists more of what was found, in the same place.
 */
internal class SearchPage(private val look: PageLook, private val openKeyboard: Boolean) : ScaffoldComponent() {
    override val drawBackground = false
    override val showSearchBar = false
    override val hasIme = true
    override val isAtTop: MutableState<Boolean?> = mutableStateOf(true)
    override val isAtBottom: MutableState<Boolean?> = mutableStateOf(true)
    override var isSticky by mutableStateOf(false)

    override val darkSystemBarIcons: Boolean?
        get() = !look.tone.isDark

    private val launcher = PageLauncher()

    /** "All results" was asked for. */
    private var expanded by mutableStateOf(false)

    // Not remembered in the composition, which would restore the old query when opened again
    private val fieldState = TextFieldState()

    /** Focus the field (true) or drop focus (false). */
    private var wantFocus = false
    private var focusTick by mutableIntStateOf(0)

    companion object {
        /** Set right before opening search to look for one kind of thing only. */
        var startWith: SearchPrefix? = null

        /** Set right before opening search to look for this text. */
        var startText: String? = null
    }

    override fun onPreActivate(state: LauncherScaffoldState) {
        val prefix = startWith
        startWith = null
        val text = startText
        startText = null
        if (text != null) fieldState.setTextAndPlaceCursorAtEnd(text)
        else if (prefix != null) fieldState.setTextAndPlaceCursorAtEnd("${prefix.letter} ")
        else if (!openKeyboard) return
        wantFocus = true
        focusTick++
    }

    override fun onPreDismiss(state: LauncherScaffoldState) {
        wantFocus = false
        focusTick++
    }

    override suspend fun onDismiss(state: LauncherScaffoldState) {
        super.onDismiss(state)
        expanded = false
        fieldState.clearText()
    }

    override val backdrop: Modifier get() = look.backdrop

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        val searchVM = viewModel<SearchVM>()
        val tone = look.tone
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val back = LocalOnBackPressedDispatcherOwner.current
        val keyboard = LocalSoftwareKeyboardController.current
        val focusManager = LocalFocusManager.current
        val focusRequester = remember { FocusRequester() }
        val scroll = rememberScrollState()
        val clipboard = LocalClipboardManager.current
        val favoritesService: FavoritesService = koinInject()
        val searchableRepository: SavableSearchableRepository = koinInject()
        val contactSettings: ContactSearchSettings = koinInject()
        val callOnTap by remember(contactSettings) { contactSettings.callOnTap }
            .collectAsStateWithLifecycle(false)

        SideEffect(isActive) {
            if (!isActive) {
                searchVM.reset()
            }
        }
        // Coming back from an app means going home, not back to the old search. After a lock it stays.
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            if (isActive && !context.isLocking()) scope.launch { state.reset() }
        }
        SideEffect(searchVM.isSearchEmpty.value) { isSticky = !searchVM.isSearchEmpty.value }

        // The field's own state is the source of truth; the engine just follows it.
        val lastChange = remember { AtomicLong(0) }
        LaunchedEffect(fieldState) {
            snapshotFlow { fieldState.text.toString() }.collect {
                lastChange.set(SystemClock.uptimeMillis())
                val (prefix, query) = splitPrefix(it)
                // An empty query makes the engine drop its filters
                searchVM.searchOnly(query, if (query.isEmpty()) null else prefix?.category)
            }
        }
        // The engine also forgets the query after a while in the background, while the text stays
        LaunchedEffect(searchVM) {
            snapshotFlow { isActive && searchVM.isSearchEmpty.value }.collect { forgotten ->
                if (!forgotten) return@collect
                val (prefix, query) = splitPrefix(fieldState.text.toString())
                if (query.isNotBlank()) searchVM.searchOnly(query, prefix?.category)
            }
        }
        // Results arrive asynchronously, so remember when they last changed.
        DisposableEffect(searchVM) {
            val lists = listOf<Any>(
                searchVM.rankedResults, searchVM.calculatorResults, searchVM.unitConverterResults,
                searchVM.searchActionResults,
            )
            val handle = Snapshot.registerApplyObserver { changed, _ ->
                if (changed.any { c -> lists.any { it === c } }) lastChange.set(SystemClock.uptimeMillis())
            }
            onDispose { handle.dispose() }
        }

        LaunchedEffect(focusTick) {
            if (focusTick == 0) return@LaunchedEffect
            if (wantFocus) {
                var tries = 0
                while (!runCatching { focusRequester.requestFocus() }.getOrDefault(false) && ++tries < 3) {
                    withFrameNanos { } // not attached yet
                }
                keyboard?.show()
            } else {
                focusManager.clearFocus()
                keyboard?.hide()
            }
        }

        // The longer list needs the room of the keyboard. Either list starts at the best match.
        LaunchedEffect(expanded, isActive) {
            if (expanded) {
                focusManager.clearFocus()
                keyboard?.hide()
            }
            scroll.scrollTo(0)
        }
        LaunchedEffect(scroll) {
            snapshotFlow { scroll.value to scroll.maxValue }.collect { (value, max) ->
                isAtBottom.value = value == 0 // reversed: 0 is the bottom
                isAtTop.value = value >= max
            }
        }
        BackHandler(enabled = expanded && isActive) { expanded = false }

        val typedText = fieldState.text.toString()
        val hold = rememberAppHold(launcher, isActive)
        BackHandler(enabled = hold.active && isActive) { hold.close() }
        // Whatever the menu was for is gone when these change
        LaunchedEffect(typedText, expanded, isActive) { hold.close() }
        LaunchedEffect(typedText) { expanded = false }
        // What a long press on anything but an app opens: its card, with what can be done with it
        var details by remember { mutableStateOf<SavableSearchable?>(null) }
        LaunchedEffect(typedText, isActive) { details = null }
        val (prefix, query) = splitPrefix(typedText)
        val favorites by produceState<List<SavableSearchable>>(emptyList(), isActive) {
            favoritesService.getFavorites(includeTypes = listOf("app"), limit = MaxMatches)
                .collect { value = it }
        }

        // The people reached most with this prefix, until a name is typed
        val people by produceState<List<SavableSearchable>>(emptyList(), isActive, prefix) {
            value = emptyList()
            if (!isActive || prefix?.category != SearchCategory.Contacts) return@produceState
            // Some may be hidden or deleted by now
            val keys = LaunchUsage.mostUsed(context, prefix, MaxMatches * 2)
            if (keys.isEmpty()) return@produceState
            searchableRepository.getByKeys(keys)
                .combine(searchableRepository.getKeys(maxVisibility = VisibilityLevel.Hidden)) { found, hidden ->
                    found.filter { it.key !in hidden }.sortedBy { keys.indexOf(it.key) }.take(MaxMatches)
                }
                .collect { value = it }
        }

        // What was found, best first
        val candidates by remember(searchVM) {
            derivedStateOf {
                // Filtered here too: until the engine catches up, its results are for the last query
                val (only, term) = splitPrefix(fieldState.text.toString())
                if (term.isBlank()) emptyList()
                else searchVM.rankedResults.value.results.filter { only == null || only.accepts(it.item) }
            }
        }
        val rankedQuery = searchVM.rankedResults.value.query
        val bestRanked = bestOf(candidates.map { it.ranked })
        val bestResult = candidates.find { it.ranked === bestRanked }
        val best = bestResult?.let(::Match)
        // Weak matches are only in "All results"
        val strong = strongOf(candidates.map { it.ranked }).toSet()
        val matches = candidates.filter { it.ranked in strong }
        val actions = searchVM.searchActionResults
        val enterAction = actions.firstOrNull { it !is PrivateSpaceLockAction }
        // "e" and "pi" are constants, but more likely the start of a name
        // and "555-1234" is no subtraction if it is someone's number
        val isNumberOfBest = (best?.item as? Contact)?.let { contact ->
            matchesPhoneNumber(query, contact.phoneNumbers.map { it.number })
        } == true
        val result = if (prefix != null || isPlainNumber(query) || isNumberOfBest || query.none { it.isDigit() }) null
        else searchVM.calculatorResults.firstOrNull()?.let {
            ResultLine("= ${it.formattedString}", it.solution.toString())
        } ?: searchVM.unitConverterResults.firstOrNull()?.values?.firstOrNull()?.let {
            ResultLine("= ${it.formattedValue} ${it.symbol}", "${it.value} ${it.symbol}")
        }
        val launchOnEnter by searchVM.launchOnEnter.collectAsStateWithLifecycle()
        // Nothing is ranked before the first results, which isn't the same as no matches
        val note = if (rankedQuery.isEmpty() && query.isNotBlank()) SearchNote.Silent else searchNote(
            query, best?.label, enterAction?.label, enterAction is WebsearchAction,
            result?.display, launchOnEnter,
        )

        // The note names the best match, unless it says something else. Then it's in the list.
        val named = bestResult.takeIf { note is SearchNote.Opens }
        // Favourites are for browsing and wrap; everything else is a column above the field
        val listed = query.isNotBlank() || prefix != null
        val limit = if (listed) MaxListed else MaxMatches
        val others = if (query.isBlank()) {
            (if (prefix == null) favorites else people.filter { prefix.accepts(it) })
                .take(limit).map { Match(it, null, false) }
        }
        else (if (expanded) candidates else matches).filter { it !== named }
            .take(if (expanded) MaxExpanded else limit).map(::Match)
        // Found by meaning. Never the best match, so it can arrive late without changing what Enter does.
        val related = rememberRelated(typedText, isActive, others.map { it.item } + listOfNotNull(best?.item))
        val hasMore = query.isNotBlank() && prefix?.isDirect != true && (
                // "All results" also has the weak matches left out here
                matches.size < candidates.size || matches.size - (if (named != null) 1 else 0) > limit)

        val missingContacts by searchVM.missingContactsPermission.collectAsStateWithLifecycle(false)
        val missingCalendar by searchVM.missingCalendarPermission.collectAsStateWithLifecycle(false)
        val missingFiles by searchVM.missingFilesPermission.collectAsStateWithLifecycle(false)
        // A missing permission may be why nothing matches. Waited for, as some sources take longer.
        val nothing = prefix == null && query.isNotBlank() && rankedQuery == query.trim() &&
                candidates.isEmpty() && result == null
        val stillNothing by produceState(false, typedText, nothing) {
            value = false
            if (nothing) {
                delay(ActionSettleMs)
                value = true
            }
        }
        // One letter isn't enough for any of these to search
        fun asksFor(category: SearchCategory) =
            if (prefix != null) prefix.category == category
            else nothing && stillNothing && query.trim().length >= 2
        val permission = when {
            missingContacts && asksFor(SearchCategory.Contacts) -> MissingPermission(
                R.string.missing_permission_contact_search,
                searchVM::requestContactsPermission, searchVM::disableContactsSearch,
            )
            missingCalendar && asksFor(SearchCategory.Calendar) -> MissingPermission(
                R.string.missing_permission_calendar_search,
                searchVM::requestCalendarPermission, searchVM::disableCalendarSearch,
            )
            missingFiles && asksFor(SearchCategory.Files) -> MissingPermission(
                R.string.missing_permission_files_search,
                searchVM::requestFilesPermission, searchVM::disableFilesSearch,
            )
            else -> null
        }

        // With several numbers, the dialer shows which one it is
        val callFirst = { contact: Contact ->
            launcher.call(
                context, contact, contact.phoneNumbers.first().number,
                direct = callOnTap && contact.phoneNumbers.size == 1,
            )
        }
        val open = { item: SavableSearchable, bounds: IntRect? ->
            when {
                item !is Contact -> launcher.launch(context, item, bounds)
                prefix == SearchPrefix.Phone -> callFirst(item)
                prefix == SearchPrefix.Message -> launcher.message(context, item, item.phoneNumbers.first().number)
                prefix == SearchPrefix.WhatsApp -> launcher.whatsApp(context, item, item.phoneNumbers.first().number)
                else -> launcher.launch(context, item, bounds)
            }
        }
        // Called once a match is open. Without a typed name there is nothing to learn.
        val learn = { item: SavableSearchable ->
            val (typedPrefix, term) = splitPrefix(fieldState.text.toString())
            searchVM.recordChoice(typedPrefix?.category, term, item)
        }
        val latestOpen by rememberUpdatedState(open)
        val latestBest by rememberUpdatedState(best)
        // From the same composition as the best match, so the two belong together
        val latestRankedQuery by rememberUpdatedState(rankedQuery)
        val latestAction by rememberUpdatedState(enterAction)
        val latestResult by rememberUpdatedState(result)
        val latestLaunchOnEnter by rememberUpdatedState(launchOnEnter)
        val onEnter: () -> Unit = {
            val typed = fieldState.text.toString()
            val (typedPrefix, term) = splitPrefix(typed)
            keyboard?.hide()
            if (typedPrefix?.isDirect == true) {
                if (term.isNotBlank()) {
                    if (typedPrefix == SearchPrefix.Maps) launcher.openMaps(context, term.trim())
                    else WebsearchAction("", term.trim(), searchVM.webWithSift.value).start(context)
                }
            } else scope.launch {
                // Only results for what was typed count. The exact name and what was chosen before are
                // right, even if more results are on their way. Otherwise, wait until they settle.
                val wanted = term.trim()
                withTimeoutOrNull(EnterTimeoutMs) {
                    while (true) {
                        if (latestRankedQuery == wanted) {
                            if (latestBest?.isChosen == true || latestBest?.label.equals(wanted, ignoreCase = true)) break
                            val settle = if (latestBest != null) SettleMs else ActionSettleMs
                            if (SystemClock.uptimeMillis() - lastChange.get() >= settle) break
                        }
                        delay(16)
                    }
                } ?: return@launch
                if (fieldState.text.toString() != typed) return@launch
                when (enterTarget(term, latestBest != null, latestAction != null, latestResult != null, latestLaunchOnEnter)) {
                    EnterTarget.Match -> latestBest!!.item.let { if (latestOpen(it, null)) learn(it) }
                    EnterTarget.Action -> latestAction!!.start(context)
                    EnterTarget.None -> {}
                }
            }
        }

        val size = fieldTextSizeSp(
            typedText.length,
            if (typedText.isEmpty()) 4 else ghostFor(query, best?.label).length,
        )
        val ghost = if (typedText.isEmpty()) stringResource(R.string.minimal_search_type)
        else ghostFor(query, best?.label)

        Column(
            modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.systemBars.union(WindowInsets.displayCutout).union(WindowInsets.ime)
                )
                .padding(horizontal = SidePadding),
        ) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                // The buttons pad their glyphs by 12dp; moved out so the glyphs line up with the side padding
                IconButton(
                    onClick = {
                        // Opened as the assistant, this is the home page and there is nothing behind it
                        if (state.currentGesture == null) back?.onBackPressedDispatcher?.onBackPressed()
                        else scope.launch { state.navigateBack() }
                    },
                    modifier = Modifier.offset(x = (-12).dp),
                ) {
                    Icon(
                        painterResource(R.drawable.arrow_back_24px),
                        stringResource(R.string.minimal_search_close),
                        tint = tone.muted,
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = {
                        context.startActivity(
                            Intent(context, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    modifier = Modifier.offset(x = 12.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.settings_24px),
                        stringResource(R.string.minimal_search_settings),
                        tint = tone.muted,
                    )
                }
            }

            HoldArea(hold, tone, Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
                Column(
                    Modifier.verticalScroll(scroll, enabled = !state.isDragged, reverseScrolling = true)
                ) {
                    // Above the matches, so that arriving late it doesn't move them
                    RelatedRows(related, tone) { app ->
                        MatchText(Match(app, null, false), tone, hold) { bounds -> open(app, bounds) }
                    }
                    if (others.isNotEmpty()) {
                        // Best nearest the field, so the list reads bottom-up.
                        val shown = others.asReversed()
                        val row: @Composable (Match) -> Unit = { match ->
                            val contact = match.item as? Contact
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MatchText(
                                    match, tone, hold, Modifier.weight(1f, fill = false),
                                    onLongClick = { details = match.item },
                                ) { bounds ->
                                    if (open(match.item, bounds)) learn(match.item)
                                }
                                if (contact != null && contact.phoneNumbers.isNotEmpty() &&
                                    prefix != SearchPrefix.Message && prefix != SearchPrefix.WhatsApp
                                ) {
                                    val description = stringResource(R.string.minimal_search_call, match.label)
                                    IconButton(onClick = { if (callFirst(contact)) learn(contact) }) {
                                        Icon(painterResource(R.drawable.call_24px), description, tint = tone.ink)
                                    }
                                }
                            }
                        }
                        if (listed) Column(Modifier.fillMaxWidth()) { shown.forEach { row(it) } }
                        else FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                        ) { shown.forEach { row(it) } }
                    }
                    if (permission != null) PermissionNote(permission, tone)
                }
            }

            val fieldLabel = stringResource(R.string.minimal_search_field)
            val fieldStyle = TextStyle(
                fontFamily = PageFontFamily,
                fontSize = size.sp,
                fontWeight = FontWeight.W700,
                color = tone.ink,
                letterSpacing = (-0.035).em,
                // The field clips to its lines, and the font's own are too short for a bold "g"
                lineHeight = 1.4.em,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            )
            BasicTextField(
                state = fieldState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .focusRequester(focusRequester)
                    .onFocusChanged { if (it.isFocused) expanded = false }
                    .semantics { contentDescription = fieldLabel },
                textStyle = fieldStyle,
                cursorBrush = SolidColor(tone.ink),
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Go,
                ),
                onKeyboardAction = KeyboardActionHandler { onEnter() },
                // The ghost is a separate text behind the field. As an output transformation, the
                // keyboard takes it for typed text and drops letters.
                decorator = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = Color.Transparent)) { append(typedText) }
                                withStyle(SpanStyle(color = tone.muted, fontWeight = FontWeight.W200)) { append(ghost) }
                            },
                            modifier = Modifier.clearAndSetSemantics { },
                            style = fieldStyle,
                            maxLines = 1,
                            softWrap = false,
                        )
                        field()
                    }
                },
            )

            val direct = prefix?.isDirect == true && query.isNotBlank()
            val noteText: AnnotatedString = if (direct) AnnotatedString(stringResource(
                if (prefix == SearchPrefix.Maps) R.string.minimal_search_maps else R.string.minimal_search_web
            )) else when (note) {
                SearchNote.Hint -> AnnotatedString(prefix?.let { stringResource(it.label) }.orEmpty())
                SearchNote.NoMatches -> AnnotatedString(stringResource(R.string.minimal_search_no_matches))
                SearchNote.NoMatchesWeb -> AnnotatedString(stringResource(R.string.minimal_search_no_matches_web))
                SearchNote.Silent -> AnnotatedString("")
                is SearchNote.Opens -> {
                    // The translation decides where the name goes, so format with a mark and look for it
                    val formatted = stringResource(
                        when (prefix) {
                            SearchPrefix.Phone -> R.string.minimal_search_calls
                            SearchPrefix.Message -> R.string.minimal_search_messages
                            SearchPrefix.WhatsApp -> R.string.minimal_search_opens_whatsapp
                            else -> R.string.minimal_search_opens
                        },
                        NameMark,
                    )
                    val at = formatted.indexOf(NameMark)
                    if (at < 0) AnnotatedString(formatted) else buildAnnotatedString {
                        append(formatted.substring(0, at))
                        withStyle(SpanStyle(color = tone.ink, fontWeight = FontWeight.W600)) { append(note.name) }
                        append(formatted.substring(at + NameMark.length).replace(NameMark, note.name))
                    }
                }
                is SearchNote.NoMatchesAction -> AnnotatedString(
                    stringResource(R.string.minimal_search_no_matches_action, note.label)
                )
                is SearchNote.Result -> AnnotatedString(note.text)
            }
            val isResult = note is SearchNote.Result && !direct
            val copyLabel = stringResource(R.string.minimal_search_copy)
            val bestApp = best?.rememberEntry()
            val bestItem = best?.item
            val moreLabel = stringResource(R.string.action_more_actions)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .weight(1f)
                        .then(
                            if (direct) Modifier.clickable(role = Role.Button, onClick = onEnter)
                            else when (note) {
                                is SearchNote.Result -> Modifier.clickable(onClickLabel = copyLabel) {
                                    clipboard.setText(AnnotatedString(result!!.copyText))
                                }
                                is SearchNote.Opens ->
                                    if (bestApp != null) Modifier.appHold(bestApp, hold, null, onPress = {}) { onEnter() }
                                    else Modifier.combinedClickable(
                                        role = Role.Button,
                                        onLongClickLabel = moreLabel,
                                        onLongClick = { details = bestItem },
                                        onClick = onEnter,
                                    )
                                else -> Modifier
                            }
                        )
                        .heightIn(min = if (isResult) 48.dp else 0.dp)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = noteText,
                        color = tone.muted,
                        style = searchStyle(18.sp, FontWeight.W400).copy(lineHeight = 26.sp),
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isResult) Icon(
                        painterResource(R.drawable.content_copy_24px),
                        null,
                        Modifier.padding(start = 8.dp).size(20.dp),
                        tint = tone.muted,
                    )
                }
                // After the note, not between the matches and the field
                if (expanded || hasMore) TextButton(
                    stringResource(
                        if (expanded) R.string.minimal_search_fewer_results
                        else R.string.minimal_search_all_results
                    ),
                    tone,
                    Modifier.padding(start = 8.dp),
                ) { expanded = !expanded }
            }

            val bestContact = best?.item as? Contact
            val numbers = bestContact?.phoneNumbers.orEmpty()
            val hasWhatsApp = remember(isActive) {
                context.packageManager.getApplicationInfoOrNull("com.whatsapp") != null
            }
            // Prefixes while nothing is typed, actions after. Always as high, so the field stays put.
            val rowScroll = key(typedText.isEmpty()) { rememberScrollState() }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 16.dp)
                    .height(48.dp)
                    .horizontalScroll(rowScroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (typedText.isEmpty()) {
                    SearchPrefix.entries.filter { it != SearchPrefix.WhatsApp || hasWhatsApp }.forEach {
                        ActionChip(stringResource(it.label), tone, {
                            Icon(painterResource(it.icon), null, Modifier.size(20.dp), tint = tone.ink)
                        }, hint = it.letter.toString()) {
                            fieldState.setTextAndPlaceCursorAtEnd("${it.letter} ")
                            wantFocus = true
                            focusTick++
                        }
                    }
                } else {
                    val (short, long) = when (prefix) {
                        SearchPrefix.Message -> R.string.search_action_message to R.string.minimal_search_message
                        SearchPrefix.WhatsApp -> R.string.minimal_search_prefix_whatsapp to R.string.minimal_search_whatsapp
                        else -> R.string.search_action_call to R.string.minimal_search_call
                    }
                    numbers.forEach { (number) ->
                        val label = if (numbers.size == 1) stringResource(short) else stringResource(long, number)
                        val icon = when (prefix) {
                            SearchPrefix.Message -> R.drawable.sms_24px
                            // No WhatsApp glyph here; it opens another app
                            SearchPrefix.WhatsApp -> R.drawable.open_in_new_24px
                            else -> R.drawable.call_24px
                        }
                        ActionChip(label, tone, {
                            Icon(painterResource(icon), null, Modifier.size(20.dp), tint = tone.ink)
                        }) {
                            val opened = when (prefix) {
                                SearchPrefix.Message -> launcher.message(context, bestContact!!, number)
                                SearchPrefix.WhatsApp -> launcher.whatsApp(context, bestContact!!, number)
                                else -> launcher.call(context, bestContact!!, number, callOnTap)
                            }
                            if (opened) learn(bestContact!!)
                        }
                    }
                    actions.forEach { action ->
                        ActionChip(action.label, tone, {
                            CompositionLocalProvider(LocalContentColor provides tone.ink) {
                                SearchActionIcon(action, 20.dp)
                            }
                        }) { action.start(context) }
                    }
                }
            }
            HiddenRow(hold, tone)
        }

        DismissableBottomSheet(
            state = details,
            expanded = { it != null },
            onDismissRequest = { details = null },
        ) { item ->
            if (item != null) Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                ListItem(
                    modifier = Modifier.fillMaxWidth(),
                    // As it is now: it may have been renamed from this card
                    item = (candidates.map { it.item } + people).find { it.key == item.key } ?: item,
                    showDetails = true,
                    // The card's own back button, or something it does that ends it
                    onShowDetails = { if (!it) details = null },
                )
            }
        }
    }
}

private val SearchPrefix.category
    get() = when (this) {
        SearchPrefix.Contact, SearchPrefix.Phone, SearchPrefix.Message, SearchPrefix.WhatsApp -> SearchCategory.Contacts
        SearchPrefix.File -> SearchCategory.Files
        SearchPrefix.Event -> SearchCategory.Calendar
        // These show no matches; the calculator is the cheapest thing to search
        SearchPrefix.Web, SearchPrefix.Maps -> SearchCategory.Calculator
    }

private val SearchPrefix.label
    get() = when (this) {
        SearchPrefix.Contact -> R.string.minimal_search_prefix_contact
        SearchPrefix.Phone -> R.string.minimal_search_prefix_phone
        SearchPrefix.Message -> R.string.minimal_search_prefix_message
        SearchPrefix.WhatsApp -> R.string.minimal_search_prefix_whatsapp
        SearchPrefix.File -> R.string.minimal_search_prefix_file
        SearchPrefix.Event -> R.string.minimal_search_prefix_event
        SearchPrefix.Web -> R.string.minimal_search_prefix_web
        SearchPrefix.Maps -> R.string.minimal_search_prefix_maps
    }

private val SearchPrefix.icon
    get() = when (this) {
        SearchPrefix.Contact -> R.drawable.person_24px
        SearchPrefix.Phone -> R.drawable.call_24px
        SearchPrefix.Message -> R.drawable.sms_24px
        SearchPrefix.WhatsApp -> R.drawable.open_in_new_24px
        SearchPrefix.File -> R.drawable.description_24px
        SearchPrefix.Event -> R.drawable.event_24px
        SearchPrefix.Web -> R.drawable.language_24px
        SearchPrefix.Maps -> R.drawable.location_on_24px
    }

private fun SearchPrefix.accepts(item: SavableSearchable) = when (this) {
    SearchPrefix.Contact -> item is Contact
    SearchPrefix.Phone, SearchPrefix.Message, SearchPrefix.WhatsApp ->
        item is Contact && item.phoneNumbers.isNotEmpty()
    SearchPrefix.File -> item is File
    SearchPrefix.Event -> item is CalendarEvent
    SearchPrefix.Web, SearchPrefix.Maps -> false
}

private class Match(
    val item: SavableSearchable,
    val kind: Int?,
    val work: Boolean,
    val isChosen: Boolean = false,
) {
    constructor(result: RankedResult) :
            this(result.item, kindOf(result.item), result.isWork, result.ranked.isChosen)

    val label: String = item.labelOverride ?: item.label

    /** For the hold menu, which only apps have. */
    @Composable
    fun rememberEntry(): AppEntry? = remember(item, label, work) {
        (item as? Application)?.let { AppEntry(it, label, work, label) }
    }
}

/** The word for what [item] is; apps need none. */
private fun kindOf(item: SavableSearchable): Int? = when (item) {
    is Application -> null
    is Contact -> R.string.minimal_search_kind_contact
    is CalendarEvent -> R.string.minimal_search_kind_event
    is File -> R.string.minimal_search_kind_file
    is Website -> R.string.minimal_search_kind_website
    else -> R.string.minimal_search_kind_shortcut
}

private fun kindIcon(kind: Int) = when (kind) {
    R.string.minimal_search_kind_contact -> R.drawable.person_24px
    R.string.minimal_search_kind_event -> R.drawable.event_24px
    R.string.minimal_search_kind_file -> R.drawable.description_24px
    R.string.minimal_search_kind_website -> R.drawable.language_24px
    else -> R.drawable.bolt_24px // app shortcuts
}

private class ResultLine(val display: String, val copyText: String)

/** A kind of thing that can't be searched without a permission. */
private class MissingPermission(
    @StringRes val message: Int,
    val grant: (AppCompatActivity) -> Unit,
    val turnOff: () -> Unit,
)

@Composable
private fun PermissionNote(permission: MissingPermission, tone: PageTone) {
    val context = LocalContext.current
    Text(
        stringResource(permission.message),
        color = tone.muted,
        style = searchStyle(16.sp, FontWeight.W400),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        TextButton(stringResource(R.string.grant_permission), tone, Modifier.widthIn(min = 48.dp)) {
            permission.grant(context as AppCompatActivity)
        }
        TextButton(stringResource(R.string.turn_off), tone, Modifier.widthIn(min = 48.dp), permission.turnOff)
    }
}

internal fun searchStyle(size: TextUnit, weight: FontWeight) = TextStyle(
    fontFamily = PageFontFamily,
    fontSize = size,
    fontWeight = weight,
)

@Composable
private fun TextButton(
    text: String,
    tone: PageTone,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, color = tone.muted, style = searchStyle(16.sp, FontWeight.W400))
    }
}

/** [hint] is shown muted after the label and not read aloud. */
@Composable
private fun ActionChip(
    label: String,
    tone: PageTone,
    icon: @Composable () -> Unit,
    hint: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(tone.soft)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(8.dp))
        Text(label, color = tone.ink, maxLines = 1, style = searchStyle(17.sp, FontWeight.W500))
        if (hint != null) Text(
            hint,
            Modifier.padding(start = 8.dp).clearAndSetSemantics { },
            color = tone.muted,
            style = searchStyle(17.sp, FontWeight.W400),
        )
    }
}

@Composable
private fun MatchText(
    match: Match,
    tone: PageTone,
    hold: AppHold,
    modifier: Modifier = Modifier,
    /** Not for apps, which have the hold menu. */
    onLongClick: (() -> Unit)? = null,
    onClick: (IntRect?) -> Unit,
) {
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val suffix = if (match.work) stringResource(R.string.minimal_work_suffix) else null
    val kindDescription = match.kind?.let { stringResource(it) }
    val app = match.rememberEntry()
    val moreLabel = stringResource(R.string.action_more_actions)
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) PageMotion.PressScale else 1f, PageMotion.Snappy, label = "press")
    Row(
        modifier
            .heightIn(min = 48.dp)
            .then(
                if (app != null) Modifier
                    .appHold(app, hold, badge = null, onPress = { pressed = it }, onOpen = onClick)
                    .graphicsLayer {
                        scaleX = press
                        scaleY = press
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        // The menu draws the held app itself
                        alpha = if (hold.entry === app) 0f else 1f
                    }
                else Modifier
                    .onGloballyPositioned { coordinates[0] = it }
                    .combinedClickable(
                        role = Role.Button,
                        onLongClickLabel = moreLabel,
                        onLongClick = onLongClick,
                    ) {
                        onClick(coordinates[0]?.takeIf { it.isAttached }?.boundsInWindow()?.roundToIntRect())
                    }
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            match.label,
            modifier = Modifier.weight(1f, fill = false), // leaves room for the suffix
            color = tone.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = searchStyle(24.sp, FontWeight.W300),
        )
        if (match.kind != null) {
            // An icon says the type at a glance; the word stays for screen readers
            Icon(
                painterResource(kindIcon(match.kind)),
                kindDescription,
                Modifier.padding(start = 8.dp).size(18.dp),
                tint = tone.muted,
            )
        }
        if (suffix != null) {
            Text(
                suffix,
                color = tone.muted,
                maxLines = 1,
                softWrap = false,
                style = searchStyle(15.sp, FontWeight.W400),
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}
