package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Boîte de dialogue interactive de recadrage (déplacement tactile + zoom par pincement ou curseur).
 * Utilisée pour le logo (1:1), la photo d'élève (portrait 3:4) et la signature (3:1).
 */
@Composable
fun ImageCropDialog(
    sourceBitmap: Bitmap,
    title: String,
    targetAspectRatio: Float,
    outputWidth: Int,
    outputHeight: Int,
    preserveTransparency: Boolean = false,
    onDismiss: () -> Unit,
    onCropConfirmed: (Bitmap) -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val imageBitmap = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Fermer le recadrage")
                    }
                }

                Text(
                    text = "Faites glisser l'image et ajustez le zoom pour cadrer parfaitement.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                var viewportWidthPx by remember { mutableFloatStateOf(1f) }
                var viewportHeightPx by remember { mutableFloatStateOf(1f) }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0F172A)),
                    contentAlignment = Alignment.Center
                ) {
                    val cropModifier = if (targetAspectRatio >= 1f) {
                        Modifier
                            .fillMaxWidth(0.86f)
                            .aspectRatio(targetAspectRatio)
                    } else {
                        Modifier
                            .height(270.dp)
                            .aspectRatio(targetAspectRatio)
                    }

                    Box(
                        modifier = cropModifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (preserveTransparency) Color(0xFFE2E8F0) else Color.Black)
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val newScale = (scale * zoom).coerceIn(0.6f, 4.5f)
                                    scale = newScale
                                    offset += pan
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            viewportWidthPx = size.width
                            viewportHeightPx = size.height

                            val bmpW = sourceBitmap.width.toFloat()
                            val bmpH = sourceBitmap.height.toFloat()
                            val baseScale = if (preserveTransparency) {
                                min(size.width / bmpW, size.height / bmpH)
                            } else {
                                max(size.width / bmpW, size.height / bmpH)
                            }
                            val effectiveScale = baseScale * scale
                            val drawW = bmpW * effectiveScale
                            val drawH = bmpH * effectiveScale
                            val left = (size.width - drawW) / 2f + offset.x
                            val top = (size.height - drawH) / 2f + offset.y

                            drawImage(
                                image = imageBitmap,
                                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))
                            )

                            // Grille des tiers discrète
                            val thirdW = size.width / 3f
                            val thirdH = size.height / 3f
                            val gridColor = Color.White.copy(alpha = 0.28f)
                            drawLine(gridColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 1f)
                            drawLine(gridColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokeWidth = 1f)
                            drawLine(gridColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 1f)
                            drawLine(gridColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokeWidth = 1f)

                            drawRect(
                                color = Color(0xFFD4AF37),
                                topLeft = Offset.Zero,
                                size = Size(size.width, size.height),
                                style = Stroke(width = 4f)
                            )
                        }
                    }
                }

                // Curseur de zoom accessible sur téléphone comme sur ordinateur/émulateur
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = { scale = (scale - 0.2f).coerceIn(0.6f, 4.5f) }) {
                        Icon(Icons.Default.ZoomOut, contentDescription = "Dézoomer")
                    }
                    Slider(
                        value = scale,
                        onValueChange = { scale = it },
                        valueRange = 0.6f..4.5f,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { scale = (scale + 0.2f).coerceIn(0.6f, 4.5f) }) {
                        Icon(Icons.Default.ZoomIn, contentDescription = "Zoomer")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Annuler")
                    }
                    Button(
                        onClick = {
                            val cropped = renderCroppedBitmap(
                                source = sourceBitmap,
                                viewportW = viewportWidthPx,
                                viewportH = viewportHeightPx,
                                userScale = scale,
                                userOffset = offset,
                                outputW = outputWidth,
                                outputH = outputHeight,
                                preserveTransparency = preserveTransparency
                            )
                            onCropConfirmed(cropped)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("confirm_crop_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                        Text("Valider")
                    }
                }
            }
        }
    }
}

private fun renderCroppedBitmap(
    source: Bitmap,
    viewportW: Float,
    viewportH: Float,
    userScale: Float,
    userOffset: Offset,
    outputW: Int,
    outputH: Int,
    preserveTransparency: Boolean
): Bitmap {
    val result = Bitmap.createBitmap(outputW, outputH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result)
    if (!preserveTransparency) {
        canvas.drawColor(android.graphics.Color.WHITE)
    }

    val bmpW = source.width.toFloat()
    val bmpH = source.height.toFloat()
    val baseScale = if (preserveTransparency) {
        min(viewportW / bmpW, viewportH / bmpH)
    } else {
        max(viewportW / bmpW, viewportH / bmpH)
    }
    val effectiveScale = baseScale * userScale
    val drawW = bmpW * effectiveScale
    val drawH = bmpH * effectiveScale
    val leftInView = (viewportW - drawW) / 2f + userOffset.x
    val topInView = (viewportH - drawH) / 2f + userOffset.y

    val scaleToOutputX = outputW.toFloat() / viewportW.coerceAtLeast(1f)
    val scaleToOutputY = outputH.toFloat() / viewportH.coerceAtLeast(1f)

    val matrix = Matrix().apply {
        postScale(effectiveScale * scaleToOutputX, effectiveScale * scaleToOutputY)
        postTranslate(leftInView * scaleToOutputX, topInView * scaleToOutputY)
    }
    canvas.drawBitmap(source, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    return result
}
