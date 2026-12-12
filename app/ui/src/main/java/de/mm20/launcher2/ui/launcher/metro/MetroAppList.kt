package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.sheets.LocalBottomSheetManager

@Composable
internal fun MetroAppList(
    modifier: Modifier,
    listState: LazyListState,
    apps: Map<String, MetroApp>,
    matches: List<FinderName>,
    sky: MetroSky,
    reverse: Boolean,
    enabled: Boolean = true,
    solo: Boolean = false,
    scrollEnabled: Boolean = true,
    selection: Set<String>? = null,
    pinned: Set<String> = emptySet(),
    onPin: ((MetroApp) -> Unit)? = null,
    firstItems: LazyListScope.() -> Unit = {},
    onTap: (MetroApp, IntRect?) -> Unit,
) {
    LazyColumn(
        modifier, state = listState, reverseLayout = reverse, userScrollEnabled = scrollEnabled,
        verticalArrangement = if (selection != null && !reverse) Arrangement.spacedBy(MetroGap)
        else Arrangement.spacedBy(MetroGap, Alignment.Bottom),
        contentPadding = PaddingValues(bottom = if (selection == null || reverse) 12.dp else 4.dp),
    ) {
        firstItems()
        itemsIndexed(matches, key = { _, name -> name.key }, contentType = { _, _ -> "app" }) { index, name ->
            val app = apps[name.key] ?: return@itemsIndexed
            val picker = selection != null
            val checked = selection?.contains(name.key) == true
            val rowSize = if (picker) 56.dp else if (solo) 88.dp else if (reverse) 60.dp else 48.dp
            val labelSize = if (picker) 18 else if (solo) 44 else if (reverse) 30 else 22
            val skyRow = if (matches.size > 8) index * 8 / matches.size else index + 3
            val color = sky.tileColor(skyRow)
            val background = metroAnimatedColor(color)
            val ink = metroInk(background)
            val rowShape = RoundedCornerShape(if (picker) 6.dp else 14.dp)
            var actions by remember { mutableStateOf(false) }
            val more = stringResource(R.string.metro_app_actions)
            Box(Modifier.animateItem(fadeInSpec = null, placementSpec = MetroMotion.layout(), fadeOutSpec = null)) {
                val press = if (picker) {
                    Modifier.metroPress(app.name, rowShape, ink) { onTap(app, null) }
                        .semantics { selected = checked }
                } else {
                    Modifier.metroLaunchSource(app.name, rowShape, Color.White, enabled,
                        holdLabel = if (onPin == null) null else more,
                        onHold = if (onPin == null) null else { { actions = true } },
                    ) { bounds -> onTap(app, bounds) }.semantics {
                        if (enabled && onPin != null) customActions = listOf(CustomAccessibilityAction(more) { actions = true; true })
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(rowSize).then(press)
                        .then(if (picker) Modifier.clip(rowShape).drawBehind { drawRect(background.value) }.padding(end = 12.dp)
                        else Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (picker) 4.dp else 16.dp),
                ) {
                    Box(Modifier.size(rowSize).clip(rowShape).drawBehind { if (!picker) drawRect(background.value) },
                        contentAlignment = Alignment.Center,
                    ) { MetroAppIcon(app, 26.dp, ink, metroColor(color)) }
                    MetroText(app.name, labelSize, if (picker) ink else Color.White,
                        Modifier.weight(1f).padding(end = if (picker) 0.dp else 12.dp))
                    if (picker) MetroChoiceIndicator(checked, ink)
                }
                if (actions && onPin != null) {
                    MetroFinderMenu(app, app.key in pinned, onDismiss = { actions = false }, onPin = { onPin(app) })
                }
            }
        }
    }
}

@Composable
internal fun MetroChoiceIndicator(checked: Boolean, ink: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(28.dp).clip(CircleShape).background(if (checked) ink else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(if (checked) R.drawable.check_20px else R.drawable.add_20px), null, Modifier.size(20.dp),
            tint = if (!checked) ink else if (ink == Color.White) metroColor(0x0B1726) else Color.White)
    }
}

@Composable
private fun MetroFinderMenu(app: MetroApp, pinned: Boolean, onDismiss: () -> Unit, onPin: () -> Unit) {
    val context = LocalContext.current
    val sheets = LocalBottomSheetManager.current
    DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(if (pinned) R.string.metro_unpin_from_start else R.string.metro_pin_to_start)) },
            onClick = { onDismiss(); onPin() },
        )
        if (!app.app.isPrivate) {
            DropdownMenuItem(text = { Text(stringResource(R.string.metro_app_info)) },
                onClick = { onDismiss(); app.app.openAppDetails(context) })
            DropdownMenuItem(text = { Text(stringResource(R.string.metro_customize)) },
                onClick = { onDismiss(); sheets.showCustomizeSearchableModal(app.app) })
        }
    }
}
