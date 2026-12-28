package com.terasumi.sellerkeyboard.keyboard

import android.content.Context
import com.terasumi.sellerkeyboard.clipboard.ClipboardRepository
import com.terasumi.sellerkeyboard.clipboard.SQLiteClipboardStore
import com.terasumi.sellerkeyboard.database.DatabaseHelper
import com.terasumi.sellerkeyboard.service.SellerKeyboard
import com.terasumi.sellerkeyboard.settings.KeyboardSettingsRepository

internal fun Context.clipboardRepository(): ClipboardRepository {
    return (this as? SellerKeyboard)?.clipboardRepository()
        ?: ClipboardRepository(
            store = SQLiteClipboardStore(DatabaseHelper(this)),
            historyEnabled = { KeyboardSettingsRepository(this).clipboardHistoryEnabled },
            autoDeleteDays = { KeyboardSettingsRepository(this).clipboardAutoDeleteDays }
        ).apply { refresh() }
}
