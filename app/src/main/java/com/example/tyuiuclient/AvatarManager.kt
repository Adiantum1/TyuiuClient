package com.example.tyuiuclient

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object AvatarManager {

    fun avatarFileForAccount(context: Context, accountId: String): File {
        val safeHash = accountId.ifBlank { "default" }.hashCode().toUInt().toString(16)
        return File(context.filesDir, "avatar_$safeHash.jpg")
    }

    fun hasAvatar(context: Context, accountId: String): Boolean {
        val f = avatarFileForAccount(context, accountId)
        return f.exists() && f.length() > 0L
    }

    fun deleteAvatar(context: Context, accountId: String) {
        runCatching { avatarFileForAccount(context, accountId).delete() }
    }

    /**
     * Decodes a picked image URI with EXIF orientation applied and safe downsampling (<= 1280px).
     */
    suspend fun decodeBitmapForCrop(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val w = info.size.width
                        val h = info.size.height
                        val longest = max(w, h)
                        if (longest > maxDim && longest > 0) {
                            val ratio = maxDim.toFloat() / longest.toFloat()
                            decoder.setTargetSize(
                                (w * ratio).roundToInt().coerceAtLeast(1),
                                (h * ratio).roundToInt().coerceAtLeast(1)
                            )
                        }
                    }
                } else {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, bounds)
                    }
                    var sample = 1
                    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                        sample *= 2
                    }
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val raw = context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    } ?: return@runCatching null

                    val orientation = context.contentResolver.openInputStream(uri)?.use {
                        ExifInterface(it).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    } ?: ExifInterface.ORIENTATION_NORMAL

                    val degrees = when (orientation) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                    if (degrees != 0f) {
                        val m = Matrix().apply { postRotate(degrees) }
                        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                        if (rotated !== raw) raw.recycle()
                        rotated
                    } else {
                        raw
                    }
                }
            }.getOrNull()
        }

    /**
     * Renders the exact circular crop region into a crisp 512x512 square Bitmap and saves it per account.
     */
    suspend fun cropAndSaveAvatar(
        context: Context,
        accountId: String,
        source: Bitmap,
        viewportSizePx: Float,
        cropDiameterPx: Float,
        userScale: Float,
        userOffset: Offset,
        outputSize: Int = 512,
        targetFile: File? = null,
        usePng: Boolean = false
    ): File? = withContext(Dispatchers.IO) {
        if (viewportSizePx <= 0f || cropDiameterPx <= 0f) return@withContext null
        runCatching {
            val bmpW = source.width.toFloat()
            val bmpH = source.height.toFloat()

            // Base scale matches ContentScale.Crop inside the crop circle diameter
            val baseScale = max(cropDiameterPx / bmpW, cropDiameterPx / bmpH)
            val totalScale = baseScale * userScale

            val displayedW = bmpW * totalScale
            val displayedH = bmpH * totalScale

            // Image center in viewport coordinates
            val imgCenterX = viewportSizePx / 2f + userOffset.x
            val imgCenterY = viewportSizePx / 2f + userOffset.y

            val imgLeft = imgCenterX - displayedW / 2f
            val imgTop = imgCenterY - displayedH / 2f

            // Crop box in viewport coordinates (centered square bounding the circular mask)
            val cropLeft = (viewportSizePx - cropDiameterPx) / 2f
            val cropTop = (viewportSizePx - cropDiameterPx) / 2f

            // Map crop box back to source bitmap coordinates
            val srcLeft = ((cropLeft - imgLeft) / totalScale).coerceIn(0f, bmpW - 1f)
            val srcTop = ((cropTop - imgTop) / totalScale).coerceIn(0f, bmpH - 1f)
            val srcSize = (cropDiameterPx / totalScale)
                .coerceAtMost(min(bmpW - srcLeft, bmpH - srcTop))
                .coerceAtLeast(1f)

            val outBitmap = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(outBitmap)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            val srcRect = android.graphics.Rect(
                srcLeft.roundToInt(),
                srcTop.roundToInt(),
                (srcLeft + srcSize).roundToInt().coerceAtMost(source.width),
                (srcTop + srcSize).roundToInt().coerceAtMost(source.height)
            )
            val dstRect = android.graphics.Rect(0, 0, outputSize, outputSize)
            canvas.drawBitmap(source, srcRect, dstRect, paint)

            val file = targetFile ?: avatarFileForAccount(context, accountId)
            FileOutputStream(file).use { fos ->
                if (usePng) {
                    outBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                } else {
                    outBitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                }
            }
            outBitmap.recycle()
            file
        }.getOrNull()
    }
}

/**
 * Reusable circular account avatar: displays the account's cropped photo when present,
 * falling back cleanly to a dynamic-palette gradient circle with initials.
 */
