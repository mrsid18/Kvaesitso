package de.mm20.launcher2.ui.launcher.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.component.weather.WeatherIcon
import de.mm20.launcher2.ui.component.weather.WeatherIconColors
import de.mm20.launcher2.ui.launcher.widgets.weather.weatherIconById

/** How a layout wants the sentence to look. The color of its text is passed apart, as it may be animated. */
@Immutable
data class BriefStyle(
    /** For the parts that open something, and the icons. */
    val ink: Color,
    /** What is behind the text, for the clouds of the icons to fade into. */
    val background: Color,
    /** For the icons. */
    val muted: Color,
    val fontFamily: FontFamily,
    val fontWeight: FontWeight,
    /** Weight of the parts that open something. */
    val boldWeight: FontWeight,
    val letterSpacing: TextUnit,
    val lineHeight: TextUnit,
    val minSize: TextUnit,
    val maxSize: TextUnit,
)

/** Kvaesitso's weather icon in the colors of a layout, as large as its place. */
@Composable
internal fun BriefWeatherIcon(icon: BriefIcon, ink: Color, muted: Color, background: Color) {
    val colors = remember(ink, muted, background) {
        fun cloud(fade: Float) = lerp(muted, background, fade)
        WeatherIconColors(
            sun = ink, moon = ink,
            cloud1 = cloud(0f), cloud2 = cloud(0.15f), cloud3 = cloud(0.3f), cloud4 = cloud(0.4f), cloud5 = cloud(0.55f),
            rain = ink, snow = ink, hail = ink, fog = muted, wind = muted,
            lightningBolt = ink, hot = ink, cold = ink,
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        WeatherIcon(
            weatherIconById(icon.id),
            // Always draws at 24 dp
            Modifier.requiredSize(24.dp).scale(maxWidth / 24.dp),
            night = icon.night,
            colors = colors,
        )
    }
}

/**
 * The sentence, as large as fits.
 * [muted] is read in the draw phase only, so a color tween never rebuilds the text.
 */
@Composable
fun BriefText(brief: List<BriefPart>, style: BriefStyle, muted: State<Color>) {
    val context = LocalContext.current
    val linkInk = style.ink
    val icons = remember(brief, style) {
        brief.filter { it.icon != null }.associate { part ->
            val icon = part.icon!!
            val tap = part.onTap
            icon.toString() to InlineTextContent(Placeholder(1.em, 1.em, PlaceholderVerticalAlign.TextCenter)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        // The text link beside it is the screen reader's stop, so not a second one
                        .clearAndSetSemantics { }
                        .then(
                            if (tap == null) Modifier else Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { tap(context) }
                        )
                ) { BriefWeatherIcon(icon, style.ink, style.muted, style.background) }
            }
        }
    }
    val text = remember(brief, linkInk, style.boldWeight) {
        val bold = SpanStyle(fontWeight = style.boldWeight, color = linkInk, textDecoration = TextDecoration.None)
        buildAnnotatedString {
            for (part in brief) {
                val tap = part.onTap
                if (part.icon != null) {
                    appendInlineContent(part.icon.toString(), " ")
                    append(Typography.nbsp) // keeps the icon on the line of the words it belongs to
                    continue
                }
                if (tap == null) append(part.text)
                else withLink(
                    LinkAnnotation.Clickable(tag = part.text, styles = TextLinkStyles(bold)) { tap(context) }
                ) { append(part.text) }
            }
        }
    }
    BoxWithConstraints {
        // Auto size shrinks the text when there is less room, but doesn't grow it back when there is more
        key(constraints) {
            BasicText(
                text,
                style = TextStyle(
                    fontFamily = style.fontFamily,
                    fontWeight = style.fontWeight,
                    lineHeight = style.lineHeight,
                    letterSpacing = style.letterSpacing,
                ),
                color = { muted.value },
                overflow = TextOverflow.Clip,
                inlineContent = icons,
                autoSize = TextAutoSize.StepBased(minFontSize = style.minSize, maxFontSize = style.maxSize, stepSize = 1.sp),
            )
        }
    }
}
