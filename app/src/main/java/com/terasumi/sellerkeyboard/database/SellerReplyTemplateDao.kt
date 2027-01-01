package com.terasumi.sellerkeyboard.database

import android.content.ContentValues
import android.database.Cursor
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.terasumi.sellerkeyboard.seller.ReplySortMode
import com.terasumi.sellerkeyboard.seller.SellerReplyTemplate
import com.terasumi.sellerkeyboard.seller.SellerSearchNormalizer

class SellerReplyTemplateDao(private val dbHelper: DatabaseHelper) {

    fun upsert(template: SellerReplyTemplate): Boolean {
        val values = template.toValues()
        val rowId = dbHelper.writableDatabase.insertWithOnConflict(
            SellerReplyTemplateTable.TABLE_NAME,
            null,
            values,
            android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
        )
        return rowId >= 0
    }

    fun syncLegacy(id: Int, title: String, body: String, mediaUrls: List<String>): Boolean {
        val stableId = "legacy-$id"
        val values = ContentValues().apply {
            put(SellerReplyTemplateTable.COLUMN_TITLE, title)
            put(SellerReplyTemplateTable.COLUMN_BODY, body)
            put(SellerReplyTemplateTable.COLUMN_MEDIA_URLS, encodeStringList(mediaUrls))
            put(SellerReplyTemplateTable.COLUMN_UPDATED_AT, System.currentTimeMillis())
        }
        val updated = dbHelper.writableDatabase.update(
            SellerReplyTemplateTable.TABLE_NAME,
            values,
            "${SellerReplyTemplateTable.COLUMN_ID} = ?",
            arrayOf(stableId)
        )
        return updated > 0 || upsert(
            SellerReplyTemplate(
                id = stableId,
                title = title,
                body = body,
                mediaUrls = mediaUrls,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    fun listActive(
        query: String = "",
        limit: Int = 100,
        sortMode: ReplySortMode = ReplySortMode.SMART,
        profileId: String? = null,
        preferredReplyPackId: String? = null
    ): List<SellerReplyTemplate> {
        val boundedLimit = limit.coerceIn(1, MAX_QUERY_ROWS)
        val normalizedQuery = SellerSearchNormalizer.normalize(query)
        val hasPreferredPack = !preferredReplyPackId.isNullOrBlank()
        val canPushLimitToSql = normalizedQuery.isEmpty() && profileId == null && !hasPreferredPack
        val sqlLimit = if (canPushLimitToSql) boundedLimit else MAX_QUERY_ROWS

        val cursor = dbHelper.readableDatabase.query(
            SellerReplyTemplateTable.TABLE_NAME,
            ALL_COLUMNS,
            "${SellerReplyTemplateTable.COLUMN_ARCHIVED} = 0",
            null,
            null,
            null,
            sortMode.orderByClause(),
            sqlLimit.toString()
        )
        val matches = cursor.use { result ->
            val list = ArrayList<SellerReplyTemplate>(minOf(result.count, boundedLimit))
            while (result.moveToNext()) {
                val template = result.toTemplate()
                if (profileId != null && template.profileIds.isNotEmpty() && profileId !in template.profileIds) {
                    continue
                }
                if (normalizedQuery.isNotEmpty() &&
                    !SellerSearchNormalizer.matchesNormalized(template, normalizedQuery)
                ) {
                    continue
                }
                list.add(template)
                if (!hasPreferredPack && list.size >= boundedLimit) break
            }
            list
        }
        return if (!hasPreferredPack) {
            matches
        } else {
            matches.sortedByDescending { it.replyPackId == preferredReplyPackId }.take(boundedLimit)
        }
    }

    fun findById(id: String): SellerReplyTemplate? {
        val cursor = dbHelper.readableDatabase.query(
            SellerReplyTemplateTable.TABLE_NAME,
            ALL_COLUMNS,
            "${SellerReplyTemplateTable.COLUMN_ID} = ?",
            arrayOf(id),
            null,
            null,
            null,
            "1"
        )
        return cursor.use { result ->
            if (result.moveToFirst()) result.toTemplate() else null
        }
    }

    fun markUsed(id: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        dbHelper.writableDatabase.execSQL(
            "UPDATE ${SellerReplyTemplateTable.TABLE_NAME} SET " +
                "${SellerReplyTemplateTable.COLUMN_USAGE_COUNT} = " +
                "${SellerReplyTemplateTable.COLUMN_USAGE_COUNT} + 1, " +
                "${SellerReplyTemplateTable.COLUMN_UPDATED_AT} = ? WHERE " +
                "${SellerReplyTemplateTable.COLUMN_ID} = ?",
            arrayOf<Any?>(nowMillis, id)
        )
        return true
    }

    fun archive(id: String): Boolean = updateFlag(
        id,
        SellerReplyTemplateTable.COLUMN_ARCHIVED,
        true
    )

    fun setFavorite(id: String, favorite: Boolean): Boolean = updateFlag(
        id,
        SellerReplyTemplateTable.COLUMN_FAVORITE,
        favorite
    )

    fun delete(id: String): Boolean = dbHelper.writableDatabase.delete(
        SellerReplyTemplateTable.TABLE_NAME,
        "${SellerReplyTemplateTable.COLUMN_ID} = ?",
        arrayOf(id)
    ) > 0

    fun resetUsageSignals(): Boolean {
        val values = ContentValues().apply {
            put(SellerReplyTemplateTable.COLUMN_USAGE_COUNT, 0L)
        }
        dbHelper.writableDatabase.update(
            SellerReplyTemplateTable.TABLE_NAME,
            values,
            null,
            null
        )
        return true
    }

    private fun updateFlag(id: String, column: String, value: Boolean): Boolean {
        val values = ContentValues().apply { put(column, if (value) 1 else 0) }
        return dbHelper.writableDatabase.update(
            SellerReplyTemplateTable.TABLE_NAME,
            values,
            "${SellerReplyTemplateTable.COLUMN_ID} = ?",
            arrayOf(id)
        ) > 0
    }

    private fun SellerReplyTemplate.toValues() = ContentValues().apply {
        put(SellerReplyTemplateTable.COLUMN_ID, id)
        put(SellerReplyTemplateTable.COLUMN_TITLE, title)
        put(SellerReplyTemplateTable.COLUMN_BODY, body)
        put(SellerReplyTemplateTable.COLUMN_CATEGORY, category)
        put(SellerReplyTemplateTable.COLUMN_TAGS, encodeStringList(tags))
        put(SellerReplyTemplateTable.COLUMN_FAVORITE, if (favorite) 1 else 0)
        put(SellerReplyTemplateTable.COLUMN_USAGE_COUNT, usageCount)
        put(SellerReplyTemplateTable.COLUMN_SHORTCUT, shortcut)
        put(SellerReplyTemplateTable.COLUMN_MEDIA_URLS, encodeStringList(mediaUrls))
        put(SellerReplyTemplateTable.COLUMN_REPLY_PACK_ID, replyPackId)
        put(SellerReplyTemplateTable.COLUMN_PROFILE_IDS, encodeStringList(profileIds))
        put(SellerReplyTemplateTable.COLUMN_ARCHIVED, if (archived) 1 else 0)
        put(SellerReplyTemplateTable.COLUMN_CREATED_AT, createdAtMillis)
        put(SellerReplyTemplateTable.COLUMN_UPDATED_AT, updatedAtMillis)
    }

    private fun Cursor.toTemplate() = SellerReplyTemplate(
        id = getString(IDX_ID),
        title = getString(IDX_TITLE),
        body = getString(IDX_BODY),
        category = getString(IDX_CATEGORY),
        tags = stringList(getString(IDX_TAGS)),
        favorite = getInt(IDX_FAVORITE) == 1,
        usageCount = getLong(IDX_USAGE_COUNT),
        shortcut = getString(IDX_SHORTCUT),
        mediaUrls = stringList(getString(IDX_MEDIA_URLS)),
        replyPackId = getString(IDX_REPLY_PACK_ID),
        profileIds = stringList(getString(IDX_PROFILE_IDS)),
        archived = getInt(IDX_ARCHIVED) == 1,
        createdAtMillis = getLong(IDX_CREATED_AT),
        updatedAtMillis = getLong(IDX_UPDATED_AT)
    )

    private fun encodeStringList(list: List<String>): String =
        if (list.isEmpty()) "[]" else GSON.toJson(list)

    private fun stringList(json: String?): List<String> {
        if (json.isNullOrBlank() || json == "[]") return emptyList()
        return runCatching<List<String>> {
            GSON.fromJson(json, STRING_LIST_TYPE) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val MAX_QUERY_ROWS = 500
        val GSON: Gson = Gson()
        val STRING_LIST_TYPE = object : TypeToken<List<String>>() {}.type

        const val IDX_ID = 0
        const val IDX_TITLE = 1
        const val IDX_BODY = 2
        const val IDX_CATEGORY = 3
        const val IDX_TAGS = 4
        const val IDX_FAVORITE = 5
        const val IDX_USAGE_COUNT = 6
        const val IDX_SHORTCUT = 7
        const val IDX_MEDIA_URLS = 8
        const val IDX_REPLY_PACK_ID = 9
        const val IDX_PROFILE_IDS = 10
        const val IDX_ARCHIVED = 11
        const val IDX_CREATED_AT = 12
        const val IDX_UPDATED_AT = 13

        fun ReplySortMode.orderByClause(): String = when (this) {
            ReplySortMode.SMART ->
                "${SellerReplyTemplateTable.COLUMN_FAVORITE} DESC, " +
                    "${SellerReplyTemplateTable.COLUMN_USAGE_COUNT} DESC, " +
                    "${SellerReplyTemplateTable.COLUMN_UPDATED_AT} DESC"
            ReplySortMode.RECENT ->
                "${SellerReplyTemplateTable.COLUMN_UPDATED_AT} DESC"
            ReplySortMode.ALPHABETICAL ->
                "${SellerReplyTemplateTable.COLUMN_TITLE} COLLATE NOCASE ASC"
            ReplySortMode.CATEGORY ->
                "${SellerReplyTemplateTable.COLUMN_CATEGORY} COLLATE NOCASE ASC, " +
                    "${SellerReplyTemplateTable.COLUMN_TITLE} COLLATE NOCASE ASC"
        }

        val ALL_COLUMNS = arrayOf(
            SellerReplyTemplateTable.COLUMN_ID,
            SellerReplyTemplateTable.COLUMN_TITLE,
            SellerReplyTemplateTable.COLUMN_BODY,
            SellerReplyTemplateTable.COLUMN_CATEGORY,
            SellerReplyTemplateTable.COLUMN_TAGS,
            SellerReplyTemplateTable.COLUMN_FAVORITE,
            SellerReplyTemplateTable.COLUMN_USAGE_COUNT,
            SellerReplyTemplateTable.COLUMN_SHORTCUT,
            SellerReplyTemplateTable.COLUMN_MEDIA_URLS,
            SellerReplyTemplateTable.COLUMN_REPLY_PACK_ID,
            SellerReplyTemplateTable.COLUMN_PROFILE_IDS,
            SellerReplyTemplateTable.COLUMN_ARCHIVED,
            SellerReplyTemplateTable.COLUMN_CREATED_AT,
            SellerReplyTemplateTable.COLUMN_UPDATED_AT
        )
    }
}
