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
import com.nijatva.photos.data.Prefs
import com.nijatva.photos.ui.components.MemoryCard
import com.nijatva.photos.ui.components.PhotoGrid
import com.nijatva.photos.ui.vm.PhotosVMFactory
import com.nijatva.photos.ui.vm.PhotosViewModel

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
                onDelete = { deleteSelected() }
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
                media = sortedMedia,
                favorites = favorites,
                selected = selected,
                onOpenPhoto = onOpenPhoto,
                onToggleSelect = { item ->
                    selected = if (item.id in selected) selected - item.id else selected + item.id
                },
                showScrubber = true,
                // The Memories carousel is one extra item at the top when it is shown.
                leadingItems = if (memories.isNotEmpty()) 1 else 0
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
    onDelete: () -> Unit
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
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = "Delete")
        }
    }
}
