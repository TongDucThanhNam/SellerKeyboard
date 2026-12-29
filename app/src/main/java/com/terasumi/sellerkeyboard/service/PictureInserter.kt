package com.terasumi.sellerkeyboard.service

import android.content.ClipDescription
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.inputmethodservice.InputMethodService
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.terasumi.sellerkeyboard.ime.EditorSession
import com.terasumi.sellerkeyboard.ime.PICTURE_MIME_TYPE
import com.terasumi.sellerkeyboard.ime.acceptsPictures
import com.terasumi.sellerkeyboard.seller.ProductImageSourcePolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Hands pictures to the app that is being typed into.
 *
 * Loading one takes time, and by then the user may be in another chat. [currentEditor] tells the
 * text fields apart, so that a late picture, or the text in its place, never lands there.
 */
internal class PictureInserter(
    private val service: InputMethodService,
    private val scope: CoroutineScope,
    private val session: () -> EditorSession,
    private val currentEditor: () -> Long,
    private val insertText: (String) -> Unit
) {
    /** Inserts the picture behind [imageUrl], or [fallbackText] when that is not possible. */
    fun insertFromWeb(imageUrl: String, fallbackText: String, allowTestSource: Boolean = false) {
        val editor = currentEditor()
        fun insertFallback() {
            if (currentEditor() == editor) insertText(fallbackText)
        }
        if (!isAllowedSource(imageUrl, allowTestSource) || !session().acceptsPictures()) {
            insertFallback()
            return
        }
        Glide.with(service).load(imageUrl).into(object : CustomTarget<Drawable>() {
            override fun onResourceReady(resource: Drawable, transition: Transition<in Drawable>?) {
                val bitmap = (resource as? BitmapDrawable)?.bitmap
                if (bitmap == null) {
                    insertFallback()
                    return
                }
                scope.launch {
                    val file = try {
                        withContext(Dispatchers.IO) { writeShared(bitmap) }
                    } catch (error: IOException) {
                        Log.e(TAG, "Picture could not be written: ${error.javaClass.simpleName}")
                        null
                    }
                    if (file == null || !insert(file, editor, "Seller product image")) insertFallback()
                }
            }

            override fun onLoadFailed(errorDrawable: Drawable?) = insertFallback()

            override fun onLoadCleared(placeholder: Drawable?) = Unit
        })
    }

    /** Inserts a picture that the app keeps itself. */
    fun insertStored(file: File): Boolean =
        session().acceptsPictures() && file.isFile && insert(file, currentEditor(), "Seller reply image")

    private fun insert(file: File, editor: Long, description: String): Boolean {
        if (currentEditor() != editor) return false
        val connection = service.currentInputConnection ?: return false
        val info = service.currentInputEditorInfo ?: return false
        return try {
            InputConnectionCompat.commitContent(
                connection,
                info,
                InputContentInfoCompat(
                    FileProvider.getUriForFile(service, FILE_AUTHORITY, file),
                    ClipDescription(description, arrayOf(PICTURE_MIME_TYPE)),
                    null
                ),
                InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                null
            )
        } catch (error: RuntimeException) {
            Log.e(TAG, "The app rejected the picture: ${error.javaClass.simpleName}")
            false
        }
    }

    @Throws(IOException::class)
    private fun writeShared(bitmap: Bitmap): File {
        val directory = File(service.cacheDir, "seller_product_shares").apply { mkdirs() }
        directory.listFiles()
            ?.sortedByDescending(File::lastModified)
            ?.drop(MAX_SHARED_FILES - 1)
            ?.forEach(File::delete)
        return File.createTempFile("product_", ".jpg", directory).also { file ->
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        }
    }

    private fun isAllowedSource(imageUrl: String, allowTestSource: Boolean): Boolean {
        if (ProductImageSourcePolicy.evaluate(imageUrl, sellerAuthorized = true).canShare) return true
        if (!allowTestSource) return false

        val uri = imageUrl.toUri()
        if (uri.scheme.equals("http", ignoreCase = true) &&
            uri.host == "127.0.0.1" && uri.port == TEST_IMAGE_PORT
        ) {
            return true
        }
        val path = uri.path
        if (!uri.scheme.equals("file", ignoreCase = true) || path.isNullOrBlank()) return false
        return runCatching {
            File(path).canonicalFile.toPath().startsWith(service.cacheDir.canonicalFile.toPath())
        }.getOrDefault(false)
    }

    private companion object {
        const val TAG = "PictureInserter"
        const val FILE_AUTHORITY = "com.terasumi.sellerkeyboard.fileprovider"
        const val MAX_SHARED_FILES = 5
        const val TEST_IMAGE_PORT = 18080
    }
}
