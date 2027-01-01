package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Language
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.feedback.FeedbackKind
import com.terasumi.sellerkeyboard.ime.CursorTrack
import com.terasumi.sellerkeyboard.ime.EditorSession
import com.terasumi.sellerkeyboard.keyboard.theme.KeyboardColors
import com.terasumi.sellerkeyboard.keyboard.theme.LightKeyboardColors
import com.terasumi.sellerkeyboard.settings.KeyboardHeightPreset
import com.terasumi.sellerkeyboard.settings.KeyboardPreferences
import com.terasumi.sellerkeyboard.settings.OneHandedSide
import kotlin.math.roundToInt

private const val ONE_HANDED_WIDTH = 0.78f

/** Height of a row including the gap below it, which is also its touch height. */
internal fun keyRowPitch(preset: KeyboardHeightPreset, isLandscape: Boolean): Dp = when (preset) {
    KeyboardHeightPreset.COMPACT -> if (isLandscape) 40.dp else 48.dp
    KeyboardHeightPreset.STANDARD -> if (isLandscape) 44.dp else 54.dp
    KeyboardHeightPreset.TALL -> if (isLandscape) 50.dp else 60.dp
}

internal fun numberRowPitch(preset: KeyboardHeightPreset): Dp = when (preset) {
    KeyboardHeightPreset.COMPACT -> 44.dp
    KeyboardHeightPreset.STANDARD -> 48.dp
    KeyboardHeightPreset.TALL -> 54.dp
}

/** Landscape has no room for a fifth row. */
internal fun visibleRows(
    rows: List<List<KeyboardKeyDefinition>>,
    isLandscape: Boolean
): List<List<KeyboardKeyDefinition>> = if (isLandscape && rows.size == 5) rows.drop(1) else rows

/** The key area for a fixed layout. */
@Composable
fun Keyboard(
    keyboardRows: List<List<KeyboardKeyDefinition>>,
    keyboardState: KeyboardState,
    myColor: KeyboardColors,
    isLandscape: Boolean,
    popupPreviewEnabled: Boolean = true,
    keyBorders: Boolean = false,
    heightPreset: KeyboardHeightPreset = KeyboardHeightPreset.STANDARD,
    oneHandedSide: OneHandedSide = OneHandedSide.OFF,
    onAction: (KeyboardAction) -> Unit
) {
    val currentRows by rememberUpdatedState(keyboardRows)
    val currentState by rememberUpdatedState(keyboardState)
    val currentOnAction by rememberUpdatedState(onAction)
    KeyboardKeys(
        rows = { currentRows },
        isCapsLockOn = { currentState == KeyboardState.DOUBLECAPS },
        style = KeyboardKeyStyle(
            colors = myColor,
            isLandscape = isLandscape,
            showPopups = popupPreviewEnabled,
            showBorders = keyBorders,
            heightPreset = heightPreset,
            oneHandedSide = oneHandedSide
        ),
        spaceBar = SpaceBarLabel(),
        input = remember {
            object : KeyboardKeyInput {
                override fun onFeedback(kind: FeedbackKind) = Unit
                override fun onAction(action: KeyboardAction) = currentOnAction(action)
            }
        }
    )
}

@Immutable
internal data class KeyboardKeyStyle(
    val colors: KeyboardColors,
    val isLandscape: Boolean,
    val showPopups: Boolean = true,
    val showBorders: Boolean = false,
    val showSymbolHints: Boolean = false,
    val heightPreset: KeyboardHeightPreset = KeyboardHeightPreset.STANDARD,
    val oneHandedSide: OneHandedSide = OneHandedSide.OFF,
    /** Holding the emoji key opens the list of keyboards. */
    val offersKeyboardSwitch: Boolean = false,
    /** Replaces the height that [heightPreset] gives. */
    val rowPitch: Dp? = null,
    /** Empty room below the last row in which a touch still counts for its keys. */
    val bottomMargin: Dp = 0.dp,
    val holdMillis: Int = KeyboardPreferences.DEFAULT_HOLD_MILLIS
)

