package com.terasumi.sellerkeyboard.keyboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex

/** What is below the strip. A page that is on its way out keeps showing what it had. */
internal data class ShownPage(
    val page: KeyboardPage,
    val sessionId: Long,
    val entry: InImeEntryState,
    val customerMessage: String? = null,
    val replyToFill: ReplyToFill? = null
)

/**
 * Moves between the letters and the panels. Only the opacity and the position of finished layers
 * change, and never the height, so the app behind the keyboard is not laid out again.
 *
 * The [letters] stay composed underneath: coming back to them is what happens most, and they have
 * to take the first key at once, even while they are still fading in.
 */
@Composable
internal fun LettersOrPanel(
    shown: ShownPage,
    letters: @Composable (isShown: () -> Boolean) -> Unit,
    panel: @Composable (ShownPage) -> Unit
) {
    val transition = updateTransition(shown, label = "page")
    val isLetters = shown.page == KeyboardPage.Keyboard
    val currentIsLetters by rememberUpdatedState(isLetters)
    val isLettersShown = remember { { currentIsLetters } }
    val lettersAlpha = transition.animateFloat(
        transitionSpec = {
            when {
                isAnotherField() -> snap()
                targetState.page == KeyboardPage.Keyboard -> appearing()
                else -> tween(EXIT_MILLIS)
            }
        },
        label = "letters"
    ) { if (it.page == KeyboardPage.Keyboard) 1f else 0f }

    Box {
        Box(
            Modifier
                .zIndex(if (isLetters) 1f else 0f)
                .fadingLayer(isLetters, lettersAlpha)
                .then(if (isLetters) Modifier else Modifier.clearAndSetSemantics {})
        ) {
            // Passed on without being read, or every switch would compose all the keys again.
            letters(isLettersShown)
        }
        transition.AnimatedContent(
            transitionSpec = {
                val enter = if (isAnotherField()) {
                    EnterTransition.None
                } else {
                    fadeIn(appearing()) + slideInVertically(appearing()) { it / RISE }
                }
                val exit = if (isAnotherField()) ExitTransition.None else fadeOut(tween(EXIT_MILLIS))
                enter togetherWith exit using null
            },
            contentKey = { it.page }
        ) { state ->
            // Takes every touch, so that nothing reaches the page that is fading out below.
            if (state.page != KeyboardPage.Keyboard) Box(Modifier.pointerInput(Unit) {}) { panel(state) }
        }
    }
}

/** The keyboard opened somewhere else: there is nothing to come from. */
private fun Transition.Segment<ShownPage>.isAnotherField() = initialState.sessionId != targetState.sessionId

/** Leaves the content out completely once it cannot be seen any more. */
@Composable
private fun Modifier.fadingLayer(isShown: Boolean, alpha: State<Float>): Modifier {
    val isVisible by remember(alpha) { derivedStateOf { alpha.value > 0f } }
    return layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            if (isShown || isVisible) placeable.placeWithLayer(0, 0) { this.alpha = alpha.value }
        }
    }
}

/** Waits until the page before it is nearly gone, then shows most of itself at once. */
private fun <T> appearing() = tween<T>(ENTER_MILLIS, delayMillis = EXIT_MILLIS - 20, easing = LinearOutSlowInEasing)

private const val ENTER_MILLIS = 130
private const val EXIT_MILLIS = 60

/** The part of its height by which a panel rises while it appears. */
private const val RISE = 14
