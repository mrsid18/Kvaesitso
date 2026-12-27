package de.mm20.launcher2.ui.launcher.widgets.today

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.today.BriefStyle
import de.mm20.launcher2.ui.launcher.today.BriefText
import de.mm20.launcher2.ui.launcher.today.rememberBrief

@Composable
fun TodayWidget() {
    val brief = rememberBrief()
    val colors = MaterialTheme.colorScheme
    val body = MaterialTheme.typography.bodyLarge
    val title = MaterialTheme.typography.titleLarge

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        if (brief.isEmpty()) {
            Text(
                text = stringResource(R.string.widget_today_empty),
                style = body,
                color = colors.onSurfaceVariant,
            )
        } else {
            val style = remember(colors, body, title) {
                BriefStyle(
                    ink = colors.onSurface,
                    background = colors.surface,
                    muted = colors.onSurfaceVariant,
                    fontFamily = body.fontFamily ?: FontFamily.Default,
                    fontWeight = body.fontWeight ?: FontWeight.Normal,
                    boldWeight = title.fontWeight ?: FontWeight.Bold,
                    // The title's, as it is made for the large size
                    letterSpacing = title.letterSpacing,
                    lineHeight = title.lineHeight,
                    minSize = 16.sp,
                    maxSize = 22.sp,
                )
            }
            BriefText(brief, style, rememberUpdatedState(colors.onSurfaceVariant))
        }
    }
}
