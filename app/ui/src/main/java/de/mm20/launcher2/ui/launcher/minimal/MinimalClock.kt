package de.mm20.launcher2.ui.launcher.minimal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.pages.PageFontFamily
import de.mm20.launcher2.ui.launcher.today.BriefWeatherIcon
import de.mm20.launcher2.ui.launcher.today.GlanceState
import de.mm20.launcher2.ui.launcher.today.clockWords
import de.mm20.launcher2.ui.launcher.today.openClock

/** Above the apps: the time, the date with the next alarm, and the weather if [showWeather]. */
@Composable
internal fun MinimalClock(state: GlanceState, showWeather: Boolean, ink: Color, muted: Color, background: Color) {
    val context = LocalContext.current
    val words = clockWords()
    val line = TextStyle(fontFamily = PageFontFamily, fontSize = 20.sp, color = muted)
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f, fill = false).clickable(role = Role.Button) { openClock(context) }) {
            // The lines under it come first, the time gets what they leave
            BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                // Auto size shrinks the text when there is less room, but doesn't grow it back when there is more
                key(constraints) {
                    BasicText(
                        words.time,
                        style = TextStyle(
                            fontFamily = PageFontFamily,
                            fontWeight = FontWeight.W300,
                            lineHeight = 1.1.em,
                            letterSpacing = (-0.03).em,
                            color = ink,
                        ),
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 64.sp, stepSize = 1.sp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    words.date,
                    Modifier.weight(1f, fill = false),
                    style = line,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                state.glance.alarm?.let { alarm ->
                    val label = stringResource(R.string.minimal_brief_alarm, alarm)
                    Icon(
                        painterResource(R.drawable.alarm_24px),
                        contentDescription = null,
                        modifier = Modifier.padding(start = 14.dp, end = 5.dp).size(20.dp),
                        tint = muted,
                    )
                    BasicText(alarm, Modifier.semantics { contentDescription = label }, style = line, maxLines = 1)
                }
            }
        }
        val weather = state.glance.weather
        if (showWeather && weather != null) Row(
            Modifier.heightIn(min = 40.dp).clickable(role = Role.Button) { state.openWeather(context) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            weather.icon?.let {
                Box(Modifier.padding(end = 8.dp).size(24.dp)) { BriefWeatherIcon(it, ink, muted, background) }
            }
            BasicText(weather.temperature, style = line.copy(color = ink, fontWeight = FontWeight.W600), maxLines = 1)
            weather.detail?.let {
                BasicText(it, Modifier.padding(start = 8.dp), style = line, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
