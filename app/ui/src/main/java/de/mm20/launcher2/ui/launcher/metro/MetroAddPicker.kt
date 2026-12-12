package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.mm20.launcher2.preferences.MetroTileConfig
import de.mm20.launcher2.preferences.MetroTileKind
import de.mm20.launcher2.ui.R

@Composable
internal fun ColumnScope.MetroAddPicker(
    sky: MetroSky,
    live: MetroLive,
    saved: List<MetroTileConfig>,
    draft: List<MetroTileConfig>,
    people: List<MetroTileConfig>,
    model: MetroApps,
    toggle: (MetroTileConfig) -> Unit,
    onChoosePerson: () -> Unit,
    onDone: () -> Unit,
) {
    val finder by model.finder.collectAsStateWithLifecycle(null, minActiveState = Lifecycle.State.RESUMED)
    val data = finder
    val pinned = remember(saved) { saved.pinnedAppKeys() }
    val names = remember(data, pinned) { data?.names.orEmpty().filterNot { it.key in pinned } }
    val selected = remember(draft) { draft.mapTo(mutableSetOf()) { it.id } }
    var showKeys by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val results = remember(names, query, data?.weights) { findMetroApps(names, query, data?.weights.orEmpty()) }
    val listState = rememberLazyListState()
    LaunchedEffect(query) { listState.requestScrollToItem(0) }

    val specialRows = remember(saved, people, live.weather != null, live.alarm != null, live.battery != null,
        live.freeBytes != null, live.canPickPerson) {
        buildList {
            if (live.weather != null) add(metroSpecialTile(MetroTileKind.Weather))
            if (live.alarm != null) add(metroSpecialTile(MetroTileKind.NextAlarm))
            if (live.battery != null) add(metroSpecialTile(MetroTileKind.Battery))
            if (live.freeBytes != null) add(metroSpecialTile(MetroTileKind.Storage))
            addAll(people)
            if (live.canPickPerson) add(metroSpecialTile(MetroTileKind.Person))
        }.filter { candidate -> saved.none { it.sameTile(candidate) } }.chunked(2)
    }

    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val keyHeight = ((maxHeight - 130.dp) / 4).coerceIn(44.dp, 54.dp)
        Column(Modifier.fillMaxWidth()) {
            MetroAppList(Modifier.weight(1f).fillMaxWidth(), listState, data?.apps.orEmpty(), results.matches, sky,
                reverse = query.isNotEmpty(), selection = selected,
                firstItems = {
                    if (query.isEmpty()) {
                        itemsIndexed(specialRows, key = { _, row -> "special:${row.first().id}" }, contentType = { _, _ -> "special" }) { index, row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MetroGap)) {
                                row.forEachIndexed { column, tile ->
                                    val checked = tile.id in selected
                                    val choosePerson = tile.kind == MetroTileKind.Person && tile.key == null
                                    val reading = if (choosePerson && !live.contactsAllowed) {
                                        MetroReading(stringResource(R.string.metro_person), R.drawable.person_add_24px,
                                            supporting = stringResource(R.string.metro_allow_contacts))
                                    } else metroReading(tile, live)
                                    val rgb = sky.tileColor(index * 2)
                                    val background = metroAnimatedColor(rgb)
                                    val ink = metroInk(background)
                                    val shape = tileCorners(TileSlot(column, index, 1, 1), specialRows.size, columns = 2).shape()
                                    Box(Modifier.weight(1f).height(180.dp)
                                        .metroPress(reading.description(), shape, ink) {
                                            if (choosePerson) onChoosePerson() else toggle(tile)
                                        }.semantics { if (!choosePerson) this.selected = checked }
                                        .clip(shape).drawBehind { drawRect(background.value) },
                                    ) {
                                        MetroReadingContent(reading, ink, small = false, picker = true)
                                        MetroChoiceIndicator(checked, ink, Modifier.align(AbsoluteAlignment.TopRight).padding(12.dp))
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        item(key = "add-apps-heading") {
                            MetroText(stringResource(when {
                                data == null -> R.string.metro_loading_apps
                                names.isEmpty() -> R.string.metro_no_apps_to_add
                                else -> R.string.metro_all_apps
                            }), 18, weight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp).semantics { heading() })
                        }
                    } else if (results.matches.isEmpty()) {
                        item(key = "add-no-matches") {
                            MetroText(stringResource(R.string.metro_no_matches), 18, modifier = Modifier.padding(8.dp))
                        }
                    }
                },
            ) { app, _ -> toggle(metroAppTile(app.key)) }

            if (names.isNotEmpty()) {
                val label = stringResource(if (showKeys) R.string.metro_hide_letters else R.string.metro_find_app)
                val shape = RoundedCornerShape(6.dp)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(MetroGap)) {
                    Box(Modifier.weight(1f).heightIn(min = 44.dp).metroPress(label, shape) {
                        showKeys = !showKeys
                    }.clip(shape).background(MetroControl).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) { MetroText(label, 16) }
                    if (showKeys && names.any { it.isOther }) {
                        FinderKey(stringResource(R.string.metro_other_key), stringResource(R.string.metro_other_names),
                            Modifier.width(44.dp), 44.dp, shape, query != MetroOtherQuery, MetroControl,
                            ink = Color.White, fontSize = 20) { query = MetroOtherQuery }
                    }
                }
            }
            if (showKeys) {
                Spacer(Modifier.height(MetroGap))
                FinderKeys(sky, results.nextLetters, query, true, keyHeight) { query = it }
            }
        }
    }
    MetroBar(
        if (draft.isEmpty()) stringResource(R.string.metro_tap_to_add) else pluralStringResource(R.plurals.metro_add_count, draft.size, draft.size),
        stringResource(R.string.metro_done), enabled = true, onTrailing = onDone,
    )
}