/** What the space bar shows, and what TalkBack says when holding it switches the language. */
@Immutable
internal data class SpaceBarLabel(
    val text: String = "",
    val toggleDescription: String? = null
)

/** Receives what the keys do. The fields of a panel have no cursor to drag. */
internal interface KeyboardKeyInput {
    fun beginCursorDrag(): CursorTrack? = null
    fun beginDeleteDrag(): CursorTrack? = null
    fun onFeedback(kind: FeedbackKind)
    fun onAction(action: KeyboardAction)
    fun onToggleLanguage() = Unit
    fun onSwitchKeyboard() = Unit
}

/**
 * The key area. [rows] is read at touch time as well as while composing, so a key typed right
 * after Shift is already a capital even if the new labels have not been drawn yet.
 */
@Composable
internal fun KeyboardKeys(
    rows: () -> List<List<KeyboardKeyDefinition>>,
    isCapsLockOn: () -> Boolean,
    style: KeyboardKeyStyle,
    spaceBar: SpaceBarLabel,
    input: KeyboardKeyInput,
    /** False while the keys are kept ready behind something else. */
    isShown: () -> Boolean = { true },
    /** When non-null, letter case and Shift glyph are read only during draw/semantics. */
    isUppercase: (() -> Boolean)? = null,
    /** Case-invariant rows used to keep [KeyLayer] composed, measured and placed across Shift. */
    layoutRows: (() -> List<List<KeyboardKeyDefinition>>)? = null
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().background(style.colors.keyboardBackground),
        contentAlignment = when (style.oneHandedSide) {
            OneHandedSide.RIGHT -> Alignment.CenterEnd
            OneHandedSide.LEFT, OneHandedSide.OFF -> Alignment.CenterStart
        }
    ) {
        val density = LocalDensity.current
        val surfaceWidth = maxWidth * (if (style.oneHandedSide == OneHandedSide.OFF) 1f else ONE_HANDED_WIDTH)
        val dimensions = remember(density, surfaceWidth, style) {
            with(density) {
                KeyboardDimensions(
                    width = surfaceWidth.toPx(),
                    rowPitch = (style.rowPitch ?: keyRowPitch(style.heightPreset, style.isLandscape)).toPx(),
                    numberRowPitch = numberRowPitch(style.heightPreset).toPx(),
                    horizontalGap = 5.dp.toPx(),
                    verticalGap = (if (style.isLandscape) 6.dp else 9.dp).toPx(),
                    bottomMargin = style.bottomMargin.toPx()
                )
            }
        }
        val currentRows by rememberUpdatedState(rows)
        val currentLayoutRows by rememberUpdatedState(layoutRows ?: rows)
        val geometryState = remember(dimensions, style.isLandscape) {
            derivedStateOf {
                KeyboardGeometry.resolve(visibleRows(currentLayoutRows(), style.isLandscape), dimensions)
            }
        }
        val touchGeometryState = remember(dimensions, style.isLandscape) {
            derivedStateOf {
                KeyboardGeometry.resolve(visibleRows(currentRows(), style.isLandscape), dimensions)
            }
        }
        val geometry by geometryState
        val hasNumberRow = geometry.rows.size > 4
        val controller = rememberTouchController(
            geometry = { touchGeometryState.value },
            style = style,
            offersLanguageSwitch = spaceBar.toggleDescription != null,
            input = input
        )
        // A finger that is still down must not go on deleting where nobody can see it.
        LaunchedEffect(controller, isShown) {
            snapshotFlow(isShown).collect { if (!it) controller.cancelAll() }
        }

        Box(
            modifier = Modifier
                .size(surfaceWidth, with(density) { geometry.height.toDp() })
                .keyTouches(controller)
        ) {
            KeyLayer(geometry, { touchGeometryState.value }, hasNumberRow, isCapsLockOn, isUppercase, style, spaceBar, controller, input)
            // The keys of a number pad are wide enough to see around a finger.
            TouchOverlay(controller, if (geometry.isPad) style.copy(showPopups = false) else style)
            StickyAlternatives(controller)
        }
    }
}

