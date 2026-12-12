package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ui.R

@Composable
internal fun MetroBar(
    primary: String,
    trailing: String,
    enabled: Boolean,
    trailingEnabled: Boolean = true,
    onPrimary: (() -> Unit)? = null,
    onTrailing: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(MetroGap)) {
        val left = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 6.dp, bottomEnd = 6.dp)
        val right = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 28.dp, bottomEnd = 28.dp)
        val primaryInput = if (onPrimary == null) Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            else Modifier.metroPress(primary, left, enabled = enabled, onClick = onPrimary)
        Box(
            Modifier.weight(1f).height(56.dp).then(primaryInput).clip(left).background(MetroControl)
                .padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart,
        ) { MetroText(primary, 18) }
        Box(
            Modifier.width(88.dp).height(56.dp).metroPress(trailing, right, enabled = enabled && trailingEnabled, onClick = onTrailing)
                .clip(right).background(MetroControl), contentAlignment = Alignment.Center,
        ) { MetroText(trailing, 18) }
    }
}

@Composable
internal fun BoxScope.MetroTileEditButtons(
    shortfall: Dp,
    topRow: Boolean,
    onUnpin: () -> Unit,
    onResize: () -> Unit,
) {
    // On a compressed row, keep both 44 dp targets distinct instead of stacking their hit areas.
    MetroCornerButton(
        Modifier.align(AbsoluteAlignment.TopRight).offset(y = if (topRow) 0.dp else -shortfall),
        R.drawable.close_20px, stringResource(R.string.metro_unpin),
        RoundedCornerShape(bottomStart = 16.dp), onUnpin,
    )
    MetroCornerButton(
        Modifier.align(AbsoluteAlignment.BottomRight).offset(y = if (topRow) shortfall else 0.dp),
        R.drawable.resize_24px, stringResource(R.string.metro_resize),
        RoundedCornerShape(topStart = 16.dp), onResize,
    )
}

@Composable
private fun MetroCornerButton(modifier: Modifier, icon: Int, label: String, shape: RoundedCornerShape, click: () -> Unit) {
    Box(
        modifier.size(44.dp).metroPress(label, shape, onClick = click).clip(shape).background(Color(0xFF0B1726)),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size(20.dp), tint = Color.White) }
}
