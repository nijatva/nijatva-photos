package com.nijatva.photos.data

import android.content.ContentResolver
import android.net.Uri
import android.os.Bundle

/**
 * Publishes albums to the Nijatva hub, so the launcher's search can find "the trip to Goa"
 * without indexing a single photo.
 *
 * Albums, not photos: the hub allows 500 items per app, and one row per album is both smaller
 * and more useful than a row per image. The hub never receives an image — only a name, a count
 * and a uri that points back into this app.
 *
 * Every call is wrapped: no hub, an older hub, or a permission refusal leaves Photos working
 * exactly as before.
 *
 * The constants mirror nijatva-core's :contract module, which owns this protocol.
 */
object Hub {

    private val ENDPOINT = Uri.parse("content://com.nijatva.hub/search")
    private const val SCHEME = "nijatva://photos/album/"

    fun publishAlbum(
        resolver: ContentResolver,
        albumId: Long,
        name: String,
        photoCount: Int,
        createdAt: Long,
    ) {
        if (name.isBlank()) return

        val body = Bundle().apply {
            putString("type", "album")
            putString("title", name.take(200))
            putString("snippet", if (photoCount == 1) "1 photo" else "$photoCount photos")
            putString("uri", SCHEME + albumId)
            putLong("modified", createdAt)
        }
        call(resolver, "publish", body)
    }

    fun removeAlbum(resolver: ContentResolver, albumId: Long) {
        val body = Bundle().apply { putString("uri", SCHEME + albumId) }
        call(resolver, "remove", body)
    }

    private fun call(resolver: ContentResolver, method: String, body: Bundle) {
        try {
            resolver.call(ENDPOINT, method, null, body)
        } catch (e: Exception) {
            // No hub, no permission, an older hub: nothing here can fail the screen.
        }
    }
}
