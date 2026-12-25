package com.nijatva.photos.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import com.nijatva.photos.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton

import androidx.compose.ui.platform.LocalContext
import com.nijatva.photos.data.MediaItem
import com.nijatva.photos.data.PhotoStack
import com.nijatva.photos.data.buildStacks
import com.nijatva.photos.data.Prefs
import com.nijatva.photos.ui.components.MemoryCard
import com.nijatva.photos.ui.components.PhotoGrid
import com.nijatva.photos.ui.vm.PhotosVMFactory
import com.nijatva.photos.ui.vm.PhotosViewModel
import kotlinx.coroutines.launch
import com.nijatva.photos.ui.components.formatSize
import com.nijatva.photos.ui.RenameResult
import com.nijatva.photos.ui.renameMedia
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.background

@Composable
fun PhotosScreen(
    onOpenPhoto: (MediaItem) -> Unit,
    onOpenSearch: () -> Unit = {}
) {
    val context = LocalContext.current
    val vm: PhotosViewModel = viewModel(factory = PhotosVMFactory)

    val media by vm.media.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val memories by vm.memories.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()

    val permissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
    var granted by remember {
        mutableStateOf(
            permissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        granted = result.values.all { it }
        if (granted) vm.refresh()
    }

    // Re-scan whenever the tab is opened with permission granted,
    // and again on every re-entry (so renames / private items update).
    LaunchedEffect(granted) {
        if (granted) vm.refresh()
    }
    LaunchedEffect(Unit) {
        if (granted) vm.refresh()
    }

    var newestFirst by remember { mutableStateOf(Prefs.newestFirst(context)) }
    val sortedMedia = remember(media, newestFirst) {
        if (newestFirst) media else media.asReversed()
    }

    // Bursts: 3+ photos from the same folder taken within 10 seconds of each other show as
    // one cell with a count badge; tapping it opens the whole burst.
    val stacks = remember(sortedMedia) { buildStacks(sortedMedia) }
    val stackByCover = remember(stacks) { stacks.associateBy { it.cover.id } }
    val stackSizes = remember(stackByCover) { stackByCover.mapValues { it.value.items.size } }
    val hiddenByStack = remember(stacks) {
        stacks.flatMap { it.items.drop(1) }.map { it.id }.toSet()
    }
    val gridMedia = remember(sortedMedia, hiddenByStack) {
        sortedMedia.filter { it.id !in hiddenByStack }
    }

    // ---- multi-select ----
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val selectedItems = remember(selected, sortedMedia) {
        sortedMedia.filter { it.id in selected }
    }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            selected = emptySet()
            vm.refresh()
        }
    }

    val scope = rememberCoroutineScope()
    var batchRename by remember { mutableStateOf(false) }
    var comparePair by remember { mutableStateOf<Pair<MediaItem, MediaItem>?>(null) }
    var openStack by remember { mutableStateOf<PhotoStack?>(null) }

    fun renameSelected(base: String) {
        val items = selectedItems
        if (items.isEmpty() || base.isBlank()) return
        scope.launch {
            var done = 0
            items.forEachIndexed { index, item ->
                val ext = item.displayName.substringAfterLast('.', "")
                val name = if (ext.isNotEmpty()) "${base}_${index + 1}.$ext" else "${base}_${index + 1}"
                if (renameMedia(context, item, name) is RenameResult.Success) done++
            }
            Toast.makeText(context, "Renamed $done of ${items.size}", Toast.LENGTH_SHORT).show()
            selected = emptySet()
            vm.refresh()
        }
    }

    fun shareSelected() {
        val uris = ArrayList(selectedItems.map { Uri.parse(it.uri) })
        if (uris.isEmpty()) return
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share"))
        selected = emptySet()
    }

    fun favouriteSelected() {
        selectedItems.forEach { vm.toggleFavorite(it.id) }
        selected = emptySet()
    }

    fun deleteSelected() {
        val uris = selectedItems.map { Uri.parse(it.uri) }
        if (uris.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val request = MediaStore.createDeleteRequest(context.contentResolver, uris)
            deleteLauncher.launch(
                IntentSenderRequest.Builder(request.intentSender).build()
            )
        } else {
            Toast.makeText(
                context,
                "Deleting needs Android 11 or newer",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            SelectionBar(
                count = selected.size,
                onClose = { selected = emptySet() },
                onShare = { shareSelected() },
                onFavourite = { favouriteSelected() },
                onDelete = { deleteSelected() },
                onRename = { batchRename = true },
                onCompare = {
                    val two = selectedItems.take(2)
                    if (two.size == 2) comparePair = two[0] to two[1]
                }
            )
        } else {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.brand_logo),
                    contentDescription = "Nijatva Photos",
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Text(
                    "Nijatva Photos",
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Filled.Search, contentDescription = "Search")
                }
                IconButton(onClick = {
                    newestFirst = !newestFirst
                    Prefs.setNewestFirst(context, newestFirst)
                }) {
                    Icon(
                        if (newestFirst) Icons.Filled.KeyboardArrowUp
                        else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (newestFirst) "Newest first" else "Oldest first"
                    )
                }
            }
        }
        }
        when {
            !granted -> PermissionNeeded { permissionLauncher.launch(permissions) }

            loading && media.isEmpty() -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }

            media.isEmpty() -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "No photos or videos found on this device",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            else -> PhotoGrid(
                media = gridMedia,
                favorites = favorites,
                selected = selected,
                onOpenPhoto = { item ->
                    val stack = stackByCover[item.id]
                    if (stack != null) openStack = stack else onOpenPhoto(item)
                },
                onToggleSelect = { item ->
                    selected = if (item.id in selected) selected - item.id else selected + item.id
                },
                showScrubber = true,
                // The Memories carousel is one extra item at the top when it is shown.
                leadingItems = if (memories.isNotEmpty()) 1 else 0,
                stackSizes = stackSizes
            ) {
                if (memories.isNotEmpty()) {
                    item(key = "memories", span = { GridItemSpan(maxCurrentLineSpan) }) {
                        Column {
                            Text(
                                "Memories",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp)
                            )
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp)) {
                                items(memories, key = { it.yearsAgo }) { memory ->
                                    MemoryCard(memory) { onOpenPhoto(memory.items.first()) }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
            }
        }
    }

    if (batchRename) {
        var base by remember { mutableStateOf("photo") }
        AlertDialog(
            onDismissRequest = { batchRename = false },
            title = { Text("Rename ${selected.size} items") },
            text = {
                OutlinedTextField(
                    value = base,
                    onValueChange = { base = it },
                    singleLine = true,
                    label = { Text("Base name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    batchRename = false
                    renameSelected(base.trim())
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { batchRename = false }) { Text("Cancel") }
            }
        )
    }

    openStack?.let { stack ->
        Dialog(
            onDismissRequest = { openStack = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${stack.items.size} similar photos",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                    TextButton(onClick = { openStack = null }) { Text("Close") }
                }
                PhotoGrid(
                    media = stack.items,
                    favorites = favorites,
                    onOpenPhoto = { item ->
                        openStack = null
                        onOpenPhoto(item)
                    }
                )
            }
        }
    }

    comparePair?.let { pair ->
        Dialog(
            onDismissRequest = { comparePair = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Compare",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { comparePair = null }) { Text("Close") }
                }
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ComparePane(pair.first, Modifier.weight(1f))
                    ComparePane(pair.second, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ComparePane(item: MediaItem, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AsyncImage(
            model = item.uri,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
        )
        Text(
            item.displayName,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1
        )
        Text(
            listOfNotNull(
                if (item.width > 0) "${item.width}\u00D7${item.height}" else null,
                formatSize(item.sizeBytes)
            ).joinToString(" \u00B7 "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PermissionNeeded(onRequest: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Allow access", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Nijatva Photos stores your photos and videos on this device. " +
                "Grant photo and video access to see your gallery.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRequest) { Text("Allow access") }
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onFavourite: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onCompare: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Filled.Close, contentDescription = "Cancel selection")
        }
        Text(
            if (count == 1) "1 selected" else "$count selected",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onShare) {
            Icon(Icons.Filled.Share, contentDescription = "Share")
        }
        IconButton(onClick = onFavourite) {
            Icon(Icons.Filled.Favorite, contentDescription = "Add to favourites")
        }
        IconButton(onClick = onRename) {
            Icon(painterResource(R.drawable.ic_edit), contentDescription = "Rename")
        }
        if (count == 2) {
            IconButton(onClick = onCompare) {
                Icon(painterResource(R.drawable.ic_compare), contentDescription = "Compare")
            }
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = "Delete")
        }
    }
}
