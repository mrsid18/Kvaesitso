package de.mm20.launcher2.ui.launcher.metro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.mm20.launcher2.icons.IconService
import de.mm20.launcher2.icons.LauncherIconRenderSettings
import de.mm20.launcher2.icons.StaticLauncherIcon
import de.mm20.launcher2.icons.TintedIconLayer
import de.mm20.launcher2.icons.TransparentLayer
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import de.mm20.launcher2.ui.launcher.transitions.EnterHomeTransitionParams
import de.mm20.launcher2.ui.launcher.transitions.HandleEnterHomeTransition
import de.mm20.launcher2.ui.theme.typography.fontfamily.GoogleSansFlex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import org.koin.compose.currentKoinScope
import java.time.LocalTime

internal val MetroGap = 4.dp
internal val MetroControl = Color(0x1FFFFFFF)
internal val MetroDisabled = Color(0x12FFFFFF)
internal val MetroMuted = Color(0xFF8496AB)

@Composable
internal fun metroSky(visible: Boolean = true): MetroSky {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    return produceState(remember { skyAtHour(LocalTime.now().hour) }, context, owner, visible) {
        if (!visible) return@produceState
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    value = skyAtHour(LocalTime.now().hour)
                }
            }
            ContextCompat.registerReceiver(context, receiver, IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }, ContextCompat.RECEIVER_NOT_EXPORTED)
            try {
                value = skyAtHour(LocalTime.now().hour)
                awaitCancellation()
            } finally {
                context.unregisterReceiver(receiver)
            }
        }
    }.value
}

internal fun metroColor(rgb: Int) = Color(rgb or 0xFF000000.toInt())

@Composable
internal fun metroAnimatedColor(rgb: Int) = animateColorAsState(metroColor(rgb), MetroMotion.sky(), label = "Metro sky")

@Composable
internal fun metroInk(background: State<Color>): Color {
    return remember(background) {
        derivedStateOf(structuralEqualityPolicy()) { metroColor(tileInk(background.value.toArgb())) }
    }.value
}

internal fun MetroCorners.shape() = RoundedCornerShape(topLeft.dp, topRight.dp, bottomRight.dp, bottomLeft.dp)

internal val MetroFont = GoogleSansFlex(mapOf("wdth" to 85f))

@Composable
internal fun MetroText(
    text: String,
    size: Int,
    color: Color = Color.White,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Medium,
    lines: Int = 1,
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = size.sp,
        lineHeight = (size + 2).sp,
        fontFamily = MetroFont,
        fontWeight = weight,
        letterSpacing = (-0.02).em,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun Modifier.metroPressScale(interaction: MutableInteractionSource, tilt: Boolean = false): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val amount = animateFloatAsState(if (pressed) 1f else 0f, MetroMotion.press(), label = "Metro press")
    val touch = if (tilt) remember { mutableStateOf(Offset.Unspecified) } else null
    if (tilt) LaunchedEffect(interaction) {
        interaction.interactions.collect { if (it is PressInteraction.Press) touch?.value = it.pressPosition }
    }
    val motion = metroAnimationScale()
    return graphicsLayer {
        val press = if (metroMotionEnabled(motion())) amount.value else 0f
        scaleX = 1f + (MetroMotion.PressScale - 1f) * press
        scaleY = scaleX
        val point = touch?.value ?: Offset.Unspecified
        if (point != Offset.Unspecified) {
            rotationX = -metroTilt(point.y, size.height) * MetroMotion.TiltDegrees * press
            rotationY = metroTilt(point.x, size.width) * MetroMotion.TiltDegrees * press
            cameraDistance = maxOf(size.width, size.height, 1f) * 4f
        }
    }
}

@Composable
internal fun Modifier.metroPress(
    label: String,
    shape: Shape,
    ink: Color = Color.White,
    enabled: Boolean = true,
    holdLabel: String? = null,
    onHold: (() -> Unit)? = null,
    clickLabel: String? = null,
    tilt: Boolean = false,
    onClick: () -> Unit,
): Modifier {
    if (!LocalMetroPanelInteractive.current) return this
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    return semantics {
        contentDescription = label
        if (!enabled) disabled()
    }.then(when {
        !enabled -> Modifier
        onHold == null -> Modifier.clickable(interaction, indication = null, onClickLabel = clickLabel,
            role = Role.Button, onClick = onClick)
        else -> Modifier.combinedClickable(interaction, indication = null, role = Role.Button,
            onClickLabel = clickLabel, onLongClickLabel = holdLabel, onLongClick = onHold, onClick = onClick)
        }).metroPressScale(interaction, tilt)
        .then(if (focused) Modifier.border(2.dp, ink, shape) else Modifier)
}