@Composable
private fun rememberTouchController(
    geometry: () -> KeyboardGeometry,
    style: KeyboardKeyStyle,
    offersLanguageSwitch: Boolean,
    input: KeyboardKeyInput
): KeyTouchController {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val viewConfiguration = LocalViewConfiguration.current
    val currentGeometry by rememberUpdatedState(geometry)
    val currentStyle by rememberUpdatedState(style)
    val currentOffersLanguageSwitch by rememberUpdatedState(offersLanguageSwitch)
    val currentInput by rememberUpdatedState(input)
    val controller = remember(scope, density, viewConfiguration, style.holdMillis) {
        KeyTouchController(
            scope = scope,
            config = with(density) {
                KeyTouchConfig(
                    cursorDragStart = 18.dp.toPx(),
                    deleteDragStart = 24.dp.toPx(),
                    cursorStep = 11.dp.toPx(),
                    deleteStep = 24.dp.toPx(),
                    panelCellWidth = 42.dp.toPx(),
                    panelCellHeight = 48.dp.toPx(),
                    panelGap = 6.dp.toPx(),
                    headroom = KEYBOARD_STRIP_HEIGHT.toPx(),
                    spaceHoldMillis = viewConfiguration.longPressTimeoutMillis,
                    alternativesHoldMillis = style.holdMillis.toLong()
                )
            },
            target = object : KeyTouchTarget {
                override val geometry: KeyboardGeometry get() = currentGeometry()

                override fun alternatives(key: KeyboardKeyDefinition): List<String> =
                    alternativesFor(key, currentStyle, currentGeometry().rows.size > 4)

                override fun beginCursorDrag(): CursorTrack? = currentInput.beginCursorDrag()
                override fun beginDeleteDrag(): CursorTrack? = currentInput.beginDeleteDrag()
                override fun onFeedback(kind: FeedbackKind) = currentInput.onFeedback(kind)
                override fun onAction(action: KeyboardAction) = currentInput.onAction(action)
                override val offersLanguageSwitch: Boolean get() = currentOffersLanguageSwitch
                override fun onToggleLanguage() = currentInput.onToggleLanguage()
                override val offersKeyboardSwitch: Boolean get() = currentStyle.offersKeyboardSwitch
                override fun onSwitchKeyboard() = currentInput.onSwitchKeyboard()
            },
            fadeOut = { millis, onChange ->
                animate(1f, 0f, animationSpec = tween(millis, easing = LinearEasing)) { value, _ -> onChange(value) }
            }
        )
    }
    DisposableEffect(controller) { onDispose(controller::cancelAll) }
    return controller
}

private fun alternativesFor(
    key: KeyboardKeyDefinition,
    style: KeyboardKeyStyle,
    hasNumberRow: Boolean
): List<String> {
    if (key.role != KeyboardKeyRole.CHARACTER) return emptyList()
    return key.alternatives
        ?: (listOfNotNull(hintFor(key, style, hasNumberRow)) + KeyAlternativeMap.forKey(key.label))
}

/** The small symbol in the corner of a key. */
private fun hintFor(key: KeyboardKeyDefinition, style: KeyboardKeyStyle, hasNumberRow: Boolean): String? = when {
    key.alternatives != null -> key.alternatives.firstOrNull()
    style.showSymbolHints -> KeyAlternativeMap.hintFor(key.label, hasNumberRow)
    else -> null
}

private fun Modifier.keyTouches(controller: KeyTouchController): Modifier = pointerInput(controller) {
    awaitPointerEventScope {
        while (true) controller.handle(awaitPointerEvent())
    }
}

private fun KeyTouchController.handle(event: PointerEvent) {
    event.changes.forEach { change ->
        val id = change.id.value
        when {
            change.changedToDownIgnoreConsumed() -> onDown(id, change.position, change.uptimeMillis)
            change.changedToUpIgnoreConsumed() ->
                // Compose reports a cancelled gesture as an "up" that is already consumed.
                if (change.isConsumed) onCancel(id) else onUp(id, change.position, change.uptimeMillis)
            change.pressed -> onMove(id, change.position)
        }
        change.consume()
    }
}

