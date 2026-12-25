package com.nijatva.photos.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.content.ContentValues
import android.provider.MediaStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.nijatva.photos.ui.GoogleLens
import com.nijatva.photos.data.MediaItem
import com.nijatva.photos.data.Prefs
import com.nijatva.photos.data.UserAlbum
import com.nijatva.photos.R
import com.nijatva.photos.findApp
import com.nijatva.photos.sync.SyncResult
import com.nijatva.photos.ui.DeleteResult
import com.nijatva.photos.ui.RenameResult
import com.nijatva.photos.ui.components.formatDate
import com.nijatva.photos.ui.NijatvaApps
import com.nijatva.photos.ui.components.ActionSheet
import com.nijatva.photos.ui.components.SheetAction
import com.nijatva.photos.ui.components.SheetSection
import com.nijatva.photos.ui.components.formatSize
import com.nijatva.photos.ui.convertToPdf
import com.nijatva.photos.ui.SharePrivacy
import com.nijatva.photos.ui.readExifLocation
import com.nijatva.photos.ui.readSharePrivacy
import com.nijatva.photos.ui.sendToGooglePhotos
import com.nijatva.photos.ui.prepareScrubbedShare
import com.nijatva.photos.ui.renameMedia
import com.nijatva.photos.ui.saveVideoFrame
import com.nijatva.photos.ui.setContactAvatar
import com.nijatva.photos.ui.setWallpaperFrom
import com.nijatva.photos.ui.vm.PhotoPagerVMFactory
import com.nijatva.photos.ui.vm.PhotoPagerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.gestures.detectTransformGestures
import com.nijatva.photos.ui.scanQrCode
import com.nijatva.photos.ui.QrResult
import android.content.ClipboardManager
import android.content.ClipData
import androidx.compose.material3.AssistChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.nijatva.photos.ui.stripAllExif
import com.nijatva.photos.ui.readExifEditable
import com.nijatva.photos.ui.editExif
import com.nijatva.photos.ui.ExifEditResult

/** Which album-sheet mode the viewer is showing. */
private enum class AlbumPickerMode(val title: String) {
    ADD("Add to album"),
    MOVE("Move to album"),
    COPY("Copy to album")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoPagerScreen(
    onBack: () -> Unit,
    onOpenAlbum: (Long) -> Unit = {},
    onOpenBucket: (String) -> Unit = {},
    onOpenEditor: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val vm: PhotoPagerViewModel = viewModel(factory = PhotoPagerVMFactory)

    val media by vm.media.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val albums by vm.userAlbums.collectAsStateWithLifecycle()

    var showInfo by remember { mutableStateOf(false) }
    var albumPicker by remember { mutableStateOf<AlbumPickerMode?>(null) }
    var showRename by remember { mutableStateOf(false) }

    // Camera: capture into our own cache through ACTION_IMAGE_CAPTURE, then copy the
    // result into MediaStore so Nijatva Gallery (and every other gallery) sees it.
    var captureUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = captureUri
        if (result.resultCode == android.app.Activity.RESULT_OK && uri != null) {
            val ok = saveCaptureToGallery(context, uri)
            Toast.makeText(
                context,
                if (ok) "Photo saved to your gallery" else "Could not save the photo",
                Toast.LENGTH_LONG
            ).show()
        }
        captureUri = null
    }
    var menuOpen by remember { mutableStateOf(false) }
    var pendingRename by remember { mutableStateOf<String?>(null) }
    // Whether the on-image Select text mode is open for the current photo.
    var selectTextOpen by remember { mutableStateOf(false) }
    var trimOpen by remember { mutableStateOf(false) }
    var slideshow by remember { mutableStateOf(false) }
    var qrResult by remember { mutableStateOf<QrResult?>(null) }
    var rateOpen by remember { mutableStateOf(false) }
    var tagsOpen by remember { mutableStateOf(false) }
    var exifOpen by remember { mutableStateOf(false) }
    var sharePrompt by remember { mutableStateOf<SharePrivacy?>(null) }
    var currentRating by remember { mutableStateOf(0) }
    var currentTags by remember { mutableStateOf<List<String>>(emptyList()) }
    val scope = rememberCoroutineScope()

