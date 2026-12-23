package com.swipegallery

import android.content.Context

/** Stores only the user's review decisions; it does not copy or modify media. */
class ReviewStore(context: Context) {
    private val prefs = context.getSharedPreferences("reviewed_media_v3", Context.MODE_PRIVATE)

    fun isReviewed(key: String): Boolean = prefs.getBoolean(key, false)
    fun markReviewed(key: String) { prefs.edit().putBoolean(key, true).apply() }
    fun unmarkReviewed(key: String) { prefs.edit().remove(key).apply() }
    fun clearReviewed() { prefs.edit().clear().apply() }
    fun reviewedCount(): Int = prefs.all.count { it.value == true }
}
