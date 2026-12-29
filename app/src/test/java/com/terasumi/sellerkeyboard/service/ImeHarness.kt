package com.terasumi.sellerkeyboard.service

import android.inputmethodservice.InputMethodService
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.setViewTreeLifecycleOwner
import com.terasumi.sellerkeyboard.R
import kotlinx.coroutines.test.StandardTestDispatcher
import org.robolectric.Robolectric
import org.robolectric.util.ReflectionHelpers

/**
 * The default rule runs the effects of Compose on whichever thread wakes them. The keyboard gets its
 * suggestions from a background thread, which would then lay it out while the main one does too.
 * On a device both happen on the main thread.
 */
@OptIn(ExperimentalTestApi::class)
internal fun imeComposeRule() =
    createAndroidComposeRule<ComponentActivity>(effectContext = StandardTestDispatcher())

/**
 * Runs the real input method service and its real UI against a real EditText, in one process.
 * The system server between them is replaced by [deliverSelection].
 */
internal class ImeHarness(
    private val rule: AndroidComposeTestRule<*, ComponentActivity>,
    private val inputType: Int = EditorInfo.TYPE_CLASS_TEXT or
        EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES or
        EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE,
    private val action: Int = EditorInfo.IME_ACTION_UNSPECIFIED,
    private val takesPictures: Boolean = false,
    prepare: (SellerKeyboard) -> Unit = {}
) {
    val service: SellerKeyboard = Robolectric.buildService(SellerKeyboard::class.java).create().get()
    lateinit var editor: EditText
        private set
    val performedActions = mutableListOf<Int>()
    val pictures = mutableListOf<Uri>()
    private var reported = 0 to 0

    init {
        prepare(service)
        rule.runOnUiThread {
            val activity = rule.activity
            editor = EditText(activity).apply {
                inputType = this@ImeHarness.inputType
                imeOptions = action
                setOnEditorActionListener { _, actionId, _ -> performedActions += actionId; true }
                if (takesPictures) {
                    setOnReceiveContentListener(arrayOf("image/*")) { _, content ->
                        pictures += content.clip.getItemAt(0).uri
                        null
                    }
                }
            }
            val root = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(editor, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
                addView(
                    FrameLayout(activity).apply {
                        val keyboard = service.onCreateInputView()
                        // A service lifecycle never goes past STARTED; compose tests want RESUMED.
                        keyboard.setViewTreeLifecycleOwner(activity)
                        addView(keyboard)
                    },
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                )
            }
            activity.setContentView(root)
            editor.requestFocus()
            startInput(restarting = false)
        }
        rule.waitForIdle()
    }

    val text: String get() = editor.text.toString()

    /** What the framework does when the editor gains focus or restarts its input. */
    fun startInput(restarting: Boolean) {
        val info = EditorInfo()
        val connection = checkNotNull(editor.onCreateInputConnection(info))
        info.packageName = "com.example.chat"
        val framework = InputMethodService::class.java
        ReflectionHelpers.setField(framework, service, "mInputConnection", connection)
        ReflectionHelpers.setField(framework, service, "mStartedInputConnection", connection)
        ReflectionHelpers.setField(framework, service, "mInputEditorInfo", info)
        reported = editor.selectionStart to editor.selectionEnd
        service.onStartInput(info, restarting)
        service.onStartInputView(info, restarting)
    }

    fun type(keys: String) = keys.forEach { key ->
        tap(if (key == ' ') hasDescriptionPrefix(service.getString(R.string.key_space)) else hasContentDescription(key.toString()))
    }

    /** Presses a key of a connected keyboard and returns whether the app would see it. */
    fun pressPhysicalKey(keyCode: Int, metaState: Int = 0): Boolean {
        var reachesApp = false
        rule.runOnUiThread {
            val time = SystemClock.uptimeMillis()
            fun event(action: Int) = KeyEvent(time, time, action, keyCode, 0, metaState)
            reachesApp = !service.onKeyDown(keyCode, event(KeyEvent.ACTION_DOWN))
            check(service.onKeyUp(keyCode, event(KeyEvent.ACTION_UP)) != reachesApp)
        }
        deliverSelection()
        return reachesApp
    }

    fun tap(description: String) = tap(hasContentDescription(description))

    fun tap(matcher: SemanticsMatcher) {
        touch(matcher) { down(center); up() }
        deliverSelection()
    }

    fun touch(matcher: SemanticsMatcher, gesture: TouchInjectionScope.() -> Unit) {
        node(matcher).performTouchInput(gesture)
        rule.waitForIdle()
    }

    /** Clicks before the keyboard gets to draw what the click before has changed. */
    fun clickInOneFrame(vararg matchers: SemanticsMatcher) {
        val clicks = matchers.map { checkNotNull(node(it).fetchSemanticsNode().config[SemanticsActions.OnClick].action) }
        rule.runOnUiThread { clicks.forEach { it() } }
        deliverSelection()
    }

    fun node(matcher: SemanticsMatcher): SemanticsNodeInteraction = rule.onNode(matcher)

    fun centerOf(description: String): Offset =
        node(hasContentDescription(description)).fetchSemanticsNode().boundsInRoot.center

    fun moveCursor(position: Int) {
        rule.runOnUiThread { editor.setSelection(position) }
        deliverSelection()
    }

    fun deliverSelection() {
        rule.runOnUiThread {
            val now = editor.selectionStart to editor.selectionEnd
            if (now == reported) return@runOnUiThread
            val spans = editor.text
            service.onUpdateSelection(
                reported.first,
                reported.second,
                now.first,
                now.second,
                android.view.inputmethod.BaseInputConnection.getComposingSpanStart(spans),
                android.view.inputmethod.BaseInputConnection.getComposingSpanEnd(spans)
            )
            reported = now
        }
        rule.waitForIdle()
    }

    companion object {
        fun hasDescriptionPrefix(prefix: String): SemanticsMatcher =
            hasContentDescription(prefix, substring = true)

    }
}
