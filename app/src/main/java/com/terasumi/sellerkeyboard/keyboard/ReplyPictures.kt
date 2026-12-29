package com.terasumi.sellerkeyboard.keyboard

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.database.decodeThumbnail
import com.terasumi.sellerkeyboard.seller.SellerReplyTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** What the app that is being typed into can do with the pictures of a reply. */
internal data class PictureTarget(
    val acceptsPictures: Boolean,
    /** Returns whether the app took it. */
    val insert: (File) -> Boolean
)

/** The pictures that are kept on this device. A link to a website is not one of them. */
internal fun SellerReplyTemplate.storedPictures(): List<File> =
    mediaUrls.map { File(it.removePrefix("file://")) }.filter(File::isAbsolute)

/**
 * The pictures of a reply. Each one is inserted by its own tap: many chat apps send a picture at
 * once, so it must never leave together with the text.
 */
@Composable
internal fun ReplyPictures(pictures: List<File>, target: PictureTarget, modifier: Modifier = Modifier) {
    val typing = LocalInImeTyping.current
    if (!target.acceptsPictures) {
        Text(
            text = pluralStringResource(R.plurals.replies_pictures_refused, pictures.size, pictures.size),
            color = typing.style.colors.hintColor,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 2,
            modifier = modifier
        )
        return
    }
    var inserted by remember(pictures) { mutableStateOf(emptySet<File>()) }
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(pictures) { index, picture ->
            Picture(
                picture = picture,
                description = stringResource(R.string.replies_insert_picture, index + 1),
                wasInserted = picture in inserted,
                onClick = {
                    typing.onKeyDown()
                    if (target.insert(picture)) inserted = inserted + picture
                }
            )
        }
    }
}

@Composable
private fun Picture(picture: File, description: String, wasInserted: Boolean, onClick: () -> Unit) {
    val colors = LocalInImeTyping.current.style.colors
    val sizePx = with(LocalDensity.current) { PICTURE_SIZE.roundToPx() }
    val bitmap by produceState<Bitmap?>(null, picture, sizePx) {
        value = withContext(Dispatchers.IO) { decodeThumbnail(picture.path, sizePx) }
    }
    Box(
        modifier = Modifier
            .size(PICTURE_SIZE)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.spaceBarBackground)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = description
                selected = wasInserted
            },
        contentAlignment = Alignment.Center
    ) {
        bitmap?.let {
            Image(it.asImageBitmap(), contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (wasInserted) {
            Box(
                Modifier.fillMaxSize().background(colors.keyActionBackground.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = colors.onActionColor)
            }
        }
    }
}

private val PICTURE_SIZE = 52.dp
