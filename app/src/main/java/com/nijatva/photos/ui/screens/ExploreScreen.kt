package com.nijatva.photos.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.nijatva.photos.data.MediaItem
import com.nijatva.photos.data.Prefs
import com.nijatva.photos.ui.components.PhotoGrid
import com.nijatva.photos.ui.vm.PhotosVMFactory
import com.nijatva.photos.ui.vm.PhotosViewModel
import com.nijatva.photos.ui.vm.SmartVMFactory
import com.nijatva.photos.ui.vm.SmartViewModel
import java.time.Instant
import java.time.ZoneId

/**
 * Explore — everything the local index knows, in one place: people (photos with faces), the
 * on-device categories and years. Tap any of them to see those photos; search is one tap away.
 *
 * <p>All of it comes from the ML Kit index on this device. Nothing here talks to a server.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    onOpenPhoto: (MediaItem) -> Unit,
    onOpenSearch: () -> Unit = {}
) {
    val smart: SmartViewModel = viewModel(factory = SmartVMFactory)
    val photos: PhotosViewModel = viewModel(factory = PhotosVMFactory)

    val labelCounts by smart.labelCounts.collectAsStateWithLifecycle()
    val people by smart.peopleItems.collectAsStateWithLifecycle()
    val labelItems by smart.labelItems.collectAsStateWithLifecycle()
    val selectedLabel by smart.selectedLabel.collectAsStateWithLifecycle()
    val indexed by smart.indexedCount.collectAsStateWithLifecycle()
    val scanning by smart.scanProgress.collectAsStateWithLifecycle()

    val media by photos.media.collectAsStateWithLifecycle()
    val favorites by photos.favorites.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val recent = remember(media) {
        Prefs.recentlyViewed(context)
            .mapNotNull { id -> media.firstOrNull { it.id == id } }
            .take(12)
    }

    var selectedYear by remember { mutableStateOf<Int?>(null) }

    val years = remember(media) {
        media.groupBy {
            Instant.ofEpochMilli(it.dateTakenMillis).atZone(ZoneId.systemDefault()).year
        }.toSortedMap(compareByDescending { it }).map { (year, items) -> year to items.size }
    }

    if (selectedLabel != null) {
        Column(Modifier.fillMaxSize()) {
            ExploreFilterHeader(selectedLabel ?: "", onClear = { smart.closeLabel() })
            PhotoGrid(labelItems, favorites, onOpenPhoto)
        }
        return
    }

    val year = selectedYear
    if (year != null) {
        val items = media.filter {
            Instant.ofEpochMilli(it.dateTakenMillis).atZone(ZoneId.systemDefault()).year == year
        }
        Column(Modifier.fillMaxSize()) {
            ExploreFilterHeader("$year", onClear = { selectedYear = null })
            PhotoGrid(items, favorites, onOpenPhoto)
        }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Explore",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onOpenSearch) {
                Icon(Icons.Filled.Search, contentDescription = "Search")
            }
        }

        if (indexed == 0 && scanning == null) {
            Card(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Nothing indexed yet", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Scan your photos once and they can be browsed by what is in them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = { smart.scan() }) { Text("Scan my photos") }
                }
            }
        }

        scanning?.let { progressPair ->
            val done = progressPair.first
            val total = progressPair.second
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Text("Scanning $done of $total", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                CircularProgressIndicator(
                    progress = { if (total > 0) done.toFloat() / total else 0f },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (recent.isNotEmpty()) {
            SectionTitle("Recently viewed")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems(recent) { item ->
                    AsyncImage(
                        model = item.uri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenPhoto(item) }
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        if (people.isNotEmpty()) {
            SectionTitle("People")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems(people.take(20)) { item ->
                    AsyncImage(
                        model = item.uri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenPhoto(item) }
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        if (labelCounts.isNotEmpty()) {
            SectionTitle("Categories")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                labelCounts.take(24).forEach { entry ->
                    AssistChip(
                        onClick = { smart.openLabel(entry.first) },
                        label = {
                            Text("${entry.first.replaceFirstChar { it.uppercase() }} · ${entry.second}")
                        }
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        if (years.isNotEmpty()) {
            SectionTitle("Years")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                years.forEach { entry ->
                    AssistChip(
                        onClick = { selectedYear = entry.first },
                        label = { Text("${entry.first} · ${entry.second}") }
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
    )
}

@Composable
private fun ExploreFilterHeader(label: String, onClear: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(label.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { onClear() }
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text("Clear", style = MaterialTheme.typography.labelLarge)
        }
    }
}
