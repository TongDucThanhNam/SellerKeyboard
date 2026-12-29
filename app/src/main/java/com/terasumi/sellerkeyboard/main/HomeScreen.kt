package com.terasumi.sellerkeyboard.main

import SnippetsDao
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.terasumi.sellerkeyboard.AppRoute
import com.terasumi.sellerkeyboard.MyApplication
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.backend.ConvexAuthRepository
import com.terasumi.sellerkeyboard.backend.RestorePlan
import com.terasumi.sellerkeyboard.backend.SnippetBackupRepository
import com.terasumi.sellerkeyboard.backend.planSnippetRestore
import com.terasumi.sellerkeyboard.database.DatabaseHelper
import com.terasumi.sellerkeyboard.database.SnippetImageStore
import com.terasumi.sellerkeyboard.database.Snippets
import com.terasumi.sellerkeyboard.ui.theme.SellerKeyboardTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    navController: NavController,
    convexAuthRepository: ConvexAuthRepository? = null,
    snippetBackupRepository: SnippetBackupRepository? = null,
    showCloudBackup: Boolean = false
) {
    val context = LocalContext.current
    val application = context.applicationContext as? MyApplication
    val authRepository = remember(showCloudBackup, application, convexAuthRepository) {
        when {
            !showCloudBackup -> convexAuthRepository
            convexAuthRepository != null -> convexAuthRepository
            else -> application?.convexAuthRepository
        }
    }
    val backupRepository = remember(showCloudBackup, application, snippetBackupRepository) {
        when {
            !showCloudBackup -> snippetBackupRepository
            snippetBackupRepository != null -> snippetBackupRepository
            else -> application?.snippetBackupRepository
        }
    }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // Null until the list has been read once.
    var snippets by remember { mutableStateOf<List<Snippets>?>(null) }
    // Swiped away, but still stored for as long as the deletion can be undone.
    var undoableIds by remember { mutableStateOf(emptySet<Int>()) }
    val visibleSnippets = snippets.orEmpty().filterNot { it.id in undoableIds }
    var signedInEmail by rememberSaveable {
        mutableStateOf(authRepository?.currentSession()?.email.orEmpty())
    }
    var cloudEmail by rememberSaveable {
        mutableStateOf(authRepository?.currentSession()?.email.orEmpty())
    }
    var cloudPassword by rememberSaveable { mutableStateOf("") }
    var isCloudBusy by remember { mutableStateOf(false) }
    var restorePlan by remember { mutableStateOf<RestorePlan?>(null) }

    val cloudUnavailable = stringResource(R.string.cloud_backup_unavailable)
    val cloudRegistered = stringResource(R.string.cloud_backup_registered)
    val cloudLoggedIn = stringResource(R.string.cloud_backup_logged_in)
    val cloudLoggedOut = stringResource(R.string.cloud_backup_logged_out)
    val cloudNoSnippets = stringResource(R.string.cloud_backup_no_snippets)
    val cloudBackupSavedSuffix = stringResource(R.string.cloud_backup_saved_suffix)
    val cloudRestoreEmpty = stringResource(R.string.cloud_restore_empty)
    val cloudRestoreSuccessSuffix = stringResource(R.string.cloud_restore_success_suffix)
    val cloudGenericError = stringResource(R.string.cloud_error_generic)

    val snippetDeleted = stringResource(R.string.snippet_deleted)
    val undo = stringResource(R.string.undo)

    suspend fun refreshSnippets() {
        snippets = withContext(Dispatchers.IO) { fetchDataFromSQLite(context) }
    }

    fun delete(id: Int) {
        undoableIds += id
        scope.launch {
            var isUndone = false
            try {
                snackbarHostState.currentSnackbarData?.dismiss()
                isUndone = snackbarHostState.showSnackbar(
                    message = snippetDeleted,
                    actionLabel = undo,
                    duration = SnackbarDuration.Short
                ) == SnackbarResult.ActionPerformed
            } finally {
                // Also runs when the screen goes away while the message is still showing.
                if (!isUndone) {
                    withContext(NonCancellable + Dispatchers.IO) { deleteDataFromSQLite(context, id) }
                }
            }
            refreshSnippets()
            undoableIds -= id
        }
    }

    fun runCloudOperation(block: suspend () -> String?) {
        if (isCloudBusy) {
            return
        }
        isCloudBusy = true
        scope.launch {
            val message = try {
                block()
            } catch (e: Exception) {
                e.message ?: cloudGenericError
            } finally {
                isCloudBusy = false
            }
            if (!message.isNullOrBlank()) {
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    LaunchedEffect(context) {
        withContext(Dispatchers.IO) {
            runCatching { DatabaseHelper(context).use(SnippetImageStore(context)::tidy) }
        }
        refreshSnippets()
    }

    LaunchedEffect(authRepository) {
        val currentEmail = authRepository?.currentSession()?.email.orEmpty()
        signedInEmail = currentEmail
        if (cloudEmail.isBlank()) {
            cloudEmail = currentEmail
        }
    }

    AppScreen(
        title = stringResource(R.string.app_name),
        onBack = null,
        snackbarHostState = snackbarHostState,
        actions = {
            IconButton(onClick = { navController.navigate(AppRoute.SETTINGS) }) {
                Icon(Icons.Outlined.Tune, stringResource(R.string.tool_settings))
            }
        },
        floatingActionButton = {
            AddButton(
                label = stringResource(R.string.add_snippet),
                onClick = { navController.navigate(AppRoute.ADD_SNIPPET) }
            )
        }
    ) {
        item("try") { TryKeyboard() }
        item("menu") {
            Group {
                LinkRow(
                    title = stringResource(R.string.tool_settings),
                    summary = stringResource(R.string.settings_summary),
                    icon = Icons.Outlined.Keyboard,
                    onClick = { navController.navigate(AppRoute.SETTINGS) }
                )
                LinkRow(
                    title = stringResource(R.string.products),
                    summary = stringResource(R.string.products_summary),
                    icon = Icons.Outlined.Sell,
                    onClick = { navController.navigate(AppRoute.PRODUCTS) }
                )
                LinkRow(
                    title = stringResource(R.string.templates_title),
                    summary = stringResource(R.string.templates_summary),
                    icon = Icons.Outlined.QuestionAnswer,
                    onClick = { navController.navigate(AppRoute.TEMPLATES) }
                )
                LinkRow(
                    title = stringResource(R.string.profiles_title),
                    summary = stringResource(R.string.profiles_summary),
                    icon = Icons.Outlined.Apps,
                    onClick = { navController.navigate(AppRoute.PROFILES) }
                )
                LinkRow(
                    title = stringResource(R.string.pack_title),
                    summary = stringResource(R.string.pack_summary),
                    icon = Icons.Outlined.ImportExport,
                    onClick = { navController.navigate(AppRoute.REPLY_PACKS) }
                )
            }
        }
        if (showCloudBackup) {
            item("cloud") {
                CloudBackupCard(
                    signedInEmail = signedInEmail,
                    email = cloudEmail,
                    password = cloudPassword,
                    isBusy = isCloudBusy,
                    isCloudAvailable = authRepository != null && backupRepository != null,
                    onEmailChange = { cloudEmail = it },
                    onPasswordChange = { cloudPassword = it },
                    onRegister = {
                        runCloudOperation {
                            val repository = authRepository
                                ?: throw IllegalStateException(cloudUnavailable)
                            val session = withContext(Dispatchers.IO) {
                                repository.register(cloudEmail, cloudPassword)
                            }
                            signedInEmail = session.email
                            cloudEmail = session.email
                            cloudPassword = ""
                            cloudRegistered
                        }
                    },
                    onLogin = {
                        runCloudOperation {
                            val repository = authRepository
                                ?: throw IllegalStateException(cloudUnavailable)
                            val session = withContext(Dispatchers.IO) {
                                repository.login(cloudEmail, cloudPassword)
                            }
                            signedInEmail = session.email
                            cloudEmail = session.email
                            cloudPassword = ""
                            cloudLoggedIn
                        }
                    },
                    onLogout = {
                        runCloudOperation {
                            val repository = authRepository
                                ?: throw IllegalStateException(cloudUnavailable)
                            withContext(Dispatchers.IO) {
                                repository.logout()
                            }
                            signedInEmail = ""
                            cloudPassword = ""
                            cloudLoggedOut
                        }
                    },
                    onBackupNow = {
                        runCloudOperation {
                            val repository = backupRepository
                                ?: throw IllegalStateException(cloudUnavailable)
                            val snippets = visibleSnippets
                            if (snippets.isEmpty()) {
                                cloudNoSnippets
                            } else {
                                val savedCount = withContext(Dispatchers.IO) {
                                    repository.backup(snippets)
                                }
                                "$savedCount $cloudBackupSavedSuffix"
                            }
                        }
                    },
                    onRestore = {
                        runCloudOperation {
                            val repository = backupRepository
                                ?: throw IllegalStateException(cloudUnavailable)
                            val remoteSnippets = withContext(Dispatchers.IO) {
                                repository.listBackup()
                            }
                            val plan = planSnippetRestore(
                                remoteSnippets = remoteSnippets,
                                localSnippets = visibleSnippets
                            )
                            if (plan.snippetsToInsert.isEmpty()) {
                                cloudRestoreEmpty
                            } else {
                                restorePlan = plan
                                null
                            }
                        }
                    }
                )
            }
        }
        item("snippets") { SnippetSectionHeader(snippetCount = visibleSnippets.size) }
        if (snippets != null && visibleSnippets.isEmpty()) {
            item("empty") {
                EmptyState(
                    icon = Icons.Outlined.QuestionAnswer,
                    title = stringResource(R.string.empty_snippet_title),
                    message = stringResource(R.string.empty_snippet_description)
                )
            }
        }
        items(visibleSnippets, key = Snippets::id) { snippet ->
            SnippetCard(
                snippet = snippet,
                onClick = { navController.navigate(AppRoute.editSnippet(snippet.id)) },
                onDelete = { delete(snippet.id) },
                modifier = Modifier.animateItem()
            )
        }
    }

    restorePlan?.let { pendingPlan ->
        RestoreBackupDialog(
            restorePlan = pendingPlan,
            isBusy = isCloudBusy,
            onConfirm = {
                runCloudOperation {
                    val insertedCount = withContext(Dispatchers.IO) {
                        insertSnippetsIntoSQLite(context, pendingPlan.snippetsToInsert)
                    }
                    restorePlan = null
                    refreshSnippets()
                    "$insertedCount $cloudRestoreSuccessSuffix"
                }
            },
            onDismiss = { restorePlan = null }
        )
    }
}

/** A field to type in, and the way to this keyboard while another one is selected. */
@Composable
private fun TryKeyboard() {
    val context = LocalContext.current
    // The keyboard picker is a window of its own, so its result is known when the focus returns.
    val hasFocus = LocalWindowInfo.current.isWindowFocused
    val isSelected = remember(hasFocus) { isSelectedKeyboard(context) }
    var text by rememberSaveable { mutableStateOf("") }
    Group {
        FormField(
            label = stringResource(R.string.home_try),
            value = text,
            onChange = { text = it },
            help = stringResource(if (isSelected) R.string.home_try_telex else R.string.home_other_keyboard)
        )
        if (!isSelected) {
            GroupContent {
                Button(
                    onClick = { context.getSystemService(InputMethodManager::class.java)?.showInputMethodPicker() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.home_use_keyboard), Modifier.padding(vertical = 6.dp)) }
            }
        }
    }
}

private fun isSelectedKeyboard(context: Context): Boolean =
    Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        ?.startsWith(context.packageName + "/") == true

@Composable
fun SnippetCard(
    snippet: Snippets,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Not saveable: a card that comes back after undo has to start in its place again.
    val swipe = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled) { it * 0.35f } }
    val deleteLabel = stringResource(R.string.delete_snippet)
    SwipeToDismissBox(
        state = swipe,
        enableDismissFromStartToEnd = false,
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onDelete() },
        backgroundContent = { SwipeBackground(isDeleting = swipe.targetValue == SwipeToDismissBoxValue.EndToStart) },
        modifier = modifier.widthIn(max = CONTENT_WIDTH)
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().semantics {
                customActions = listOf(CustomAccessibilityAction(deleteLabel) { onDelete(); true })
            }
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = snippet.title.ifBlank { stringResource(R.string.snippet_untitled) },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = highlightBlanks(
                            snippet.content.ifBlank { stringResource(R.string.snippet_content_empty) },
                            MaterialTheme.colorScheme.primary
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val imageCount = snippet.imageUrls.count(String::isNotBlank)
                    if (imageCount > 1) {
                        Text(
                            text = pluralStringResource(R.plurals.snippet_images_count, imageCount, imageCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                snippet.imageUrls.firstOrNull(String::isNotBlank)?.let { Thumbnail(it) }
            }
        }
    }
}

@Composable
private fun Thumbnail(path: String) {
    val sizePx = with(LocalDensity.current) { THUMBNAIL_SIZE.roundToPx() }
    val bitmap by produceState<Bitmap?>(null, path, sizePx) {
        value = withContext(Dispatchers.IO) { decodeThumbnail(path, sizePx) }
    }
    bitmap?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = stringResource(R.string.snippet_image),
            modifier = Modifier.size(THUMBNAIL_SIZE).clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop
        )
    }
}

/** Decodes about as many pixels as are shown, instead of the whole photo. */
internal fun decodeThumbnail(path: String, sizePx: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val options = BitmapFactory.Options().apply {
        inSampleSize = Integer.highestOneBit((minOf(bounds.outWidth, bounds.outHeight) / sizePx).coerceAtLeast(1))
    }
    BitmapFactory.decodeFile(path, options)
}.getOrNull()

private val THUMBNAIL_SIZE = 64.dp

private fun deleteDataFromSQLite(context: Context, snippetId: Int) {
    DatabaseHelper(context).use { SnippetsDao(it).deleteSnippetById(snippetId) }
}

private fun insertSnippetsIntoSQLite(context: Context, snippets: List<Snippets>): Int {
    DatabaseHelper(context).use { helper ->
        val dao = SnippetsDao(helper)
        snippets.forEach(dao::insertSnippet)
    }
    return snippets.size
}

fun fetchDataFromSQLite(context: Context): List<Snippets> =
    DatabaseHelper(context).use { SnippetsDao(it).fetchSnippets() }

@Preview(showBackground = true)
@Composable
fun HomeScreenPreview() {
    SellerKeyboardTheme {
        HomeScreen(navController = rememberNavController())
    }
}
