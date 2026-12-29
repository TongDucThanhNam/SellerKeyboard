package com.terasumi.sellerkeyboard

import android.app.Application
import com.terasumi.sellerkeyboard.backend.ConvexAuthRepository
import com.terasumi.sellerkeyboard.backend.SnippetBackupRepository
import dev.convex.android.ConvexClient
import com.terasumi.sellerkeyboard.database.DatabaseHelper

class MyApplication : Application() {
    /** Shared by the app and the keyboard, so that neither waits for the other's lock. */
    internal val database by lazy { DatabaseHelper(this) }

    private val convexClientDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ConvexClient(getString(R.string.convex_url))
    }
    val convexClient: ConvexClient get() = convexClientDelegate.value

    private val convexAuthRepositoryDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ConvexAuthRepository(this, convexClient)
    }
    val convexAuthRepository: ConvexAuthRepository get() = convexAuthRepositoryDelegate.value

    private val snippetBackupRepositoryDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SnippetBackupRepository(convexClient, convexAuthRepository)
    }
    val snippetBackupRepository: SnippetBackupRepository get() = snippetBackupRepositoryDelegate.value

    internal fun cloudDependencyInitializationState(): CloudDependencyInitializationState =
        CloudDependencyInitializationState(
            client = convexClientDelegate.isInitialized(),
            auth = convexAuthRepositoryDelegate.isInitialized(),
            backup = snippetBackupRepositoryDelegate.isInitialized()
        )
}

internal data class CloudDependencyInitializationState(
    val client: Boolean,
    val auth: Boolean,
    val backup: Boolean
)
