package com.terasumi.sellerkeyboard.database


import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import com.terasumi.sellerkeyboard.MyApplication

/** The one connection of this process. It stays open: opening it again costs more than keeping it. */
internal val Context.database: DatabaseHelper get() = (applicationContext as MyApplication).database

class DatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    init {
        // The keyboard reads replies while the clipboard history is being written.
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(SnippetsTable.SQL_CREATE_TABLE)
        db.execSQL(SellerReplyTemplateTable.SQL_CREATE_TABLE)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.transaction {
            if (oldVersion < 2) {
                db.execSQL(SellerReplyTemplateTable.SQL_CREATE_TABLE)
                db.execSQL(SellerReplyTemplateTable.SQL_MIGRATE_LEGACY_SNIPPETS)
            }
            if (oldVersion in 2 until 3) {
                db.execSQL(SellerReplyTemplateTable.SQL_ADD_REPLY_PACK_COLUMN)
            }
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        db.execSQL(SellerReplyTemplateTable.SQL_CREATE_TABLE)
        runCatching { db.execSQL(SellerReplyTemplateTable.SQL_ADD_REPLY_PACK_COLUMN) }
        db.execSQL(SellerReplyTemplateTable.SQL_MIGRATE_LEGACY_SNIPPETS)
    }

    companion object {
        const val DATABASE_VERSION = 3
        const val DATABASE_NAME = "SellerKeyboard.db"
    }
}
