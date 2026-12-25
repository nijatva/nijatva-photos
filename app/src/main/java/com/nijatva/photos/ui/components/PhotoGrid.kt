package com.nijatva.photos.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nijatva.photos.data.MediaItem
import com.nijatva.photos.data.Memory
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.gestures.detectDragGestures

private sealed interface GridEntry {
    data class Header(val label: String, val count: Int) : GridEntry
    data class Photo(val item: MediaItem) : GridEntry
}

/**
 * The main photo grid, grouped by day with sticky-style day headers.
 * [extraContent] lets screens inject additional full-span rows at the top
 * (e.g. the Memories carousel on the Photos tab).
 */
@Composable
fun PhotoGrid(
    media: List<MediaItem>,
    favorites: Set<Long>,
    onOpenPhoto: (MediaItem) -> Unit,
    // Selection is opt-in and comes after onOpenPhoto, so the existing callers that pass
    // media, favorites and onOpenPhoto positionally keep compiling.
    selected: Set<Long> = emptySet(),
    onToggleSelect: (MediaItem) -> Unit = {},
    // Fast-scroll bar on the right edge, the way Google Photos has it. Off by default:
    // only the Photos tab asks for it.
    showScrubber: Boolean = false,
    // How many items extraContent adds at the top, so the scrubber lands on the right day.
    leadingItems: Int = 0,
    // Photos that are the cover of a burst: cover id -> number of photos in the burst.
    stackSizes: Map<Long, Int> = emptyMap(),
    // Must stay last: callers pass it as a trailing lambda.
    extraContent: (LazyGridScope.() -> Unit)? = null
) {
    val entries = remember(media) { groupByDay(media) }
    val gridState = rememberLazyGridState()
    Box(Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(1.dp)
    ) {
        extraContent?.invoke(this)
        entries.forEach { entry ->
            when (entry) {
                is GridEntry.Header -> item(
                    key = "header-${entry.label}",
                    span = { GridItemSpan(maxCurrentLineSpan) }
                ) {
                    DayHeader(entry.label, entry.count)
                }

                is GridEntry.Photo -> item(
                    key = "photo-${entry.item.id}",
                    contentType = "photo"
                ) {
                    val selecting = selected.isNotEmpty()
                    PhotoCell(
                        item = entry.item,
                        selected = entry.item.id in selected,
                        selectionMode = selecting,
                        stackCount = stackSizes[entry.item.id] ?: 0,
                        onClick = {
                            if (selecting) onToggleSelect(entry.item) else onOpenPhoto(entry.item)
                        },
                        onLongClick = { onToggleSelect(entry.item) }
                    )
                }
            }
        }
    }
    if (showScrubber && entries.size > 24) {
        Box(Modifier.align(Alignment.CenterEnd)) {
            TimelineScrubber(entries, leadingItems, gridState)
        }
    }
    }
}

/** "Today", "Yesterday", "30 Nov" for this year, "30 Nov 2024" for older days. */
private fun dayLabel(date: java.time.LocalDate, today: java.time.LocalDate): String = when {
    date == today -> "Today"
    date == today.minusDays(1) -> "Yesterday"
    date.year == today.year -> DateTimeFormatter.ofPattern("d MMM").format(date)
    else -> DateTimeFormatter.ofPattern("d MMM yyyy").format(date)
}

private fun groupByDay(media: List<MediaItem>): List<GridEntry> {
    val zone = ZoneId.systemDefault()
    val today = java.time.LocalDate.now(zone)
    val entries = mutableListOf<GridEntry>()
    // media is sorted newest-first; groupBy preserves that order.
    media.groupBy { Instant.ofEpochMilli(it.dateTakenMillis).atZone(zone).toLocalDate() }
        .forEach { (_, items) ->
            entries += GridEntry.Header(
                dayLabel(
                    Instant.ofEpochMilli(items.first().dateTakenMillis).atZone(zone).toLocalDate(),
                    today
                ),
                items.size
            )
            items.forEach { entries += GridEntry.Photo(it) }
        }
    return entries
}

@Composable
fun DayHeader(label: String, count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 12.dp, bottom = 4.dp, end = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Text(
            if (count == 1) "1 item" else "$count items",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotoCell(
    item: MediaItem,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    stackCount: Int = 0,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    Box(
        Modifier
            .padding(0.5.dp)
            .aspectRatio(1f)
            .clip(RoundedCornerShape(2.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (item.isVideo && item.durationMs != null) {
            Text(
                formatDuration(item.durationMs),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp)
            )
        }
        if (stackCount > 1) {
            Text(
                stackCount.toString(),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
        if (selectionMode) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                        else Color.Transparent
                    )
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else Color.Black.copy(alpha = 0.35f)
                    )
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

/** Card for one "N years ago today" memory. */
@Composable
fun MemoryCard(memory: Memory, onClick: () -> Unit) {
    Box(
        Modifier
            .width(230.dp)
            .height(150.dp)
            .padding(end = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = memory.items.first().uri,
            contentDescription = memory.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))
                    )
                )
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
        ) {
            Text(memory.title, color = Color.White, style = MaterialTheme.typography.titleMedium)
            Text(
                if (memory.items.size == 1) "1 photo" else "${memory.items.size} photos",
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

/**
 * Fast-scroll bar: drag along the right edge and the grid jumps to that day, with the date
 * shown in a small bubble - the way Google Photos does it.
 */
@Composable
private fun TimelineScrubber(
    entries: List<GridEntry>,
    leadingItems: Int,
    gridState: LazyGridState
) {
    val scope = rememberCoroutineScope()
    var height by remember { mutableIntStateOf(0) }
    var bubble by remember { mutableStateOf<String?>(null) }
    val headerIndexes = remember(entries) {
        entries.mapIndexedNotNull { index, entry ->
            if (entry is GridEntry.Header) index else null
        }
    }

    fun jump(y: Float) {
        if (height <= 0 || entries.isEmpty()) return
        val fraction = (y / height).coerceIn(0f, 1f)
        val entryIndex = (fraction * (entries.size - 1)).toInt()
        bubble = headerIndexes.lastOrNull { it <= entryIndex }
            ?.let { (entries[it] as GridEntry.Header).label }
        scope.launch { gridState.scrollToItem((leadingItems + entryIndex).coerceAtLeast(0)) }
    }

    Box(
        Modifier
            .fillMaxHeight()
            .width(28.dp)
            .onSizeChanged { height = it.height }
            .pointerInput(entries) {
                detectDragGestures(
                    onDragStart = { jump(it.y) },
                    onDrag = { change, _ -> jump(change.position.y) },
                    onDragEnd = { bubble = null },
                    onDragCancel = { bubble = null }
                )
            }
    ) {
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(vertical = 16.dp, horizontal = 4.dp)
                .width(3.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f))
        )
        bubble?.let { label ->
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}
