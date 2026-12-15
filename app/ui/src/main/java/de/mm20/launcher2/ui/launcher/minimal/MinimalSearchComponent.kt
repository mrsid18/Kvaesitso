@file:OptIn(ExperimentalLayoutApi::class)

package de.mm20.launcher2.ui.launcher.minimal

import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.text.rememberTextMeasurer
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
import de.mm20.launcher2.preferences.search.ContactSearchSettings
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.File
import de.mm20.launcher2.search.ResultScore
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.isUnspecified
import de.mm20.launcher2.searchactions.actions.PrivateSpaceLockAction
import de.mm20.launcher2.searchactions.actions.WebsearchAction
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.searchable.VisibilityLevel
import de.mm20.launcher2.services.favorites.FavoritesService
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.SearchActionIcon
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.SearchComponent
import de.mm20.launcher2.ui.launcher.search.SearchCategory
import de.mm20.launcher2.ui.launcher.search.SearchColumn
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.settings.SettingsActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.util.concurrent.atomic.AtomicLong

private val SidePadding = 28.dp
private const val MaxMatches = 8

/** Typed matches and people go in one column, so they stay short; favourites wrap and may be more. */
private const val MaxListed = 5

/** Stands in for the name while the translated note is formatted, to find where the name lands. */
private const val NameMark = "@@name@@"

/** Results this long after the last keystroke or result change count as belonging to the query. */
private const val SettleMs = 150L

/** Actions like web search arrive before apps do, so they have to wait longer to win. */
private const val ActionSettleMs = 500L

/**
 * Search with one big text field, on top of Kvaesitso's search. Everything sits above the keyboard.
 * Enter opens the best match; "All results" switches to the classic result list.
 */
