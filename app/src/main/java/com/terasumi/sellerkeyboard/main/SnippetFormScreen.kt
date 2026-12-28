package com.terasumi.sellerkeyboard.main

import SnippetsDao
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import com.bumptech.glide.Glide
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.database.DatabaseHelper
import com.terasumi.sellerkeyboard.database.SnippetImageStore
import com.terasumi.sellerkeyboard.database.Snippets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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
            DatabaseHelper(context).use { SnippetsDao(it).fetchSnippetById(snippetId) }
        }
        title = snippet?.title.orEmpty()
        content = snippet?.content.orEmpty()
        pictures = snippet?.imageUrls.orEmpty().map(::pictureLink).distinct()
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

    AppScreen(
        title = stringResource(if (snippetId == null) R.string.add_snippet else R.string.edit_snippet),
        onBack = onBack,
        snackbarHostState = snackbar
    ) {
        item("text") {
            Group {
                GroupContent {
                    FormField(
                        label = stringResource(R.string.snippet_title),
                        value = title,
                        onChange = { title = limit(it, title, MAX_TITLE_LENGTH) },
                        placeholder = stringResource(R.string.snippet_title_placeholder),
                        help = stringResource(R.string.title_helper)
                    )
                    FormField(
                        label = stringResource(R.string.snippet_content),
                        value = content,
                        onChange = { content = limit(it, content, MAX_CONTENT_LENGTH) },
                        placeholder = stringResource(R.string.snippet_content_placeholder),
                        help = "${content.length}/$MAX_CONTENT_LENGTH",
                        minLines = 5
                    )
                }
            }
        }
        item("pictures") {
            Group(title = "${stringResource(R.string.images_section_title)} (${pictures.size}/$MAX_PICTURES)") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    items(pictures, key = { it }) { link ->
                        PictureTile(thumbnails[link], onOpen = { enlarged = link }, onRemove = { remove(link) })
                    }
                    if (pictures.size < MAX_PICTURES) {
                        item("add") { AddPictureTile { picker.launch(PickVisualMediaRequest(ImageOnly)) } }
                    }
                }
            }
        }
        item("save") {
            SaveButton(
                isEnabled = isRead && !isSaving && title.isNotBlank() && content.isNotBlank(),
                onClick = ::save
            )
        }
    }
    enlarged?.let { link -> PictureDialog(link, onDismiss = { enlarged = null }) }
}

@Composable
private fun PictureTile(picture: Bitmap?, onOpen: () -> Unit, onRemove: () -> Unit) {
    Box(
        modifier = Modifier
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
private fun AddPictureTile(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .size(TILE_SIZE)
            .clip(TILE_SHAPE)
            .background(colors.secondaryContainer)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Icon(Icons.Outlined.AddPhotoAlternate, null, tint = colors.onSecondaryContainer)
        Text(
            text = stringResource(R.string.add_images),
            color = colors.onSecondaryContainer,
            style = MaterialTheme.typography.labelMedium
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
    DatabaseHelper(context).use { helper ->
        val dao = SnippetsDao(helper)
        if (id == null) {
            dao.insertSnippet(Snippets(0, title, content, paths))
        } else {
            dao.updateSnippetById(id, title, content, paths)
        }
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

/** Keeps a longer text from elsewhere, such as a restored backup, but does not let it grow. */
private fun limit(text: String, previous: String, max: Int): String = text.take(maxOf(max, previous.length))

/** Snippets keep plain paths. */
private fun pictureLink(stored: String): String =
    if (stored.toUri().scheme.isNullOrEmpty()) Uri.fromFile(File(stored)).toString() else stored

private const val MAX_TITLE_LENGTH = 50
private const val MAX_CONTENT_LENGTH = 1000
private const val MAX_PICTURES = 5
private const val THUMBNAIL_PX = 320

/** Sharp on every phone, while a camera photo would take over 40 MB of memory at full size. */
private const val FULL_SIZE_PX = 2048
private val TILE_SIZE = 96.dp
private val TILE_SHAPE = RoundedCornerShape(12.dp)
