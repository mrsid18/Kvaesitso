package de.mm20.launcher2.ui.launcher.metro

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.minimal.AppEntry
import de.mm20.launcher2.ui.launcher.minimal.MinimalApp
import de.mm20.launcher2.ui.launcher.minimal.MinimalAppsVM
import de.mm20.launcher2.ui.launcher.minimal.MinimalHomeVM
import de.mm20.launcher2.ui.launcher.minimal.MinimalLauncher

private const val KeyColumns = 7

/**
 * Find an app, over the home screen: letter keys at the bottom, the apps they find above them. Only
 * letters that some app continues with can be pressed, so typing never ends with nothing. Nothing typed
 * lists all apps.
 *
 * The apps and their order are Minimal's ([MinimalAppsVM]): one list to keep right.
 */
@Composable
internal fun MetroFinder(insets: PaddingValues, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val vm = viewModel<MinimalAppsVM>()
    val homeVm = viewModel<MinimalHomeVM>() // for the shortcuts of a held app
    val data by vm.groups.collectAsStateWithLifecycle()
    val sky = MetroThemes.sky
    val context = LocalContext.current
    val launcher = remember { MinimalLauncher() }
    val list = rememberLazyListState()
    var typed by remember { mutableStateOf("") }

    val entries = remember(data) { data?.groups?.flatten().orEmpty() }
    val starts = remember(entries) { entries.map { metroFinderStarts(it.normalizedLabel) } }
    val found = remember(starts, typed) { metroFind(starts, typed) }
    val hits = remember(found, entries) { found.hits.map { entries[it] } }

    BackHandler { if (typed.isNotEmpty()) typed = "" else onClose() }
    LaunchedEffect(typed) { list.scrollToItem(0) }
    // Coming back from an app means coming back to the tiles
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onClose() }

    Column(
        modifier
            .fillMaxSize()
            .background(sky.ground)
            .clickable(interactionSource = null, indication = null) {} // nothing reaches the tiles below
            .padding(insets)
            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 12.dp)
    ) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = list,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            itemsIndexed(hits, key = { _, it -> it.app.key }) { i, entry ->
                AppRow(
                    entry = entry,
                    fill = sky.row(metroFinderStep(i, hits.size)),
                    height = when {
                        hits.size == 1 && typed.isNotEmpty() -> 88
                        typed.isNotEmpty() -> 60
                        else -> 48
                    },
                    loadShortcuts = { homeVm.shortcuts(MinimalApp(entry.app, entry.label, FontWeight.W300)) },
                    onOpen = { launcher.launch(context, entry.app) },
                    onOpenShortcut = { launcher.launch(context, it) },
                    onOpenInfo = { entry.app.openAppDetails(context) },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when {
                    typed.isEmpty() -> stringResource(R.string.metro_all_apps)
                    hits.size == 1 -> stringResource(R.string.metro_only_match)
                    else -> pluralStringResource(R.plurals.metro_apps_found, hits.size, hits.size)
                },
                modifier = Modifier.weight(1f),
                color = Color.White,
                style = TextStyle(fontFamily = MetroFontFamily, fontWeight = FontWeight.W600, fontSize = 22.sp, letterSpacing = (-0.01).em),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                Modifier
                    .height(48.dp)
                    .clickable(role = Role.Button, onClick = onClose)
                    .padding(start = 24.dp, end = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.metro_start),
                    color = Color.White,
                    style = TextStyle(fontFamily = MetroFontFamily, fontWeight = FontWeight.W500, fontSize = 18.sp),
                )
            }
        }
        Keys(
            sky = sky,
            next = found.next,
            typed = typed,
            onType = { typed += it },
            onBack = { typed = typed.dropLast(1) },
            onAll = { typed = "" },
        )
    }
}

