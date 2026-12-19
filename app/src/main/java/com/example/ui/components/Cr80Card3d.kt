package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.Card3dPreferences
import kotlinx.coroutines.launch
import kotlin.math.abs

val LocalCard3dPreferences = compositionLocalOf { Card3dPreferences() }

/**
 * Aperçu interactif 3D de la carte CR80 (85,6 × 54 mm) basé uniquement sur Compose
 * `graphicsLayer` et `Canvas`. Les effets ne s'appliquent qu'à l'écran (jamais aux exports PDF/PNG).
 */
@Composable
fun Cr80FlipCard(
    rectoBitmap: Bitmap,
    versoBitmap: Bitmap,
    isBackShown: Boolean,
    onToggleFlip: () -> Unit,
    modifier: Modifier = Modifier,
    showFlipButton: Boolean = true
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = LocalCard3dPreferences.current

    val reduceMotion = remember(context) { isSystemAnimationsDisabled(context) }
    val isPowerSave = remember(context) { isPowerSaveModeActive(context) }

    val full3dActive = prefs.effectsEnabled && !reduceMotion && !isPowerSave
    val sensorActive = full3dActive && prefs.sensorTiltEnabled
    val sheenActive = full3dActive && prefs.glossSheenEnabled
    val sensitivity = prefs.sensitivity.coerceIn(0.4f, 1.6f)

    var isDragging by remember { mutableStateOf(false) }
    var dragYaw by remember { mutableFloatStateOf(0f) }
    var dragPitch by remember { mutableFloatStateOf(0f) }
    var sensorYaw by remember { mutableFloatStateOf(0f) }
    var sensorPitch by remember { mutableFloatStateOf(0f) }

    // Animation d'entrée légère (< 1 s)
    val entryProgress = remember { Animatable(if (full3dActive) 0f else 1f) }
    val entryTilt = remember { Animatable(if (full3dActive) -12f else 0f) }

    LaunchedEffect(full3dActive) {
        if (!full3dActive) {
            entryProgress.snapTo(1f)
            entryTilt.snapTo(0f)
        } else {
            launch {
                entryProgress.animateTo(1f, animationSpec = tween(durationMillis = 420))
            }
            launch {
                entryTilt.animateTo(10f, animationSpec = tween(durationMillis = 360))
                entryTilt.animateTo(
                    0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
        }
    }

    // Inclinaison optionnelle via les capteurs (rotation vector ou accéléromètre + filtre passe-bas)
    DisposableEffect(sensorActive, lifecycleOwner) {
        if (!sensorActive) {
            sensorYaw = 0f
            sensorPitch = 0f
            return@DisposableEffect onDispose {}
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationVector = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val activeSensor = rotationVector ?: accelerometer

        if (sensorManager == null || activeSensor == null) {
            return@DisposableEffect onDispose {}
        }

        val rotMatrix = FloatArray(9)
        val orientAngles = FloatArray(3)
        var filteredYaw = 0f
        var filteredPitch = 0f
        val alpha = 0.14f
        val maxAmp = 12f

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (rawYaw, rawPitch) = when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        SensorManager.getOrientation(rotMatrix, orientAngles)
                        // orientAngles[2] = roll, orientAngles[1] = pitch
                        val rollDeg = Math.toDegrees(orientAngles[2].toDouble()).toFloat()
                        val pitchDeg = Math.toDegrees(orientAngles[1].toDouble()).toFloat()
                        (rollDeg * 0.45f) to (pitchDeg * 0.35f)
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        val ax = event.values.getOrNull(0) ?: 0f
                        val ay = event.values.getOrNull(1) ?: 0f
                        (-ax * 1.6f) to ((ay - 4.5f) * 1.4f)
                    }
                    else -> 0f to 0f
                }

                filteredYaw += alpha * ((rawYaw * sensitivity).coerceIn(-maxAmp, maxAmp) - filteredYaw)
                filteredPitch += alpha * ((rawPitch * sensitivity).coerceIn(-maxAmp, maxAmp) - filteredPitch)
                sensorYaw = filteredYaw
                sensorPitch = filteredPitch
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        var isRegistered = false
        fun register() {
            if (!isRegistered) {
                isRegistered = sensorManager.registerListener(listener, activeSensor, SensorManager.SENSOR_DELAY_UI)
            }
        }
        fun unregister() {
            if (isRegistered) {
                sensorManager.unregisterListener(listener)
                isRegistered = false
            }
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    unregister()
                    sensorYaw = 0f
                    sensorPitch = 0f
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    val targetFlip = if (isBackShown) 180f else 0f
    val animatedBaseFlip by animateFloatAsState(
        targetValue = targetFlip,
        animationSpec = if (reduceMotion) {
            tween(durationMillis = 0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        },
        label = "card_base_flip"
    )

    val springYaw by animateFloatAsState(
        targetValue = if (isDragging) dragYaw else if (full3dActive) sensorYaw else 0f,
        animationSpec = if (isDragging || reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessLow),
        label = "card_yaw"
    )
    val springPitch by animateFloatAsState(
        targetValue = if (isDragging) dragPitch else if (full3dActive) sensorPitch else 0f,
        animationSpec = if (isDragging || reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessLow),
        label = "card_pitch"
    )

    val totalRotationY = animatedBaseFlip + springYaw + entryTilt.value
    val totalRotationX = springPitch.coerceIn(-20f, 20f)
    val normalizedAngleY = ((totalRotationY % 360f) + 360f) % 360f
    val showBackFace = normalizedAngleY in 90f..270f

    val rectoImg = remember(rectoBitmap) { rectoBitmap.asImageBitmap() }
    val versoImg = remember(versoBitmap) { versoBitmap.asImageBitmap() }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(85.6f / 54f)
                .pointerInput(full3dActive, isBackShown) {
                    detectTapGestures(
                        onDoubleTap = { onToggleFlip() }
                    )
                }
                .pointerInput(full3dActive, sensitivity, isBackShown) {
                    if (!full3dActive) return@pointerInput
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            dragYaw = 0f
                            dragPitch = 0f
                        },
                        onDragEnd = {
                            val currentDragYaw = dragYaw
                            isDragging = false
                            dragYaw = 0f
                            dragPitch = 0f
                            // Bascule vers recto ou verso si glissement significatif
                            if (abs(currentDragYaw) >= 14f) {
                                val nextShouldBeBack = if (currentDragYaw < 0f) true else false
                                if (nextShouldBeBack != isBackShown) {
                                    onToggleFlip()
                                }
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            dragYaw = 0f
                            dragPitch = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val factor = 0.22f * sensitivity
                            dragYaw = (dragYaw + dragAmount.x * factor).coerceIn(-20f, 20f)
                            dragPitch = (dragPitch - dragAmount.y * factor).coerceIn(-20f, 20f)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            // Ombre portée dynamique se déplaçant avec l'inclinaison
            if (full3dActive) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = entryProgress.value * 0.85f
                            translationX = (-springYaw * 0.55f).dp.toPx()
                            translationY = (10f + springPitch * 0.45f).dp.toPx()
                            scaleX = 0.96f
                            scaleY = 0.94f
                        }
                ) {
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.34f), Color.Transparent),
                            center = center,
                            radius = size.maxDimension * 0.62f
                        ),
                        cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                    )
                }
            }

            // Fines couches de tranche pour suggérer l'épaisseur de la carte PVC
            val depthLayers = if (full3dActive) 3 else 0
            for (layer in depthLayers downTo 1) {
                val edgeOffsetDp = (layer * 1.1f)
                val edgeShiftSign = if (totalRotationY >= 0f) -1f else 1f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = entryProgress.value
                            rotationX = totalRotationX
                            rotationY = totalRotationY
                            cameraDistance = 14f * density
                            translationX = edgeShiftSign * edgeOffsetDp * (abs(springYaw + entryTilt.value) / 20f).coerceIn(0.15f, 1f) * density
                        }
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRoundRect(
                            color = if (layer == depthLayers) Color(0xFF94A3B8) else Color(0xFFCBD5E1),
                            cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx())
                        )
                    }
                }
            }

            // Face principale (Recto ou Verso) + reflet brillant dynamique (écran uniquement)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = entryProgress.value
                        rotationX = totalRotationX
                        rotationY = totalRotationY
                        cameraDistance = 14f * density
                        shadowElevation = if (full3dActive) 10.dp.toPx() else 6.dp.toPx()
                        shape = RoundedCornerShape(16.dp)
                        clip = true
                    }
            ) {
                if (!showBackFace) {
                    Image(
                        bitmap = rectoImg,
                        contentDescription = "Aperçu recto de la carte scolaire",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        bitmap = versoImg,
                        contentDescription = "Aperçu verso de la carte scolaire",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationY = 180f }
                    )
                }

                // Reflet brillant diagonal réagissant à l'inclinaison (aperçu écran uniquement)
                if (sheenActive) {
                    val tiltShift = ((springYaw + entryTilt.value) / 20f).coerceIn(-1f, 1f)
                    val pitchShift = (springPitch / 20f).coerceIn(-1f, 1f)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val offsetX = size.width * (0.5f + tiltShift * 0.45f)
                        val offsetY = size.height * (0.5f - pitchShift * 0.35f)
                        val sheenBrush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.0f),
                                Color.White.copy(alpha = 0.22f),
                                Color.White.copy(alpha = 0.04f),
                                Color.Transparent
                            ),
                            start = Offset(offsetX - size.width * 0.42f, offsetY - size.height * 0.65f),
                            end = Offset(offsetX + size.width * 0.42f, offsetY + size.height * 0.65f)
                        )
                        drawRect(brush = sheenBrush)
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.16f),
                            cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
            }
        }

        if (showFlipButton) {
            FilledTonalButton(
                onClick = onToggleFlip,
                modifier = Modifier.testTag("flip_card_button")
            ) {
                Icon(Icons.Default.FlipCameraAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isBackShown) "Voir le Recto" else "Retourner (Verso)")
            }
        }
    }
}

private fun isPowerSaveModeActive(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
    return pm.isPowerSaveMode
}

private fun isSystemAnimationsDisabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)
}