/** All keys at rest. In its own layer, so highlighting a key does not redraw the others. */
@Composable
private fun KeyLayer(
    geometry: KeyboardGeometry,
    touchGeometry: () -> KeyboardGeometry,
    hasNumberRow: Boolean,
    isCapsLockOn: () -> Boolean,
    isUppercase: (() -> Boolean)?,
    style: KeyboardKeyStyle,
    spaceBar: SpaceBarLabel,
    controller: KeyTouchController,
    input: KeyboardKeyInput
) {
    val textMeasurer = rememberTextMeasurer(cacheSize = 128)
    Layout(
        modifier = Modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        },
        content = {
            geometry.keys.forEachIndexed { index, bounds ->
                Key(
                    index = index,
                    bounds = bounds,
                    touchGeometry = touchGeometry,
                    hint = hintFor(bounds.key, style, hasNumberRow),
                    hasAlternatives = alternativesFor(bounds.key, style, hasNumberRow).isNotEmpty(),
                    isCapsLockOn = isCapsLockOn,
                    isUppercase = isUppercase,
                    isPad = geometry.isPad,
                    style = style,
                    spaceBar = spaceBar,
                    textMeasurer = textMeasurer,
                    controller = controller,
                    input = input
                )
            }
        }
    ) { measurables, _ ->
        val placeables = measurables.mapIndexed { index, measurable ->
            val touch = geometry.keys[index].touch
            measurable.measure(
                Constraints.fixed(
                    touch.right.roundToInt() - touch.left.roundToInt(),
                    touch.bottom.roundToInt() - touch.top.roundToInt()
                )
            )
        }
        layout(geometry.width.roundToInt(), geometry.height.roundToInt()) {
            placeables.forEachIndexed { index, placeable ->
                val touch = geometry.keys[index].touch
                placeable.place(touch.left.roundToInt(), touch.top.roundToInt())
            }
        }
    }
}

