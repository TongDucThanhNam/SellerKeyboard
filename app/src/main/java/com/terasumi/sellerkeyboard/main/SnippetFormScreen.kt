package com.terasumi.sellerkeyboard.main

import SnippetsDao
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import com.bumptech.glide.Glide
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.database.database
import com.terasumi.sellerkeyboard.database.SnippetImageStore
import com.terasumi.sellerkeyboard.database.Snippets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class SnippetText(
    val title: String = "",
    val content: String = "",
    val pictures: List<String> = emptyList()
) {
    companion object {
        val Saver = listSaver<SnippetText, String>(
            save = { listOf(it.title, it.content) + it.pictures },
            restore = { SnippetText(it[0], it[1], it.drop(2)) }
        )
    }
}

/** Writes a new snippet, or changes the one with [snippetId]. */
@Composable
internal fun SnippetFormScreen(snippetId: Int?, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var title by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    /** Links to the pictures, in their order. */
    var pictures by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var isRead by rememberSaveable { mutableStateOf(snippetId == null) }
    /** What the form began with, to know whether something would be lost. */
    var saved by rememberSaveable(stateSaver = SnippetText.Saver) { mutableStateOf(SnippetText()) }
    var isSaving by remember { mutableStateOf(false) }
    val thumbnails = remember { mutableStateMapOf<String, Bitmap>() }
    var enlarged by remember { mutableStateOf<String?>(null) }

    val unreadable = stringResource(R.string.snippet_image_unreadable)
    val removed = stringResource(R.string.image_removed)
    val undo = stringResource(R.string.undo)
    val saveError = stringResource(R.string.snippet_save_error)

    LaunchedEffect(snippetId) {
        if (isRead || snippetId == null) return@LaunchedEffect
        val snippet = withContext(Dispatchers.IO) {
            SnippetsDao(context.database).fetchSnippetById(snippetId)
        }
        saved = SnippetText(
            title = snippet?.title.orEmpty(),
            content = snippet?.content.orEmpty(),
            pictures = snippet?.imageUrls.orEmpty().map(::pictureLink).distinct()
        )
        title = saved.title
        content = saved.content
        pictures = saved.pictures
        isRead = true
    }
    LaunchedEffect(pictures) {
        val missing = pictures.filterNot { it in thumbnails }
        val broken = missing.filter { link ->
            val thumbnail = readPicture(context, link, THUMBNAIL_PX)
            if (thumbnail != null) thumbnails[link] = thumbnail
            thumbnail == null
        }
        if (broken.isNotEmpty()) {
            pictures = pictures - broken.toSet()
            scope.launch { snackbar.showSnackbar(unreadable) }
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_PICTURES)
    ) { uris ->
        pictures = (pictures + uris.map(Uri::toString)).distinct().take(MAX_PICTURES)
    }

    fun remove(link: String) {
        val before = pictures
        pictures = before - link
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val answer = snackbar.showSnackbar(removed, undo, duration = SnackbarDuration.Short)
            if (answer == SnackbarResult.ActionPerformed && link !in pictures) {
                val index = before.indexOf(link).coerceAtMost(pictures.size)
                pictures = (pictures.take(index) + link + pictures.drop(index)).take(MAX_PICTURES)
            }
        }
    }

    fun save() {
        isSaving = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { store(context, snippetId, title.trim(), content.trim(), pictures) }
                onBack()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                isSaving = false
                snackbar.showSnackbar(saveError)
            }
        }
    }

    val hasChanges = title != saved.title || content != saved.content || pictures != saved.pictures
    val leave = rememberFormExit(hasChanges = hasChanges && !isSaving, onLeave = onBack)
    BackHandler(enabled = hasChanges && !isSaving, onBack = leave)
    AppScreen(
        title = stringResource(if (snippetId == null) R.string.add_snippet else R.string.edit_snippet),
        onBack = leave,
        snackbarHostState = snackbar,
        actions = {
            SaveAction(
                isEnabled = isRead && !isSaving && title.isNotBlank() && content.isNotBlank(),
                onClick = ::save
            )
        }
    ) {
        item("text") {
            MessageEditor(
                title = title,
                onTitleChange = { title = it.take(maxOf(MAX_TITLE_LENGTH, title.length)) },
                body = content,
                onBodyChange = { content = it },
                maxBodyLength = MAX_CONTENT_LENGTH
            ) {
                AnimatedVisibility(pictures.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp)
                    ) {
                        items(pictures, key = { it }) { link ->
                            PictureTile(
                                picture = thumbnails[link],
                                onOpen = { enlarged = link },
                                onRemove = { remove(link) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
                FieldDivider()
                EditorFooter(
                    pictureCount = pictures.size,
                    length = content.length,
                    onAddPictures = { picker.launch(PickVisualMediaRequest(ImageOnly)) }
                )
            }
        }
    }
    enlarged?.let { link -> PictureDialog(link, onDismiss = { enlarged = null }) }
}

@Composable
private fun PictureTile(picture: Bitmap?, onOpen: () -> Unit, onRemove: () -> Unit, modifier: Modifier) {
    Box(
        modifier = modifier
            .size(TILE_SIZE)
            .clip(TILE_SHAPE)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = picture != null, onClick = onOpen),
        contentAlignment = Alignment.Center
    ) {
        if (picture == null) {
            CircularProgressIndicator(Modifier.size(24.dp))
        } else {
            Image(
                bitmap = picture.asImageBitmap(),
                contentDescription = stringResource(R.string.preview_image),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        // The touch area is larger than the button that shows.
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(44.dp)
                .clickable(role = Role.Button, onClick = onRemove)
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 12.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Close, stringResource(R.string.remove_image), Modifier.size(16.dp))
        }
    }
}

@Composable
private fun EditorFooter(pictureCount: Int, length: Int, onAddPictures: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onAddPictures, enabled = pictureCount < MAX_PICTURES) {
            Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.size(20.dp))
            val label = stringResource(R.string.add_images)
            Text(
                text = if (pictureCount == 0) label else "$label ($pictureCount/$MAX_PICTURES)",
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = "$length/$MAX_CONTENT_LENGTH",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PictureDialog(link: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val picture by produceState<Bitmap?>(null, link) { value = readPicture(context, link, FULL_SIZE_PX) }
    Dialog(onDismissRequest = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss),
            horizontalArrangement = Arrangement.Center
        ) {
            picture?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = stringResource(R.string.preview_image),
                    modifier = Modifier.clip(TILE_SHAPE)
                )
            } ?: CircularProgressIndicator()
        }
    }
}

