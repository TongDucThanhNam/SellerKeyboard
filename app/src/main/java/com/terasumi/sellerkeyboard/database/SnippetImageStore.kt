package com.terasumi.sellerkeyboard.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.gson.Gson
import java.io.File
import java.io.IOException
import java.util.UUID

/** The pictures of snippets, kept where Android does not clear them to free space. */
class SnippetImageStore(context: Context) {
    private val cacheDirectory = context.cacheDir
    private val directory = File(context.filesDir, "snippet_images")

    @Throws(IOException::class)
    fun save(bitmap: Bitmap): String {
        directory.mkdirs()
        val file = File(directory, "$FILE_PREFIX${UUID.randomUUID()}$FILE_SUFFIX")
        val isWritten = file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        if (!isWritten) {
            file.delete()
            throw IOException("The picture could not be written")
        }
        return file.absolutePath
    }

    /** The path of a picture that is stored already, or null for one from elsewhere. */
    fun storedPath(uri: Uri): String? {
        if (uri.scheme != "file") return null
        val file = uri.path?.let(::File) ?: return null
        return file.absolutePath.takeIf { file.parentFile == directory && file.isFile }
    }

    /**
     * Moves the pictures that earlier versions left in the cache, and deletes those that no
     * snippet or reply uses any more.
     */
    fun tidy(helper: DatabaseHelper) {
        val database = helper.writableDatabase
        moveOutOfCache(database)
        val references = references(database)
        val newestToDelete = System.currentTimeMillis() - UNUSED_AGE_MILLIS
        pictures(directory)
            // A picture is written before the snippet that uses it.
            .filter { it.lastModified() < newestToDelete }
            .filterNot { picture -> references.any { picture.name in it } }
            .forEach(File::delete)
    }

    private fun moveOutOfCache(database: SQLiteDatabase) {
        val references = references(database)
        pictures(cacheDirectory)
            .filter { picture -> references.any { pathInJson(picture) in it } }
            .forEach { cached ->
                val kept = cached.copyTo(File(directory, cached.name), overwrite = true)
                database.beginTransaction()
                try {
                    REFERENCE_COLUMNS.forEach { (table, column) ->
                        database.execSQL(
                            "UPDATE $table SET $column = REPLACE($column, ?, ?)",
                            arrayOf(pathInJson(cached), pathInJson(kept))
                        )
                    }
                    database.setTransactionSuccessful()
                } finally {
                    database.endTransaction()
                }
                cached.delete()
            }
    }

    /** The columns hold JSON, which escapes some characters, such as the backslashes of a Windows path. */
    private fun pathInJson(file: File): String = Gson().toJson(file.absolutePath).removeSurrounding("\"")

    private fun references(database: SQLiteDatabase): List<String> =
        REFERENCE_COLUMNS.flatMap { (table, column) ->
            database.rawQuery("SELECT $column FROM $table WHERE $column LIKE '%$FILE_PREFIX%'", null).use { cursor ->
                List(cursor.count) { row ->
                    cursor.moveToPosition(row)
                    cursor.getString(0)
                }
            }
        }

    private fun pictures(directory: File): List<File> =
        directory.listFiles { file -> file.name.startsWith(FILE_PREFIX) && file.name.endsWith(FILE_SUFFIX) }
            .orEmpty()
            .toList()

    private companion object {
        const val FILE_PREFIX = "img_"
        const val FILE_SUFFIX = ".jpg"
        const val JPEG_QUALITY = 92
        const val UNUSED_AGE_MILLIS = 60 * 60 * 1000L
        val REFERENCE_COLUMNS = listOf(
            SnippetsTable.TABLE_NAME to SnippetsTable.COLUMN_IMAGE_URLS,
            SellerReplyTemplateTable.TABLE_NAME to SellerReplyTemplateTable.COLUMN_MEDIA_URLS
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