    if (media.isEmpty()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) { CircularProgressIndicator() }
        return
    }

    val pagerState = rememberPagerState(initialPage = vm.initialIndex, pageCount = { media.size })

    // Slideshow: advance every 3 seconds until the user taps to stop.
    LaunchedEffect(slideshow) {
        while (slideshow && media.size > 1) {
            delay(3000)
            pagerState.animateScrollToPage((pagerState.currentPage + 1) % media.size)
        }
    }
    val current = media[pagerState.currentPage.coerceIn(0, media.size - 1)]
    val isFavorite = current.id in favorites

    // Remember what was viewed (Explore -> Recently viewed).
    LaunchedEffect(current.id) { Prefs.addRecentlyViewed(context, current.id) }

    // Tags and star rating of the photo on screen.
    LaunchedEffect(current.id) {
        val repo = context.findApp().container.repository
        currentRating = runCatching { repo.ratingOf(current.id) }.getOrDefault(0)
        currentTags = runCatching { repo.tagsFor(current.id) }.getOrDefault(emptyList())
    }

    // ---- actions (need `current`, so they live here) ----

    val doConvertPdf: () -> Unit = {
        scope.launch {
            val name = convertToPdf(context, Uri.parse(current.uri), current.displayName)
            Toast.makeText(
                context,
                if (name != null) "Saved $name to Downloads" else "Could not convert to PDF",
                Toast.LENGTH_LONG
            ).show()
        }
        Unit
    }

    val contactPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) scope.launch {
            val ok = setContactAvatar(context, Uri.parse(current.uri), uri)
            Toast.makeText(
                context,
                if (ok) "Contact photo updated" else "Could not update contact photo",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val contactPermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) contactPicker.launch(null)
        else Toast.makeText(
            context, "Contacts permission is needed to set an avatar", Toast.LENGTH_SHORT
        ).show()
    }

    val legacyStorage = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) doConvertPdf()
        else Toast.makeText(
            context, "Storage permission is needed to save the PDF", Toast.LENGTH_SHORT
        ).show()
    }

    val doWallpaper: () -> Unit = {
        scope.launch {
            val ok = setWallpaperFrom(context, Uri.parse(current.uri))
            Toast.makeText(
                context, if (ok) "Wallpaper set" else "Could not set wallpaper", Toast.LENGTH_SHORT
            ).show()
        }
        Unit
    }

    val doContactAvatar: () -> Unit = {
        val needed = arrayOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS
        )
        if (needed.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        ) contactPicker.launch(null)
        else contactPermissions.launch(needed)
    }

    val intentSenderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            pendingRename?.let { target ->
                scope.launch {
                    if (renameMedia(context, current, target) is RenameResult.Success) {
                        vm.refreshMedia()
                        Toast.makeText(context, "Renamed", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Rename failed", Toast.LENGTH_SHORT).show()
                    }
                    pendingRename = null
                }
            }
        } else pendingRename = null
    }

    val onConvertPdf: () -> Unit = {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val perm = Manifest.permission.WRITE_EXTERNAL_STORAGE
            if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
                doConvertPdf()
            } else {
                legacyStorage.launch(perm)
            }
        } else {
            doConvertPdf()
        }
        Unit
    }

    // ---- layout ----

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(state = pagerState) { page ->
            val pageItem = media[page]
            if (pageItem.isVideo) {
                VideoPlayer(uri = pageItem.uri, modifier = Modifier.fillMaxSize())
            } else {
                ZoomablePhoto(
                    uri = pageItem.uri,
                    onLongPress = { selectTextOpen = true }
                )
            }
        }

        // Top bar: back | date & time | camera + overflow menu
        val takenAt = remember(current.id) {
            val zdt = java.time.Instant.ofEpochMilli(current.dateTakenMillis)
                .atZone(java.time.ZoneId.systemDefault())
            java.time.format.DateTimeFormatter.ofPattern("d MMMM").format(zdt) to
                java.time.format.DateTimeFormatter.ofPattern("h:mm a").format(zdt).lowercase()
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(top = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    takenAt.first,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    takenAt.second,
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.labelSmall
                )
            }
            IconButton(onClick = {
                val target = createCaptureUri(context)
                if (target == null) {
                    NijatvaApps.openCamera(context)
                } else {
                    captureUri = target
                    val intent = android.content.Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                        putExtra(MediaStore.EXTRA_OUTPUT, target)
                        addFlags(android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    }
                    try {
                        cameraLauncher.launch(intent)
                    } catch (e: Exception) {
                        captureUri = null
                        NijatvaApps.openCamera(context)
                    }
                }
            }) {
                Icon(
                    painterResource(R.drawable.ic_camera),
                    contentDescription = "Open camera",
                    tint = Color.White
                )
            }
            Row {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, "More options", tint = Color.White)
                }
            }
        }

        // ---- Material 3 categorized action sheet (overflow menu) ----
        if (menuOpen) {
            ActionSheet(
                sections = listOf(
                    SheetSection("Nijatva apps", buildList {
                        add(SheetAction("Edit in Nijatva Editor", R.drawable.ic_edit) {
                            // The sibling editor, or a plain message. Opening the in-app
                            // Photalius editor here made this row lie about what it does.
                            if (!NijatvaApps.editInPhotoEditor(context, current.uri, current.mimeType)) {
                                Toast.makeText(
                                    context,
                                    "Nijatva Editor is not installed — use Edit in Photalius",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        })
                        if (current.mimeType?.startsWith("video/") == true) {
                            add(SheetAction("Play in Nijatva Player", R.drawable.ic_play) {
                                NijatvaApps.playVideo(context, current.uri, current.mimeType)
                            })
                        }
                        add(SheetAction("Open Nijatva Camera", R.drawable.ic_camera) {
                            NijatvaApps.openCamera(context)
                        })
                    }),
                    SheetSection("Edit", buildList {
                        add(SheetAction("Edit in Photalius", R.drawable.ic_edit) {
                            onOpenEditor(current.uri)
                        })
                        if (current.isVideo) {
                            add(SheetAction("Trim video", R.drawable.ic_edit) {
                                trimOpen = true
                            })
                            add(SheetAction("Save frame", R.drawable.ic_camera) {
                                scope.launch {
                                    val name = saveVideoFrame(context, current.uri)
                                    Toast.makeText(
                                        context,
                                        if (name != null) "Saved $name to Pictures/Nijatva Photos"
                                        else "Could not save the frame",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            })
                        }
                    }),
                    SheetSection("Cloud", listOf(
                        SheetAction("Back up now", R.drawable.ic_cloud_upload) {
                            // No destination is configured, and none ships with the app.
                            scope.launch {
                                val result = context.findApp().container.syncEngine.enqueue(current.id)
                                val message = when (result) {
                                    SyncResult.Success -> "Backed up"
                                    SyncResult.NotConfigured ->
                                        "No backup destination is set \u2014 the item is queued on this device only"
                                    is SyncResult.Error -> "Backup failed: ${result.message}"
                                }
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        },
                        SheetAction("Back up to Google Photos", R.drawable.ic_camera) {
                            sendToGooglePhotos(context, current)
                        }
                    )),
                    SheetSection("Organize", listOf(
                        SheetAction("Move to album", R.drawable.ic_folder) {
                            albumPicker = AlbumPickerMode.MOVE
                        },
                        SheetAction("Copy to album", R.drawable.ic_copy) {
                            albumPicker = AlbumPickerMode.COPY
                        },
                        SheetAction("Rename", R.drawable.ic_edit) {
                            showRename = true
                        }
                    )),
                    SheetSection("Security", listOf(
                        SheetAction("Set as private", R.drawable.ic_lock) {
                            vm.makePrivate(current.id)
                            Toast.makeText(
                                context, "Moved to the private vault", Toast.LENGTH_SHORT
                            ).show()
                            onBack()
                        },
                        SheetAction("Set as wallpaper", R.drawable.ic_wallpaper) {
                            doWallpaper()
                        },
                        SheetAction("Set as contact avatar", R.drawable.ic_person) {
                            doContactAvatar()
                        }
                    )),
                    SheetSection("Organise", listOf(
                        SheetAction("Rate", R.drawable.ic_star) {
                            rateOpen = true
                        },
                        SheetAction("Tags", R.drawable.ic_tag) {
                            tagsOpen = true
                        },
                        SheetAction("Edit metadata", R.drawable.ic_edit) {
                            exifOpen = true
                        }
                    )),
                    SheetSection("Conversion & search", listOf(
                        SheetAction("Convert to PDF", R.drawable.ic_pdf) {
                            onConvertPdf()
                        },
                        SheetAction("Google Lens", R.drawable.ic_lens) {
                            GoogleLens.open(context, current.uri, current.mimeType)
                        },
                        SheetAction("Select text", R.drawable.ic_lens) {
                            // The photo stays on screen and the recognised lines are highlighted
                            // on it: long-press a line, drag to extend, then Copy, Select all or
                            // Share from the pill at the bottom.
                            selectTextOpen = true
                        },
                        SheetAction("Scan QR code", R.drawable.ic_qr) {
                            scope.launch {
                                val found = scanQrCode(context, current.uri)
                                if (found == null) {
                                    Toast.makeText(
                                        context, "No QR code in this photo", Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    qrResult = found
                                }
                            }
                        },
                        SheetAction("Slideshow", R.drawable.ic_play) {
                            slideshow = true
                        },
                    ))
                ),
                onDismiss = { menuOpen = false }
            )
        }

        if (selectTextOpen) {
            SelectTextScreen(
                imageUri = current.uri,
                onBack = { selectTextOpen = false }
            )
        }

        if (trimOpen) {
            TrimScreen(
                videoUri = current.uri,
                onBack = { trimOpen = false }
            )
        }

        // Bottom action bar — one seamless pill: Share | Favorite | Edit | Trash | Info
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.15f))
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = {
                scope.launch {
                    val info = readSharePrivacy(context, current)
                    if (info.hasLocation || info.hasCamera || info.hasDate) {
                        sharePrompt = info
                    } else {
                        shareItem(context, current)
                    }
                }
            }) {
                Icon(Icons.Filled.Share, "Share", tint = Color.White)
            }
            IconButton(onClick = { vm.toggleFavorite(current.id) }) {
                Icon(
                    if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    if (isFavorite) "Remove favorite" else "Favorite",
                    tint = Color.White
                )
            }
            IconButton(onClick = {
                // Open the merged in-app Photalius editor on this photo.
                onOpenEditor(current.uri)
            }) {
                Icon(Icons.Filled.Edit, "Edit in Photalius", tint = Color.White)
            }
            IconButton(onClick = {
                vm.moveToTrash(current.id)
                Toast.makeText(context, "Moved to trash", Toast.LENGTH_SHORT).show()
                onBack()
            }) {
                Icon(Icons.Filled.Delete, "Delete", tint = Color.White)
            }
            IconButton(onClick = { showInfo = true }) {
                Icon(Icons.Filled.Info, "Details", tint = Color.White)
            }
        }

        // Direct visual-search button (Google-Lens style) — one tap, no menu.
        Row(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 74.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.92f))
                .clickable { GoogleLens.open(context, current.uri, current.mimeType) }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_lens),
                contentDescription = "Visual search",
                tint = Color(0xFF1A1A1A),
                modifier = Modifier.size(20.dp)
            )
            Text(
                "Lens",
                color = Color(0xFF1A1A1A),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }

    // ---- sheets & dialogs ----

    if (showInfo) {
        DetailsSheet(
            context = context,
            item = current,
            albums = albums.filter { it.mediaIds.contains(current.id) },
            onOpenBucket = {
                showInfo = false
                current.bucketName?.let(onOpenBucket)
            },
            onOpenAlbum = {
                showInfo = false
                onOpenAlbum(it)
            },
            onDismiss = { showInfo = false }
        )
    }

    albumPicker?.let { mode ->
        AlbumPickerSheet(
            title = mode.title,
            albums = albums,
            onDismiss = { albumPicker = null },
            onPick = { albumId ->
                when (mode) {
                    AlbumPickerMode.ADD, AlbumPickerMode.COPY -> vm.addToAlbum(albumId, current.id)
                    AlbumPickerMode.MOVE -> vm.moveToAlbum(albumId, current.id)
                }
                albumPicker = null
            },
            onCreateNew = { name ->
                scope.launch {
                    vm.createAlbumAndAdd(name, current.id, move = mode == AlbumPickerMode.MOVE)
                }
                albumPicker = null
            }
        )
    }

    if (slideshow) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(bottom = 96.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { slideshow = false }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    "Slideshow · tap to stop",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }

    sharePrompt?.let { info ->
        AlertDialog(
            onDismissRequest = { sharePrompt = null },
            title = { Text("Share this photo?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("This photo carries:")
                    if (info.hasLocation) Text("\u2022 Location (GPS)")
                    if (info.hasCamera) Text("\u2022 Camera details")
                    if (info.hasDate) Text("\u2022 Date taken")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    sharePrompt = null
                    scope.launch { shareItem(context, current, forceScrub = true) }
                }) { Text("Share without metadata") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        sharePrompt = null
                        scope.launch { shareItem(context, current) }
                    }) { Text("Share as is") }
                    TextButton(onClick = { sharePrompt = null }) { Text("Cancel") }
                }
            }
        )
    }

    if (exifOpen) {
        var description by remember(current.id) { mutableStateOf("") }
        var artist by remember(current.id) { mutableStateOf("") }
        var copyright by remember(current.id) { mutableStateOf("") }
        var hasLocation by remember(current.id) { mutableStateOf(false) }
        LaunchedEffect(current.id) {
            val editable = readExifEditable(context, current.uri)
            description = editable.description
            artist = editable.artist
            copyright = editable.copyright
            hasLocation = editable.hasLocation
        }
        AlertDialog(
            onDismissRequest = { exifOpen = false },
            title = { Text("Edit metadata") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        singleLine = true,
                        label = { Text("Description") }
                    )
                    OutlinedTextField(
                        value = artist,
                        onValueChange = { artist = it },
                        singleLine = true,
                        label = { Text("Artist") }
                    )
                    OutlinedTextField(
                        value = copyright,
                        onValueChange = { copyright = it },
                        singleLine = true,
                        label = { Text("Copyright") }
                    )
                    if (hasLocation) {
                        TextButton(onClick = {
                            exifOpen = false
                            scope.launch {
                                val r = editExif(
                                    context, current.uri, null, null, null, removeGps = true
                                )
                                Toast.makeText(
                                    context,
                                    if (r is ExifEditResult.Success) "Location removed"
                                    else "Could not remove the location",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }) { Text("Remove location (GPS)") }
                    }
                    TextButton(onClick = {
                        exifOpen = false
                        scope.launch {
                            val r = stripAllExif(context, current.uri)
                            Toast.makeText(
                                context,
                                if (r is ExifEditResult.Success) "Metadata removed"
                                else "Could not remove the metadata",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }) { Text("Remove all metadata") }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    exifOpen = false
                    scope.launch {
                        val r = editExif(
                            context, current.uri, description, artist, copyright,
                            removeGps = false
                        )
                        Toast.makeText(
                            context,
                            if (r is ExifEditResult.Success) "Metadata saved"
                            else "Could not save the metadata",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { exifOpen = false }) { Text("Cancel") }
            }
        )
    }

    if (rateOpen) {
        AlertDialog(
            onDismissRequest = { rateOpen = false },
            title = { Text("Rate this photo") },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (i in 1..5) {
                        IconButton(onClick = {
                            val next = if (currentRating == i) 0 else i
                            currentRating = next
                            scope.launch {
                                context.findApp().container.repository.setRating(current.id, next)
                            }
                            rateOpen = false
                        }) {
                            Icon(
                                painterResource(R.drawable.ic_star),
                                contentDescription = "$i stars",
                                tint = if (i <= currentRating) Color(0xFFF5B301)
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { rateOpen = false }) { Text("Close") }
            }
        )
    }

    if (tagsOpen) {
        var newTag by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { tagsOpen = false },
            title = { Text("Tags") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (currentTags.isEmpty()) {
                        Text("No tags yet", style = MaterialTheme.typography.bodySmall)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            currentTags.forEach { tag ->
                                AssistChip(
                                    onClick = {
                                        currentTags = currentTags - tag
                                        scope.launch {
                                            context.findApp().container.repository
                                                .removeTag(current.id, tag)
                                        }
                                    },
                                    label = { Text("$tag \u00D7") }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = newTag,
                        onValueChange = { newTag = it },
                        singleLine = true,
                        label = { Text("Add a tag") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newTag.trim().lowercase()
                    if (clean.isNotEmpty() && clean !in currentTags) {
                        currentTags = (currentTags + clean).sorted()
                        scope.launch {
                            context.findApp().container.repository.addTag(current.id, clean)
                        }
                    }
                    newTag = ""
                    tagsOpen = false
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { tagsOpen = false }) { Text("Close") }
            }
        )
    }

    qrResult?.let { qr ->
        AlertDialog(
            onDismissRequest = { qrResult = null },
            title = { Text("QR code") },
            text = { Text(qr.value) },
            confirmButton = {
                if (qr.isUrl) {
                    TextButton(onClick = {
                        qrResult = null
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(qr.value)))
                        }.onFailure {
                            Toast.makeText(context, "No browser found", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Open") }
                } else {
                    TextButton(onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("QR", qr.value))
                        qrResult = null
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }) { Text("Copy") }
                }
            },
            dismissButton = {
                TextButton(onClick = { qrResult = null }) { Text("Close") }
            }
        )
    }

    if (showRename) {
        var newName by remember(current.id) { mutableStateOf(current.displayName) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text("File name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newName.isNotBlank()) {
                        showRename = false
                        val target = newName.trim()
                        scope.launch {
                            when (val r = renameMedia(context, current, target)) {
                                is RenameResult.Success -> {
                                    vm.refreshMedia()
                                    Toast.makeText(context, "Renamed", Toast.LENGTH_SHORT).show()
                                }
                                is RenameResult.NeedsPermission -> {
                                    pendingRename = target
                                    intentSenderLauncher.launch(
                                        IntentSenderRequest.Builder(r.sender).build()
                                    )
                                }
                                is RenameResult.Error ->
                                    Toast.makeText(context, r.message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("Cancel") }
            }
        )
    }
}

/**
 * In-app video player with Google Photos-style overlay controls:
 * pause/play | elapsed / total time | mute (per-player volume).
 * Playback stops when the page leaves the viewport.
 */
@Composable
private fun VideoPlayer(uri: String, modifier: Modifier = Modifier) {
    var isPlaying by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0) }
    var durationMs by remember { mutableStateOf(0) }

    val player = remember {
        MediaPlayer().apply {
            setOnPreparedListener { mp ->
                durationMs = mp.duration
                mp.start()
                isPlaying = true
            }
            setOnCompletionListener {
                isPlaying = false
                positionMs = durationMs
            }
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            positionMs = player.currentPosition
            delay(200)
        }
    }

    DisposableEffect(uri) {
        onDispose {
            runCatching { player.stop() }
            runCatching { player.release() }
        }
    }

    Box(modifier) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            runCatching {
                                player.reset()
                                player.setDataSource(ctx, Uri.parse(uri))
                                player.setDisplay(holder)
                                player.prepareAsync()
                            }
                        }

                        override fun surfaceChanged(
                            holder: SurfaceHolder, format: Int, width: Int, height: Int
                        ) {}

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            runCatching { player.stop() }
                        }
                    })
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Overlay control bar (screenshot style)
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                runCatching {
                    if (player.isPlaying) {
                        player.pause()
                        isPlaying = false
                    } else {
                        if (durationMs > 0 && positionMs >= durationMs) {
                            player.seekTo(0)
                            positionMs = 0
                        }
                        player.start()
                        isPlaying = true
                    }
                }
            }) {
                if (isPlaying) PauseGlyph()
                else Icon(Icons.Filled.PlayArrow, "Play", tint = Color.White)
            }
            Text(
                "${formatMillis(positionMs)} / ${formatMillis(durationMs)}",
                color = Color.White,
                style = MaterialTheme.typography.labelMedium
            )
            IconButton(onClick = {
                isMuted = !isMuted
                runCatching {
                    val volume = if (isMuted) 0f else 1f
                    player.setVolume(volume, volume)
                }
            }) {
                Icon(
                    painterResource(
                        if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on
                    ),
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    tint = Color.White
                )
            }
        }
    }
}

