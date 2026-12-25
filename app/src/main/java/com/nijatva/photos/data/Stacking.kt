package com.nijatva.photos.data

/**
 * A burst: photos taken one after another in the same folder. Shown as one cell in the grid
 * with a count badge; tapping it opens the whole burst.
 */
data class PhotoStack(val cover: MediaItem, val items: List<MediaItem>)

/**
 * Groups a newest-first list into bursts.
 *
 * A burst is [minSize] or more photos from the same folder taken within [windowMs] of the
 * first one. Videos are never stacked. Nothing is deleted or hidden - the stack is only a
 * view of the same media.
 */
fun buildStacks(
    media: List<MediaItem>,
    windowMs: Long = 10_000L,
    minSize: Int = 3
): List<PhotoStack> {
    val out = mutableListOf<PhotoStack>()
    var i = 0
    while (i < media.size) {
        val first = media[i]
        if (first.isVideo) {
            i++
            continue
        }
        var j = i + 1
        while (j < media.size) {
            val next = media[j]
            if (next.isVideo) break
            if (next.bucketName != first.bucketName) break
            if (first.dateTakenMillis - next.dateTakenMillis > windowMs) break
            j++
        }
        if (j - i >= minSize) {
            out += PhotoStack(first, media.subList(i, j))
            i = j
        } else {
            i++
        }
    }
    return out
}
