package com.nijatva.photos.ui

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Outcome of a metadata write. */
sealed interface ExifEditResult {
    data object Success : ExifEditResult
    data class NeedsPermission(val sender: IntentSender) : ExifEditResult
    data class Error(val message: String) : ExifEditResult
}

/** What the user can edit, plus whether the photo carries a location. */
data class ExifEditable(
    val description: String,
    val artist: String,
    val copyright: String,
    val hasLocation: Boolean
)

/** Tags that say where the photo was taken. */
private val GPS_TAGS = listOf(
    ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
    ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
    ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
    ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
    ExifInterface.TAG_GPS_PROCESSING_METHOD, ExifInterface.TAG_GPS_SPEED,
    ExifInterface.TAG_GPS_SPEED_REF, ExifInterface.TAG_GPS_TRACK,
    ExifInterface.TAG_GPS_TRACK_REF, ExifInterface.TAG_GPS_IMG_DIRECTION,
    ExifInterface.TAG_GPS_IMG_DIRECTION_REF, ExifInterface.TAG_GPS_MAP_DATUM,
    ExifInterface.TAG_GPS_AREA_INFORMATION, ExifInterface.TAG_GPS_DEST_LATITUDE,
    ExifInterface.TAG_GPS_DEST_LATITUDE_REF, ExifInterface.TAG_GPS_DEST_LONGITUDE,
    ExifInterface.TAG_GPS_DEST_LONGITUDE_REF, ExifInterface.TAG_GPS_DEST_BEARING,
    ExifInterface.TAG_GPS_DEST_BEARING_REF, ExifInterface.TAG_GPS_DEST_DISTANCE,
    ExifInterface.TAG_GPS_DEST_DISTANCE_REF
)

/** Everything that is not the picture itself; orientation is kept so the photo stays upright. */
private val ALL_METADATA_TAGS = GPS_TAGS + listOf(
    ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_ARTIST,
    ExifInterface.TAG_COPYRIGHT, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
    ExifInterface.TAG_SOFTWARE, ExifInterface.TAG_DATETIME,
    ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
    ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER,
    ExifInterface.TAG_ISO_SPEED_RATINGS, ExifInterface.TAG_FOCAL_LENGTH,
    ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_FLASH,
    ExifInterface.TAG_LENS_MODEL, ExifInterface.TAG_USER_COMMENT
)

/** Reads the fields the editor shows. */
suspend fun readExifEditable(context: Context, uri: String): ExifEditable =
    withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(Uri.parse(uri))?.use { input ->
                val exif = ExifInterface(input)
                ExifEditable(
                    description = exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION) ?: "",
                    artist = exif.getAttribute(ExifInterface.TAG_ARTIST) ?: "",
                    copyright = exif.getAttribute(ExifInterface.TAG_COPYRIGHT) ?: "",
                    hasLocation = exif.latLong != null
                )
            } ?: ExifEditable("", "", "", false)
        } catch (e: Exception) {
            ExifEditable("", "", "", false)
        }
    }

/**
 * Writes description, artist and copyright, and (when [removeGps] is true) clears every
 * location tag. On Android Q+ a photo the app does not own may need one-time consent.
 */
suspend fun editExif(
    context: Context,
    uri: String,
    description: String?,
    artist: String?,
    copyright: String?,
    removeGps: Boolean
): ExifEditResult = writeExif(context, uri) { exif ->
    description?.let { exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, it.ifBlank { null }) }
    artist?.let { exif.setAttribute(ExifInterface.TAG_ARTIST, it.ifBlank { null }) }
    copyright?.let { exif.setAttribute(ExifInterface.TAG_COPYRIGHT, it.ifBlank { null }) }
    if (removeGps) GPS_TAGS.forEach { exif.setAttribute(it, null) }
}

/** Removes every metadata tag except orientation - the metadata cleaner. */
suspend fun stripAllExif(context: Context, uri: String): ExifEditResult =
    writeExif(context, uri) { exif ->
        ALL_METADATA_TAGS.forEach { exif.setAttribute(it, null) }
    }

private suspend fun writeExif(
    context: Context,
    uri: String,
    block: (ExifInterface) -> Unit
): ExifEditResult = withContext(Dispatchers.IO) {
    try {
        val pfd = context.contentResolver.openFileDescriptor(Uri.parse(uri), "rw")
            ?: return@withContext ExifEditResult.Error("Could not open the photo")
        pfd.use {
            val exif = ExifInterface(it.fileDescriptor)
            block(exif)
            exif.saveAttributes()
        }
        ExifEditResult.Success
    } catch (e: Exception) {
        val sender = recoverableSender(e)
        if (sender != null) ExifEditResult.NeedsPermission(sender)
        else ExifEditResult.Error(e.message ?: "Could not write the metadata")
    }
}
