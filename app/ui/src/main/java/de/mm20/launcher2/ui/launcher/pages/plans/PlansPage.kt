package de.mm20.launcher2.ui.launcher.pages.plans

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.calendar.TasksAccess
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.isLocking
import de.mm20.launcher2.ui.launcher.pages.IconBarHeight
import de.mm20.launcher2.ui.launcher.pages.LineIcon
import de.mm20.launcher2.ui.launcher.pages.PageFontFamily
import de.mm20.launcher2.ui.launcher.pages.PageIcons
import de.mm20.launcher2.ui.launcher.pages.PageMotion
import de.mm20.launcher2.ui.launcher.pages.PageMotion.out
import de.mm20.launcher2.ui.launcher.pages.PageTone
import de.mm20.launcher2.ui.launcher.pages.SentenceText
import de.mm20.launcher2.ui.launcher.pages.people.PageLine
import de.mm20.launcher2.ui.launcher.pages.people.tabSwipe
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.scaffold.components.ScaffoldComponent
import de.mm20.launcher2.ui.launcher.today.BriefPart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as NameStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val PlanRowHeight = 54.dp
private const val WEEK_ROWS = 5
private val TabsHeight = 52.dp // with the gap to the rows
private val DateHeight = 32.dp
private val SliderHeight = 84.dp
private val WeekHeight = DateHeight + SliderHeight
private val FieldHeight = 62.dp // with the gap above it
private val LeadWidth = 70.dp
private val LeastSentence = 96.dp
private const val MAX_MARKS = 5
private const val SaidMillis = 1800L

/** Whether what is typed is saved as a to-do or a note, if the user chose. */
private enum class Kind { Todo, Note }

/**
 * Swipe left from home: the week with its events and to-dos, and what was jotted down today. The field at the
 * bottom takes both. To-dos are kept in Tasks.org, notes in the daily note of Obsidian.
 */
internal abstract class PlansPage : ScaffoldComponent() {
    /** The layout supplies the colors of the page. */
    protected abstract val pageTone: PageTone

    override val drawBackground = false
    override val showSearchBar = false
    override val reservesSearchBar = false
    override val hasIme = true
    override val isAtTop: MutableState<Boolean?> = mutableStateOf(true)
    override val isAtBottom: MutableState<Boolean?> = mutableStateOf(true)

    override val darkSystemBarIcons: Boolean
        get() = !pageTone.isDark

    abstract override val backdrop: Modifier

    /** 0 Week, 1 Notes */
    private var tab by mutableIntStateOf(0)

    /** How many days from today the slider is. */
    private var day by mutableIntStateOf(0)

    // Outlives the page, so that swiping away doesn't lose what was typed
    private val field = TextFieldState()
    private var kind by mutableStateOf<Kind?>(null)

    /** The user is away to give access or choose the vault, and comes back to this page. */
    private var asking = false
    override val survivesPause: Boolean get() = asking

    private var dismissals by mutableIntStateOf(0)

    override fun onPreDismiss(state: LauncherScaffoldState) {
        dismissals++
        super.onPreDismiss(state)
    }

    override suspend fun onDismiss(state: LauncherScaffoldState) {
        tab = 0
        day = 0
        super.onDismiss(state)
    }

