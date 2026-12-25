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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** One recognised word and where it sits on the bitmap. */
private data class OcrWord(val text: String, val box: Rect)

/**
 * Select text — the Google-Photos-style flow: the photo stays on screen, the recognised words
 * are highlighted *on the image*, and the pill at the bottom copies, selects all or shares.
 *
 * <p>Word level, not line level: long-press a word to start, drag to extend across words, then
 * drag either round handle to fine-tune the start or the end of the selection.
 */
@Composable
fun SelectTextScreen(
    imageUri: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    var bitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var words by remember(imageUri) { mutableStateOf<List<OcrWord>>(emptyList()) }
    var scanning by remember(imageUri) { mutableStateOf(true) }
    var anchor by remember(imageUri) { mutableStateOf<Int?>(null) }
    var cursor by remember(imageUri) { mutableStateOf<Int?>(null) }

    LaunchedEffect(imageUri) {
        scanning = true
        val loaded = withContext(Dispatchers.IO) { loadBitmap(context, Uri.parse(imageUri)) }
        bitmap = loaded
        words = if (loaded == null) emptyList() else recogniseWords(loaded)
        scanning = false
    }

    val firstIndex = run {
        val a = anchor ?: return@run -1
        val b = cursor ?: a
        minOf(a, b)
    }
    val lastIndex = run {
        val a = anchor ?: return@run -1
        val b = cursor ?: a
        maxOf(a, b)
    }
    val selectedText = if (firstIndex >= 0) {
        words.subList(firstIndex.coerceAtLeast(0), (lastIndex + 1).coerceAtMost(words.size))
            .joinToString(" ") { it.text }
    } else {
        words.joinToString(" ") { it.text }
    }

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
            val density = LocalDensity.current.density

            if (bmp != null) {
                // Fit-centre maths, in dp; multiplied by density when drawn or hit-tested.
                val scale = minOf(maxWidth.value / bmp.width, maxHeight.value / bmp.height)
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val dx = (maxWidth.value - drawW) / 2f
                val dy = (maxHeight.value - drawH) / 2f

                fun toScreen(box: Rect): androidx.compose.ui.geometry.Rect {
                    val left = (dx + box.left * scale) * density
                    val top = (dy + box.top * scale) * density
                    val right = (dx + box.right * scale) * density
                    val bottom = (dy + box.bottom * scale) * density
                    return androidx.compose.ui.geometry.Rect(left, top, right, bottom)
                }

                fun wordAt(point: Offset): Int? {
                    words.forEachIndexed { index, word ->
                        if (toScreen(word.box).contains(point)) return index
                    }
                    var best: Int? = null
                    var bestDistance = Float.MAX_VALUE
                    words.forEachIndexed { index, word ->
                        val r = toScreen(word.box)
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
                    return if (bestDistance < 90f) best else null
                }

                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )

                // Highlights, drawn under the touch layer.
                Canvas(Modifier.fillMaxSize()) {
                    if (firstIndex >= 0) {
                        for (i in firstIndex..lastIndex) {
                            val word = words.getOrNull(i) ?: continue
                            val r = toScreen(word.box)
                            drawRect(
                                color = Color(0x662B9FF4),
                                topLeft = Offset(r.left, r.top),
                                size = Size(r.width, r.height)
                            )
                        }
                    }
                }

                // Selection gestures: long-press a word, then drag to extend.
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(words) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    val hit = wordAt(offset)
                                    anchor = hit
                                    cursor = hit
                                },
                                onDrag = { change, _ ->
                                    if (anchor != null) {
                                        wordAt(change.position)?.let { cursor = it }
                                    }
                                },
                                onDragEnd = {},
                                onDragCancel = {}
                            )
                        }
                )

                // Draggable handles, drawn on top so they win the touch.
                if (firstIndex >= 0) {
                    val startWord = words.getOrNull(firstIndex)
                    val endWord = words.getOrNull(lastIndex)
                    if (startWord != null) {
                        val r = toScreen(startWord.box)
                        SelectionHandle(
                            x = r.left,
                            y = r.bottom,
                            onDrag = { point ->
                                wordAt(point)?.let { hit ->
                                    anchor = hit.coerceAtMost(lastIndex)
                                    cursor = lastIndex
                                }
                            }
                        )
                    }
                    if (endWord != null) {
                        val r = toScreen(endWord.box)
                        SelectionHandle(
                            x = r.right,
                            y = r.bottom,
                            onDrag = { point ->
                                wordAt(point)?.let { hit ->
                                    anchor = firstIndex
                                    cursor = hit.coerceAtLeast(firstIndex)
                                }
                            }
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

        if (!scanning && words.isEmpty()) {
            Text(
                "No text found in this photo",
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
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
            TextButton(onClick = { copyOut() }, enabled = words.isNotEmpty()) {
                Text("Copy", color = if (words.isEmpty()) Color.White.copy(alpha = 0.4f) else Color.White)
            }
            Text("|", color = Color.White.copy(alpha = 0.3f))
            TextButton(
                onClick = {
                    if (words.isNotEmpty()) {
                        anchor = 0
                        cursor = words.lastIndex
                    }
                },
                enabled = words.isNotEmpty()
            ) {
                Text("Select all", color = if (words.isEmpty()) Color.White.copy(alpha = 0.4f) else Color.White)
            }
            Text("|", color = Color.White.copy(alpha = 0.3f))
            TextButton(onClick = { shareOut() }, enabled = words.isNotEmpty()) {
                Text("Share", color = if (words.isEmpty()) Color.White.copy(alpha = 0.4f) else Color.White)
            }
        }
    }
}

/** A round drag handle sitting at one end of the selection. */
@Composable
private fun SelectionHandle(
    x: Float,
    y: Float,
    onDrag: (Offset) -> Unit
) {
    val density = LocalDensity.current.density
    Box(
        Modifier
            .offset { IntOffset((x - 11 * density).toInt(), (y - 11 * density).toInt()) }
            .size(22.dp)
            .clip(CircleShape)
            .background(Color(0xFF2B9FF4))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDrag(it) },
                    onDrag = { change, _ -> onDrag(change.position) }
                )
            }
    )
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

private suspend fun recogniseWords(bitmap: Bitmap): List<OcrWord> =
    suspendCancellableCoroutine { continuation ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { text ->
                val found = text.textBlocks
                    .flatMap { block -> block.lines }
                    .flatMap { line -> line.elements }
                    .mapNotNull { element ->
                        val box = element.boundingBox ?: return@mapNotNull null
                        OcrWord(element.text, box)
                    }
                recognizer.close()
                continuation.resume(found)
            }
            .addOnFailureListener {
                recognizer.close()
                continuation.resume(emptyList())
            }
    }
