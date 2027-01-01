package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.terasumi.sellerkeyboard.feedback.FeedbackKind
import com.terasumi.sellerkeyboard.ime.CursorTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** Distances in pixels, times in milliseconds. */
internal data class KeyTouchConfig(
    /** How far a finger slides over Space, or away from Delete, before it is more than a sloppy tap. */
    val cursorDragStart: Float,
    val deleteDragStart: Float,
    val cursorStep: Float,
    val deleteStep: Float,
    val panelCellWidth: Float,
    val panelCellHeight: Float,
    val panelGap: Float,
    /** Room above the keys in which a popup may be drawn. */
    val headroom: Float,
    val spaceHoldMillis: Long,
    val alternativesHoldMillis: Long,
    val deleteRepeatDelayMillis: Long = 400
)

/** What touches act on. Everything is asked for at touch time, never captured in advance. */
internal interface KeyTouchTarget {
    /** The layout for the current shift state, even if it has not been drawn yet. */
    val geometry: KeyboardGeometry

    fun hasAlternatives(key: KeyboardKeyDefinition): Boolean = alternatives(key).isNotEmpty()
    fun alternatives(key: KeyboardKeyDefinition): List<String>

    /** Both end the current word; null when there is nothing to drag through. */
    fun beginCursorDrag(): CursorTrack?
    fun beginDeleteDrag(): CursorTrack?
    fun onFeedback(kind: FeedbackKind)
    fun onAction(action: KeyboardAction)

    /** Whether holding Space switches the language. */
    val offersLanguageSwitch: Boolean
    fun onToggleLanguage()

    /** Whether holding the emoji key leads to the other keyboards of the device. */
    val offersKeyboardSwitch: Boolean
    fun onSwitchKeyboard()
}

internal val KeyboardKeyRole.feedback: FeedbackKind
    get() = when (this) {
        KeyboardKeyRole.SPACE -> FeedbackKind.SPACE
        KeyboardKeyRole.DELETE -> FeedbackKind.DELETE
        KeyboardKeyRole.ENTER -> FeedbackKind.ENTER
        else -> FeedbackKind.KEY
    }

/** A key under a finger, or what is left to see of it. Read it while drawing only. */
@Stable
internal class TouchedKey(val bounds: KeyBounds) {
    var isPressed = true
    var highlight by mutableFloatStateOf(1f)
    var popup by mutableFloatStateOf(if (bounds.key.role == KeyboardKeyRole.CHARACTER) 1f else 0f)
    var fadeJob: Job? = null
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
    /** [NOTHING] while the finger is far below the key, which is the way out. */
    var selectedIndex by mutableIntStateOf(defaultIndex)

    val cellWidth: Float get() = bounds.width / items.size

    companion object {
        const val NOTHING = -1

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
    private val target: KeyTouchTarget,
    /** Reports values from 1 to 0 for as long as it is told. */
    private val fadeOut: suspend (millis: Int, onChange: (Float) -> Unit) -> Unit
) {
    /** Keys to highlight, the ones that were touched last on top. */
    var touchedKeys by mutableStateOf<List<TouchedKey>>(emptyList())
        private set
    var panel by mutableStateOf<AlternativesPanel?>(null)
        private set

    private val presses = LinkedHashMap<Long, Press>()

    private class Press(var bounds: KeyBounds, val start: Offset, val startMillis: Long) {
        var timer: Job? = null
        var isFinished = false
        var touchedKey: TouchedKey? = null

        /** The key already did its work when it was touched, like Shift. */
        var isModifier = false

        /** Other keys were used while this modifier was held, so it is over when the finger lifts. */
        var isChorded = false
        var hasRepeated = false
        var drag: TrackDrag? = null
        var canDrag = true

        val role: KeyboardKeyRole get() = bounds.key.role
        val isDragging: Boolean get() = drag != null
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
        var bounds = target.geometry.keyAt(position) ?: return
        if (bounds.key.role == KeyboardKeyRole.CHARACTER && holdShift()) {
            // The same key, now as a capital.
            bounds = target.geometry.keyAt(position) ?: bounds
        }
        val press = Press(bounds, position, uptimeMillis)
        presses[id] = press
        target.onFeedback(press.role.feedback)
        when (press.role) {
            KeyboardKeyRole.CHARACTER -> startHoldingCharacter(press)
            KeyboardKeyRole.DELETE -> startRepeatingDelete(press)
            KeyboardKeyRole.SPACE -> if (target.offersLanguageSwitch) signalHold(press)
            KeyboardKeyRole.EMOJI -> if (target.offersKeyboardSwitch) signalHold(press)
            KeyboardKeyRole.SHIFT, KeyboardKeyRole.LAYOUT_SWITCH -> {
                press.isModifier = true
                target.onAction(bounds.key.action)
            }
            else -> Unit
        }
        highlight(press)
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
        letGo(press)
    }

    /** The gesture was taken away, for example by the system or by the keyboard closing. */
    fun onCancel(id: Long) {
        val press = presses.remove(id) ?: return
        cancel(press)
    }

    fun cancelAll() {
        presses.keys.toList().forEach(::onCancel)
        panel = null
        touchedKeys.forEach { it.fadeJob?.cancel() }
        touchedKeys = emptyList()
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
            if (press.isChorded) endChord(press) else slideFromModifier(press, position)
            return
        }
        when (press.role) {
            KeyboardKeyRole.SPACE -> when {
                press.isDragging -> target.onAction(KeyboardAction.FinishCursorMove)
                target.offersLanguageSwitch &&
                    uptimeMillis - press.startMillis >= config.spaceHoldMillis -> target.onToggleLanguage()
                else -> commit(press, uptimeMillis)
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
        letGo(press)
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
                press.isDragging -> if (press.drag?.isAtOrigin == false) target.onAction(press.bounds.key.action)
                !press.hasRepeated -> target.onAction(press.bounds.key.action)
            }
            else -> target.onAction(press.bounds.key.action)
        }
        // Only now: the second finger can be faster than the lifting of the first after a tap.
        presses.values.filter { it.role == KeyboardKeyRole.LAYOUT_SWITCH }.forEach { it.isChorded = true }
    }