/** Two-bar pause glyph (the pause icon is not in the core icon set). */
@Composable
private fun PauseGlyph() {
    Canvas(Modifier.size(width = 18.dp, height = 18.dp)) {
        val bar = size.width / 5f
        drawRect(
            color = Color.White,
            topLeft = Offset(0f, 0f),
            size = Size(bar, size.height)
        )
        drawRect(
            color = Color.White,
            topLeft = Offset(bar * 4f, 0f),
            size = Size(bar, size.height)
        )
    }
}

private fun formatMillis(ms: Int): String {
    val totalSeconds = ms / 1000
    return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

/** Circular white-on-translucent action button used in the viewer's bottom bar. */
@Composable
private fun CircleAction(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.15f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = Color.White)
    }
}

private suspend fun shareItem(
    context: Context,
    item: MediaItem,
    forceScrub: Boolean = false
) {
    var uriToShare = Uri.parse(item.uri)
    var scrubbed = false
    // "Erase personal information" (Settings), or the privacy prompt before sharing.
    if ((forceScrub || Prefs.stripMetadata(context)) && !item.isVideo) {
        val file = prepareScrubbedShare(context, item)
        if (file != null) {
            uriToShare = FileProvider.getUriForFile(
                context, "com.nijatva.photos.fileprovider", file
            )
            scrubbed = true
        }
    }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = item.mimeType
        putExtra(Intent.EXTRA_STREAM, uriToShare)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share via"))
    if (scrubbed) {
        Toast.makeText(
            context, "Shared without location / camera metadata", Toast.LENGTH_SHORT
        ).show()
    }
}

