package com.terasumi.sellerkeyboard.clipboard

import java.util.concurrent.Executor
import java.util.concurrent.FutureTask
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Clipboard history. The functions that read or write the store do so on the calling thread; the
 * keyboard goes through [post], so that typing never waits for the database.
 */
class ClipboardRepository(
    private val store: ClipboardStore,
    private val classifier: ClipboardClassifier = ClipboardClassifier(),
    private val contentPolicy: ClipboardContentPolicy = ClipboardContentPolicy(),
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val historyEnabled: () -> Boolean = { true },
    private val autoDeleteDays: () -> Int = { DEFAULT_AUTO_DELETE_DAYS },
    private val maxItems: Int = DEFAULT_MAX_ITEMS,
    /** Must run its tasks one after the other. */
    private val worker: Executor = Executor(Runnable::run)
) {
    private val itemsState = MutableStateFlow<List<ClipboardItem>>(emptyList())

    fun observeRecent(): StateFlow<List<ClipboardItem>> = itemsState.asStateFlow()

    fun post(action: ClipboardRepository.() -> Unit) = worker.execute { action() }

    /** The stored history once everything posted so far is done. */
    fun listRecent(): List<ClipboardItem> {
        val read = FutureTask {
            refresh()
            itemsState.value
        }
        worker.execute(read)
        return read.get()
    }

    @Synchronized
    fun saveText(
        text: CharSequence?,
        source: ClipboardSource = ClipboardSource.SystemClipboard,
        isMarkedSensitive: Boolean = false
    ): ClipboardItem? {
        if (!historyEnabled()) {
            itemsState.value = emptyList()
            return null
        }
        if (isMarkedSensitive) {
            return null
        }

        val normalized = contentPolicy.normalizeForStorage(text) ?: return null
        if (!contentPolicy.canStore(normalized)) {
            return null
        }

        cleanupExpired()
        val latest = store.latestByCreatedAt()
        if (latest?.text == normalized) {
            refresh()
            return latest
        }

        val now = nowMillis()
        val type = classifier.classify(normalized)
        val inserted = store.insert(
            ClipboardItem(
                text = normalized,
                type = type,
                source = source,
                createdAtMillis = now,
                updatedAtMillis = now,
                sensitive = type == ClipboardItemType.PhoneNumber ||
                    type == ClipboardItemType.TrackingCode
            )
        )
        store.pruneUnpinned(maxItems)
        refresh()
        return inserted
    }

    @Synchronized
    fun setPinned(id: Long, pinned: Boolean): Boolean {
        val changed = store.setPinned(id = id, pinned = pinned, updatedAtMillis = nowMillis())
        refresh()
        return changed
    }

    @Synchronized
    fun markUsed(id: Long): Boolean {
        val changed = store.markUsed(id = id, updatedAtMillis = nowMillis())
        refresh()
        return changed
    }

    @Synchronized
    fun delete(id: Long): Boolean {
        val changed = store.delete(id)
        refresh()
        return changed
    }

    @Synchronized
    fun clear(): Boolean {
        val changed = store.clear()
        refresh()
        return changed
    }

    @Synchronized
    fun refresh() {
        if (!historyEnabled()) {
            itemsState.value = emptyList()
            return
        }

        cleanupExpired()
        store.pruneUnpinned(maxItems)
        itemsState.value = store.listRecent(maxItems)
    }

    private fun cleanupExpired() {
        val days = autoDeleteDays()
        if (days <= 0) {
            return
        }

        val cutoff = nowMillis() - days * MILLIS_PER_DAY
        store.deleteOlderThan(cutoff)
    }

    private companion object {
        private const val DEFAULT_AUTO_DELETE_DAYS = 30
        private const val DEFAULT_MAX_ITEMS = 20
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1_000L
    }
}