    private fun commitEarlierFingers(uptimeMillis: Long) {
        presses.values.filterNot { it.isFinished || it.isModifier }.forEach { commit(it, uptimeMillis) }
    }

    private fun cancel(press: Press) {
        press.timer?.cancel()
        letGo(press)
        if (press.isFinished) return
        press.isFinished = true
        if (press.role == KeyboardKeyRole.CHARACTER) panel = null
        if (press.isChorded) endChord(press)
        press.drag?.let { target.onAction(KeyboardAction.RestoreCursor(it.origin)) }
    }

    /** A second finger during a cursor or delete drag means the user wants out of it. */
    private fun cancelDrags(): Boolean {
        val dragging = presses.values.filter { it.isDragging && !it.isFinished }
        dragging.forEach(::cancel)
        return dragging.isNotEmpty()
    }

    private fun startHoldingCharacter(press: Press) {
        press.timer?.cancel()
        val bounds = press.bounds
        if (!target.hasAlternatives(bounds.key)) return
        press.timer = scope.launch {
            delay(config.alternativesHoldMillis)
            val items = target.alternatives(bounds.key)
            if (items.isEmpty()) return@launch
            panel = openPanel(bounds, items, isSticky = false)
            press.touchedKey?.popup = 0f
            target.onFeedback(FeedbackKind.HOLD)
        }
    }

    /** Tells that the key does its second job if the finger lifts now. */
    private fun signalHold(press: Press) {
        press.timer = scope.launch {
            delay(config.spaceHoldMillis)
            target.onFeedback(FeedbackKind.HOLD)
        }
    }

    private fun moveOnCharacter(press: Press, position: Offset) {
        val openPanel = panel
        if (openPanel != null) {
            val cells = ((position.x - press.start.x) / openPanel.cellWidth).roundToInt()
            val selected = if (position.y > press.bounds.touch.bottom + press.bounds.visual.height) {
                AlternativesPanel.NOTHING
            } else {
                (openPanel.defaultIndex + cells).coerceIn(openPanel.items.indices)
            }
            if (selected != openPanel.selectedIndex) {
                openPanel.selectedIndex = selected
                target.onFeedback(FeedbackKind.STEP)
            }
            return
        }
        if (isStillOn(press.bounds, position)) return
        val next = target.geometry.keyAt(position) ?: return
        if (next.key.role != KeyboardKeyRole.CHARACTER) return
        press.bounds = next
        startHoldingCharacter(press)
        highlight(press)
    }

    private fun startRepeatingDelete(press: Press) {
        press.timer = scope.launch {
            delay(config.deleteRepeatDelayMillis)
            var count = 0
            while (true) {
                press.hasRepeated = true
                target.onFeedback(FeedbackKind.REPEATED_DELETE)
                val byWord = count >= LETTERS_BEFORE_WORDS
                target.onAction(if (byWord) KeyboardAction.DeleteWord else press.bounds.key.action)
                delay(if (byWord) DELETE_WORD_INTERVAL_MS else DELETE_INTERVAL_MS)
                count++
            }
        }
    }

