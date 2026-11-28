package app.kurumi.desktop.player

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerLogicTest {
    @Test fun formatsTime() {
        assertEquals("01:12:04", formatTime(4_324_000))
        assertEquals("00:00:00", formatTime(-5))
        assertEquals("01:58:00", formatTime(7_080_999))
    }

    @Test fun completedThreshold() {
        assertTrue(isCompleted(92, 100))
        assertFalse(isCompleted(91, 100))
        assertFalse(isCompleted(5, 0))
    }

    @Test fun resumeDecision() {
        assertEquals(0L, resumeStartMs(10_000))
        assertEquals(41_000L, resumeStartMs(41_000))
    }

    @Test fun upNextWindow() {
        val d = 1_500_000L
        assertNull(upNextSeconds(d - 31_000, d, true, false))
        assertEquals(10, upNextSeconds(d - 29_000, d, true, false))
        assertEquals(10, upNextSeconds(d - 10_000, d, true, false))
        assertEquals(3, upNextSeconds(d - 2_500, d, true, false))
        assertEquals(0, upNextSeconds(d, d, true, false))
        assertNull(upNextSeconds(d - 5_000, d, false, false))
        assertNull(upNextSeconds(d - 5_000, d, true, true))
        assertNull(upNextSeconds(50_000, 55_000, true, false)) // tiny clips never prompt
    }

    @Test fun speedStepsClampAndLabels() {
        assertEquals(1.25f, stepSpeed(1f, 1))
        assertEquals(0.5f, stepSpeed(0.5f, -1))
        assertEquals(2f, stepSpeed(2f, 1))
        assertEquals("1x", speedLabel(1f))
        assertEquals("0.75x", speedLabel(0.75f))
    }

    @Test fun subtitleCycle() {
        assertNull(nextSubtitleId(emptyList(), null))
        assertEquals(4, nextSubtitleId(listOf(4, 5), null))
        assertEquals(5, nextSubtitleId(listOf(4, 5), 4))
        assertNull(nextSubtitleId(listOf(4, 5), 5))
    }

    @Test fun seekFractionClamps() {
        assertEquals(0.5f, seekFraction(50f, 100f))
        assertEquals(1f, seekFraction(500f, 100f))
        assertEquals(0f, seekFraction(-3f, 100f))
        assertEquals(0f, seekFraction(5f, 0f))
    }

    @Test fun keymap() {
        assertEquals(PlayerAction.TogglePlay, playerActionFor(Key.Spacebar, false))
        assertEquals(PlayerAction.TogglePlay, playerActionFor(Key.K, false))
        assertEquals(PlayerAction.SeekBack, playerActionFor(Key.J, false))
        assertEquals(PlayerAction.SeekForward, playerActionFor(Key.DirectionRight, false))
        assertEquals(PlayerAction.VolumeUp, playerActionFor(Key.DirectionUp, false))
        assertEquals(PlayerAction.ToggleFullscreen, playerActionFor(Key.F, false))
        assertEquals(PlayerAction.Escape, playerActionFor(Key.Escape, false))
        assertEquals(PlayerAction.SpeedUp, playerActionFor(Key.Period, true))
        assertNull(playerActionFor(Key.Period, false))
        assertNull(playerActionFor(Key.Q, false))
    }
}
