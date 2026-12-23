package com.swipegallery

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore

/**
 * Reads the user's existing shared media. Android 11+ exposes the shared MediaStore
 * trash state; older Android versions do not provide the same shared trash API.
 */
class MediaRepository(private val context: Context) {

    fun loadAllMedia(includeTrashed: Boolean = false): List<MediaItem> {
        val items = mutableListOf<MediaItem>()
        items += queryImages(includeTrashed)
        items += queryVideos(includeTrashed)
        return items.sortedByDescending { it.dateAdded }
    }

    private fun queryImages(includeTrashed: Boolean): List<MediaItem> {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val pathColumn = if (Build.VERSION.SDK_INT >= 29) MediaStore.Images.Media.RELATIVE_PATH
            else MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        val projection = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            pathColumn,
            MediaStore.Images.Media.DATE_ADDED
        )
        if (Build.VERSION.SDK_INT >= 30) projection += MediaStore.MediaColumns.IS_TRASHED
        return query(collection, projection.toTypedArray(), pathColumn, false, includeTrashed)
    }

    private fun queryVideos(includeTrashed: Boolean): List<MediaItem> {
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val pathColumn = if (Build.VERSION.SDK_INT >= 29) MediaStore.Video.Media.RELATIVE_PATH
            else MediaStore.Video.Media.BUCKET_DISPLAY_NAME
        val projection = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.MIME_TYPE,
            pathColumn,
            MediaStore.Video.Media.DATE_ADDED
        )
        if (Build.VERSION.SDK_INT >= 30) projection += MediaStore.MediaColumns.IS_TRASHED
        return query(collection, projection.toTypedArray(), pathColumn, true, includeTrashed)
    }

    private fun query(
        collection: android.net.Uri,
        projection: Array<String>,
        pathColumn: String,
        isVideo: Boolean,
        includeTrashed: Boolean
    ): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        val selection = if (Build.VERSION.SDK_INT >= 30) {
            "${MediaStore.MediaColumns.IS_TRASHED} = ?"
        } else null
        val selectionArgs = if (Build.VERSION.SDK_INT >= 30) {
            arrayOf(if (includeTrashed) "1" else "0")
        } else null

        context.contentResolver.query(
            collection, projection, selection, selectionArgs,
            "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val pathCol = cursor.getColumnIndexOrThrow(pathColumn)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val trashCol = if (Build.VERSION.SDK_INT >= 30)
                cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED) else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val trashed = trashCol >= 0 && cursor.getInt(trashCol) == 1
                result += MediaItem(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    name = cursor.getString(nameCol) ?: if (isVideo) "Video" else "Image",
                    mimeType = cursor.getString(mimeCol),
                    relativePath = cursor.getString(pathCol) ?: "",
                    dateAdded = cursor.getLong(dateCol),
                    isVideo = isVideo,
                    isTrashed = trashed
                )
            }
        }
        return result
    }
}
