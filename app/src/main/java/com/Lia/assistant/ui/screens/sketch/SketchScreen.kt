package com.Lia.assistant.ui.screens.sketch

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaEmptyState
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure on-device photo-to-pencil-sketch studio using the zero-permission Android Photo Picker.
 * Photos never leave the device.
 */
@Composable
fun SketchScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var sketchBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showOriginal by remember { mutableStateOf(false) }
    var blurRadius by remember { mutableFloatStateOf(10f) }
    var processing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        processing = true
        statusMessage = null
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { loadScaledBitmap(context, uri, 960) }
            if (loaded == null) {
                statusMessage = "फ़ोटो नहीं खुल सकी। दूसरी फ़ोटो चुनें।"
                processing = false
            } else {
                showOriginal = false
                sourceBitmap = loaded
            }
        }
    }

    // Debounced single-pass sketch generation when photo or softness slider changes
    LaunchedEffect(sourceBitmap, blurRadius) {
        val src = sourceBitmap ?: return@LaunchedEffect
        processing = true
        delay(80L)
        sketchBitmap = withContext(Dispatchers.Default) {
            PhotoSketchProcessor.toPencilSketch(src, blurRadius.roundToInt())
        }
        processing = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.accent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = NovaSpacing.lg)
            .padding(bottom = NovaSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
    ) {
        NovaTopBar(
            title = "Create Sketch",
            subtitle = "Photos into pencil sketches",
            onBack = onBack
        )

        NovaGlassCard(elevation = 4.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = colors.accentSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(NovaSpacing.sm))
                Text(
                    text = "100% on-device: आपकी फ़ोटो कहीं अपलोड या शेयर नहीं होती।",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        val activeBitmap = if (showOriginal) sourceBitmap else sketchBitmap
        val previewShape = RoundedCornerShape(NovaRadii.lg)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 5f)
                .clip(previewShape)
                .background(colors.surfaceGlass)
                .border(BorderStroke(1.dp, colors.surfaceBorder), previewShape),
            contentAlignment = Alignment.Center
        ) {
            when {
                activeBitmap != null -> {
                    Image(
                        bitmap = activeBitmap.asImageBitmap(),
                        contentDescription = if (showOriginal) "Original photo" else "Pencil sketch preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (processing) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.background.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = colors.accent)
                        }
                    }
                }
                processing -> {
                    CircularProgressIndicator(color = colors.accent)
                }
                else -> {
                    NovaEmptyState(
                        icon = Icons.Default.AddPhotoAlternate,
                        title = "Pick a photo",
                        subtitle = "Turn any photo into a clean pencil sketch right on your phone.",
                        actionLabel = "Choose Photo",
                        onAction = {
                            picker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                }
            }
        }

        if (sourceBitmap != null) {
            NovaGlassCard(elevation = 4.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sketch softness",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${blurRadius.roundToInt()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accentSecondary
                    )
                }
                Slider(
                    value = blurRadius,
                    onValueChange = { blurRadius = it },
                    valueRange = 3f..20f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent,
                        inactiveTrackColor = colors.surfaceBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sketch_intensity_slider")
                )
                Spacer(Modifier.height(NovaSpacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)
                ) {
                    NovaButton(
                        text = if (showOriginal) "Show Sketch" else "Show Original",
                        onClick = { showOriginal = !showOriginal },
                        style = NovaButtonStyle.SECONDARY,
                        icon = Icons.Default.AutoFixHigh,
                        modifier = Modifier.weight(1f),
                        testTag = "sketch_toggle_preview"
                    )
                    NovaButton(
                        text = "New Photo",
                        onClick = {
                            picker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        style = NovaButtonStyle.SECONDARY,
                        modifier = Modifier.weight(1f),
                        testTag = "sketch_pick_new"
                    )
                }
                Spacer(Modifier.height(NovaSpacing.sm))
                NovaButton(
                    text = "Save Sketch to Gallery",
                    onClick = {
                        val bmp = sketchBitmap ?: return@NovaButton
                        processing = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { saveBitmapToGallery(context, bmp) }
                            statusMessage = if (ok) {
                                "स्केच गैलरी (Pictures/JoyaSketches) में सेव हो गया।"
                            } else {
                                "सेव नहीं हो पाया। फिर से कोशिश करें।"
                            }
                            processing = false
                        }
                    },
                    style = NovaButtonStyle.PRIMARY,
                    icon = Icons.Default.Download,
                    enabled = sketchBitmap != null && !processing,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "sketch_save_button"
                )
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            Text(
                text = statusMessage.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.accentSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun loadScaledBitmap(context: Context, uri: Uri, maxEdge: Int): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val longest = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longest / (sample * 2) >= maxEdge) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        } ?: return null

        val oriented = applyExifOrientation(context, uri, decoded)
        val w = oriented.width
        val h = oriented.height
        val scale = min(1f, maxEdge.toFloat() / max(w, h).coerceAtLeast(1))
        if (scale < 0.99f) {
            Bitmap.createScaledBitmap(
                oriented,
                (w * scale).roundToInt().coerceAtLeast(1),
                (h * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else oriented
    }.getOrNull()
}

private fun applyExifOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
    return runCatching {
        val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }.getOrDefault(bitmap)
}

