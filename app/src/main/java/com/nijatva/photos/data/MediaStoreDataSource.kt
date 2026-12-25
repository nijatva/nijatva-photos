package com.nijatva.photos.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads all photos and videos from the device MediaStore.
 * Nijatva Photos is LOCAL-FIRST: media is never copied, moved or uploaded —
 * it is read in place, exactly like Google Photos does.
 */
class MediaStoreDataSource(private val context: Context) {

    suspend fun loadMedia(): List<MediaItem> = withContext(Dispatchers.IO) {
        val photos = query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false)
        val videos = query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true)
        (photos + videos).sortedByDescending { it.dateTakenMillis }
    }

    private fun query(collection: Uri, isVideo: Boolean): List<MediaItem> {
        val useRelativePath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        val projection = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT
        )
        if (isVideo) projection.add(MediaStore.Video.Media.DURATION)
        // RELATIVE_PATH only exists on Android 10+; on older devices derive it from DATA.
        projection.add(
            if (useRelativePath) MediaStore.MediaColumns.RELATIVE_PATH
            else MediaStore.MediaColumns.DATA
        )

        val items = mutableListOf<MediaItem>()
        context.contentResolver.query(collection, projection.toTypedArray(), null, null, null)
            ?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
                val durationCol =
                    if (isVideo) cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION) else -1
                val pathCol = cursor.getColumnIndexOrThrow(projection.last())

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val rawPath = cursor.getString(pathCol)
                    val relativePath = when {
                        useRelativePath -> rawPath
                        rawPath != null -> rawPath.substringBeforeLast('/')
                            .removePrefix("/storage/emulated/0/") + "/"
                        else -> null
                    }
                    items += MediaItem(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id).toString(),
                        displayName = cursor.getString(nameCol) ?: "Unknown",
                        dateTakenMillis = cursor.getLong(dateCol) * 1000L,
                        mimeType = cursor.getString(mimeCol)
                            ?: (if (isVideo) "video/mp4" else "image/jpeg"),
                        sizeBytes = cursor.getLong(sizeCol),
                        bucketName = cursor.getString(bucketCol),
                        durationMs = if (isVideo && !cursor.isNull(durationCol))
                            cursor.getLong(durationCol) else null,
                        width = if (cursor.isNull(widthCol)) 0 else cursor.getInt(widthCol),
                        height = if (cursor.isNull(heightCol)) 0 else cursor.getInt(heightCol),
                        relativePath = relativePath
                    )
                }
            }
        return items
    }

    /**
     * 64-bit difference hash (dHash) of a photo's thumbnail: the picture is shrunk to 9x8
     * grey pixels and each pixel is compared with the one to its right. Two photos that
     * look alike have hashes that differ in only a few bits.
     */
    fun perceptualHash(uri: String): Long? {
        return try {
            val u = Uri.parse(uri)
            val bitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(u, android.util.Size(9, 8), null)
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(u)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sample = 1
                while (bounds.outWidth / sample > 64 || bounds.outHeight / sample > 64) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(u)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }
            if (bitmap == null) return null
            val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
            var hash = 0L
            var bit = 0
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    val left = grey(scaled.getPixel(x, y))
                    val right = grey(scaled.getPixel(x + 1, y))
                    if (left > right) hash = hash or (1L shl bit)
                    bit++
                }
            }
            scaled.recycle()
            hash
        } catch (e: Exception) {
            null
        }
    }

    private fun grey(color: Int): Int =
        ((color shr 16 and 0xFF) * 299 + (color shr 8 and 0xFF) * 587 + (color and 0xFF) * 114) / 1000

    /**
     * Sharpness score: the variance of the Laplacian over a small greyscale copy of the
     * thumbnail. A sharp photo has crisp edges and scores high; a blurry one is smooth
     * and scores low. Null when the photo cannot be read.
     */
    fun blurScore(uri: String): Double? {
        return try {
            val u = Uri.parse(uri)
            val bitmap: Bitmap = context.contentResolver
                .loadThumbnail(u, android.util.Size(256, 256), null) ?: return null
            val w = bitmap.width
            val h = bitmap.height
            if (w < 3 || h < 3) return null
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            val grey = IntArray(w * h) { grey(pixels[it]) }
            var sum = 0.0
            var sumSq = 0.0
            var n = 0
            for (y in 1 until h - 1) {
                for (x in 1 until w - 1) {
                    val i = y * w + x
                    val lap = 4 * grey[i] - grey[i - 1] - grey[i + 1] - grey[i - w] - grey[i + w]
                    sum += lap
                    sumSq += lap.toDouble() * lap
                    n++
                }
            }
            if (n == 0) return null
            val mean = sum / n
            sumSq / n - mean * mean
        } catch (e: Exception) {
            null
        }
    }
}