internal open class MinimalSearchComponent(private val openKeyboard: Boolean) :
    SearchComponent(openKeyboard = openKeyboard) {
    override val drawBackground = false
    override val showSearchBar = false

    /** The colors of the page. Open so that another layout can dress this search in its own. */
    protected open val searchTone: MinimalTone
        get() = MinimalThemes.tone

    override val darkSystemBarIcons: Boolean?
        get() = !searchTone.isDark

    private val launcher = MinimalLauncher()

    private var showAll by mutableStateOf(false)

    // Not remembered in the composition, which would restore the old query when opened again
    private val fieldState = TextFieldState()

    /** Focus the field (true) or drop focus (false). Our field, not the hidden classic search bar. */
    private var wantFocus = false
    private var focusTick by mutableIntStateOf(0)

    companion object {
        /** Set right before opening search to look for one kind of thing only. */
        var startWith: SearchPrefix? = null
    }

    override fun onPreActivate(state: LauncherScaffoldState) {
        val prefix = startWith
        startWith = null
        if (prefix != null) fieldState.setTextAndPlaceCursorAtEnd("${prefix.letter} ")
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
        showAll = false
        fieldState.clearText()
    }

    override val backdrop: Modifier get() = MinimalThemes.backdrop

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        val searchVM = viewModel<SearchVM>()
        val tone = searchTone
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val keyboard = LocalSoftwareKeyboardController.current
        val focusManager = LocalFocusManager.current
        val focusRequester = remember { FocusRequester() }
        val scroll = rememberScrollState()
        val lazyListState = rememberLazyListState()
        val clipboard = LocalClipboardManager.current
        val favoritesService: FavoritesService = koinInject()
        val searchableRepository: SavableSearchableRepository = koinInject()
        val contactSettings: ContactSearchSettings = koinInject()
        val callOnTap by remember(contactSettings) { contactSettings.callOnTap }
            .collectAsStateWithLifecycle(false)

        SideEffect(isActive) {
            if (!isActive) {
                searchVM.reset()
                lazyListState.requestScrollToItem(0, 0)
            }
        }
        // Coming back from an app means going home, not back to the old search
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            if (isActive) scope.launch { state.reset() }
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
        // Results arrive asynchronously, so remember when they last changed.
        DisposableEffect(searchVM) {
            val lists = listOf<Any>(
                searchVM.appResults, searchVM.workAppResults, searchVM.appShortcutResults,
                searchVM.contactResults, searchVM.calendarResults, searchVM.fileResults,
                searchVM.websiteResults,
                searchVM.calculatorResults, searchVM.unitConverterResults, searchVM.searchActionResults,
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

        LaunchedEffect(showAll) {
            if (showAll) {
                focusManager.clearFocus()
                keyboard?.hide()
                snapshotFlow { lazyListState.canScrollBackward to lazyListState.canScrollForward }
                    .collect { (back, forward) ->
                        isAtTop.value = !back
                        isAtBottom.value = !forward
                    }
            } else {
                snapshotFlow { scroll.value to scroll.maxValue }.collect { (value, max) ->
                    isAtBottom.value = value == 0 // reversed: 0 is the bottom
                    isAtTop.value = value >= max
                }
            }
        }
        BackHandler(enabled = showAll && isActive) { showAll = false }

        val typedText = fieldState.text.toString()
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
            val keys = MinimalUsage.mostUsed(context, prefix, MaxMatches * 2)
            if (keys.isEmpty()) return@produceState
            searchableRepository.getByKeys(keys)
                .combine(searchableRepository.getKeys(maxVisibility = VisibilityLevel.Hidden)) { found, hidden ->
                    found.filter { it.key !in hidden }.sortedBy { keys.indexOf(it.key) }.take(MaxMatches)
                }
                .collect { value = it }
        }

        // Candidates in display priority; the query decides which one is best.
        val candidates by remember(searchVM) {
            derivedStateOf {
                // Filtered here too: until the engine catches up, its results are for the last query
                val only = splitPrefix(fieldState.text.toString()).first
                buildList {
                    searchVM.appResults.forEach { add(Match(it, null, false)) }
                    searchVM.workAppResults.forEach { add(Match(it, null, true)) }
                    searchVM.appShortcutResults.forEach { add(Match(it, R.string.minimal_search_kind_shortcut, false)) }
                    searchVM.contactResults.forEach { add(Match(it, R.string.minimal_search_kind_contact, false)) }
                    searchVM.calendarResults.forEach { add(Match(it, R.string.minimal_search_kind_event, false)) }
                    searchVM.fileResults.forEach { add(Match(it, R.string.minimal_search_kind_file, false)) }
                    searchVM.websiteResults.forEach { add(Match(it, R.string.minimal_search_kind_website, false)) }
                }.filter { only == null || only.accepts(it.item) }
            }
        }
        val scores = candidates.map { m ->
            (m.item.score.takeUnless { it.isUnspecified }
                ?: ResultScore.from(query.trim(), listOf(m.label))).score
        }
        val strong = withoutWeakMatches(query, candidates.map { it.label })
        val matches = strong.map { candidates[it] }
        val bestIndex = if (query.isBlank()) null
        else bestMatchIndex(query, matches.map { it.label }, strong.map { scores[it] })
        val best = bestIndex?.let { matches[it] }
        // Favourites are for browsing and wrap; everything else is a column above the field
        val listed = query.isNotBlank() || prefix != null
        val limit = if (listed) MaxListed else MaxMatches
        val others = if (query.isBlank()) {
            (if (prefix == null) favorites else people.filter { prefix.accepts(it) })
                .take(limit).map { Match(it, null, false) }
        }
        else matches.filterIndexed { i, _ -> i != bestIndex }.take(limit)
        val hasMore = query.isNotBlank() && prefix?.isDirect != true && (
                // "All results" also has the weak matches left out here
                matches.size < candidates.size || matches.size - (if (best != null) 1 else 0) > limit ||
                        searchVM.privateSpaceAppResults.isNotEmpty())

        val actions = searchVM.searchActionResults
        val enterAction = actions.firstOrNull { it !is PrivateSpaceLockAction }
        // "e" and "pi" are constants, but more likely the start of a name
        val result = if (prefix != null || query.none { it.isDigit() }) null
        else searchVM.calculatorResults.firstOrNull()?.let {
            ResultLine("= ${it.formattedString}", it.solution.toString())
        } ?: searchVM.unitConverterResults.firstOrNull()?.values?.firstOrNull()?.let {
            ResultLine("= ${it.formattedValue} ${it.symbol}", "${it.value} ${it.symbol}")
        }
        val launchOnEnter by searchVM.launchOnEnter.collectAsStateWithLifecycle()
        val note = searchNote(
            query, best?.label, enterAction?.label, enterAction is WebsearchAction,
            result?.display, launchOnEnter,
        )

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
        val latestOpen by rememberUpdatedState(open)
        val latestBest by rememberUpdatedState(best)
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
                    else WebsearchAction("", term.trim()).start(context)
                }
            } else scope.launch {
                // A name that starts with what was typed is right, even if more results are on their way.
                // Otherwise, wait until the results belong to what was typed.
                while (latestBest?.label?.startsWith(term.trim(), ignoreCase = true) != true) {
                    val settle = if (latestBest != null) SettleMs else ActionSettleMs
                    val wait = settle - (SystemClock.uptimeMillis() - lastChange.get())
                    if (wait <= 0) break
                    delay(wait.coerceAtMost(16))
                }
                if (fieldState.text.toString() != typed) return@launch
                when (enterTarget(term, latestBest != null, latestAction != null, latestResult != null, latestLaunchOnEnter)) {
                    EnterTarget.Match -> latestOpen(latestBest!!.item, null)
                    EnterTarget.Action -> latestAction!!.start(context)
                    EnterTarget.None -> {}
                }
            }
        }

        if (showAll) {
            Column(
                modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
            ) {
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { showAll = false }
                        .padding(horizontal = SidePadding),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        stringResource(R.string.minimal_search_back),
                        color = tone.ink,
                        style = searchStyle(17.sp, FontWeight.W500),
                    )
                }
                SearchColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    state = lazyListState,
                    userScrollEnabled = !state.isDragged,
                )
            }
            return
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
                    onClick = { scope.launch { state.navigateBack() } },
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

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
                Column(Modifier.verticalScroll(scroll, reverseScrolling = true)) {
                    if (others.isNotEmpty()) {
                        // Best nearest the field, so the list reads bottom-up.
                        val shown = others.asReversed()
                        val row: @Composable (Match) -> Unit = { match ->
                            val contact = match.item as? Contact
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MatchText(match, tone, Modifier.weight(1f, fill = false)) { bounds ->
                                    open(match.item, bounds)
                                }
                                if (contact != null && contact.phoneNumbers.isNotEmpty() &&
                                    prefix != SearchPrefix.Message && prefix != SearchPrefix.WhatsApp
                                ) {
                                    val description = stringResource(R.string.minimal_search_call, match.label)
                                    IconButton(onClick = { callFirst(contact) }) {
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
                }
            }

            if (typedText.isEmpty()) PrefixList(tone) {
                fieldState.setTextAndPlaceCursorAtEnd("${it.letter} ")
                focusRequester.requestFocus()
                keyboard?.show()
            }

            val fieldLabel = stringResource(R.string.minimal_search_field)
            val fieldStyle = TextStyle(
                fontFamily = MinimalFontFamily,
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
                SearchNote.Hint -> AnnotatedString(stringResource(prefix?.label ?: R.string.minimal_search_hint))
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
                                is SearchNote.Opens -> Modifier.clickable(role = Role.Button, onClick = onEnter)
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
                if (hasMore) TextButton(
                    stringResource(R.string.minimal_search_all_results),
                    tone,
                    Modifier.padding(start = 8.dp),
                ) { showAll = true }
            }

            val bestContact = best?.item as? Contact
            val numbers = bestContact?.phoneNumbers.orEmpty()
            if (actions.isNotEmpty() || numbers.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 16.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
                            when (prefix) {
                                SearchPrefix.Message -> launcher.message(context, bestContact!!, number)
                                SearchPrefix.WhatsApp -> launcher.whatsApp(context, bestContact!!, number)
                                else -> launcher.call(context, bestContact!!, number, callOnTap)
                            }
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
            } else {
                Box(Modifier.height(16.dp))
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

private fun SearchPrefix.accepts(item: SavableSearchable) = when (this) {
    SearchPrefix.Contact -> item is Contact
    SearchPrefix.Phone, SearchPrefix.Message, SearchPrefix.WhatsApp ->
        item is Contact && item.phoneNumbers.isNotEmpty()
    SearchPrefix.File -> item is File
    SearchPrefix.Event -> item is CalendarEvent
    SearchPrefix.Web, SearchPrefix.Maps -> false
}

/** The letters that can go in front of a search. Tapping one types it. */
@Composable
private fun PrefixList(tone: MinimalTone, onClick: (SearchPrefix) -> Unit) {
    val style = searchStyle(16.sp, FontWeight.W400)
    val gap = 12.dp
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labels = SearchPrefix.entries.map { it to stringResource(it.label) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Three columns when the longest label fits one, else two; large fonts and narrow screens end up there
        val widest = labels.maxOf { (prefix, label) ->
            with(density) { measurer.measure(AnnotatedString("${prefix.letter} $label"), style, maxLines = 1).size.width.toDp() }
        }
        val columns = if (widest + 2.dp <= (maxWidth - gap * 2) / 3) 3 else 2 // the letter is bold, so a little wider
        Column(Modifier.fillMaxWidth()) {
            labels.chunked(columns).forEach { rowItems ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    rowItems.forEach { (prefix, label) ->
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) { onClick(prefix) },
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                buildAnnotatedString {
                                    withStyle(SpanStyle(color = tone.ink, fontWeight = FontWeight.W700)) { append(prefix.letter) }
                                    append(" $label")
                                },
                                color = tone.muted,
                                style = style,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    // Keeps the last row's cells the same width as the rest
                    repeat(columns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private class Match(val item: SavableSearchable, val kind: Int?, val work: Boolean) {
    val label: String = item.labelOverride ?: item.label
}

private fun kindIcon(kind: Int) = when (kind) {
    R.string.minimal_search_kind_contact -> R.drawable.person_24px
    R.string.minimal_search_kind_event -> R.drawable.event_24px
    R.string.minimal_search_kind_file -> R.drawable.description_24px
    R.string.minimal_search_kind_website -> R.drawable.language_24px
    else -> R.drawable.bolt_24px // app shortcuts
}

private class ResultLine(val display: String, val copyText: String)

private fun searchStyle(size: TextUnit, weight: FontWeight) = TextStyle(
    fontFamily = MinimalFontFamily,
    fontSize = size,
    fontWeight = weight,
)

@Composable
private fun TextButton(
    text: String,
    tone: MinimalTone,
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

@Composable
private fun ActionChip(label: String, tone: MinimalTone, icon: @Composable () -> Unit, onClick: () -> Unit) {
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
    }
}

@Composable
private fun MatchText(
    match: Match,
    tone: MinimalTone,
    modifier: Modifier = Modifier,
    onClick: (IntRect?) -> Unit,
) {
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val suffix = if (match.work) stringResource(R.string.minimal_work_suffix) else null
    val kindDescription = match.kind?.let { stringResource(it) }
    Row(
        modifier
            .heightIn(min = 48.dp)
            .onGloballyPositioned { coordinates[0] = it }
            .clickable(role = Role.Button) {
                onClick(coordinates[0]?.takeIf { it.isAttached }?.boundsInWindow()?.roundToIntRect())
            },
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
