package com.terasumi.sellerkeyboard.keyboard

import com.terasumi.sellerkeyboard.ime.CursorTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackDragTest {
    private val track = CursorTrack(stops = (0..10).toList(), origin = 5)

    @Test
    fun everyStep_reachesTheNextStop() {
        val drag = TrackDrag(track, step = 10f, startX = 100f)
        assertTrue(drag.moveTo(110f))
        assertEquals(6, drag.position)
        assertTrue(drag.moveTo(80f))
        assertEquals(3, drag.position)
        assertTrue(drag.moveTo(100f))
        assertTrue(drag.isAtOrigin)
    }

    @Test
    fun aRestingFinger_doesNotFlickerBetweenTwoStops() {
        val drag = TrackDrag(track, step = 10f, startX = 100f)
        assertTrue(drag.moveTo(106.1f))
        repeat(5) {
            assertFalse(drag.moveTo(104.9f))
            assertFalse(drag.moveTo(106.1f))
        }
        assertEquals(6, drag.position)
    }

    @Test
    fun beyondTheEndOfTheText_theWayBackStartsWhereTheFingerTurns() {
        val drag = TrackDrag(track, step = 10f, startX = 100f)
        assertTrue(drag.moveTo(400f))
        assertEquals(10, drag.position)
        assertFalse(drag.moveTo(600f))
        assertTrue(drag.moveTo(590f))
        assertEquals(9, drag.position)
    }
}