/** One app: its icon on a rounded square of the sky, and its name. A hold opens its menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    entry: AppEntry,
    fill: Color,
    height: Int,
    loadShortcuts: suspend () -> List<de.mm20.launcher2.search.AppShortcut>,
    onOpen: () -> Unit,
    onOpenShortcut: (de.mm20.launcher2.search.AppShortcut) -> Unit,
    onOpenInfo: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.975f else 1f, tween(MetroPressMs), label = "press")
    var menu by remember { mutableStateOf(false) }
    val rowHeight by androidx.compose.animation.core.animateDpAsState(height.dp, tween(MetroMoveMs, easing = MetroEasing), label = "row")
    val color by animateColorAsState(fill, tween(MetroSkyMs), label = "fill")
    val ink = metroInk(color)
    val textSize = when (height) {
        88 -> 44.sp
        60 -> 30.sp
        else -> 22.sp
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .combinedClickable(
                interactionSource = source,
                indication = null,
                onClick = onOpen,
                onLongClickLabel = stringResource(R.string.minimal_show_shortcuts),
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menu = true
                },
            ),
    ) {
        Row(
            Modifier.graphicsLayer {
                scaleX = press
                scaleY = press
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(rowHeight).background(color, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                MetroAppIcon(entry.app, rowHeight * 0.44f, ink)
            }
            Spacer(Modifier.width(16.dp))
            Text(
                entry.label,
                modifier = Modifier.weight(1f, fill = false),
                color = Color.White,
                style = TextStyle(fontFamily = MetroFontFamily, fontWeight = FontWeight.W500, fontSize = textSize, letterSpacing = (-0.02).em),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.isWork) Text(
                stringResource(R.string.minimal_work_suffix),
                modifier = Modifier.padding(start = 8.dp, end = 12.dp),
                color = MetroMuted,
                style = TextStyle(fontFamily = MetroFontFamily, fontSize = 15.sp, fontWeight = FontWeight.W500),
                maxLines = 1,
            )
        }
        MetroAppMenu(menu, color, loadShortcuts, { menu = false }, onOpenShortcut, onOpenInfo)
    }
}

/**
 * A to Z, then Back and All, seven to a row. Letters that some app continues with take the color of the
 * lower sky, a row each; the others are dim and can't be pressed.
 */
@Composable
private fun Keys(
    sky: MetroSky,
    next: Set<Char>,
    typed: String,
    onType: (Char) -> Unit,
    onBack: () -> Unit,
    onAll: () -> Unit,
) {
    val keys = ('a'..'z').toList()
    val rows = (keys.size + 2 + KeyColumns - 1) / KeyColumns
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (r in 0 until rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (c in 0 until KeyColumns) {
                    val i = r * KeyColumns + c
                    fun corner(atC: Int, atR: Int) = if (c == atC && r == atR) 24.dp else 6.dp
                    val shape = RoundedCornerShape(
                        topStart = corner(0, 0),
                        topEnd = corner(KeyColumns - 1, 0),
                        bottomEnd = corner(KeyColumns - 1, rows - 1),
                        bottomStart = corner(0, rows - 1),
                    )
                    val modifier = Modifier.weight(1f)
                    when {
                        i < keys.size -> {
                            val ch = keys[i]
                            val on = ch in next
                            val fill = sky.row(4 + r)
                            Key(
                                text = ch.uppercase(),
                                label = ch.uppercase(),
                                enabled = on,
                                fill = if (on) fill else MetroDisabled,
                                ink = if (on) metroInk(fill) else MetroMuted,
                                textSize = 20,
                                shape = shape,
                                onClick = { onType(ch) },
                                modifier = modifier,
                            )
                        }
                        i == keys.size -> Key(
                            text = stringResource(R.string.metro_key_back),
                            label = stringResource(R.string.metro_key_back_label),
                            enabled = typed.isNotEmpty(),
                            fill = MetroControl,
                            ink = if (typed.isNotEmpty()) Color.White else MetroMuted,
                            textSize = 15,
                            shape = shape,
                            onClick = onBack,
                            modifier = modifier,
                        )
                        i == keys.size + 1 -> Key(
                            text = stringResource(R.string.metro_key_all),
                            label = stringResource(R.string.metro_key_all_label),
                            enabled = typed.isNotEmpty(),
                            fill = MetroControl,
                            ink = if (typed.isNotEmpty()) Color.White else MetroMuted,
                            textSize = 15,
                            shape = shape,
                            onClick = onAll,
                            modifier = modifier,
                        )
                        else -> Spacer(modifier)
                    }
                }
            }
        }
    }
}

@Composable
private fun Key(
    text: String,
    label: String,
    enabled: Boolean,
    fill: Color,
    ink: Color,
    textSize: Int,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.94f else 1f, tween(MetroPressMs), label = "press")
    val color by animateColorAsState(fill, tween(200), label = "key")
    Box(
        modifier
            .height(54.dp)
            .graphicsLayer { scaleX = press; scaleY = press }
            .background(color, shape)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = ink,
            style = TextStyle(fontFamily = MetroFontFamily, fontWeight = FontWeight.W600, fontSize = textSize.sp, textAlign = TextAlign.Center),
            maxLines = 1,
        )
    }
}