    @Composable
    override fun Component(modifier: Modifier, insets: PaddingValues, state: LauncherScaffoldState) {
        val vm = viewModel<PlansVM>()
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val haptics = LocalHapticFeedback.current
        val focusManager = LocalFocusManager.current
        val tone = pageTone
        val mutedState = rememberUpdatedState(tone.muted)
        val locale = Locale.getDefault()

        val now by vm.now.collectAsStateWithLifecycle()
        val week by vm.week.collectAsStateWithLifecycle()
        val notes by vm.notes.collectAsStateWithLifecycle()
        val hasVault by vm.hasVault.collectAsStateWithLifecycle()
        val missing by vm.missingPermission.collectAsStateWithLifecycle()
        val tasksAccess by vm.tasksAccess.collectAsStateWithLifecycle()
        val strings = remember(now, locale) { vm.strings() }
        val today = now.toLocalDate()
        val onWeek = tab == 0

        var said by remember { mutableStateOf<String?>(null) }
        var saidId by remember { mutableIntStateOf(0) }
        LaunchedEffect(saidId) {
            if (saidId > 0) {
                delay(SaidMillis)
                said = null
            }
        }
        fun say(text: String) {
            said = text
            saidId++
        }

        val slide = remember { Animatable(0f) }
        val slidePx = with(LocalDensity.current) { 48.dp.toPx() }
        fun switchTab(to: Int) {
            if (to == tab) return
            val from = if (to > tab) slidePx else -slidePx
            said = null
            kind = null
            tab = to
            scope.launch {
                slide.snapTo(from)
                slide.animateTo(0f, out(PageMotion.SentenceMs))
            }
        }
        // As between People and Calls: swiping right on the first tab still goes home
        val tabSwipe = Modifier.tabSwipe(
            canSwipe = { left -> tab == if (left) 0 else 1 },
            onDrag = { dx -> scope.launch { slide.snapTo((dx * 0.4f).coerceIn(-slidePx, slidePx)) } },
            onEnd = { switch ->
                if (switch) switchTab(1 - tab)
                else scope.launch { slide.animateTo(0f, PageMotion.Snappy) }
            },
        )

        LaunchedEffect(isActive) { if (isActive) vm.refresh() }
        LaunchedEffect(dismissals) { if (dismissals > 0) focusManager.clearFocus() }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            vm.refresh()
            if (asking) scope.launch {
                delay(500) // the scaffold asks whether to stay after this
                asking = false
            }
        }
        // Coming back from an app means going home, not back to this page. After a lock it stays.
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            if (isActive && !asking && !context.isLocking()) scope.launch { state.reset() }
        }

        val notVault = stringResource(R.string.minimal_plans_not_vault)
        val vaultPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
            if (tree != null) scope.launch { if (!vm.setVault(tree)) say(notVault) }
        }
        fun chooseVault() {
            asking = true
            try {
                vaultPicker.launch(null)
            } catch (e: ActivityNotFoundException) {
                asking = false
                say(context.getString(R.string.minimal_plans_failed))
            }
        }
        fun askAccess(group: PermissionGroup) {
            val activity = context as? AppCompatActivity ?: return
            asking = true
            vm.requestPermission(activity, group)
        }
        fun openNotes() {
            scope.launch { if (!vm.openNotes(context)) say(context.getString(R.string.minimal_plans_failed)) }
        }

        // ---- What is typed ----

        val todayWord = stringResource(R.string.minimal_plans_word_today)
        val tomorrowWord = stringResource(R.string.minimal_plans_word_tomorrow)
        val words = remember(today, locale, todayWord, tomorrowWord) { dayWords(today, locale, todayWord, tomorrowWord) }
        val typed = field.text.toString()
        val draft = remember(typed, words) { parseDraft(typed, words, locale) }
        val asTodo = when (kind) {
            null -> draft.isTodo || onWeek
            else -> kind == Kind.Todo
        }
        // A typed day wins. Otherwise a to-do lands on the day the slider is on.
        val target = draft.day ?: day
        fun nameOf(offset: Int) = when (offset) {
            0 -> todayWord
            1 -> tomorrowWord
            else -> strings.weekday(today.plusDays(offset.toLong()))
        }

        var saving by remember { mutableStateOf(false) }
        var addedOn by remember { mutableIntStateOf(-1) } // the day of a to-do that isn't in the list yet
        fun save() {
            val text = if (asTodo) draft.todo else draft.note
            if (text.isEmpty() || saving) return
            if (asTodo) when (tasksAccess) {
                TasksAccess.Ready -> {}
                TasksAccess.NeedsPermission -> return askAccess(PermissionGroup.Tasks)
                TasksAccess.ReadOnly -> return say(context.getString(R.string.minimal_plans_old_tasks))
                TasksAccess.NotInstalled -> return say(context.getString(R.string.minimal_plans_no_tasks))
            } else if (!hasVault) return chooseVault()
            val to = target
            val todo = asTodo
            saving = true
            scope.launch {
                try {
                    val saved = if (todo) vm.addTodo(text, today.plusDays(to.toLong())) else vm.addNote(text)
                    if (!saved) return@launch say(context.getString(R.string.minimal_plans_failed))
                    if (field.text.toString() == typed) field.clearText()
                    kind = null
                    if (todo) {
                        day = to
                        addedOn = to
                    }
                    say(
                        if (todo) context.getString(R.string.minimal_plans_saved_todo, nameOf(to))
                        else context.getString(R.string.minimal_plans_saved_note)
                    )
                } finally {
                    saving = false
                }
            }
        }

        // ---- Sentence ----

        val shownDay = week?.getOrNull(day)
        val brief = when {
            onWeek -> shownDay?.let { d ->
                // Without access, "is clear" would be a guess
                val unknown = missing != null && d.events.isEmpty() && d.todos.isEmpty()
                if (unknown) null else weekBrief(d, now, strings)
            }
            else -> notes?.let { notesBrief(it.size, strings) }
        }
        val sentence = remember(brief, today) {
            brief?.parts.orEmpty().map { part ->
                val tap: ((Context) -> Unit)? = when (part.tap) {
                    PlanTap.Calendar -> { c -> vm.openCalendar(c, today.plusDays(day.toLong())) }
                    PlanTap.Todos -> { c -> vm.openTasks(c) }
                    PlanTap.Event -> { c -> brief?.event?.let { vm.open(c, it.key) } }
                    PlanTap.Notes -> { _ -> openNotes() }
                    else -> null
                }
                BriefPart(part.text, tap)
            }
        }

        BoxWithConstraints(modifier.fillMaxSize().padding(insets).padding(horizontal = 28.dp)) {
            // The sentence gets what the keyboard or a short screen leaves before the rows do, and the
            // slider only shows if there is enough for it. Notes fill the room of both, so the tabs stay put.
            val fixed = TabsHeight + FieldHeight + IconBarHeight
            val sliderHeight = if (maxHeight >= fixed + WeekHeight + LeastSentence / 2) WeekHeight else 0.dp
            val showWeek = onWeek && sliderHeight > 0.dp
            val rows = ((maxHeight - fixed - LeastSentence - sliderHeight) / PlanRowHeight).toInt().coerceIn(0, WEEK_ROWS)
            val listHeight = PlanRowHeight * rows + if (onWeek) 0.dp else sliderHeight

            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(top = 16.dp)) {
                    Crossfade(sentence, animationSpec = out(PageMotion.SentenceMs), label = "brief") {
                        SentenceText(it, tone, mutedState)
                    }
                }

                Row(
                    Modifier.fillMaxWidth().height(TabsHeight).then(tabSwipe),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    listOf(R.string.minimal_plans_week, R.string.minimal_plans_notes).forEachIndexed { i, name ->
                        val selected = tab == i
                        Box(
                            Modifier.height(48.dp).selectable(selected, role = Role.Tab) { switchTab(i) },
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                stringResource(name),
                                style = TextStyle(
                                    fontFamily = PageFontFamily,
                                    fontSize = 18.sp,
                                    fontWeight = if (selected) FontWeight.W700 else FontWeight.W400,
                                    color = if (selected) tone.ink else tone.muted,
                                ),
                            )
                        }
                    }
                }

                // Rows. The room is kept while loading and when empty, so that nothing below moves.
                val scroll = remember(tab, if (onWeek) day else 0) { ScrollState(0) }
                val count = notes?.size
                // The newest note is the last one
                LaunchedEffect(scroll, count) { if (!onWeek) scroll.scrollTo(scroll.maxValue) }
                // So is a to-do that was just added
                val todos = shownDay?.todos?.size
                LaunchedEffect(scroll, todos) {
                    if (onWeek && addedOn == day) {
                        scroll.animateScrollTo(scroll.maxValue)
                        addedOn = -1
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(listHeight)
                        .then(tabSwipe)
                        .graphicsLayer {
                            translationX = slide.value
                            alpha = 1f - (abs(slide.value) / (slidePx * 2)).coerceAtMost(0.7f)
                        }
                        .verticalScroll(scroll),
                ) {
                    val line = Modifier.height(PlanRowHeight)
                    if (onWeek) {
                        when (val group = missing) {
                            PermissionGroup.Calendar -> PageLine(stringResource(R.string.minimal_allow_calendar), tone, line) { askAccess(group) }
                            PermissionGroup.Tasks -> PageLine(stringResource(R.string.minimal_allow_tasks), tone, line) { askAccess(group) }
                            else -> {}
                        }
                        shownDay?.events?.forEach { event ->
                            PlanRow(
                                event.title, FontWeight.W600, tone,
                                Modifier.clickable(role = Role.Button) { vm.open(context, event.key) },
                                lead = { SmallText(eventLabel(event, shownDay.date, strings), tone, 18) },
                            )
                        }
                        shownDay?.todos?.forEach { todo ->
                            PlanRow(
                                todo.title, FontWeight.W300, tone,
                                Modifier.toggleable(todo.done, role = Role.Checkbox) {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    scope.launch {
                                        if (!vm.toggle(context, todo)) say(context.getString(R.string.minimal_plans_failed))
                                    }
                                },
                                done = todo.done,
                                lead = { LineIcon(if (todo.done) PageIcons.Ticked else PageIcons.Box, tone.muted, 2f) },
                            )
                        }
                    } else {
                        if (!hasVault) PageLine(stringResource(R.string.minimal_plans_choose_vault), tone, line) { chooseVault() }
                        notes?.forEach { jot ->
                            PlanRow(
                                jot.text, FontWeight.W400, tone,
                                Modifier.clickable(role = Role.Button) { openNotes() },
                                note = strings.shortTime(jot.time),
                            )
                        }
                    }
                }

                if (showWeek) WeekSlider(week, today, day, tone, locale) { to ->
                    if (to != day) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        day = to
                        said = null
                    }
                }

                DraftField(
                    placeholder = if (asTodo) stringResource(R.string.minimal_plans_field_todo, nameOf(target))
                    else stringResource(R.string.minimal_plans_field_note),
                    asTodo = asTodo,
                    tone = tone,
                    onFlip = { kind = if (asTodo) Kind.Note else Kind.Todo },
                    onDone = { save() },
                )

                Row(Modifier.fillMaxWidth().height(IconBarHeight), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .clickable(role = Role.Button) { scope.launch { state.navigateBack() } }
                            .padding(end = 20.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicText(
                            stringResource(R.string.minimal_home),
                            style = TextStyle(fontFamily = PageFontFamily, fontSize = 17.sp, fontWeight = FontWeight.W500, color = tone.ink),
                        )
                    }
                    val hint = said ?: when {
                        typed.isNotBlank() && asTodo -> when (tasksAccess) {
                            TasksAccess.NotInstalled -> stringResource(R.string.minimal_plans_no_tasks)
                            TasksAccess.ReadOnly -> stringResource(R.string.minimal_plans_old_tasks)
                            else -> stringResource(R.string.minimal_plans_saves_todo, nameOf(target))
                        }
                        typed.isNotBlank() ->
                            stringResource(if (hasVault) R.string.minimal_plans_saves_note else R.string.minimal_plans_no_vault)
                        onWeek -> if (showWeek) stringResource(R.string.minimal_plans_slide_hint) else ""
                        notes.isNullOrEmpty() -> ""
                        else -> stringResource(R.string.minimal_plans_notes_hint)
                    }
                    Crossfade(
                        hint,
                        Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        animationSpec = out(PageMotion.LabelMs),
                        label = "hint",
                    ) { text ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { SmallText(text, tone, 16) }
                    }
                }
            }
        }
    }

    /** One line to write in, with a button for what it is saved as. */
    @Composable
    private fun DraftField(placeholder: String, asTodo: Boolean, tone: PageTone, onFlip: () -> Unit, onDone: () -> Unit) {
        val label = stringResource(R.string.minimal_plans_field)
        val flip = stringResource(if (asTodo) R.string.minimal_plans_to_note else R.string.minimal_plans_to_todo)
        val style = TextStyle(
            fontFamily = PageFontFamily,
            fontSize = 25.sp,
            fontWeight = FontWeight.W500,
            letterSpacing = (-0.015).em,
            color = tone.ink,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(FieldHeight)
                .padding(top = 4.dp)
                .drawBehind { drawRect(tone.ink, Offset.Zero, Size(size.width, 2.dp.toPx())) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                state = field,
                modifier = Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = label },
                textStyle = style,
                cursorBrush = SolidColor(tone.ink),
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                // Doesn't call the default action, which would close the keyboard: often more follows
                onKeyboardAction = KeyboardActionHandler { onDone() },
                decorator = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (field.text.isEmpty()) BasicText(
                            placeholder,
                            Modifier.clearAndSetSemantics { },
                            style = style.copy(color = tone.muted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        inner()
                    }
                },
            )
            // Hangs out by its padding, so that the icon lines up with the edge
            IconButton(onFlip, Modifier.offset(x = 12.dp).semantics { contentDescription = flip }) {
                LineIcon(if (asTodo) PageIcons.Ticked else PageIcons.Note, tone.ink, 2f)
            }
        }
    }
}

