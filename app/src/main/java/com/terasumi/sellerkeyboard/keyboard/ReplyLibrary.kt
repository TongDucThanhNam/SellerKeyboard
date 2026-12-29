package com.terasumi.sellerkeyboard.keyboard

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.terasumi.sellerkeyboard.database.DatabaseHelper
import com.terasumi.sellerkeyboard.database.SellerReplyTemplateDao
import com.terasumi.sellerkeyboard.seller.SellerReplyTemplate

/** The saved replies, open for as long as the keyboard is, whichever panel it shows. */
internal class ReplyLibrary(context: Context) : AutoCloseable {
    private val database = lazy { DatabaseHelper(context) }
    private var lastShown: Pair<Owner, List<SellerReplyTemplate>>? = null

    val dao by lazy { SellerReplyTemplateDao(database.value) }

    /** The list as it was last time, so that the panel does not open empty while it is read again. */
    fun lastShown(owner: Owner): List<SellerReplyTemplate>? = lastShown?.takeIf { it.first == owner }?.second

    fun remember(owner: Owner, replies: List<SellerReplyTemplate>) {
        lastShown = owner to replies
    }

    override fun close() {
        if (database.isInitialized()) database.value.close()
    }

    /** What decides which replies there are, and in which order. */
    data class Owner(val profileId: String, val replyPackId: String?)
}

@Composable
internal fun rememberReplyLibrary(): ReplyLibrary {
    val context = LocalContext.current
    val library = remember(context) { ReplyLibrary(context) }
    DisposableEffect(library) { onDispose(library::close) }
    return library
}
