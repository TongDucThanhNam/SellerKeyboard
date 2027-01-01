package com.terasumi.sellerkeyboard.service

import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.File

/**
 * FileProvider looks for the root of a file by comparing text up to a `/`, so on Windows it finds
 * none. This compares the folders instead; a file outside every root is still refused.
 */
@Implements(className = "androidx.core.content.FileProvider\$SimplePathStrategy", isInAndroidSdk = false)
class ShadowFileProviderPaths {
    @Implementation
    fun belongsToRoot(filePath: String, rootPath: String): Boolean =
        File(filePath) != File(rootPath) && File(filePath).startsWith(File(rootPath))
}
