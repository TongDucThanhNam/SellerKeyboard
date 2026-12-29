package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Distances in pixels, times in milliseconds. */
internal data class KeyTouchConfig(
    val touchSlop: Float,
    val cursorStep: Float,
    val deleteStep: Float,
    val panelCellWidth: Float,
    val panelCellHeight: Float,
    val panelGap: Float,
    /** Room above the keys in which a popup may be drawn. */
    val headroom: Float,
    val spaceHoldMillis: Long,
    val alternativesHoldMillis: Long = 280,
    val deleteRepeatDelayMillis: Long = 400
)

/** What touches act on. Everything is asked for at touch time, never captured in advance. */
internal interface KeyTouchTarget {
    /** The layout for the current shift state, even if it has not been drawn yet. */
    val geometry: KeyboardGeometry

    fun alternatives(key: KeyboardKeyDefinition): List<String>

    /** Ends the current word and returns the cursor position, or -1 when it is unknown. */
    fun beginCursorGesture(): Int
    fun onKeyDown()
    fun onAction(action: KeyboardAction)
    fun onToggleLanguage()

    /** Whether holding the emoji key leads to the other keyboards of the device. */
    val offersKeyboardSwitch: Boolean
    fun onSwitchKeyboard()
}

/** The row of extra characters above a held key. */
@Stable
internal class AlternativesPanel(
    val items: List<String>,
    val defaultIndex: Int,
    val bounds: Rect,
    /** Opened from TalkBack: it stays until an entry is chosen instead of following a finger. */
    val isSticky: Boolean
) {
    var selectedIndex by mutableIntStateOf(defaultIndex)

    val cellWidth: Float get() = bounds.width / items.size

    companion object {
        fun open(
            anchor: Rect,
            items: List<String>,
            surfaceWidth: Float,
            config: KeyTouchConfig,
            isSticky: Boolean
        ): AlternativesPanel {
            // The first entry sits right above the finger; the rest grow towards the middle.
            val growsLeft = anchor.center.x > surfaceWidth / 2f
            val ordered = if (growsLeft) items.reversed() else items
            val defaultIndex = if (growsLeft) items.lastIndex else 0
            val cellWidth = minOf(config.panelCellWidth, surfaceWidth / items.size)
            val width = cellWidth * items.size
            val left = (anchor.center.x - (defaultIndex + 0.5f) * cellWidth)
                .coerceIn(0f, (surfaceWidth - width).coerceAtLeast(0f))
            val top = (anchor.top - config.panelGap - config.panelCellHeight)
                .coerceAtLeast(-config.headroom)
            return AlternativesPanel(
                items = ordered,
                defaultIndex = defaultIndex,
                bounds = Rect(left, top, left + width, top + config.panelCellHeight),
                isSticky = isSticky
            )
        }
    }
}

/**
 * Turns the touches on the whole key area into actions.
 *
 * One handler sees every finger, which per-key handlers cannot: when a second finger lands before
 * the first is lifted, the first key is typed right away, so fast typing keeps its order.
 */
