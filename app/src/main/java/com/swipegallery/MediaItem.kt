package com.swipegallery

import android.net.Uri

/** One item from shared MediaStore storage. The original file is never copied by SwipeGallery. */
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val mimeType: String?,
    val relativePath: String,
    val dateAdded: Long,
    val isVideo: Boolean
) {
    // URI is used as the persistent key because image and video MediaStore IDs can overlap.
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
