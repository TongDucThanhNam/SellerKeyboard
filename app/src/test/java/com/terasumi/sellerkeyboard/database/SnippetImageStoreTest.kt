package com.terasumi.sellerkeyboard.database

import SnippetsDao
import android.graphics.Bitmap
import android.net.Uri
import com.terasumi.sellerkeyboard.seller.SellerReplyTemplate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class SnippetImageStoreTest {
    private val context = RuntimeEnvironment.getApplication()
    private val store = SnippetImageStore(context)
    private val helper = DatabaseHelper(context)
    private val snippets = SnippetsDao(helper)
    private val replies = SellerReplyTemplateDao(helper)
    private val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)

    @After
    fun close() = helper.close()

    @Test
    fun savedPicture_isOutsideTheCacheAndRecognizedLater() {
        val path = store.save(bitmap)
        assertTrue(File(path).startsWith(context.filesDir))
        assertEquals(path, store.storedPath(Uri.fromFile(File(path))))
        assertNull(store.storedPath(Uri.fromFile(File(context.cacheDir, "img_x.jpg"))))
        assertNull(store.storedPath(Uri.parse("content://media/1")))
    }

    @Test
    fun picturesInTheCache_moveWithTheRepliesThatUseThem() {
        val cached = File(context.cacheDir, "img_old.jpg").apply { writeText("picture") }
        val unrelated = File(context.cacheDir, "img_unused.jpg").apply { writeText("other") }
        val id = snippets.insertSnippet(Snippets(0, "Size", "Bảng size", listOf(cached.absolutePath))).toInt()
        // Changed on the screen for advanced replies since.
        val edited = replies.findById("legacy-$id")!!.copy(title = "Tên mới", tags = listOf("size"))
        replies.upsert(edited)

        store.tidy(helper)

        val path = snippets.fetchSnippetById(id)!!.imageUrls.single()
        assertEquals("picture", File(path).readText())
        assertTrue(File(path).startsWith(context.filesDir))
        assertEquals(edited.copy(mediaUrls = listOf(path)), replies.findById("legacy-$id"))
        assertFalse(cached.exists())
        assertTrue(unrelated.exists())
    }

    @Test
    fun onlyOldPicturesThatNothingUses_areDeleted() {
        val inSnippet = aged(store.save(bitmap))
        val inReply = aged(store.save(bitmap))
        val unused = aged(store.save(bitmap))
        val justWritten = File(store.save(bitmap))
        snippets.insertSnippet(Snippets(0, "Size", "Bảng size", listOf(inSnippet.absolutePath)))
        replies.upsert(
            SellerReplyTemplate(
                id = "copy", title = "Bản sao", body = "Size", mediaUrls = listOf(inReply.absolutePath)
            )
        )

        store.tidy(helper)

        assertEquals(
            listOf(true, true, false, true),
            listOf(inSnippet, inReply, unused, justWritten).map(File::exists)
        )
    }

    private fun aged(path: String) = File(path).apply { setLastModified(System.currentTimeMillis() - 7_200_000) }
}
