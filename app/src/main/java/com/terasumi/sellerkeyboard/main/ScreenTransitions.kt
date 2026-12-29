package com.terasumi.sellerkeyboard.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable

/** Screens move a little to the side they go to, so that going on and going back look different. */
internal fun screenEnter(isForward: Boolean): EnterTransition =
    fadeIn(tween(ENTER_MILLIS - EXIT_MILLIS, delayMillis = EXIT_MILLIS)) +
        slideInHorizontally(tween(ENTER_MILLIS, easing = DECELERATE)) { if (isForward) it / SHIFT else -it / SHIFT }

internal fun screenExit(isForward: Boolean): ExitTransition =
    fadeOut(tween(EXIT_MILLIS)) +
        slideOutHorizontally(tween(ENTER_MILLIS, easing = DECELERATE)) { if (isForward) -it / SHIFT else it / SHIFT }

/** A list and the [form] that opens from it, with the same movement as between screens. */
@Composable
internal fun <T : Any> FormSwitch(form: T?, content: @Composable (form: T?) -> Unit) {
    AnimatedContent(
        targetState = form,
        contentKey = { it != null },
        transitionSpec = {
            val isForward = targetState != null
            screenEnter(isForward) togetherWith screenExit(isForward)
        },
        label = "form"
    ) { content(it) }
}

private const val ENTER_MILLIS = 260
private const val EXIT_MILLIS = 80
private const val SHIFT = 12
private val DECELERATE = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
