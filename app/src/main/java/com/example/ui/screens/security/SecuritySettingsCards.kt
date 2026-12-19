package com.example.ui.screens.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSecurityPreferences
import com.example.data.local.Card3dPreferences
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import kotlin.math.roundToInt

@Composable
fun AppSecuritySettingsCard(
    securityPrefs: AppSecurityPreferences,
    canUseDeviceLock: Boolean,
    onToggleAppLock: (Boolean) -> Unit,
    onToggleFlagSecure: (Boolean) -> Unit,
    onSetDrivePasswordClick: () -> Unit,
    onClearDrivePasswordClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Sécurité",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }

            // 1. Verrouillage biométrique / code d'appareil
            SettingsToggleRow(
                title = "Verrouiller l'application",
                subtitle = if (canUseDeviceLock) {
                    "Demande l'empreinte, le visage ou le code du téléphone après 2 minutes en arrière-plan."
                } else {
                    "Aucun verrouillage d'écran n'est configuré sur cet appareil (cette option restera sans effet tant qu'un code n'est pas défini)."
                },
                checked = securityPrefs.appLockEnabled,
                onCheckedChange = onToggleAppLock,
                testTag = "toggle_app_lock"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            // 2. FLAG_SECURE
            SettingsToggleRow(
                title = "Masquer l'application dans les aperçus récents et bloquer les captures d'écran",
                subtitle = "Protège les photos et données scolaires contre les captures d'écran et l'aperçu du multitâche.",
                checked = securityPrefs.flagSecureEnabled,
                onCheckedChange = onToggleFlagSecure,
                testTag = "toggle_flag_secure"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            // 3. Mot de passe optionnel de chiffrement des sauvegardes Drive
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Chiffrement des sauvegardes Google Drive (AES-256)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (securityPrefs.hasDriveBackupPassword) {
                        "Un mot de passe est configuré (stocké chiffré dans Android Keystore). Les archives ZIP envoyées sur Drive sont protégées en AES-256."
                    } else {
                        "Aucun mot de passe configuré pour les sauvegardes automatiques Google Drive."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onSetDrivePasswordClick,
                        modifier = Modifier.testTag("set_drive_backup_password_button")
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (securityPrefs.hasDriveBackupPassword) "Modifier le mot de passe" else "Définir un mot de passe")
                    }
                    if (securityPrefs.hasDriveBackupPassword) {
                        TextButton(
                            onClick = onClearDrivePasswordClick,
                            modifier = Modifier.testTag("clear_drive_backup_password_button")
                        ) {
                            Text("Retirer", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Effects3dSettingsCard(
    prefs: Card3dPreferences,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleSensorTilt: (Boolean) -> Unit,
    onToggleGlossSheen: (Boolean) -> Unit,
    onSensitivityChange: (Float) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Effets 3D",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(Icons.Default.ViewInAr, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }

            SettingsToggleRow(
                title = "Activer les effets 3D sur l'aperçu des cartes",
                subtitle = "Inclinaison tactile, ombre dynamique et épaisseur de carte. Automatiquement désactivés en mode économie d'énergie ou si les animations système sont coupées.",
                checked = prefs.effectsEnabled,
                onCheckedChange = onToggleEnabled,
                testTag = "toggle_3d_effects"
            )

            SettingsToggleRow(
                title = "Inclinaison avec le téléphone (capteurs)",
                subtitle = "Incline légèrement la carte lorsque vous penchez l'appareil.",
                checked = prefs.sensorTiltEnabled,
                enabled = prefs.effectsEnabled,
                onCheckedChange = onToggleSensorTilt,
                testTag = "toggle_3d_sensor"
            )

            SettingsToggleRow(
                title = "Reflet brillant sur l'aperçu",
                subtitle = "Affiché uniquement à l'écran (jamais dans les fichiers PDF ou PNG exportés).",
                checked = prefs.glossSheenEnabled,
                enabled = prefs.effectsEnabled,
                onCheckedChange = onToggleGlossSheen,
                testTag = "toggle_3d_sheen"
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val pct = (prefs.sensitivity * 100f).roundToInt()
                Text(
                    text = "Sensibilité de l'inclinaison : $pct %",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (prefs.effectsEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = prefs.sensitivity,
                    onValueChange = onSensitivityChange,
                    valueRange = 0.4f..1.6f,
                    enabled = prefs.effectsEnabled,
                    modifier = Modifier.testTag("slider_3d_sensitivity")
                )
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
fun BackupPasswordExportDialog(
    title: String = "Protéger la sauvegarde ZIP",
    description: String = "Choisissez un mot de passe pour chiffrer l'archive en AES-256. Vous en aurez besoin pour restaurer cette sauvegarde.",
    allowWithoutPassword: Boolean = true,
    onDismiss: () -> Unit,
    onConfirmPassword: (String) -> Unit,
    onProceedWithoutPassword: () -> Unit = {}
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        localError = null
                    },
                    label = { Text("Mot de passe") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showPassword) "Masquer" else "Afficher"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_export_password_input")
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        localError = null
                    },
                    label = { Text("Confirmer le mot de passe") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_export_password_confirm_input")
                )

                if (!localError.isNullOrBlank()) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (allowWithoutPassword) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StatusWarningContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = StatusWarning,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Sans mot de passe, toute personne ayant accès au fichier ZIP pourra lire les données et photos.",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusWarning
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onProceedWithoutPassword,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_export_without_password_button")
                    ) {
                        Text("Sans mot de passe")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        password.length < 4 -> localError = "Le mot de passe doit contenir au moins 4 caractères."
                        password != confirmPassword -> localError = "Les deux mots de passe ne correspondent pas."
                        else -> onConfirmPassword(password)
                    }
                },
                modifier = Modifier.testTag("backup_export_confirm_password_button")
            ) {
                Text("Chiffrer (AES-256)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        }
    )
}

@Composable
fun BackupPasswordPromptDialog(
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sauvegarde chiffrée", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Cette archive ZIP est protégée par mot de passe. Saisissez-le pour ouvrir la sauvegarde.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Mot de passe") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showPassword) "Masquer" else "Afficher"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_import_password_input")
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(password) },
                enabled = password.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(),
                modifier = Modifier.testTag("backup_import_confirm_password_button")
            ) {
                Text("Déverrouiller")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        }
    )
}
