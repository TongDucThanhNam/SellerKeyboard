package com.terasumi.sellerkeyboard.service

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.terasumi.sellerkeyboard.settings.KeyboardPreferences
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Key vibration and click sound. Both are calls into system services that can take a few
 * milliseconds, so they run on their own thread instead of holding up the key press.
 */
internal class KeyFeedback(context: Context) : AutoCloseable {
    private val executor = Executors.newSingleThreadExecutor { task -> Thread(task, "key-feedback") }
    private val audioManager by lazy { context.getSystemService(AudioManager::class.java) }
    private val vibrator: Vibrator? by lazy {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.takeIf(Vibrator::hasVibrator)
    }

    fun play(preferences: KeyboardPreferences) {
        if (!preferences.soundEnabled && !preferences.hapticEnabled) return
        try {
            executor.execute {
                if (preferences.soundEnabled) {
                    audioManager?.playSoundEffect(
                        AudioManager.FX_KEYPRESS_STANDARD,
                        preferences.soundVolume
                    )
                }
                if (preferences.hapticEnabled) vibrate(preferences.hapticStrength)
            }
        } catch (_: RejectedExecutionException) {
            // The service is shutting down.
        }
    }

    private fun vibrate(strength: Int) {
        try {
            vibrator?.vibrate(VibrationEffect.createOneShot(DURATION_MS, strength))
        } catch (_: SecurityException) {
            // Device policy blocks haptics for the current user or profile.
        }
    }

    override fun close() {
        executor.shutdownNow()
    }

    private companion object {
        const val DURATION_MS = 12L
    }
}