@Composable
private fun SmallText(text: String, tone: PageTone, size: Int) {
    BasicText(
        text,
        style = TextStyle(fontFamily = PageFontFamily, fontSize = size.sp, color = tone.muted, fontFeatureSettings = "tnum"),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** An event, a to-do or a note. [lead] is in a column of its own in front of the title. */
@Composable
private fun PlanRow(
    title: String,
    weight: FontWeight,
    tone: PageTone,
    modifier: Modifier,
    done: Boolean = false,
    note: String? = null,
    lead: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().height(PlanRowHeight).graphicsLayer { alpha = if (done) 0.75f else 1f },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (lead != null) Box(Modifier.width(LeadWidth).padding(end = 8.dp)) { lead() }
        BasicText(
            title,
            Modifier.weight(1f),
            style = TextStyle(
                fontFamily = PageFontFamily,
                fontSize = 24.sp,
                fontWeight = weight,
                letterSpacing = (-0.015).em,
                color = tone.ink,
                textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (note != null) Box(Modifier.padding(start = 12.dp)) { SmallText(note, tone, 17) }
    }
}

/** Seven days to slide over. Long marks over a day are its events, short ones its open to-dos. */
@Composable
private fun WeekSlider(
    week: List<PlanDay>?,
    today: LocalDate,
    day: Int,
    tone: PageTone,
    locale: Locale,
    onDay: (Int) -> Unit,
) {
    val date = today.plusDays(day.toLong())
    val pattern = remember(locale) {
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)
    }
    val dateText = pattern.format(date)
    Row(
        Modifier.fillMaxWidth().height(DateHeight),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            dateText,
            style = TextStyle(fontFamily = PageFontFamily, fontSize = 17.sp, fontWeight = FontWeight.W600, color = tone.ink),
        )
        SmallText(
            when (day) {
                0 -> stringResource(R.string.minimal_plans_today)
                1 -> stringResource(R.string.minimal_plans_tomorrow)
                else -> pluralStringResource(R.plurals.minimal_plans_in_days, day, day)
            },
            tone, 16,
        )
    }

    val select by rememberUpdatedState(onDay)
    val label = stringResource(R.string.minimal_plans_day)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val thumb by animateFloatAsState(day.toFloat(), PageMotion.Snappy, label = "day")
    Box(
        Modifier
            .fillMaxWidth()
            .height(SliderHeight)
            .clearAndSetSemantics {
                contentDescription = label
                stateDescription = dateText
                progressBarRangeInfo = ProgressBarRangeInfo(day.toFloat(), 0f..(PLAN_DAYS - 1).toFloat(), PLAN_DAYS - 2)
                setProgress { select(it.roundToInt().coerceIn(0, PLAN_DAYS - 1)); true }
            }
            .pointerInput(rtl) {
                fun dayAt(x: Float): Int {
                    val i = (x / size.width * PLAN_DAYS).toInt().coerceIn(0, PLAN_DAYS - 1)
                    return if (rtl) PLAN_DAYS - 1 - i else i
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // All of it is consumed, so that sliding right doesn't swipe the page away
                    down.consume()
                    select(dayAt(down.position.x))
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed || change.isConsumed) break
                        change.consume()
                        select(dayAt(change.position.x))
                    }
                }
            }
            .drawBehind {
                drawRect(tone.ink, Offset(0f, 48.dp.toPx()), Size(size.width, 2.dp.toPx()))
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            for (i in 0 until PLAN_DAYS) {
                val selected = i == day
                val color = if (selected) tone.ink else tone.muted
                val plan = week?.getOrNull(i)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(
                        Modifier.height(46.dp).padding(bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val events = plan?.events?.size ?: 0
                        repeat((events + (plan?.open ?: 0)).coerceAtMost(MAX_MARKS)) { n ->
                            Spacer(Modifier.size(if (n < events) 22.dp else 8.dp, 4.dp).background(color, RoundedCornerShape(2.dp)))
                        }
                    }
                    BasicText(
                        today.plusDays(i.toLong()).dayOfWeek.getDisplayName(NameStyle.NARROW_STANDALONE, locale),
                        Modifier.padding(top = 8.dp),
                        style = TextStyle(
                            fontFamily = PageFontFamily,
                            fontSize = 17.sp,
                            lineHeight = 24.sp,
                            fontWeight = if (selected) FontWeight.W800 else FontWeight.W400,
                            color = color,
                        ),
                    )
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val step = maxWidth / PLAN_DAYS
            Spacer(
                Modifier
                    .graphicsLayer { translationX = thumb * step.toPx() * if (rtl) -1 else 1 }
                    .padding(top = 46.dp)
                    .size(step, 6.dp)
                    .background(tone.ink, RoundedCornerShape(3.dp))
            )
        }
    }
}