@Composable
private fun Key(
    index: Int,
    bounds: KeyBounds,
    touchGeometry: () -> KeyboardGeometry,
    hint: String?,
    hasAlternatives: Boolean,
    isCapsLockOn: () -> Boolean,
    isUppercase: (() -> Boolean)?,
    isPad: Boolean,
    style: KeyboardKeyStyle,
    spaceBar: SpaceBarLabel,
    textMeasurer: TextMeasurer,
    controller: KeyTouchController,
    input: KeyboardKeyInput
) {
    val key = bounds.key
    val colors = style.colors
    val isShiftKey = key.role == KeyboardKeyRole.SHIFT
    val isLetterKey = key.role == KeyboardKeyRole.CHARACTER && key.label.length == 1 && key.label[0].isLetter()
    val shiftOffIcon = if (isShiftKey) rememberVectorPainter(ImageVector.vectorResource(R.drawable.arrow)) else null
    val shiftOnIcon = if (isShiftKey) rememberVectorPainter(ImageVector.vectorResource(R.drawable.arrow_up)) else null
    val icon = if (isShiftKey) null else keyIcon(key)?.let { rememberVectorPainter(it) }
    val offersSwitch = key.role == KeyboardKeyRole.EMOJI && style.offersKeyboardSwitch
    val switchIcon = if (offersSwitch) rememberVectorPainter(Icons.Outlined.Language) else null
    val switchLabel = if (offersSwitch) stringResource(R.string.key_switch_keyboard) else null
    val text = if (icon != null || isShiftKey) "" else keyText(key, spaceBar)
    val fontSize = keyFontSize(key, text, isPad, style.isLandscape)
    val contentColor = when (key.role) {
        KeyboardKeyRole.ENTER -> colors.onActionColor
        KeyboardKeyRole.SPACE -> colors.hintColor
        else -> colors.iconColor
    }
    val shiftOffDesc = if (isShiftKey) stringResource(R.string.key_shift_off) else ""
    val shiftOnDesc = if (isShiftKey) stringResource(R.string.key_shift_on) else ""
    val capsLockDesc = if (isShiftKey) stringResource(R.string.key_caps_lock) else ""
    val baseDescription = if (key.role == KeyboardKeyRole.SPACE && spaceBar.toggleDescription != null) {
        "${localizedDescription(key)}. ${spaceBar.toggleDescription}"
    } else if (isShiftKey) {
        ""
    } else {
        localizedDescription(key)
    }
    val upperDescription = if (isLetterKey) baseDescription.uppercase() else baseDescription
    val lowerDescription = if (isLetterKey) baseDescription.lowercase() else baseDescription
    Spacer(
        modifier = Modifier
            .semantics {
                contentDescription = when {
                    isShiftKey -> when {
                        isCapsLockOn() -> capsLockDesc
                        isUppercase?.invoke() == true || (isUppercase == null && key.label != "shift") -> shiftOnDesc
                        else -> shiftOffDesc
                    }
                    isLetterKey && isUppercase != null -> if (isUppercase()) upperDescription else lowerDescription
                    else -> baseDescription
                }
                role = Role.Button
                onClick {
                    val liveKey = touchGeometry().keys.getOrNull(index)?.key ?: key
                    input.onFeedback(liveKey.role.feedback)
                    input.onAction(liveKey.action)
                    true
                }
                if (hasAlternatives) {
                    onLongClick {
                        val liveBounds = touchGeometry().keys.getOrNull(index) ?: bounds
                        controller.openStickyAlternatives(liveBounds)
                        true
                    }
                } else if (key.role == KeyboardKeyRole.SPACE && spaceBar.toggleDescription != null) {
                    onLongClick {
                        input.onFeedback(FeedbackKind.HOLD)
                        input.onToggleLanguage()
                        true
                    }
                } else if (switchLabel != null) {
                    onLongClick(switchLabel) {
                        input.onFeedback(FeedbackKind.HOLD)
                        input.onSwitchKeyboard()
                        true
                    }
                }
            }
            .drawWithCache {
                val face = bounds.visual.translate(-bounds.touch.left, -bounds.touch.top)
                val textStyle = TextStyle(
                    color = contentColor,
                    fontSize = fontSize,
                    fontWeight = if (key.role == KeyboardKeyRole.CHARACTER) FontWeight.Normal else FontWeight.Medium
                )
                val labelConstraints = Constraints(maxWidth = face.width.roundToInt().coerceAtLeast(0))
                val lowerLabel = if (isLetterKey && isUppercase != null) {
                    textMeasurer.measure(text.lowercase(), textStyle, TextOverflow.Ellipsis, maxLines = 1, constraints = labelConstraints)
                } else {
                    text.takeIf(String::isNotEmpty)?.let {
                        textMeasurer.measure(it, textStyle, TextOverflow.Ellipsis, maxLines = 1, constraints = labelConstraints)
                    }
                }
                val upperLabel = if (isLetterKey && isUppercase != null) {
                    textMeasurer.measure(text.uppercase(), textStyle, TextOverflow.Ellipsis, maxLines = 1, constraints = labelConstraints)
                } else null
                val hintLabel = hint?.let {
                    textMeasurer.measure(it, TextStyle(color = colors.hintColor, fontSize = 10.sp))
                }
                val iconSize = (if (style.isLandscape) 20.dp else 23.dp).toPx()
                onDrawBehind {
                    drawKeyFace(face, keyFaceColor(key, colors), style)
                    val label = if (upperLabel != null && isUppercase?.invoke() == true) upperLabel else lowerLabel
                    label?.let {
                        val nudge = if (hintLabel != null) 1.5.dp.toPx() else 0f
                        drawText(it, topLeft = Offset(face.center.x - it.size.width / 2f, face.center.y - it.size.height / 2f + nudge))
                    }
                    hintLabel?.let {
                        drawText(it, topLeft = Offset(face.right - it.size.width - 4.dp.toPx(), face.top + 1.dp.toPx()))
                    }
                    val drawnIcon = if (isShiftKey) {
                        val active = isCapsLockOn() || (isUppercase?.invoke() ?: (key.label != "shift"))
                        if (active) shiftOnIcon else shiftOffIcon
                    } else icon
                    drawnIcon?.let { drawIcon(it, face.center, iconSize, contentColor) }
                    switchIcon?.let {
                        val size = 10.dp.toPx()
                        val inset = 3.dp.toPx() + size / 2f
                        drawIcon(it, Offset(face.right - inset, face.top + inset), size, colors.hintColor)
                    }
                    if (isShiftKey && isCapsLockOn()) {
                        drawRoundRect(
                            color = contentColor,
                            topLeft = Offset(face.center.x - 6.dp.toPx(), face.bottom - 7.dp.toPx()),
                            size = Size(12.dp.toPx(), 2.5.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx())
                        )
                    }
                }
            }
    )
}

