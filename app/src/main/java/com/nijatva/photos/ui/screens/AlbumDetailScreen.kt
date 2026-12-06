package com.nijatva.photos.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.nijatva.photos.R
import com.nijatva.photos.data.MediaItem
import com.nijatva.photos.ui.components.PhotoGrid
import com.nijatva.photos.ui.vm.AlbumDetailVMFactory
import com.nijatva.photos.ui.vm.AlbumDetailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailScreen(
    onBack: () -> Unit,
    onOpenPhoto: (MediaItem) -> Unit
) {
    val vm: AlbumDetailViewModel = viewModel(factory = AlbumDetailVMFactory)

    val media by vm.media.collectAsStateWithLifecycle()
    val allMedia by vm.allMedia.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val title by vm.title.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current

    // ---- multi-select on the album grid ----
    var picked by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val pickedItems = remember(picked, media) { media.filter { it.id in picked } }
    BackHandler(enabled = picked.isNotEmpty()) { picked = emptySet() }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            picked = emptySet()
            Toast.makeText(context, "Deleted", Toast.LENGTH_SHORT).show()
        }
    }

    fun sharePicked(context: android.content.Context) {
        val uris = ArrayList(pickedItems.map { Uri.parse(it.uri) })
        if (uris.isEmpty()) return
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share"))
        picked = emptySet()
    }

    fun removePicked() {
        if (picked.isEmpty()) return
        vm.updateMembers(emptyList(), picked.toList())
        picked = emptySet()
    }

    fun deletePicked(context: android.content.Context) {
        val uris = pickedItems.map { Uri.parse(it.uri) }
        if (uris.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val request = MediaStore.createDeleteRequest(context.contentResolver, uris)
            deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        } else {
            Toast.makeText(context, "Deleting needs Android 11 or newer", Toast.LENGTH_SHORT).show()
        }
    }

    val mediaIds by vm.mediaIds.collectAsStateWithLifecycle()

    var showPicker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            if (vm.isUserAlbum) {
                ExtendedFloatingActionButton(
                    onClick = { showPicker = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Add photos") }
                )
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (picked.isNotEmpty()) {
                AlbumSelectionBar(
                    count = picked.size,
                    onClose = { picked = emptySet() },
                    onShare = { sharePicked(context) },
                    onRemove = { removePicked() },
                    onDelete = { deletePicked(context) }
                )
            }
            Box(Modifier.weight(1f)) {
                if (media.isEmpty()) {
                    Text(
                        "This album is empty. Tap \u201CAdd photos\u201D to pick some.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    PhotoGrid(
                        media = media,
                        favorites = favorites,
                        onOpenPhoto = onOpenPhoto,
                        selected = picked,
                        onToggleSelect = { item ->
                            picked = if (item.id in picked) picked - item.id else picked + item.id
                        }
                    )
                }
            }
        }
    }

    if (showPicker && vm.isUserAlbum) {
        MediaPickerDialog(
            allMedia = allMedia,
            initial = mediaIds,
            onDismiss = { showPicker = false },
            onConfirm = { selected ->
                val added = selected - mediaIds
                val removed = mediaIds - selected
                vm.updateMembers(added.toList(), removed.toList())
                showPicker = false
            }
        )
    }
}

@Composable
private fun MediaPickerDialog(
    allMedia: List<MediaItem>,
    initial: Set<Long>,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit
) {
    var selected by remember { mutableStateOf(initial) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Text("Select photos", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = { onConfirm(selected) }) { Text("Done (${selected.size})") }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(1.dp)
                ) {
                    items(allMedia, key = { it.id }) { item ->
                        val checked = item.id in selected
                        Box(
                            Modifier
                                .aspectRatio(1f)
                                .padding(1.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .clickable {
                                    selected = if (checked) selected - item.id else selected + item.id
                                }
                        ) {
                            AsyncImage(
                                model = item.uri,
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (checked) {
                                Checkbox(
                                    checked = true,
                                    onCheckedChange = null,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun AlbumSelectionBar(
    count: Int,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit,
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
        IconButton(onClick = onRemove) {
            Icon(
                painterResource(R.drawable.ic_album_remove),
                contentDescription = "Remove from album"
            )
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = "Delete")
        }
    }
}
