package com.terasumi.sellerkeyboard.keyboard

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.terasumi.sellerkeyboard.database.database
import com.terasumi.sellerkeyboard.database.SellerReplyTemplateDao
import com.terasumi.sellerkeyboard.seller.SellerReplyTemplate

/** The saved replies, kept for as long as the keyboard is there, whichever panel it shows. */
internal class ReplyLibrary(context: Context) {
    private var lastShown: Pair<Owner, List<SellerReplyTemplate>>? = null

    val dao by lazy { SellerReplyTemplateDao(context.database) }

    /** The list as it was last time, so that the panel does not open empty while it is read again. */
    fun lastShown(owner: Owner): List<SellerReplyTemplate>? = lastShown?.takeIf { it.first == owner }?.second

    fun remember(owner: Owner, replies: List<SellerReplyTemplate>) {
        lastShown = owner to replies
    }

    /** What decides which replies there are, and in which order. */
    data class Owner(val profileId: String, val replyPackId: String?)
}

@Composable
internal fun rememberReplyLibrary(): ReplyLibrary {
    val context = LocalContext.current
    return remember(context) { ReplyLibrary(context) }
}