/** Everything that follows a finger. State is read while drawing, so touches never recompose. */
@Composable
private fun TouchOverlay(controller: KeyTouchController, style: KeyboardKeyStyle) {
    val textMeasurer = rememberTextMeasurer(cacheSize = 64)
    Spacer(
        modifier = Modifier
            .matchLayer()
            .drawBehind {
                val touchedKeys = controller.touchedKeys
                touchedKeys.forEach { touched ->
                    drawRoundRect(
                        color = style.colors.pressedOverlay,
                        topLeft = touched.bounds.visual.topLeft,
                        size = touched.bounds.visual.size,
                        cornerRadius = keyCorner(style),
                        alpha = touched.highlight
                    )
                }
                if (style.showPopups) {
                    touchedKeys.forEach { if (it.popup > 0f) drawPreview(it, textMeasurer, style) }
                }
                controller.panel?.let { drawPanel(it, textMeasurer, style) }
            }
    )
}

private fun Modifier.matchLayer(): Modifier = fillMaxWidth().height(0.dp).graphicsLayer(clip = false)

private fun DrawScope.drawPreview(touched: TouchedKey, textMeasurer: TextMeasurer, style: KeyboardKeyStyle) {
    val key = touched.bounds.visual
    val alpha = touched.popup
    val width = maxOf(key.width * 1.3f, 46.dp.toPx())
    val height = (if (style.isLandscape) 46.dp else 54.dp).toPx()
    val left = (key.center.x - width / 2f).coerceIn(2.dp.toPx(), maxOf(2.dp.toPx(), size.width - width - 2.dp.toPx()))
    val top = (key.top - height - 4.dp.toPx()).coerceAtLeast(2.dp.toPx() - KEYBOARD_STRIP_HEIGHT.toPx())
    drawPopup(Rect(left, top, left + width, top + height), style, alpha)
    val label = textMeasurer.measure(
        touched.bounds.key.label,
        TextStyle(color = style.colors.iconColor, fontSize = 30.sp)
    )
    drawText(
        label,
        topLeft = Offset(
            left + (width - label.size.width) / 2f,
            top + (height - label.size.height) / 2f
        ),
        alpha = alpha
    )
}

private fun DrawScope.drawPanel(panel: AlternativesPanel, textMeasurer: TextMeasurer, style: KeyboardKeyStyle) {
    drawPopup(panel.bounds, style)
    panel.items.forEachIndexed { index, item ->
        val left = panel.bounds.left + index * panel.cellWidth
        val isSelected = index == panel.selectedIndex && !panel.isSticky
        if (isSelected) {
            val inset = 3.dp.toPx()
            drawRoundRect(
                color = style.colors.keyActionBackground,
                topLeft = Offset(left + inset, panel.bounds.top + inset),
                size = Size(panel.cellWidth - 2 * inset, panel.bounds.height - 2 * inset),
                cornerRadius = CornerRadius(8.dp.toPx())
            )
        }
        val label = textMeasurer.measure(
            item,
            TextStyle(
                color = if (isSelected) style.colors.onActionColor else style.colors.iconColor,
                fontSize = 23.sp
            )
        )
        drawText(
            label,
            topLeft = Offset(
                left + (panel.cellWidth - label.size.width) / 2f,
                panel.bounds.top + (panel.bounds.height - label.size.height) / 2f
            )
        )
    }
}

