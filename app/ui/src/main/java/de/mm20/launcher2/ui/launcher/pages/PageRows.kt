package de.mm20.launcher2.ui.launcher.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.launcher.pages.PageMotion.out
import de.mm20.launcher2.ui.launcher.today.BriefPart
import de.mm20.launcher2.ui.launcher.today.BriefStyle
import de.mm20.launcher2.ui.launcher.today.BriefText

internal val HomeRowHeight = 54.dp

private class RowMemo(var shortcut: String? = null, var from: Float = 0f)

/**
 * One row. The name and the choice that takes its place in hold mode ([slot]) are separate layers,
 * so each can fade on its own. Everything animated is read in graphicsLayer only. With [trailing],
 * the name takes the rest of the row, so that [trailing] ends at the edge and is never pushed off.
 * With [rest], which is drawn small after [label], a long [label] shrinks before it is cut off.
 */
@Composable
internal fun HomeRow(
    modifier: Modifier,
    label: String,
    fontWeight: FontWeight,
    badge: Int?,
    slot: String?,
    holding: Boolean,
    isHeld: Boolean,
    toward: Int,
    distance: Int,
    pressed: Boolean,
    lit: Boolean,
    ink: Color,
    fontSize: TextUnit = 36.sp,
    height: Dp = HomeRowHeight,
    rest: String? = null,
    restColor: Color = ink,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    fontFamily: FontFamily = PageFontFamily,
) {
    val density = LocalDensity.current
    val memo = remember { RowMemo() }
    slot?.let { memo.shortcut = it }
    if (toward != 0) memo.from = toward * with(density) { PageMotion.ShortcutSlide.toPx() }
    val nameHidden = holding && !isHeld
    val showShortcut = slot != null
    val delay = (distance * PageMotion.StaggerMs).coerceAtMost(PageMotion.MaxStaggerMs)

    val name = remember { Animatable(if (nameHidden) 0f else 1f) }
    val shortcut = remember { Animatable(if (showShortcut) 1f else 0f) }
    val press = remember { Animatable(1f) }
    val nudge by PageMotion.nudge(lit, with(density) { PageMotion.NudgeDistance.toPx() })

    LaunchedEffect(nameHidden) {
        name.animateTo(if (nameHidden) 0f else 1f, out(if (nameHidden) PageMotion.NamesOutMs else PageMotion.NamesInMs))
    }
    LaunchedEffect(showShortcut) {
        if (showShortcut) shortcut.animateTo(1f, out(PageMotion.ShortcutsInMs, delay))
        else shortcut.animateTo(0f, out(PageMotion.ShortcutsOutMs))
    }
    // Presses in at once and keeps building slowly, so the hold feels like it charges.
    LaunchedEffect(pressed) {
        if (pressed) {
            press.animateTo(PageMotion.PressScale, PageMotion.Snappy)
            press.animateTo(PageMotion.HoldScale, tween(HoldMillis.toInt(), easing = LinearEasing))
        } else press.animateTo(1f, PageMotion.Snappy)
    }

    Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.CenterStart) {
        Row(
            Modifier
                .graphicsLayer {
                    alpha = name.value
                    scaleX = press.value
                    scaleY = press.value
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .then(if (nameHidden) Modifier.clearAndSetSemantics { } else Modifier),
        ) {
            Row(Modifier.weight(1f, fill = trailing != null)) {
                val weight = if (isHeld) FontWeight.W800 else fontWeight
                BasicText(
                    label,
                    modifier = Modifier.alignByBaseline(),
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontWeight = weight,
                        color = ink,
                        fontSize = fontSize,
                        letterSpacing = (-0.02).em,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = if (rest == null) null
                    else TextAutoSize.StepBased(minFontSize = fontSize * 0.6f, maxFontSize = fontSize, stepSize = 1.sp),
                )
                var cut by remember { mutableStateOf(false) }
                if (!rest.isNullOrEmpty()) BasicText(
                    rest,
                    onTextLayout = { cut = it.isLineEllipsized(0) },
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .alignByBaseline()
                        // A letter or two and an ellipsis say nothing
                        .drawWithContent { if (!cut || size.width >= 48.dp.toPx()) drawContent() }
                        .padding(start = 8.dp),
                    style = TextStyle(fontFamily = fontFamily, fontSize = 20.sp, color = restColor),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            badge?.let { PageBadge(it, ink) }
            trailing?.invoke(this)
        }
        memo.shortcut?.let { choice ->
            BasicText(
                choice,
                modifier = Modifier
                    .graphicsLayer {
                        alpha = shortcut.value
                        translationY = (1f - shortcut.value) * memo.from
                        translationX = nudge
                    }
                    .then(if (showShortcut) Modifier else Modifier.clearAndSetSemantics { }),
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = if (lit) FontWeight.W700 else FontWeight.W300,
                    color = ink,
                    fontSize = 26.sp,
                    letterSpacing = (-0.02).em,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** [BriefText] in the colors of the page. */
@Composable
internal fun SentenceText(brief: List<BriefPart>, tone: PageTone, muted: State<Color>) {
    val style = remember(tone) {
        BriefStyle(
            ink = tone.ink,
            background = tone.background,
            muted = tone.muted,
            fontFamily = PageFontFamily,
            fontWeight = FontWeight.W300,
            boldWeight = FontWeight.W600,
            letterSpacing = (-0.015).em,
            lineHeight = (40 / 31f).em,
            minSize = 20.sp,
            maxSize = 31.sp,
        )
    }
    BriefText(brief, style, muted)
}

/** A line of small text on the page, a button if there is an [onClick]. */
@Composable
internal fun PageLine(text: String, tone: PageTone, modifier: Modifier, onClick: (() -> Unit)?) {
    Box(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(
            text,
            style = TextStyle(
                fontFamily = PageFontFamily,
                fontSize = 17.sp,
                fontWeight = if (onClick != null) FontWeight.W500 else FontWeight.W400,
                color = if (onClick != null) tone.ink else tone.muted,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