@Composable
fun AccountAvatar(
    accountId: String,
    initials: String,
    avatarVersion: Long,
    size: Dp = 38.dp,
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalAppPalette.current
    val avatarFile = remember(accountId, avatarVersion) {
        AvatarManager.avatarFileForAccount(context, accountId)
    }
    val hasFile = remember(avatarFile, avatarVersion) {
        avatarFile.exists() && avatarFile.length() > 0L
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        palette.primary.copy(alpha = if (isActive) 0.85f else 0.35f),
                        palette.secondary.copy(alpha = if (isActive) 0.85f else 0.35f)
                    )
                )
            )
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.25f),
                shape = CircleShape
            )
    ) {
        if (hasFile) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(avatarFile)
                    .memoryCacheKey("avatar_${accountId}_$avatarVersion")
                    .diskCacheKey("avatar_${accountId}_$avatarVersion")
                    .crossfade(true)
                    .build(),
                contentDescription = "Аватар профиля",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initials,
                color = if (MaterialTheme.colorScheme.surface.luminance() > 0.45f && (palette.primary.luminance() + palette.secondary.luminance()) / 2f > 0.30f) Color(0xFF17242E) else Color.White,
                fontWeight = FontWeight.Bold,
                style = if (size >= 48.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium
            )
        }
    }
}

/**
 * Interactive circular avatar cropper dialog with pinch-to-zoom, pan gestures, and circular cutout mask.
 */
@Composable
fun AvatarCropDialog(
    imageUri: Uri,
    accountId: String,
    title: String = "Обрезка аватарки",
    targetFile: File? = null,
    usePng: Boolean = false,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalAppPalette.current

    var bitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var isDecoding by remember(imageUri) { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewportIntSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(imageUri) {
        isDecoding = true
        bitmap = AvatarManager.decodeBitmapForCrop(context, imageUri)
        isDecoding = false
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = if (MaterialTheme.colorScheme.surface.luminance() > 0.45f) MaterialTheme.colorScheme.surface else Color(0xFF111722),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Двигайте и масштабируйте фото двумя пальцами",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF070A0F))
                        .onSizeChanged { viewportIntSize = it }
                        .pointerInput(bitmap, viewportIntSize) {
                            val bmp = bitmap ?: return@pointerInput
                            val vpSize = viewportIntSize.width.toFloat()
                            if (vpSize <= 0f) return@pointerInput
                            val cropDiameter = vpSize * 0.84f
                            val baseScale = max(cropDiameter / bmp.width, cropDiameter / bmp.height)

                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 5f)
                                val dispW = bmp.width * baseScale * newScale
                                val dispH = bmp.height * baseScale * newScale
                                val maxOffX = ((dispW - cropDiameter) / 2f).coerceAtLeast(0f)
                                val maxOffY = ((dispH - cropDiameter) / 2f).coerceAtLeast(0f)

                                scale = newScale
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxOffX, maxOffX),
                                    y = (offset.y + pan.y).coerceIn(-maxOffY, maxOffY)
                                )
                            }
                        }
                ) {
                    val bmp = bitmap
                    when {
                        isDecoding -> CircularProgressIndicator()
                        bmp == null -> Text("Не удалось открыть фото", color = MaterialTheme.colorScheme.error)
                        else -> {
                            val vpSize = viewportIntSize.width.toFloat().coerceAtLeast(1f)
                            val cropDiameter = vpSize * 0.84f
                            val baseScale = max(cropDiameter / bmp.width, cropDiameter / bmp.height)
                            val fitScale = min(vpSize / bmp.width, vpSize / bmp.height)
                            val visualScale = (baseScale / fitScale.coerceAtLeast(0.001f)) * scale

                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = visualScale
                                        scaleY = visualScale
                                        translationX = offset.x
                                        translationY = offset.y
                                    }
                            )

                            // Circular cutout scrim overlay
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            ) {
                                val radius = (size.minDimension * 0.84f) / 2f
                                drawRect(color = Color.Black.copy(alpha = 0.62f))
                                drawCircle(
                                    color = Color.Transparent,
                                    radius = radius,
                                    center = center,
                                    blendMode = BlendMode.Clear
                                )
                                drawCircle(
                                    color = palette.primary.copy(alpha = 0.9f),
                                    radius = radius,
                                    center = center,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        enabled = !isSaving,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Отмена")
                    }
                    Button(
                        enabled = !isSaving && bitmap != null && viewportIntSize.width > 0,
                        onClick = {
                            val bmp = bitmap ?: return@Button
                            isSaving = true
                            scope.launch {
                                val vpSize = viewportIntSize.width.toFloat()
                                val saved = AvatarManager.cropAndSaveAvatar(
                                    context = context,
                                    accountId = accountId,
                                    source = bmp,
                                    viewportSizePx = vpSize,
                                    cropDiameterPx = vpSize * 0.84f,
                                    userScale = scale,
                                    userOffset = offset,
                                    outputSize = 512,
                                    targetFile = targetFile,
                                    usePng = usePng
                                )
                                isSaving = false
                                if (saved != null) {
                                    onSaved()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Сохранить")
                        }
                    }
                }
            }
        }
    }
}