    private fun dragCursor(press: Press, position: Offset) {
        val distance = position.x - press.start.x
        if (!press.isDragging) {
            if (abs(distance) < config.cursorDragStart) return
            startDrag(press, config.cursorDragStart * sign(distance), config.cursorStep, target::beginCursorDrag)
        }
        val drag = press.drag ?: return
        if (!drag.moveTo(position.x)) return
        target.onFeedback(FeedbackKind.STEP)
        target.onAction(KeyboardAction.MoveCursorTo(drag.position))
    }

    private fun dragDelete(press: Press, position: Offset) {
        if (press.hasRepeated) return
        if (!press.isDragging) {
            if (press.start.x - position.x < config.deleteDragStart) return
            startDrag(press, -config.deleteDragStart, config.deleteStep, target::beginDeleteDrag)
        }
        val drag = press.drag ?: return
        if (!drag.moveTo(position.x)) return
        target.onFeedback(FeedbackKind.STEP)
        target.onAction(
            if (drag.isAtOrigin) {
                KeyboardAction.RestoreCursor(drag.origin)
            } else {
                KeyboardAction.PreviewDelete(start = drag.position, end = drag.origin)
            }
        )
    }

    /** The first step is made at [startDistance], and every further one after another [step]. */
    private fun startDrag(press: Press, startDistance: Float, step: Float, begin: () -> CursorTrack?) {
        if (!press.canDrag) return
        val track = begin()
        if (track == null) {
            press.canDrag = false
            return
        }
        press.timer?.cancel()
        press.drag = TrackDrag(track, step, startX = press.start.x + startDistance - step * sign(startDistance))
    }

    /** Capitals until the finger on Shift lifts. Returns whether that starts now. */
    private fun holdShift(): Boolean {
        val shift = presses.values.firstOrNull { it.role == KeyboardKeyRole.SHIFT && !it.isChorded } ?: return false
        shift.isChorded = true
        target.onAction(KeyboardAction.HoldShift)
        return true
    }

    private fun endChord(press: Press) {
        when (press.role) {
            KeyboardKeyRole.SHIFT -> target.onAction(KeyboardAction.ReleaseShift)
            else -> returnToLetters(press)
        }
    }

    private fun returnToLetters(press: Press) {
        val opened = (press.bounds.key.action as? KeyboardAction.SwitchState)?.newState
        if (opened == KeyboardState.NUMBERS || opened == KeyboardState.SYMBOLS) {
            target.onAction(KeyboardAction.SwitchState(KeyboardState.NOCAPS))
        }
    }

    /** Touching Shift or ?123 and sliding to a key types just that one key. */
    private fun slideFromModifier(press: Press, position: Offset) {
        if (isStillOn(press.bounds, position)) return
        val key = target.geometry.keyAt(position)?.key ?: return
        if (key.role != KeyboardKeyRole.CHARACTER) return
        target.onAction(key.action)
        if (press.role == KeyboardKeyRole.LAYOUT_SWITCH) returnToLetters(press)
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

    /** Shows that a finger is on the key of [press], and no longer on the one before it. */
    private fun highlight(press: Press) {
        letGo(press)
        val key = TouchedKey(press.bounds)
        press.touchedKey = key
        // The same key again starts anew instead of adding to what is fading.
        val kept = ArrayList<TouchedKey>(touchedKeys.size + 1)
        for (existing in touchedKeys) {
            if (!existing.isPressed && existing.bounds.visual == key.bounds.visual) {
                existing.fadeJob?.cancel()
            } else {
                kept.add(existing)
            }
        }
        kept.add(key)
        touchedKeys = kept
    }

    /** Nothing waits for this: the next key can be typed at any time. */
    private fun letGo(press: Press) {
        val key = press.touchedKey ?: return
        press.touchedKey = null
        key.isPressed = false
        key.fadeJob = scope.launch {
            val highlight = launch { fadeOut(HIGHLIGHT_FADE_MS) { key.highlight = it } }
            if (key.popup > 0f) {
                // A quick tap is shorter than the eye needs to read the popup.
                delay(POPUP_LINGER_MS)
                fadeOut(POPUP_FADE_MS) { key.popup = it }
            }
            highlight.join()
            touchedKeys = touchedKeys - key
        }
    }

    private companion object {
        const val DELETE_INTERVAL_MS = 50L
        const val DELETE_WORD_INTERVAL_MS = 140L
        const val LETTERS_BEFORE_WORDS = 18
        const val HIGHLIGHT_FADE_MS = 110
        const val POPUP_LINGER_MS = 50L
        const val POPUP_FADE_MS = 60

        /** How far, in key heights, a finger may leave a key before the press moves on. */
        const val SLIDE_SLACK = 0.35f
    }
}
