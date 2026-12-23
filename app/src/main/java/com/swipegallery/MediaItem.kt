package com.swipegallery

import android.net.Uri

/** A row in Android's shared MediaStore. SwipeGallery never copies the original media. */
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val mimeType: String?,
    val relativePath: String,
    val dateAdded: Long,
    val isVideo: Boolean,
    val isTrashed: Boolean = false
) {
    val key: String get() = uri.toString()
    val album: String
        get() = relativePath.trimEnd('/').substringAfterLast('/').ifBlank { "Other" }
    val kindLabel: String
        get() = when {
            isVideo -> "VIDEO"
            mimeType.equals("image/gif", ignoreCase = true) -> "GIF"
            else -> "PHOTO"
        }
}
