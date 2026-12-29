package com.terasumi.sellerkeyboard.keyboard

import com.terasumi.sellerkeyboard.ime.CursorTrack
import kotlin.math.abs
import kotlin.math.roundToInt

/** A finger that moves along a [track], from one stop to the next every [step] pixels. */
internal class TrackDrag(private val track: CursorTrack, private val step: Float, startX: Float) {
    private var index = track.origin

    /** Where the finger is in the middle of the current stop. */
    private var centerX = startX

    val origin: Int get() = track.start
    val position: Int get() = track.stops[index]
    val isAtOrigin: Boolean get() = index == track.origin

    /** Returns whether [position] changed. */
    fun moveTo(x: Float): Boolean {
        val offset = (x - centerX) / step
        if (abs(offset) < REACH) return false
        val wanted = index + offset.roundToInt()
        val next = wanted.coerceIn(track.stops.indices)
        // At the end of the text the finger can go on. Way back starts wherever it turns around.
        centerX = if (next == wanted) centerX + (next - index) * step else x
        val hasMoved = next != index
        index = next
        return hasMoved
    }

    private companion object {
        /** More than half a step, or a finger resting between two stops would flicker. */
        const val REACH = 0.6f
    }
}
