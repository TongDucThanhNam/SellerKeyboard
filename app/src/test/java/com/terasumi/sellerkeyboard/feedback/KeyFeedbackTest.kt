package com.terasumi.sellerkeyboard.feedback

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import com.terasumi.sellerkeyboard.settings.KeyboardPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowVibrator

@RunWith(RobolectricTestRunner::class)
class KeyFeedbackTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
    private val shadow: ShadowVibrator = shadowOf(vibrator)

    @Before
    fun aPhoneWithAMotor() = shadow.setHasVibrator(true)

    @After
    fun forget() = ShadowVibrator.reset()

    @Test
    fun aGoodMotor_playsTheClickOfThePhone_asTouchFeedback() {
        shadow.setSupportedPrimitives(CLICK_AND_TICK)
        checkNotNull(KeyVibration.of(context)).play(FeedbackKind.KEY, 255)
        val played = checkNotNull(shadow.primitiveSegmentsInPrimitiveEffects).single()
        assertEquals(VibrationEffect.Composition.PRIMITIVE_CLICK, played.id)
        assertEquals(1f, played.scale, 0.01f)
        val attributes = shadow.vibrationAttributesFromLastVibration as VibrationAttributes
        assertEquals(VibrationAttributes.USAGE_TOUCH, attributes.usage)
    }

    @Test
    fun aPlainMotor_stillVibrates() {
        checkNotNull(KeyVibration.of(context)).play(FeedbackKind.DELETE, 128)
        assertTrue(shadow.isVibrating)
    }

    @Test
    fun aTabletWithoutAMotor_isLeftAlone() {
        shadow.setHasVibrator(false)
        assertNull(KeyVibration.of(context))
    }

    @Test
    fun vibrationThatIsOff_neverPlays() {
        KeyFeedback(context).use { feedback ->
            val off = KeyboardPreferences(hapticEnabled = false)
            feedback.prepare(off)
            feedback.play(FeedbackKind.KEY, off)
        }
        assertFalse(shadow.isVibrating)
    }

    private companion object {
        val CLICK_AND_TICK = listOf(
            VibrationEffect.Composition.PRIMITIVE_CLICK,
            VibrationEffect.Composition.PRIMITIVE_TICK
        )
    }
}