private fun saveBitmapToGallery(context: Context, bitmap: Bitmap): Boolean {
    val resolver = context.contentResolver
    var insertedUri: Uri? = null
    return runCatching {
        val filename = "joya_sketch_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/JoyaSketches")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        insertedUri = uri
        val saved = resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        } ?: false
        if (!saved) {
            resolver.delete(uri, null, null)
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        true
    }.getOrElse {
        insertedUri?.let { runCatching { resolver.delete(it, null, null) } }
        false
    }
}

internal object PhotoSketchProcessor {
    /**
     * Converts a bitmap into a graphite pencil sketch via grayscale -> invert -> separable box blur -> color dodge.
     */
    fun toPencilSketch(source: Bitmap, radius: Int = 10): Bitmap {
        val w = source.width
        val h = source.height
        val total = w * h
        val pixels = IntArray(total)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val gray = IntArray(total)
        val inverted = IntArray(total)
        for (i in 0 until total) {
            val c = pixels[i]
            val luma = ((Color.red(c) * 299) + (Color.green(c) * 587) + (Color.blue(c) * 114)) / 1000
            gray[i] = luma
            inverted[i] = 255 - luma
        }

        val blurred = boxBlurSeparable(inverted, w, h, radius.coerceIn(2, 24))
        val out = IntArray(total)
        for (i in 0 until total) {
            val base = gray[i]
            val blend = blurred[i]
            val dodged = if (blend >= 255) {
                255
            } else {
                min(255, (base * 255) / (255 - blend))
            }
            // Subtle crisp pencil contrast curve
            val finalTone = ((dodged * dodged) / 255).coerceIn(0, 255)
            out[i] = Color.rgb(finalTone, finalTone, finalTone)
        }

        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun boxBlurSeparable(input: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val horiz = IntArray(input.size)
        val output = IntArray(input.size)
        val window = radius * 2 + 1

        // Horizontal pass with sliding sum
        for (y in 0 until h) {
            val rowOffset = y * w
            var sum = input[rowOffset] * (radius + 1)
            for (x in 1..radius) {
                sum += input[rowOffset + min(x, w - 1)]
            }
            for (x in 0 until w) {
                horiz[rowOffset + x] = sum / window
                val removeIdx = max(0, x - radius)
                val addIdx = min(w - 1, x + radius + 1)
                sum += input[rowOffset + addIdx] - input[rowOffset + removeIdx]
            }
        }

        // Vertical pass with sliding sum
        for (x in 0 until w) {
            var sum = horiz[x] * (radius + 1)
            for (y in 1..radius) {
                sum += horiz[min(y, h - 1) * w + x]
            }
            for (y in 0 until h) {
                output[y * w + x] = sum / window
                val removeIdx = max(0, y - radius)
                val addIdx = min(h - 1, y + radius + 1)
                sum += horiz[addIdx * w + x] - horiz[removeIdx * w + x]
            }
        }
        return output
    }
}