@Stable
internal class KeyTouchController(
    private val scope: CoroutineScope,
    private val config: KeyTouchConfig,
    private val target: KeyTouchTarget
) {
    /** Keys under a finger. Read it while drawing only; it changes on every touch. */
    var pressedKeys by mutableStateOf<List<KeyBounds>>(emptyList())
        private set
    var previewKey by mutableStateOf<KeyBounds?>(null)
        private set
    var panel by mutableStateOf<AlternativesPanel?>(null)
        private set

    private val presses = LinkedHashMap<Long, Press>()
    private var previewJob: Job? = null

    private class Press(var bounds: KeyBounds, val start: Offset, val startMillis: Long) {
        var timer: Job? = null
        var isFinished = false

        /** The key already did its work when it was touched, like Shift. */
        var isModifier = false
        var hasRepeated = false

        /** Where the cursor was when a space or delete drag began. */
        var dragOrigin: Int? = null
        var dragSteps = 0

        val role: KeyboardKeyRole get() = bounds.key.role
        val isDragging: Boolean get() = dragOrigin != null
    }

    fun onDown(id: Long, position: Offset, uptimeMillis: Long) {
        val openPanel = panel
        if (openPanel?.isSticky == true) {
            panel = null
            if (openPanel.bounds.contains(position)) {
                chooseAlternative(openPanel, indexAt(openPanel, position))
            }
            return
        }
        if (cancelDrags()) return
        commitEarlierFingers(uptimeMillis)
        val bounds = target.geometry.keyAt(position) ?: return
        val press = Press(bounds, position, uptimeMillis)
        presses[id] = press
        target.onKeyDown()
        when (press.role) {
            KeyboardKeyRole.CHARACTER -> startHoldingCharacter(press)
            KeyboardKeyRole.DELETE -> startRepeatingDelete(press)
            KeyboardKeyRole.SHIFT, KeyboardKeyRole.LAYOUT_SWITCH -> {
                press.isModifier = true
                target.onAction(bounds.key.action)
            }
            else -> Unit
        }
        refreshPressedKeys()
    }

    fun onMove(id: Long, position: Offset) {
        val press = presses[id]?.takeUnless { it.isFinished } ?: return
        when (press.role) {
            KeyboardKeyRole.CHARACTER -> moveOnCharacter(press, position)
            KeyboardKeyRole.SPACE -> dragCursor(press, position)
            KeyboardKeyRole.DELETE -> dragDelete(press, position)
            else -> Unit
        }
    }

    fun onUp(id: Long, position: Offset, uptimeMillis: Long) {
        val press = presses.remove(id) ?: return
        press.timer?.cancel()
        if (!press.isFinished) release(press, position, uptimeMillis)
        refreshPressedKeys()
    }

    /** The gesture was taken away, for example by the system or by the keyboard closing. */
    fun onCancel(id: Long) {
        val press = presses.remove(id) ?: return
        cancel(press)
        refreshPressedKeys()
    }

    fun cancelAll() {
        presses.keys.toList().forEach(::onCancel)
        panel = null
        previewKey = null
    }

    fun openStickyAlternatives(bounds: KeyBounds) {
        val items = target.alternatives(bounds.key)
        if (items.isNotEmpty()) panel = openPanel(bounds, items, isSticky = true)
    }

    fun chooseAlternative(index: Int) {
        val current = panel ?: return
        panel = null
        chooseAlternative(current, index)
    }

    private fun release(press: Press, position: Offset, uptimeMillis: Long) {
        if (press.isModifier) {
            slideFromModifier(press, position)
            return
        }
        when (press.role) {
            KeyboardKeyRole.SPACE -> when {
                press.isDragging -> target.onAction(KeyboardAction.FinishCursorMove)
                uptimeMillis - press.startMillis >= config.spaceHoldMillis -> target.onToggleLanguage()
                else -> target.onAction(press.bounds.key.action)
            }
            KeyboardKeyRole.ENTER, KeyboardKeyRole.EMOJI -> when {
                // Sliding off takes the press back: sending by accident cannot be undone.
                !isStillOn(press.bounds, position) -> Unit
                press.role == KeyboardKeyRole.EMOJI && target.offersKeyboardSwitch &&
                    uptimeMillis - press.startMillis >= config.spaceHoldMillis -> target.onSwitchKeyboard()
                else -> target.onAction(press.bounds.key.action)
            }
            else -> commit(press, uptimeMillis)
        }
    }

    /**
     * Types what [press] stands for, without the parts that only make sense on release.
     *
     * A busy main thread can run the hold timer before it sees that the finger was lifted long
     * ago. The times of the touches tell a tap from a hold also then.
     */
    private fun commit(press: Press, uptimeMillis: Long) {
        press.timer?.cancel()
        press.isFinished = true
        when (press.role) {
            KeyboardKeyRole.CHARACTER -> {
                val openPanel = panel
                panel = null
                if (openPanel != null && uptimeMillis - press.startMillis >= config.alternativesHoldMillis) {
                    chooseAlternative(openPanel, openPanel.selectedIndex)
                } else {
                    target.onAction(press.bounds.key.action)
                }
            }
            KeyboardKeyRole.DELETE -> when {
                press.isDragging -> if (press.dragSteps > 0) target.onAction(press.bounds.key.action)
                !press.hasRepeated -> target.onAction(press.bounds.key.action)
            }
            else -> target.onAction(press.bounds.key.action)
        }
    }

    private fun commitEarlierFingers(uptimeMillis: Long) {
        presses.values.filterNot { it.isFinished || it.isModifier }.forEach { commit(it, uptimeMillis) }
    }

    private fun cancel(press: Press) {
        press.timer?.cancel()
        if (press.isFinished) return
        press.isFinished = true
        if (press.role == KeyboardKeyRole.CHARACTER) panel = null
        press.dragOrigin?.let { target.onAction(KeyboardAction.RestoreCursor(it)) }
    }

    /** A second finger during a cursor or delete drag means the user wants out of it. */
    private fun cancelDrags(): Boolean {
        val dragging = presses.values.filter { it.isDragging && !it.isFinished }
        dragging.forEach(::cancel)
        if (dragging.isNotEmpty()) refreshPressedKeys()
        return dragging.isNotEmpty()
    }

    private fun startHoldingCharacter(press: Press) {
        press.timer?.cancel()
        val bounds = press.bounds
        val items = target.alternatives(bounds.key)
        if (items.isEmpty()) return
        press.timer = scope.launch {
            delay(config.alternativesHoldMillis)
            panel = openPanel(bounds, items, isSticky = false)
            refreshPressedKeys()
        }
    }

    private fun moveOnCharacter(press: Press, position: Offset) {
        val openPanel = panel
        if (openPanel != null) {
            val cells = ((position.x - press.start.x) / openPanel.cellWidth).roundToInt()
            openPanel.selectedIndex = (openPanel.defaultIndex + cells).coerceIn(openPanel.items.indices)
            return
        }
        if (isStillOn(press.bounds, position)) return
        val next = target.geometry.keyAt(position) ?: return
        if (next.key.role != KeyboardKeyRole.CHARACTER) return
        press.bounds = next
        startHoldingCharacter(press)
        refreshPressedKeys()
    }

    private fun startRepeatingDelete(press: Press) {
        press.timer = scope.launch {
            delay(config.deleteRepeatDelayMillis)
            var count = 0
            while (true) {
                press.hasRepeated = true
                val byWord = count >= LETTERS_BEFORE_WORDS
                target.onAction(if (byWord) KeyboardAction.DeleteWord else press.bounds.key.action)
                delay(if (byWord) DELETE_WORD_INTERVAL_MS else DELETE_INTERVAL_MS)
                count++
            }
        }
    }

    private fun dragCursor(press: Press, position: Offset) {
        val steps = KeyboardGesturePolicy.cursorSteps(
            horizontalDistancePx = position.x - press.start.x,
            touchSlopPx = config.touchSlop,
            stepPx = config.cursorStep
        )
        if (!press.isDragging) {
            if (steps == 0) return
            press.dragOrigin = target.beginCursorGesture().takeIf { it >= 0 } ?: return
        }
        if (steps == press.dragSteps) return
        press.dragSteps = steps
        target.onAction(
            KeyboardAction.MoveCursorTo((checkNotNull(press.dragOrigin) + steps).coerceAtLeast(0))
        )
    }

    private fun dragDelete(press: Press, position: Offset) {
        if (press.hasRepeated) return
        val count = KeyboardGesturePolicy.deletePreviewCount(
            horizontalDistancePx = position.x - press.start.x,
            touchSlopPx = config.touchSlop,
            stepPx = config.deleteStep
        )
        if (!press.isDragging) {
            if (count == 0) return
            press.timer?.cancel()
            press.dragOrigin = target.beginCursorGesture().takeIf { it >= 0 } ?: return
        }
        if (count == press.dragSteps) return
        press.dragSteps = count
        val origin = checkNotNull(press.dragOrigin)
        target.onAction(
            if (count == 0) {
                KeyboardAction.RestoreCursor(origin)
            } else {
                KeyboardAction.PreviewDeleteBackward(graphemeCount = count, cursorPosition = origin)
            }
        )
    }

    /** Touching Shift or ?123 and sliding to a key types just that one key. */
    private fun slideFromModifier(press: Press, position: Offset) {
        if (isStillOn(press.bounds, position)) return
        val key = target.geometry.keyAt(position)?.key ?: return
        if (key.role != KeyboardKeyRole.CHARACTER) return
        target.onAction(key.action)
        if (press.role == KeyboardKeyRole.LAYOUT_SWITCH) {
            target.onAction(KeyboardAction.SwitchState(KeyboardState.NOCAPS))
        }
    }

    private fun isStillOn(bounds: KeyBounds, position: Offset): Boolean {
        val slackX = bounds.visual.height * SLIDE_SLACK
        val slackY = bounds.visual.height * SLIDE_SLACK
        return position.x in bounds.touch.left - slackX..bounds.touch.right + slackX &&
            position.y in bounds.touch.top - slackY..bounds.touch.bottom + slackY
    }

    private fun openPanel(bounds: KeyBounds, items: List<String>, isSticky: Boolean) =
        AlternativesPanel.open(
            anchor = bounds.visual,
            items = items,
            surfaceWidth = target.geometry.width,
            config = config,
            isSticky = isSticky
        )

    private fun indexAt(panel: AlternativesPanel, position: Offset): Int =
        ((position.x - panel.bounds.left) / panel.cellWidth).toInt().coerceIn(panel.items.indices)

    private fun chooseAlternative(panel: AlternativesPanel, index: Int) {
        panel.items.getOrNull(index)?.let { target.onAction(KeyboardAction.KeyPress(it)) }
    }

    private fun refreshPressedKeys() {
        val active = presses.values.filterNot { it.isFinished }
        pressedKeys = active.map { it.bounds }
        val preview = active.lastOrNull { it.role == KeyboardKeyRole.CHARACTER }
            ?.bounds
            ?.takeIf { panel == null }
        previewJob?.cancel()
        if (preview != null || panel != null) {
            previewKey = preview
        } else if (previewKey != null) {
            // A quick tap is shorter than the eye needs to read the popup.
            previewJob = scope.launch {
                delay(PREVIEW_LINGER_MS)
                previewKey = null
            }
        }
    }

    private companion object {
        const val DELETE_INTERVAL_MS = 50L
        const val DELETE_WORD_INTERVAL_MS = 140L
        const val LETTERS_BEFORE_WORDS = 18
        const val PREVIEW_LINGER_MS = 60L

        /** How far, in key heights, a finger may leave a key before the press moves on. */
        const val SLIDE_SLACK = 0.35f
    }
}
