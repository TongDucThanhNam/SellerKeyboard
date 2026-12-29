package com.terasumi.sellerkeyboard.feedback

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.VisibleForTesting

/** What a vibration motor can do, the best first. */
internal enum class VibratorAbility {
    /** Clicks and ticks made for this phone, at any strength. */
    PRIMITIVES,

    /** Clicks and ticks made for this phone, in three strengths. */
    PREDEFINED,

    /** On for a while, at any strength. */
    AMPLITUDE,

    /** On for a while. */
    ON_OFF
}

/** One short vibration. */
internal sealed interface Pulse {
    data class Primitive(val id: Int, val scale: Float) : Pulse
    data class Predefined(val id: Int) : Pulse
    data class OneShot(val millis: Long, val amplitude: Int) : Pulse
}

/**
 * Vibration that feels like a click. Switching the motor on for some milliseconds, which works on
 * every phone, feels like a buzz on most of them, so that is only the last resort.
 */
internal class KeyVibration(private val vibrator: Vibrator) {
    private val ability = abilityOf(vibrator)

    fun play(kind: FeedbackKind, strength: Int) {
        val effect = pulseFor(ability, kind, strength).toEffect() ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
            } else {
                vibrator.vibrate(effect)
            }
        } catch (_: SecurityException) {
            // Device policy blocks haptics for the current user or profile.
        }
    }

    private fun Pulse.toEffect(): VibrationEffect? = when (this) {
        is Pulse.Primitive -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            VibrationEffect.startComposition().addPrimitive(id, scale).compose()
        } else {
            null
        }
        is Pulse.Predefined -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(id)
        } else {
            null
        }
        is Pulse.OneShot -> VibrationEffect.createOneShot(millis, amplitude)
    }

    companion object {
        /** Null on a device without a vibration motor. */
        fun of(context: Context): KeyVibration? {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            return vibrator?.takeIf(Vibrator::hasVibrator)?.let(::KeyVibration)
        }

        @VisibleForTesting
        fun abilityOf(vibrator: Vibrator): VibratorAbility = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && vibrator.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_CLICK,
                VibrationEffect.Composition.PRIMITIVE_TICK
            ) -> VibratorAbility.PRIMITIVES
            hasPredefinedEffects(vibrator) -> VibratorAbility.PREDEFINED
            vibrator.hasAmplitudeControl() -> VibratorAbility.AMPLITUDE
            else -> VibratorAbility.ON_OFF
        }

        /** Android 10 has the effects, but cannot tell whether they are made for the phone. */
        private fun hasPredefinedEffects(vibrator: Vibrator): Boolean = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> false
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R -> true
            else -> vibrator.areAllEffectsSupported(
                VibrationEffect.EFFECT_CLICK,
                VibrationEffect.EFFECT_TICK
            ) != Vibrator.VIBRATION_EFFECT_SUPPORT_NO
        }

        /** [strength] is from 1 to 255. Longer than 20 ms would be felt as a buzz. */
        fun pulseFor(ability: VibratorAbility, kind: FeedbackKind, strength: Int): Pulse {
            val share = strength.coerceIn(1, MAX_STRENGTH) / MAX_STRENGTH.toFloat()
            val isLight = kind == FeedbackKind.STEP || kind == FeedbackKind.REPEATED_DELETE
            return when (ability) {
                VibratorAbility.PRIMITIVES -> Pulse.Primitive(
                    id = if (isLight) {
                        VibrationEffect.Composition.PRIMITIVE_TICK
                    } else {
                        VibrationEffect.Composition.PRIMITIVE_CLICK
                    },
                    scale = share.coerceAtLeast(FAINTEST_SCALE)
                )
                VibratorAbility.PREDEFINED -> Pulse.Predefined(
                    when {
                        isLight || share <= 1 / 3f -> VibrationEffect.EFFECT_TICK
                        share <= 2 / 3f -> VibrationEffect.EFFECT_CLICK
                        else -> VibrationEffect.EFFECT_HEAVY_CLICK
                    }
                )
                VibratorAbility.AMPLITUDE -> Pulse.OneShot(
                    millis = if (isLight) 6 else 12,
                    amplitude = strength.coerceIn(1, MAX_STRENGTH)
                )
                VibratorAbility.ON_OFF -> Pulse.OneShot(
                    millis = (if (isLight) 5 + 5 * share else 8 + 12 * share).toLong(),
                    amplitude = VibrationEffect.DEFAULT_AMPLITUDE
                )
            }
        }

        private const val MAX_STRENGTH = 255
        private const val FAINTEST_SCALE = 0.1f
    }
}