/** Reads the pictures one at a time: five photos at full size would not fit in memory together. */
private suspend fun store(context: Context, id: Int?, title: String, content: String, pictures: List<String>) {
    val images = SnippetImageStore(context)
    val paths = pictures.map { link ->
        // Writing a stored picture again would lose quality with every edit.
        images.storedPath(link.toUri()) ?: images.save(loadPicture(context, link, FULL_SIZE_PX))
    }
    val dao = SnippetsDao(context.database)
    if (id == null) {
        dao.insertSnippet(Snippets(0, title, content, paths))
    } else {
        dao.updateSnippetById(id, title, content, paths)
    }
}

/** Null for a picture that cannot be read, so that one broken file does not cost the others. */
private suspend fun readPicture(context: Context, link: String, maxSide: Int): Bitmap? = try {
    loadPicture(context, link, maxSide)
} catch (error: CancellationException) {
    throw error
} catch (_: Exception) {
    null
}

private suspend fun loadPicture(context: Context, link: String, maxSide: Int): Bitmap =
    withContext(Dispatchers.IO) {
        Glide.with(context.applicationContext)
            .asBitmap()
            .load(link.toUri())
            .centerInside()
            .submit(maxSide, maxSide)
            .get()
    }

/**
 * Snippets keep plain paths. Unlike the text of [Uri.fromFile], this link can also be read back
 * when the path starts with a drive letter, as it does in unit tests on Windows.
 */
private fun pictureLink(stored: String): String {
    val file = File(stored)
    if (!file.isAbsolute && !stored.toUri().scheme.isNullOrEmpty()) return stored
    return Uri.Builder().scheme("file").authority("").path(file.absolutePath).build().toString()
}

private const val MAX_TITLE_LENGTH = 50
private const val MAX_CONTENT_LENGTH = 1000
private const val MAX_PICTURES = 5
private const val THUMBNAIL_PX = 320

/** Sharp on every phone, while a camera photo would take over 40 MB of memory at full size. */
private const val FULL_SIZE_PX = 2048
private val TILE_SIZE = 96.dp
private val TILE_SHAPE = RoundedCornerShape(12.dp)