private fun DrawScope.drawPopup(bounds: Rect, style: KeyboardKeyStyle, alpha: Float = 1f) {
    val corner = CornerRadius(12.dp.toPx())
    drawRoundRect(
        color = style.colors.keyShadow,
        topLeft = bounds.topLeft.plus(Offset(0f, 2.dp.toPx())),
        size = bounds.size,
        cornerRadius = corner,
        alpha = alpha
    )
    drawRoundRect(style.colors.popupBackground, bounds.topLeft, bounds.size, corner, alpha = alpha)
    drawRoundRect(
        color = style.colors.keyShadow,
        topLeft = bounds.topLeft,
        size = bounds.size,
        cornerRadius = corner,
        style = Stroke(0.75.dp.toPx()),
        alpha = alpha
    )
}

/** Accessible entries for a panel opened by a long-press action instead of a finger. */
@Composable
private fun StickyAlternatives(controller: KeyTouchController) {
    val panel = controller.panel?.takeIf { it.isSticky } ?: return
    val density = LocalDensity.current
    panel.items.forEachIndexed { index, item ->
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (panel.bounds.left + index * panel.cellWidth).roundToInt(),
                        panel.bounds.top.roundToInt()
                    )
                }
                .size(with(density) { panel.cellWidth.toDp() }, with(density) { panel.bounds.height.toDp() })
                .semantics {
                    contentDescription = item
                    role = Role.Button
                    onClick {
                        controller.chooseAlternative(index)
                        true
                    }
                }
        )
    }
}

private fun DrawScope.drawKeyFace(face: Rect, color: Color, style: KeyboardKeyStyle) {
    val corner = keyCorner(style)
    drawRoundRect(style.colors.keyShadow, face.topLeft.plus(Offset(0f, 1.dp.toPx())), face.size, corner)
    drawRoundRect(color, face.topLeft, face.size, corner)
    if (style.showBorders) {
        drawRoundRect(
            color = style.colors.iconColor.copy(alpha = 0.42f),
            topLeft = face.topLeft,
            size = face.size,
            cornerRadius = corner,
            style = Stroke(1.dp.toPx())
        )
    }
}

private fun DrawScope.drawIcon(icon: Painter, center: Offset, iconSize: Float, color: Color) {
    translate(center.x - iconSize / 2f, center.y - iconSize / 2f) {
        with(icon) { draw(Size(iconSize, iconSize), colorFilter = ColorFilter.tint(color)) }
    }
}

private fun Density.keyCorner(style: KeyboardKeyStyle) =
    CornerRadius((if (style.isLandscape) 6.dp else 8.dp).toPx())

private fun keyFaceColor(key: KeyboardKeyDefinition, colors: KeyboardColors): Color = when (key.role) {
    KeyboardKeyRole.CHARACTER, KeyboardKeyRole.SPACE ->
        if (key.isMuted) colors.keyAltBackground else colors.spaceBarBackground
    KeyboardKeyRole.ENTER -> colors.keyActionBackground
    else -> colors.keyAltBackground
}

@Composable
private fun keyIcon(key: KeyboardKeyDefinition): ImageVector? = when (key.role) {
    KeyboardKeyRole.SHIFT -> ImageVector.vectorResource(
        if (key.label == "shift") R.drawable.arrow else R.drawable.arrow_up
    )
    KeyboardKeyRole.DELETE -> Icons.AutoMirrored.Outlined.Backspace
    KeyboardKeyRole.EMOJI -> Icons.Outlined.EmojiEmotions
    KeyboardKeyRole.ENTER -> when (key.contentDescription) {
        "Enter", "Return" -> Icons.AutoMirrored.Filled.KeyboardReturn
        "Send" -> Icons.AutoMirrored.Filled.Send
        "Search" -> Icons.Default.Search
        "Go", "Next" -> Icons.AutoMirrored.Filled.ArrowForward
        "Previous" -> Icons.AutoMirrored.Filled.ArrowBack
        "Done" -> Icons.Default.Check
        else -> null
    }
    else -> null
}

