package com.nijatva.photos.ui.screens

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import java.io.File
import java.util.Locale

/**
 * Trim — pick a start and an end, then re-encode that span into a new video.
 *
 * <p>Uses Media3's Transformer, so the result is a real file in Movies/Nijatva Photos, not a
 * pair of numbers stored next to the original. The original is never modified.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrimScreen(
    videoUri: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    val exo = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            prepare()
        }
    }
    DisposableEffect(videoUri) {
        onDispose { runCatching { exo.release() } }
    }

    var durationMs by remember { mutableFloatStateOf(0f) }
    var startMs by remember { mutableFloatStateOf(0f) }
    var endMs by remember { mutableFloatStateOf(0f) }
    var exporting by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }

    LaunchedEffect(exo) {
        // Duration is known once the player has prepared; poll briefly instead of blocking.
        repeat(40) {
            val d = exo.duration
            if (d > 0) {
                durationMs = d.toFloat()
                endMs = d.toFloat()
                return@LaunchedEffect
            }
            kotlinx.coroutines.delay(100)
        }
    }

    fun export() {
        if (durationMs <= 0f || endMs - startMs < 500f) {
            Toast.makeText(context, "Pick at least half a second", Toast.LENGTH_SHORT).show()
            return
        }
        exporting = true
        progress = "Preparing…"

        val output = File(context.cacheDir, "trim_${System.currentTimeMillis()}.mp4")
        val item = MediaItem.Builder()
            .setUri(videoUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs.toLong())
                    .setEndPositionMs(endMs.toLong())
                    .build()
            )
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    val saved = saveToGallery(context, output)
                    exporting = false
                    progress = ""
                    Toast.makeText(
                        context,
                        if (saved) "Saved to Movies/Nijatva Photos" else "Exported, but not saved",
                        Toast.LENGTH_LONG
                    ).show()
                    if (saved) onBack()
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    exporting = false
                    progress = ""
                    Toast.makeText(
                        context,
                        "Trim failed: ${exportException.message ?: "unknown"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            })
            .build()

        transformer.start(
            Composition.Builder(
                EditedMediaItemSequence(listOf(EditedMediaItem.Builder(item).build()))
            ).build(),
            output.absolutePath
        )
        progress = "Trimming…"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Trim video") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                AndroidView(
                    factory = { ctx -> PlayerView(ctx).apply { player = exo } },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Text(
                "Start ${format(startMs.toLong())}  ·  End ${format(endMs.toLong())}  ·  " +
                    "Length ${format((endMs - startMs).toLong())}",
                style = MaterialTheme.typography.bodyMedium
            )

            RangeSlider(
                value = startMs..endMs,
                onValueChange = { range ->
                    startMs = range.start
                    endMs = range.endInclusive
                    exo.seekTo(startMs.toLong())
                },
                valueRange = 0f..(if (durationMs > 0f) durationMs else 1f),
                enabled = durationMs > 0f && !exporting
            )

            if (progress.isNotEmpty()) {
                Text(progress, style = MaterialTheme.typography.bodySmall)
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { export() },
                    enabled = !exporting && durationMs > 0f,
                    modifier = Modifier.weight(1f)
                ) { Text(if (exporting) "Working…" else "Save trimmed copy") }
            }
        }
    }
}

private fun format(ms: Long): String {
    val total = ms / 1000
    return String.format(Locale.US, "%d:%02d", total / 60, total % 60)
}

/** Copies the finished file into Movies/Nijatva Photos so every gallery sees it. */
private fun saveToGallery(context: Context, file: File): Boolean = try {
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Nijatva Photos")
        }
    }
    val target = context.contentResolver.insert(
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values
    ) ?: return false
    context.contentResolver.openOutputStream(target)?.use { out ->
        file.inputStream().use { it.copyTo(out) }
    }
    file.delete()
    true
} catch (e: Exception) {
    false
}
