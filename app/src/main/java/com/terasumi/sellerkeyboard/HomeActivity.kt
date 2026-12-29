package com.terasumi.sellerkeyboard

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.terasumi.sellerkeyboard.main.AppProfilesScreen
import com.terasumi.sellerkeyboard.main.BoardingScreen
import com.terasumi.sellerkeyboard.main.HomeScreen
import com.terasumi.sellerkeyboard.main.KeyboardSettingsScreen
import com.terasumi.sellerkeyboard.main.ProductsScreen
import com.terasumi.sellerkeyboard.main.ReplyPackScreen
import com.terasumi.sellerkeyboard.main.ReplyTemplatesScreen
import com.terasumi.sellerkeyboard.main.SnippetFormScreen
import com.terasumi.sellerkeyboard.main.screenEnter
import com.terasumi.sellerkeyboard.main.screenExit
import com.terasumi.sellerkeyboard.service.SellerKeyboard
import com.terasumi.sellerkeyboard.ui.theme.SellerKeyboardTheme
import androidx.core.content.ContextCompat

class HomeActivity : ComponentActivity() {
    private val isSellerKeyboardEnabledState = mutableStateOf(false)
    private val showVoicePermissionDisclosure = mutableStateOf(false)
    private val opensSettings = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            isSellerKeyboardEnabledState.value = isSellerKeyboardEnabled(this)
            enableEdgeToEdge() // Enable edge-to-edge display
            setContent {
                SellerKeyboardTheme {
                    MainScreen(
                        isSellerKeyboardEnabled = isSellerKeyboardEnabledState.value,
                        opensSettings = opensSettings.value,
                        onSettingsOpened = { opensSettings.value = false }
                    )
                    if (showVoicePermissionDisclosure.value) {
                        VoicePermissionDisclosure(
                            onContinue = {
                                showVoicePermissionDisclosure.value = false
                                requestPermissions(
                                    arrayOf(Manifest.permission.RECORD_AUDIO),
                                    REQUEST_RECORD_AUDIO_PERMISSION
                                )
                            },
                            onDismiss = { showVoicePermissionDisclosure.value = false }
                        )
                    }
                }
            }
            handleRecordAudioPermissionIntent(intent)
            if (savedInstanceState == null) handleSettingsIntent(intent)
        } catch (_: Exception) {
            // Keep startup failure text-free; the companion screen can be reopened safely.
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleRecordAudioPermissionIntent(intent)
        handleSettingsIntent(intent)
    }

    private fun handleSettingsIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) == true) opensSettings.value = true
    }

    override fun onResume() {
        super.onResume()

        try {
            isSellerKeyboardEnabledState.value = isSellerKeyboardEnabled(this)
        } catch (_: Exception) {
            // Input-method manager failures contain no actionable user-facing state here.
        }
    }

    private fun handleRecordAudioPermissionIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_REQUEST_RECORD_AUDIO_PERMISSION, false) != true) {
            return
        }
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        ) {
            showVoicePermissionDisclosure.value = false
            return
        }
        showVoicePermissionDisclosure.value = true
    }

    companion object {
        private const val EXTRA_REQUEST_RECORD_AUDIO_PERMISSION =
            "com.terasumi.sellerkeyboard.extra.REQUEST_RECORD_AUDIO_PERMISSION"
        private const val EXTRA_OPEN_SETTINGS = "com.terasumi.sellerkeyboard.extra.OPEN_SETTINGS"
        private const val REQUEST_RECORD_AUDIO_PERMISSION = 1001

        /** Opens the keyboard settings, from outside the app. */
        fun keyboardSettingsIntent(context: Context): Intent =
            Intent(context, HomeActivity::class.java)
                .putExtra(EXTRA_OPEN_SETTINGS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Opens the app from the keyboard. */
        fun homeIntent(context: Context): Intent =
            Intent(context, HomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        fun recordAudioPermissionIntent(context: Context): Intent {
            return Intent(context, HomeActivity::class.java).apply {
                putExtra(EXTRA_REQUEST_RECORD_AUDIO_PERMISSION, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        }
    }
}

@Composable
private fun VoicePermissionDisclosure(
    onContinue: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Allow voice input?") },
        text = {
            Text(
                "SellerKeyboard uses the microphone only after you tap Voice. " +
                    "On-device recognition is preferred; the installed speech provider may use " +
                    "the network. A transcript is shown for review and is never sent automatically."
            )
        },
        confirmButton = {
            Button(onClick = onContinue) { Text("Continue") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Not now") }
        }
    )
}

internal object AppRoute {
    const val BOARDING = "boarding"
    const val HOME = "main"
    const val SETTINGS = "settings"
    const val PRODUCTS = "products"
    const val TEMPLATES = "templates"
    const val PROFILES = "profiles"
    const val REPLY_PACKS = "replyPacks"
    const val ADD_SNIPPET = "addSnippet"
    const val EDIT_SNIPPET = "editSnippet/{snippetId}"

    fun editSnippet(id: Int) = "editSnippet/$id"
}

@Composable
fun MainScreen(
    isSellerKeyboardEnabled: Boolean,
    opensSettings: Boolean = false,
    onSettingsOpened: () -> Unit = {}
) {
    val navController = rememberNavController()
    val startDestination = if (isSellerKeyboardEnabled) AppRoute.HOME else AppRoute.BOARDING
    // A second tap while the screen is still leaving would otherwise remove the last one as well.
    val goBack: () -> Unit = { if (navController.previousBackStackEntry != null) navController.popBackStack() }

    LaunchedEffect(isSellerKeyboardEnabled) {
        val currentRoute = navController.currentDestination?.route
        when {
            isSellerKeyboardEnabled && currentRoute == AppRoute.BOARDING -> {
                navController.navigate(AppRoute.HOME) {
                    popUpTo(AppRoute.BOARDING) { inclusive = true }
                }
            }

            !isSellerKeyboardEnabled && currentRoute == AppRoute.HOME -> {
                navController.navigate(AppRoute.BOARDING) {
                    popUpTo(AppRoute.HOME) { inclusive = true }
                }
            }
        }
    }

    LaunchedEffect(opensSettings) {
        if (opensSettings) {
            navController.navigate(AppRoute.SETTINGS) { launchSingleTop = true }
            onSettingsOpened()
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { screenEnter(isForward = true) },
        exitTransition = { screenExit(isForward = true) },
        popEnterTransition = { screenEnter(isForward = false) },
        popExitTransition = { screenExit(isForward = false) }
    ) {
        composable(AppRoute.BOARDING) { BoardingScreen() }
        composable(AppRoute.HOME) { HomeScreen(navController = navController) }
        composable(AppRoute.SETTINGS) { KeyboardSettingsScreen(onBack = goBack) }
        composable(AppRoute.PRODUCTS) { ProductsScreen(onBack = goBack) }
        composable(AppRoute.TEMPLATES) { ReplyTemplatesScreen(onBack = goBack) }
        composable(AppRoute.PROFILES) { AppProfilesScreen(onBack = goBack) }
        composable(AppRoute.REPLY_PACKS) { ReplyPackScreen(onBack = goBack) }
        composable(AppRoute.ADD_SNIPPET) { SnippetFormScreen(snippetId = null, onBack = goBack) }
        composable(
            AppRoute.EDIT_SNIPPET,
            arguments = listOf(navArgument("snippetId") { type = NavType.IntType })
        ) { entry ->
            entry.arguments?.getInt("snippetId")?.let { id ->
                SnippetFormScreen(snippetId = id, onBack = goBack)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
    SellerKeyboardTheme {
        MainScreen(true)
    }
}

@SuppressLint("ServiceCast")
fun isSellerKeyboardEnabled(context: Context): Boolean {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    val enabledInputMethods = imm.enabledInputMethodList

    val sellerKeyboardId = ComponentName(context, SellerKeyboard::class.java)
        .flattenToShortString()

    for (inputMethod in enabledInputMethods) {
        if (inputMethod.id == sellerKeyboardId) {
            return true
        }
    }
    return false
}