/** What TalkBack reads; characters read as themselves. */
@Composable
internal fun localizedDescription(key: KeyboardKeyDefinition): String = when (key.role) {
    KeyboardKeyRole.CHARACTER -> key.contentDescription
    KeyboardKeyRole.SPACE -> stringResource(R.string.key_space)
    KeyboardKeyRole.DELETE -> stringResource(R.string.key_delete)
    KeyboardKeyRole.EMOJI -> stringResource(R.string.key_emoji)
    KeyboardKeyRole.SHIFT -> stringResource(
        when (key.label) {
            "shift" -> R.string.key_shift_off
            "Shift" -> R.string.key_shift_on
            else -> R.string.key_caps_lock
        }
    )
    KeyboardKeyRole.LAYOUT_SWITCH -> stringResource(
        when (key.label) {
            "symbols" -> R.string.key_symbols
            "?123", "123?" -> R.string.key_numbers
            else -> R.string.key_letters
        }
    )
    KeyboardKeyRole.ENTER -> when (key.contentDescription) {
        "Enter" -> stringResource(R.string.action_enter)
        "Return" -> stringResource(R.string.action_return)
        "Send" -> stringResource(R.string.action_send)
        "Search" -> stringResource(R.string.action_search)
        "Go" -> stringResource(R.string.action_go)
        "Next" -> stringResource(R.string.action_next)
        "Previous" -> stringResource(R.string.action_previous)
        "Done" -> stringResource(R.string.action_done)
        else -> key.contentDescription
    }
}

private fun keyText(key: KeyboardKeyDefinition, spaceBar: SpaceBarLabel): String = when (key.role) {
    KeyboardKeyRole.SPACE -> spaceBar.text
    KeyboardKeyRole.ENTER -> if (key.label == "enter") key.contentDescription else key.label
    KeyboardKeyRole.LAYOUT_SWITCH -> when (key.label) {
        "symbols" -> "=\\<"
        "123?" -> "?123"
        "?ABC", "numbers" -> "ABC"
        else -> key.label
    }
    else -> key.label
}

private fun keyFontSize(
    key: KeyboardKeyDefinition,
    text: String,
    isPad: Boolean,
    isLandscape: Boolean
): TextUnit = when (key.role) {
    KeyboardKeyRole.CHARACTER -> when {
        isPad && text.length > 3 -> 15.sp
        isPad -> if (isLandscape) 21.sp else 24.sp
        isLandscape -> 19.sp
        else -> 22.sp
    }
    KeyboardKeyRole.SPACE -> 13.sp
    else -> when {
        isPad -> 16.sp
        text.length > 5 -> 12.sp
        isLandscape -> 14.sp
        else -> 15.sp
    }
}

@Preview
@Composable
private fun KeyboardPreview() {
    Keyboard(
        keyboardRows = KeyboardLayoutResolver.resolve(EditorSession.Inactive, KeyboardState.NOCAPS).rows,
        keyboardState = KeyboardState.NOCAPS,
        myColor = LightKeyboardColors,
        isLandscape = false,
        onAction = {}
    )
}

@Preview(device = "spec:width=1280dp,height=800dp,dpi=480")
@Composable
private fun KeyboardLandscapePreview() {
    Keyboard(
        keyboardRows = KeyboardLayoutResolver.resolve(EditorSession.Inactive, KeyboardState.SYMBOLS).rows,
        keyboardState = KeyboardState.SYMBOLS,
        myColor = LightKeyboardColors,
        isLandscape = true,
        onAction = {}
    )
}
