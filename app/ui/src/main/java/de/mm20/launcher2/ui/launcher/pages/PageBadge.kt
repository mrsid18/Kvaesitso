package de.mm20.launcher2.ui.launcher.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R

/** Notification badge behind an app name: the count, or a dot for apps that don't give one. */
@Composable
internal fun PageBadge(number: Int, color: Color, modifier: Modifier = Modifier) {
    val description = badgeDescription(number)
    Box(modifier.padding(start = 8.dp).clearAndSetSemantics { contentDescription = description }) {
        if (number > 0) BasicText(
            if (number > 99) "99+" else number.toString(),
            style = TextStyle(fontFamily = PageFontFamily, fontSize = 16.sp, fontWeight = FontWeight.W600, color = color),
            maxLines = 1,
            softWrap = false,
        ) else Box(Modifier.padding(top = 6.dp).size(8.dp).background(color, CircleShape))
    }
}

/** What screen readers say for a badge of [number]. */
@Composable
internal fun badgeDescription(number: Int): String =
    if (number > 0) pluralStringResource(R.plurals.minimal_badge_count, number, number)
    else stringResource(R.string.minimal_badge_new)
