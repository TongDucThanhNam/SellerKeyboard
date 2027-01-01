package com.terasumi.sellerkeyboard.keyboard

import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.terasumi.sellerkeyboard.HomeActivity
import com.terasumi.sellerkeyboard.autofill.InlineAutofillController
import com.terasumi.sellerkeyboard.clipboard.ClipboardRepository
import com.terasumi.sellerkeyboard.feedback.FeedbackKind
import com.terasumi.sellerkeyboard.ime.ActiveImeSurface
import com.terasumi.sellerkeyboard.ime.ContextStripSource
import com.terasumi.sellerkeyboard.autofill.EditorCompletionController
import com.terasumi.sellerkeyboard.autofill.EditorCompletionItem
import com.terasumi.sellerkeyboard.ime.EditorSession
import com.terasumi.sellerkeyboard.ime.EditorTextTracker
import com.terasumi.sellerkeyboard.ime.InputConnectionOps
import com.terasumi.sellerkeyboard.seller.SellerShortcutController
import com.terasumi.sellerkeyboard.settings.KeyboardPreferences
import com.terasumi.sellerkeyboard.settings.KeyboardSettingsRepository
import com.terasumi.sellerkeyboard.suggestion.CandidateController
import com.terasumi.sellerkeyboard.suggestion.CandidateQuery
import com.terasumi.sellerkeyboard.translation.MlKitTranslationController
import com.terasumi.sellerkeyboard.vietnamese.TonePlacement
import com.terasumi.sellerkeyboard.voice.VoiceTypingController
import java.io.File

/**
 * What the keyboard UI needs from the service that shows it.
 *
 * [session], [runtime], [preferences] and [isVietnameseOn] are backed by snapshot state, so a
 * composable that reads one of them recomposes when it changes, and only then.
 */
internal interface KeyboardHost {
    val session: EditorSession
    val runtime: KeyboardRuntimeState
    val preferences: KeyboardPreferences
    val isVietnameseOn: Boolean

    val input: KeyboardInputController
    val clipboard: ClipboardRepository
    val candidates: CandidateController?
    val completions: EditorCompletionController?
    val autofill: InlineAutofillController<View>?
    val shortcuts: SellerShortcutController?
    val voice: VoiceTypingController?
    val translation: MlKitTranslationController?

    /** Settings that are off hide a feature without tearing its controller down. */
    val isClipboardHistoryOn: Boolean
    val isVoiceTypingOn: Boolean
    val isAutofillOn: Boolean

    /** True when the user has other keyboards or languages to switch to. */
    val offersKeyboardSwitch: Boolean

    fun toggleVietnamese()

    /** Opens Android's list of keyboards. */
    fun switchKeyboard()
    fun playKeyFeedback(kind: FeedbackKind = FeedbackKind.KEY)
    fun showSurface(surface: ActiveImeSurface)
    fun reportStripSource(source: ContextStripSource)
    fun commitCompletion(item: EditorCompletionItem)
    fun commitProductImage(imageUrl: String, fallbackText: String)

    /** Inserts a picture that belongs to a saved reply, and returns whether the app took it. */
    fun commitStoredPicture(picture: File): Boolean
    fun openSettings()

    /** Lets the bar of the system below the keys look like a part of the keyboard. */
    fun paintNavigationBar(color: Color, isDark: Boolean) = Unit

    /** Opens the app where replies and products are written. */
    fun openApp()
}

/** Shows the keyboard without a service or an editor, for previews. */
internal class PreviewKeyboardHost(private val context: Context) : KeyboardHost {
    override var session by mutableStateOf(EditorSession.Inactive)
        private set
    private val coordinator = KeyboardRuntimeCoordinator()
    override val runtime: KeyboardRuntimeState get() = coordinator.state.value
    override val preferences: KeyboardPreferences = KeyboardSettingsRepository(context).snapshot()
    override val isVietnameseOn = true
    override val input = KeyboardInputController(
        inputConnectionOps = InputConnectionOps.empty(),
        textTracker = EditorTextTracker(),
        runtime = coordinator,
        sessionProvider = { session },
        options = object : TypingOptions {
            override val isVietnameseOn = true
            override val tonePlacement = TonePlacement.CLASSIC
            override val isDoubleSpacePeriodOn = true
        },
        observer = object : TypingObserver {
            override fun onTextChanged(session: EditorSession, query: CandidateQuery) = Unit
        }
    )
    override val clipboard: ClipboardRepository by lazy { context.clipboardRepository() }
    override val candidates: CandidateController? = null
    override val completions: EditorCompletionController? = null
    override val autofill: InlineAutofillController<View>? = null
    override val shortcuts: SellerShortcutController? = null
    override val voice: VoiceTypingController? = null
    override val translation: MlKitTranslationController? = null
    override val isClipboardHistoryOn = true
    override val isVoiceTypingOn = false
    override val isAutofillOn = false
    override val offersKeyboardSwitch = false

    override fun toggleVietnamese() = Unit
    override fun switchKeyboard() = Unit
    override fun playKeyFeedback(kind: FeedbackKind) = Unit
    override fun showSurface(surface: ActiveImeSurface) {
        session = session.copy(activeSurface = surface)
    }
    override fun reportStripSource(source: ContextStripSource) = Unit
    override fun commitCompletion(item: EditorCompletionItem) = Unit
    override fun commitProductImage(imageUrl: String, fallbackText: String) = Unit
    override fun commitStoredPicture(picture: File) = false
    override fun openSettings() = context.openKeyboardSettings()
    override fun openApp() = context.openHome()
}

internal fun Context.openKeyboardSettings() {
    runCatching {
        startActivity(
            HomeActivity.keyboardSettingsIntent(this)
        )
    }
}

internal fun Context.openHome() {
    runCatching { startActivity(HomeActivity.homeIntent(this)) }
}
