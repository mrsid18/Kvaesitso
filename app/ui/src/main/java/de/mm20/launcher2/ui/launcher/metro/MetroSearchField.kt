package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R

@Composable
internal fun MetroSearchField(
    query: String,
    appName: String?,
    focusRequester: FocusRequester,
    launchOnEnter: Boolean,
    compact: Boolean,
    enabled: Boolean,
    onQueryChange: (String) -> Unit,
    onEnter: (String) -> Unit,
) {
    var edit by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    val value = if (edit.text == query) edit else TextFieldValue(query, TextRange(query.length))
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val fontSize = metroQuerySize(query).coerceAtMost(if (compact) 40 else 68)
    val style = TextStyle(
        color = Color.White, fontFamily = MetroFont, fontWeight = FontWeight.Bold,
        fontSize = fontSize.sp, letterSpacing = (-0.035).em, textDirection = TextDirection.Content,
    )
    val hint = stringResource(R.string.metro_search_hint)
    val ghost = remember(query, appName, rtl) { metroCompletion(query, appName.orEmpty(), rtl) }
    val atEnd = value.selection == TextRange(query.length) && value.composition == null
    var layout by remember(style) { mutableStateOf<TextLayoutResult?>(null) }
    val measurer = rememberTextMeasurer()
    val suffix = if (atEnd && ghost.isNotEmpty()) {
        measurer.measure(ghost, style.copy(fontWeight = FontWeight.Light), maxLines = 1, softWrap = false)
    } else null
    val placeholder = if (query.isEmpty()) {
        measurer.measure(hint, style.copy(fontWeight = FontWeight.Light, fontSize = if (compact) 30.sp else 40.sp),
            maxLines = 1, softWrap = false)
    } else null

    BasicTextField(
        value = value,
        enabled = enabled,
        onValueChange = {
            edit = it
            onQueryChange(it.text)
        },
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
            .semantics { contentDescription = hint },
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            imeAction = if (launchOnEnter) ImeAction.Go else ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onGo = { onEnter(value.text) }),
        onTextLayout = { layout = it },
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                Box(Modifier.fillMaxWidth().drawWithContent {
                    clipRect {
                        if (placeholder != null) {
                            val x = if (rtl) size.width - placeholder.size.width else 0f
                            drawText(placeholder, MetroMuted, Offset(x, (size.height - placeholder.size.height) / 2))
                        }
                        // A draw-only suffix never becomes part of the input or its accessibility text.
                        val textLayout = layout
                        if (suffix != null && textLayout?.layoutInput?.text?.text == query) {
                            val x = textLayout.getCursorRect(query.length).left
                            if (x in 0f..<size.width) {
                                drawText(suffix, MetroMuted, Offset(x, textLayout.firstBaseline - suffix.firstBaseline))
                            }
                        }
                    }
                    drawContent()
                }) { field() }
            }
        },
    )
}
