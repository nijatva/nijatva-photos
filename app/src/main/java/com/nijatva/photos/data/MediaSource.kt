package com.nijatva.photos.data

/**
 * Where a photo most likely came from, read from its folder path. No scan, no database -
 * a screenshot is in .../Screenshots, a WhatsApp photo is under .../WhatsApp Images, and so on.
 */
object MediaSource {

    fun of(item: MediaItem): String {
        val path = ((item.relativePath ?: "") + "/" + (item.bucketName ?: "")).lowercase()
        return when {
            path.contains("screenshot") -> "Screenshot"
            path.contains("screenrecord") || path.contains("screen record") -> "Screen recording"
            path.contains("whatsapp") -> "WhatsApp"
            path.contains("telegram") -> "Telegram"
            path.contains("instagram") -> "Instagram"
            path.contains("facebook") -> "Facebook"
            path.contains("bluetooth") -> "Bluetooth"
            path.contains("download") -> "Download"
            path.contains("camera") || path.contains("dcim") -> "Camera"
            else -> "Other"
        }
    }
}