internal class MetroLaunchBounds {
    var coordinates: LayoutCoordinates? = null

    fun window(): IntRect? = coordinates?.takeIf { it.isAttached }?.let(::visibleBounds)

    fun screen(): IntRect? {
        val source = coordinates?.takeIf { it.isAttached } ?: return null
        val bounds = visibleBounds(source) ?: return null
        val shift = source.localToScreen(Offset.Zero) - source.localToWindow(Offset.Zero)
        return if (shift == Offset.Unspecified) null else bounds.translate(shift.x.toInt(), shift.y.toInt())
    }

    private fun visibleBounds(source: LayoutCoordinates) = source.boundsInWindow().roundToIntRect()
        .takeIf { it.width > 0 && it.height > 0 }
}

@Composable
internal fun Modifier.metroReturnTarget(app: MetroApp?, visible: Boolean, source: MetroLaunchBounds): Modifier {
    if (app != null && visible) {
        val motion = metroAnimationScale()
        HandleEnterHomeTransition(remember(app, source, motion) {
            { contract ->
                if (contract.componentName != app.app.componentName || contract.user != app.app.user ||
                    !metroMotionEnabled(motion())) null
                else source.screen()?.let { EnterHomeTransitionParams(it) }
            }
        })
    }
    return onGloballyPositioned { source.coordinates = it }
}

@Composable
internal fun Modifier.metroLaunchSource(
    label: String,
    shape: Shape,
    ink: Color,
    enabled: Boolean = true,
    holdLabel: String? = null,
    onHold: (() -> Unit)? = null,
    clickLabel: String? = null,
    tilt: Boolean = false,
    bounds: MetroLaunchBounds? = null,
    onClick: (IntRect?) -> Unit,
): Modifier {
    val source = bounds ?: remember { MetroLaunchBounds() }
    val motion = metroAnimationScale()
    return then(if (bounds == null) Modifier.onGloballyPositioned { source.coordinates = it } else Modifier)
        .metroPress(label, shape, ink, enabled, holdLabel, onHold, clickLabel, tilt) {
            onClick(source.window()?.takeIf { metroMotionEnabled(motion()) })
        }
}

@Composable
internal fun MetroAppIcon(app: MetroApp, size: Dp, ink: Color, tile: Color, modifier: Modifier = Modifier) {
    val koin = currentKoinScope()
    val pixels = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
    val icon by produceState<StaticLauncherIcon?>(null, app, pixels, koin) {
        value = withContext(Dispatchers.IO) { koin.get<IconService>().getOriginalAppIcon(app.app, pixels) }
    }
    val mono = icon?.foregroundLayer as? TintedIconLayer
    Box(modifier.size(size)) {
        if (mono != null) {
            val mask by produceState<ImageBitmap?>(null, mono, pixels) {
                value = StaticLauncherIcon(mono.copy(color = 0), TransparentLayer)
                    .render(LauncherIconRenderSettings(pixels, -1, 0, 100, 0)).asImageBitmap()
            }
            mask?.let { Image(it, contentDescription = null, colorFilter = ColorFilter.tint(ink)) }
        } else if (icon != null) {
            ShapedLauncherIcon(size = size, icon = { icon })
        } else {
            Icon(painterResource(R.drawable.apps_24px), contentDescription = null, tint = ink,
                modifier = Modifier.size(size).padding(3.dp))
        }
        if (app.work || app.privateSpace) {
            Icon(
                painterResource(if (app.work) R.drawable.enterprise_20px else R.drawable.encrypted_20px),
                contentDescription = stringResource(if (app.work) R.string.apps_profile_work else R.string.apps_profile_private),
                tint = ink,
                modifier = Modifier.align(Alignment.BottomEnd).size(14.dp).clip(CircleShape).background(tile).padding(1.dp),
            )
        }
    }
}
