package com.terasumi.sellerkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Test

class CursorTrackTest {
    @Test
    fun characters_areNeverSplit() {
        val before = "a👩‍💻"
        val after = "🇻🇳b"
        val track = CursorTrack.ofCharacters(before, after, cursor = before.length, reach = 10)
        val end = before.length
        assertEquals(listOf(0, 1, end, end + "🇻🇳".length, end + after.length), track.stops)
        assertEquals(end, track.start)
    }

    @Test
    fun theTrackEndsWithTheText() {
        val track = CursorTrack.ofCharacters("ab", "", cursor = 2, reach = 10)
        assertEquals(listOf(0, 1, 2), track.stops)
        assertEquals(2, track.origin)
    }

    @Test
    fun textInFrontOfWhatWasRead_isLeftAlone() {
        val halfOfAnEmoji = "👍".drop(1) + "ab"
        val track = CursorTrack.ofCharacters(halfOfAnEmoji, "", cursor = 600, reach = 10)
        assertEquals(listOf(598, 599, 600), track.stops)
    }

    @Test
    fun unseenText_hasAStopPerPosition() {
        val hidden = CursorTrack.ofCharacters(before = null, after = null, cursor = 2, reach = 3)
        assertEquals(listOf(0, 1, 2, 3, 4, 5), hidden.stops)
        assertEquals(2, hidden.start)

        // An app that claims there is nothing in front of a cursor that is not at the start.
        val wrong = CursorTrack.ofCharacters(before = "", after = "x", cursor = 2, reach = 3)
        assertEquals(listOf(0, 1, 2, 3), wrong.stops)
    }

    @Test
    fun words_takeTheSpacesBehindThemAlong() {
        val text = "áo này  còn "
        val track = CursorTrack.ofWords(text, cursor = text.length)
        assertEquals(listOf(0, 3, 8, 12), track.stops)
        assertEquals(text.length, track.start)
        assertEquals(listOf(0, 3), CursorTrack.ofWords("   ", cursor = 3).stops)
    }

    @Test
    fun aLongRunWithoutSpaces_startsAtAWholeCharacter() {
        val text = "👍".drop(1) + "👍👍"
        assertEquals(listOf(96, 100), CursorTrack.ofWords(text, cursor = 100).stops)
    }
}
