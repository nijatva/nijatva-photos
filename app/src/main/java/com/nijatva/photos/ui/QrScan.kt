package com.nijatva.photos.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** What a QR code or barcode in a photo says. */
data class QrResult(val value: String, val isUrl: Boolean)

/**
 * Reads the first QR code / barcode in the photo, on the device (ML Kit bundled model).
 * Returns null when the picture has no code in it.
 */
suspend fun scanQrCode(context: Context, uri: String): QrResult? = withContext(Dispatchers.IO) {
    val bitmap = decodeForQr(context, Uri.parse(uri)) ?: return@withContext null
    val scanner = BarcodeScanning.getClient()
    try {
        suspendCancellableCoroutine { cont ->
            scanner.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { codes ->
                    val code = codes.firstOrNull { !it.rawValue.isNullOrBlank() }
                    cont.resume(code?.let { QrResult(it.rawValue ?: "", it.url != null) })
                }
                .addOnFailureListener { cont.resume(null) }
        }
    } finally {
        runCatching { scanner.close() }
    }
}

private fun decodeForQr(context: Context, uri: Uri): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
} catch (e: Exception) {
    null
}
