package com.swipegallery

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import android.os.Build

class MediaRepository(private val context: Context) {
    fun loadAllMedia(): List<MediaItem> {
        val items = mutableListOf<MediaItem>()
        items += queryImages()
        items += queryVideos()
        return items.sortedByDescending { it.dateAdded }
    }

    private fun queryImages(): List<MediaItem> {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val pathColumn = if (Build.VERSION.SDK_INT >= 29) MediaStore.Images.Media.RELATIVE_PATH
            else MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            pathColumn,
            MediaStore.Images.Media.DATE_ADDED
        )
        val result = mutableListOf<MediaItem>()
        context.contentResolver.query(
            collection, projection, null, null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            val pathCol = cursor.getColumnIndexOrThrow(pathColumn)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                result += MediaItem(
                    id, ContentUris.withAppendedId(collection, id),
                    cursor.getString(nameCol) ?: "Image",
                    cursor.getString(mimeCol), cursor.getString(pathCol) ?: "",
                    cursor.getLong(dateCol), false
                )
            }
        }
        return result
    }

    private fun queryVideos(): List<MediaItem> {
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val pathColumn = if (Build.VERSION.SDK_INT >= 29) MediaStore.Video.Media.RELATIVE_PATH
            else MediaStore.Video.Media.BUCKET_DISPLAY_NAME
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.MIME_TYPE,
            pathColumn,
            MediaStore.Video.Media.DATE_ADDED
        )
        val result = mutableListOf<MediaItem>()
        context.contentResolver.query(
            collection, projection, null, null,
            "${MediaStore.Video.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val pathCol = cursor.getColumnIndexOrThrow(pathColumn)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                result += MediaItem(
                    id, ContentUris.withAppendedId(collection, id),
                    cursor.getString(nameCol) ?: "Video",
                    cursor.getString(mimeCol), cursor.getString(pathCol) ?: "",
                    cursor.getLong(dateCol), true
                )
            }
        }
        return result
    }
}
