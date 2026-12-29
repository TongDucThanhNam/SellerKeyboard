package com.terasumi.sellerkeyboard.feedback

import android.content.Context
import android.media.AudioManager
import android.os.Process
import com.terasumi.sellerkeyboard.settings.KeyboardPreferences
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/** What just happened under the finger. */
enum class FeedbackKind {
    KEY,
    SPACE,
    DELETE,
    ENTER,

    /** A held delete key took away one more piece. */
    REPEATED_DELETE,

    /** A key was held long enough to do its second job. */
    HOLD,

    /** A drag reached the next letter, word or entry. */
    STEP
}

/**
 * Key vibration and click sound. Both are calls into system services that can take a few
 * milliseconds, so they run on their own thread instead of holding up the key press.
 */
class KeyFeedback(context: Context) : AutoCloseable {
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread({
            // Felt late, a key press feels slow, however fast the letter appears.
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
            task.run()
        }, "key-feedback")
    }
    private val audioManager by lazy { context.getSystemService(AudioManager::class.java) }
    private val vibration by lazy { KeyVibration.of(context) }

    /** Does the slow first-time work, so that the first key is not the one that waits for it. */
    fun prepare(preferences: KeyboardPreferences) = inBackground {
        if (preferences.soundEnabled) audioManager?.loadSoundEffects()
        if (preferences.hapticEnabled) vibration
    }

    fun play(kind: FeedbackKind, preferences: KeyboardPreferences) {
        val sound = soundOf(kind).takeIf { preferences.soundEnabled }
        if (sound == null && !preferences.hapticEnabled) return
        inBackground {
            if (preferences.hapticEnabled) vibration?.play(kind, preferences.hapticStrength)
            if (sound != null) audioManager?.playSoundEffect(sound, preferences.soundVolume)
        }
    }

    override fun close() {
        executor.shutdownNow()
    }

    private fun inBackground(work: () -> Unit) {
        try {
            executor.execute(work)
        } catch (_: RejectedExecutionException) {
            // The owner is shutting down.
        }
    }

    companion object {
        /** The phone's own sounds; holding and dragging are only felt. */
        internal fun soundOf(kind: FeedbackKind): Int? = when (kind) {
            FeedbackKind.KEY -> AudioManager.FX_KEYPRESS_STANDARD
            FeedbackKind.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
            FeedbackKind.DELETE, FeedbackKind.REPEATED_DELETE -> AudioManager.FX_KEYPRESS_DELETE
            FeedbackKind.ENTER -> AudioManager.FX_KEYPRESS_RETURN
            FeedbackKind.HOLD, FeedbackKind.STEP -> null
        }
    }
}
