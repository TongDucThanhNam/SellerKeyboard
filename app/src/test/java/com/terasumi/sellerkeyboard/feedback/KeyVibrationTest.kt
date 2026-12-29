package com.terasumi.sellerkeyboard.feedback

import android.media.AudioManager
import android.os.VibrationEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyVibrationTest {
    @Test
    fun aPhoneWithPrimitives_clicksWithTheChosenStrength() {
        assertEquals(
            Pulse.Primitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f),
            pulse(VibratorAbility.PRIMITIVES, FeedbackKind.KEY, 255)
        )
        assertEquals(
            Pulse.Primitive(VibrationEffect.Composition.PRIMITIVE_TICK, 51 / 255f),
            pulse(VibratorAbility.PRIMITIVES, FeedbackKind.STEP, 51)
        )
    }

    @Test
    fun predefinedEffects_followTheStrengthInThreeLevels() {
        assertEquals(
            listOf(VibrationEffect.EFFECT_TICK, VibrationEffect.EFFECT_CLICK, VibrationEffect.EFFECT_HEAVY_CLICK),
            listOf(40, 128, 255).map {
                (pulse(VibratorAbility.PREDEFINED, FeedbackKind.KEY, it) as Pulse.Predefined).id
            }
        )
    }

    @Test
    fun withoutAmplitudeControl_strengthBecomesLength() {
        val (weak, strong) = listOf(1, 255).map {
            pulse(VibratorAbility.ON_OFF, FeedbackKind.KEY, it) as Pulse.OneShot
        }
        assertTrue(weak.millis < strong.millis)
        assertEquals(VibrationEffect.DEFAULT_AMPLITUDE, weak.amplitude)
    }

    @Test
    fun noKind_isEverLongEnoughToBuzz_andStepsAreLighterThanKeys() {
        listOf(VibratorAbility.AMPLITUDE, VibratorAbility.ON_OFF).forEach { ability ->
            listOf(1, 128, 255).forEach { strength ->
                fun millis(kind: FeedbackKind) = (pulse(ability, kind, strength) as Pulse.OneShot).millis
                FeedbackKind.entries.forEach { assertTrue(millis(it) in 1..20) }
                assertTrue(millis(FeedbackKind.STEP) < millis(FeedbackKind.KEY))
                assertTrue(millis(FeedbackKind.REPEATED_DELETE) < millis(FeedbackKind.DELETE))
            }
        }
    }

    @Test
    fun everyKeySoundsLikeItself_andDraggingIsSilent() {
        assertEquals(AudioManager.FX_KEYPRESS_STANDARD, KeyFeedback.soundOf(FeedbackKind.KEY))
        assertEquals(AudioManager.FX_KEYPRESS_SPACEBAR, KeyFeedback.soundOf(FeedbackKind.SPACE))
        assertEquals(AudioManager.FX_KEYPRESS_DELETE, KeyFeedback.soundOf(FeedbackKind.REPEATED_DELETE))
        assertEquals(AudioManager.FX_KEYPRESS_RETURN, KeyFeedback.soundOf(FeedbackKind.ENTER))
        assertNull(KeyFeedback.soundOf(FeedbackKind.STEP))
        assertNull(KeyFeedback.soundOf(FeedbackKind.HOLD))
    }

    private fun pulse(ability: VibratorAbility, kind: FeedbackKind, strength: Int) =
        KeyVibration.pulseFor(ability, kind, strength)
}
