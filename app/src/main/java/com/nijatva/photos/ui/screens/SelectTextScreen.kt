package com.nijatva.photos.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** One recognised line and where it sits on the bitmap. */
private data class OcrLine(val text: String, val box: Rect)

/**
 * Select text — the Google-Photos-style flow: the photo stays on screen, the recognised text
 * is highlighted *on the image*, and the pill at the bottom copies, selects all or shares.
 *
 * <p>Long-press a line to start, then drag up or down to extend the selection across lines.
 * Selection is line-level: ML Kit gives a box per line, and a line is a comfortable target for
 * a finger even on a dense poster.
 */
@Composable
fun SelectTextScreen(
    imageUri: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    var bitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var lines by remember(imageUri) { mutableStateOf<List<OcrLine>>(emptyList()) }
    var scanning by remember(imageUri) { mutableStateOf(true) }
    var anchor by remember(imageUri) { mutableStateOf<Int?>(null) }
    var cursor by remember(imageUri) { mutableStateOf<Int?>(null) }

    LaunchedEffect(imageUri) {
        scanning = true
        val loaded = withContext(Dispatchers.IO) { loadBitmap(context, Uri.parse(imageUri)) }
        bitmap = loaded
        lines = if (loaded == null) emptyList() else recognise(loaded)
        scanning = false
    }

    val selectedIndices: List<Int> = run {
        val a = anchor ?: return@run emptyList()
        val b = cursor ?: a
        if (a <= b) (a..b).toList() else (b..a).toList()
    }
    val selectedText = selectedIndices.mapNotNull { lines.getOrNull(it)?.text }
        .joinToString("\n")
        .ifBlank { lines.joinToString("\n") { it.text } }

    fun copyOut() {
        if (selectedText.isEmpty()) return
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("Photo text", selectedText))
        Toast.makeText(context, "Text copied", Toast.LENGTH_SHORT).show()
    }

    fun shareOut() {
        if (selectedText.isEmpty()) return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, selectedText)
        }
        try {
            context.startActivity(Intent.createChooser(send, "Share text"))
        } catch (e: Exception) {
            Toast.makeText(context, "No app found to share", Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = 96.dp)) {
            val bmp = bitmap
            if (bmp != null) {
                // Fit-centre: the same maths the Image composable uses, so the boxes line up.
                val scale = minOf(maxWidth.value / bmp.width, maxHeight.value / bmp.height)
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val dx = (maxWidth.value - drawW) / 2f
                val dy = (maxHeight.value - drawH) / 2f
                val density = androidx.compose.ui.platform.LocalDensity.current.density

                fun toScreen(box: Rect): androidx.compose.ui.geometry.Rect {
                    val left = (dx + box.left * scale) * density
                    val top = (dy + box.top * scale) * density
                    val right = (dx + box.right * scale) * density
                    val bottom = (dy + box.bottom * scale) * density
                    return androidx.compose.ui.geometry.Rect(left, top, right, bottom)
                }

                fun lineAt(point: Offset): Int? {
                    lines.forEachIndexed { index, line ->
                        if (toScreen(line.box).contains(point)) return index
                    }
                    // Nothing directly under the finger: take the nearest line vertically, so a
                    // drag between two lines still moves the selection.
                    var best: Int? = null
                    var bestDistance = Float.MAX_VALUE
                    lines.forEachIndexed { index, line ->
                        val r = toScreen(line.box)
                        val d = when {
                            point.y < r.top -> r.top - point.y
                            point.y > r.bottom -> point.y - r.bottom
                            else -> 0f
                        }
                        if (d < bestDistance) {
                            bestDistance = d
                            best = index
                        }
                    }
                    return if (bestDistance < 80f) best else null
                }

                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                )

                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(lines) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    val hit = lineAt(offset)
                                    anchor = hit
                                    cursor = hit
                                },
                                onDrag = { change, _ ->
                                    if (anchor != null) {
                                        lineAt(change.position)?.let { cursor = it }
                                    }
                                },
                                onDragEnd = {},
                                onDragCancel = {}
                            )
                        }
                ) {
                    selectedIndices.forEach { index ->
                        val line = lines.getOrNull(index) ?: return@forEach
                        val r = toScreen(line.box)
                        drawRect(
                            color = Color(0x662B9FF4),
                            topLeft = Offset(r.left, r.top),
                            size = Size(r.width, r.height)
                        )
                    }
                }
            } else if (scanning) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Select text",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
            }
        }

        if (!scanning && lines.isEmpty()) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("No text found in this photo", color = Color.White)
            }
        }

        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF2B2B2B))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { copyOut() }, enabled = lines.isNotEmpty()) {
                Text("Copy", color = if (lines.isEmpty()) Color.White.copy(alpha = 0.4f) else Color.White)
            }
            Text("|", color = Color.White.copy(alpha = 0.3f))
            TextButton(
                onClick = {
                    if (lines.isNotEmpty()) {
                        anchor = 0
                        cursor = lines.lastIndex
                    }
                },
                enabled = lines.isNotEmpty()
            ) {
                Text("Select all", color = if (lines.isEmpty()) Color.White.copy(alpha = 0.4f) else Color.White)
            }
            Text("|", color = Color.White.copy(alpha = 0.3f))
            TextButton(onClick = { shareOut() }, enabled = lines.isNotEmpty()) {
                Text("Share", color = if (lines.isEmpty()) Color.White.copy(alpha = 0.4f) else Color.White)
            }
        }
    }
}

/* ---------------- helpers ---------------- */

private fun loadBitmap(context: Context, uri: Uri): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
} catch (e: Exception) {
    null
}

private suspend fun recognise(bitmap: Bitmap): List<OcrLine> =
    suspendCancellableCoroutine { continuation ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { text ->
                val found = text.textBlocks
                    .flatMap { block -> block.lines }
                    .mapNotNull { line ->
                        val box = line.boundingBox ?: return@mapNotNull null
                        OcrLine(line.text, box)
                    }
                recognizer.close()
                continuation.resume(found)
            }
            .addOnFailureListener {
                recognizer.close()
                continuation.resume(emptyList())
            }
    }