/* ------------------------------------------------------------------ */
/* Details sheet (screenshot 1 workflow)                               */
/* ------------------------------------------------------------------ */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailsSheet(
    context: Context,
    item: MediaItem,
    albums: List<UserAlbum>,
    onOpenBucket: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var location by remember(item.id) { mutableStateOf<String?>(null) }
    var locationChecked by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) {
        location = readExifLocation(context, item)
        locationChecked = true
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(formatDate(item.dateTakenMillis), style = MaterialTheme.typography.titleMedium)
            Text(
                item.displayName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                if (!locationChecked) "Checking location\u2026"
                else (location ?: "No location information"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Source: ${com.nijatva.photos.data.MediaSource.of(item)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider()

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(mediaLabel(item), style = MaterialTheme.typography.titleSmall)
                Text(
                    techLine(item),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!item.relativePath.isNullOrBlank()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenBucket() }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Phone/${item.relativePath!!.trim('/')}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }

            albums.forEach { album ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAlbum(album.album.albumId) }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "From \u201C${album.album.name}\u201D album",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }

            Text(
                "Storage: On this device (local-first)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun mediaLabel(item: MediaItem): String = when {
    item.isVideo -> "Video"
    item.bucketName?.contains("screenshot", ignoreCase = true) == true -> "Screenshot"
    else -> "Photo"
}

private fun techLine(item: MediaItem): String {
    val mp = if (item.width > 0 && item.height > 0)
        "%.1fMP | ".format(item.width * item.height / 1_000_000f) else ""
    val dims = if (item.width > 0) "${item.width} \u00D7 ${item.height} | " else ""
    return "$mp${dims}${formatSize(item.sizeBytes)} | ${item.mimeType.substringAfter('/')}"
}

/* ------------------------------------------------------------------ */
/* Album picker sheet (add / move / copy)                              */
/* ------------------------------------------------------------------ */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlbumPickerSheet(
    title: String,
    albums: List<UserAlbum>,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit,
    onCreateNew: (String) -> Unit
) {
    var newAlbumName by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))

            if (albums.isEmpty()) {
                Text(
                    "No albums yet \u2014 create one below",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            albums.forEach { album ->
                ListItem(
                    headlineContent = { Text(album.album.name) },
                    supportingContent = { Text("${album.mediaIds.size} items") },
                    modifier = Modifier.clickable { onPick(album.album.albumId) }
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            OutlinedTextField(
                value = newAlbumName,
                onValueChange = { newAlbumName = it },
                label = { Text("New album name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onCreateNew(newAlbumName.trim()) },
                enabled = newAlbumName.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Create album") }
        }
    }
}


/** FileProvider uri in our cache for ACTION_IMAGE_CAPTURE to write into. */
private fun createCaptureUri(context: android.content.Context): android.net.Uri? = try {
    val dir = java.io.File(context.cacheDir, "captures").apply { mkdirs() }
    val file = java.io.File(dir, "IMG_${System.currentTimeMillis()}.jpg")
    androidx.core.content.FileProvider.getUriForFile(
        context, "com.nijatva.photos.fileprovider", file
    )
} catch (e: Exception) {
    null
}

/** Copies a captured photo into MediaStore so it shows up in every gallery app. */
private fun saveCaptureToGallery(context: android.content.Context, source: android.net.Uri): Boolean = try {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "IMG_${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Nijatva Photos")
        }
    }
    val resolver = context.contentResolver
    val dest = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
    if (dest == null) {
        false
    } else {
        resolver.openInputStream(source)?.use { input ->
            resolver.openOutputStream(dest)?.use { out -> input.copyTo(out) }
        }
        true
    }
} catch (e: Exception) {
    false
}

/**
 * The photo, with the two gestures every gallery has: pinch to zoom, and double-tap to jump
 * between fit and 2.5x. Panning only starts once the photo is zoomed in, so at fit size a
 * horizontal swipe still turns the page. Long-press is still Select text.
 */
@Composable
private fun ZoomablePhoto(uri: String, onLongPress: () -> Unit) {
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    val zoomed = scale > 1f

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(uri) {
                detectTapGestures(
                    onLongPress = { onLongPress() },
                    onDoubleTap = {
                        if (zoomed) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(uri, zoomed) {
                if (zoomed) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        offset = if (scale <= 1f) Offset.Zero else offset + pan
                    }
                }
            }
    ) {
        AsyncImage(
            model = uri,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}
