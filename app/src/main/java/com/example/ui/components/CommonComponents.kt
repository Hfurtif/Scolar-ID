package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.CountryCatalog
import com.example.data.model.CountryInfo
import com.example.data.model.DriveSyncConflict
import com.example.data.model.DriveSyncStatus
import com.example.data.model.DriveSyncUiState
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Bandeau / indicateur d'état Google Drive affichant clairement :
 * « Synchronisé » ou « En attente de synchronisation » (avec relance manuelle).
 */
@Composable
fun DriveSyncStatusBanner(
    syncState: DriveSyncUiState,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = when (syncState.status) {
        DriveSyncStatus.SYNCED -> StatusSuccessContainer
        DriveSyncStatus.PENDING, DriveSyncStatus.NEEDS_REAUTH -> StatusWarningContainer
        DriveSyncStatus.QUOTA_EXCEEDED, DriveSyncStatus.CONFLICT -> StatusErrorContainer
        DriveSyncStatus.SYNCING -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = when (syncState.status) {
        DriveSyncStatus.SYNCED -> StatusSuccess
        DriveSyncStatus.PENDING, DriveSyncStatus.NEEDS_REAUTH -> StatusWarning
        DriveSyncStatus.QUOTA_EXCEEDED, DriveSyncStatus.CONFLICT -> StatusError
        DriveSyncStatus.SYNCING -> MaterialTheme.colorScheme.primary
    }
    val icon = when (syncState.status) {
        DriveSyncStatus.SYNCED -> Icons.Default.CloudDone
        DriveSyncStatus.PENDING -> if (syncState.isOnline) Icons.Default.CloudSync else Icons.Default.CloudOff
        DriveSyncStatus.SYNCING -> Icons.Default.CloudSync
        DriveSyncStatus.NEEDS_REAUTH, DriveSyncStatus.QUOTA_EXCEEDED, DriveSyncStatus.CONFLICT -> Icons.Default.WarningAmber
    }

    val subtitleText = buildString {
        if (syncState.accountEmail.isNotBlank()) {
            append("Drive : ${syncState.accountEmail}")
        } else {
            append("Google Drive • Dossier « Cartes scolaires »")
        }
        if (syncState.pendingUploadsCount > 0) {
            append(" • ${syncState.pendingUploadsCount} élément(s) en file")
        } else if (syncState.lastSyncedAt > 0L && syncState.status == DriveSyncStatus.SYNCED) {
            val formatted = remember(syncState.lastSyncedAt) {
                SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(syncState.lastSyncedAt))
            }
            append(" • À jour à $formatted")
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = syncState.status != DriveSyncStatus.SYNCING, onClick = onSyncClick)
            .testTag("drive_sync_status_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (syncState.status == DriveSyncStatus.SYNCING) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.2.dp,
                    color = contentColor
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = syncState.status.label,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = syncState.status.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
                Text(
                    text = syncState.errorMessage?.takeIf { syncState.status != DriveSyncStatus.SYNCED } ?: subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.88f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (syncState.status != DriveSyncStatus.SYNCING) {
                val actionText = when (syncState.status) {
                    DriveSyncStatus.NEEDS_REAUTH -> "Autoriser"
                    DriveSyncStatus.CONFLICT -> "Résoudre"
                    DriveSyncStatus.QUOTA_EXCEEDED -> "Réessayer"
                    else -> "Synchroniser"
                }
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
fun DriveSyncConflictDialog(
    conflict: DriveSyncConflict,
    onKeepLocalOverwriteDrive: () -> Unit,
    onLoadDriveOverwriteLocal: () -> Unit,
    onDismiss: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("dd/MM/yyyy à HH:mm", Locale.FRANCE) }
    val localDate = remember(conflict.localUpdatedAt) { formatter.format(Date(conflict.localUpdatedAt)) }
    val remoteDate = remember(conflict.remoteUpdatedAt) { formatter.format(Date(conflict.remoteUpdatedAt)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Conflit Google Drive détecté", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Le fichier de sauvegarde sur Google Drive a été modifié plus récemment (probablement depuis un autre appareil).",
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("• Version locale : $localDate", style = MaterialTheme.typography.bodySmall)
                        Text("• Version Drive : $remoteDate", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                }
                Button(
                    onClick = onLoadDriveOverwriteLocal,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Charger la version Drive")
                }
                OutlinedButton(
                    onClick = onKeepLocalOverwriteDrive,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Garder local et écraser Drive")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Plus tard")
            }
        }
    )
}

/**
 * Carte CR80 interactive avec animation de retournement Recto / Verso.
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
    val rotation by animateFloatAsState(
        targetValue = if (isBackShown) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "card_flip"
    )
    val rectoImg = remember(rectoBitmap) { rectoBitmap.asImageBitmap() }
    val versoImg = remember(versoBitmap) { versoBitmap.asImageBitmap() }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(85.6f / 54f)
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = 14f * density
                }
                .clickable(onClick = onToggleFlip),
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 8.dp,
            color = Color.Transparent
        ) {
            if (rotation <= 90f) {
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

@Composable
fun KpiStatCard(
    title: String,
    value: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = contentColor.copy(alpha = 0.86f)
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onActionClick != null) {
            Spacer(modifier = Modifier.height(18.dp))
            Button(onClick = onActionClick) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun CountryPickerDialog(
    selectedCode: String,
    onDismiss: () -> Unit,
    onSelect: (CountryInfo) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) CountryCatalog.countries
        else CountryCatalog.countries.filter {
            it.nameFr.contains(query, ignoreCase = true) || it.code.contains(query, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Sélectionner le pays",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Rechercher un pays...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(filtered, key = { it.code }) { country ->
                        val isSelected = country.code.equals(selectedCode, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(country) }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(text = country.flagEmoji, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = country.nameFr,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = country.code,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Fermer")
                    }
                }
            }
        }
    }
}
