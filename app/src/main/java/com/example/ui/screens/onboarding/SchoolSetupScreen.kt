package com.example.ui.screens.onboarding

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import com.example.data.drive.DriveConnectionStatus
import com.example.data.drive.DriveSyncStatusInfo
import com.example.data.model.AcademicYearDefaults
import com.example.data.model.BackupRestoreMode
import com.example.data.model.BackupSummary
import com.example.data.model.CardTemplateType
import com.example.data.model.CardValidityUtils
import com.example.data.model.ClassroomEntity
import com.example.data.model.CountryCatalog
import com.example.data.model.TeacherAccentColorPresets
import com.example.security.BiometricLockHelper
import com.example.ui.components.CountryPickerDialog
import com.example.ui.components.Cr80FlipCard
import com.example.ui.components.ImageCropDialog
import com.example.ui.screens.security.AppSecuritySettingsCard
import com.example.ui.screens.security.BackupPasswordExportDialog
import com.example.ui.screens.security.BackupPasswordPromptDialog
import com.example.ui.screens.security.Effects3dSettingsCard
import com.example.ui.theme.SchoolCardColorPresets
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SchoolSetupScreen(
    viewModel: SchoolSetupViewModel,
    isSettingsMode: Boolean,
    onSetupCompleted: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profile = state.profile
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findActivity() }

    var showCountryDialog by remember { mutableStateOf(false) }
    var showAddClassDialog by remember { mutableStateOf(false) }
    var editingClassroom by remember { mutableStateOf<ClassroomEntity?>(null) }
    var showExportPasswordDialog by remember { mutableStateOf(false) }
    var showDrivePasswordDialog by remember { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }
    val canUseDeviceLock = remember(context) { BiometricLockHelper.canAuthenticate(context) }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onDriveAuthorizationIntentResult(context, result.data)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val pwd = pendingExportPassword
        pendingExportPassword = null
        uri?.let { viewModel.exportBackup(it, password = pwd) }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.onBackupFilePicked(it) }
    }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.onImagePicked(it, PendingCropTarget.LOGO) }
    }
    val signaturePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.onImagePicked(it, PendingCropTarget.SIGNATURE) }
    }
    val buildingPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.onImagePicked(it, PendingCropTarget.BUILDING) }
    }

    if (state.pendingCropBitmap != null && state.pendingCropTarget != null) {
        val target = state.pendingCropTarget!!
        val (cropTitle, aspectRatio, outW, outH, keepAlpha) = when (target) {
            PendingCropTarget.LOGO -> CropDialogParams("Recadrer le logo de l'école", 1f, 512, 512, true)
            PendingCropTarget.SIGNATURE -> CropDialogParams("Recadrer la signature / cachet", 2.6f, 650, 250, true)
            PendingCropTarget.BUILDING -> CropDialogParams("Recadrer la photo du bâtiment", 16f / 10f, 960, 600, false)
        }
        ImageCropDialog(
            sourceBitmap = state.pendingCropBitmap!!,
            title = cropTitle,
            targetAspectRatio = aspectRatio,
            outputWidth = outW,
            outputHeight = outH,
            preserveTransparency = keepAlpha,
            onDismiss = viewModel::dismissCrop,
            onCropConfirmed = viewModel::confirmCrop
        )
    }

    if (showCountryDialog && profile != null) {
        CountryPickerDialog(
            selectedCode = profile.countryCode,
            onDismiss = { showCountryDialog = false },
            onSelect = { country ->
                viewModel.updateProfile { it.copy(countryCode = country.code) }
                showCountryDialog = false
            }
        )
    }

    if (showAddClassDialog) {
        ClassroomFormDialog(
            title = "Ajouter une classe",
            initialLevel = "",
            initialName = "",
            onDismiss = { showAddClassDialog = false },
            onConfirm = { level, name ->
                viewModel.addClassroom(level, name)
                showAddClassDialog = false
            }
        )
    }

    if (editingClassroom != null) {
        val targetClass = editingClassroom!!
        ClassroomFormDialog(
            title = "Modifier la classe",
            initialLevel = targetClass.level,
            initialName = targetClass.name,
            onDismiss = { editingClassroom = null },
            onConfirm = { level, name ->
                viewModel.renameClassroom(targetClass, level, name)
                editingClassroom = null
            }
        )
    }

    if (state.pendingBackupSummary != null) {
        BackupSummaryRestoreDialog(
            summary = state.pendingBackupSummary!!,
            isBusy = state.isBackupBusy,
            onDismiss = viewModel::dismissPendingBackup,
            onRequestReplace = viewModel::requestReplaceRestore,
            onMerge = { viewModel.confirmRestore(BackupRestoreMode.MERGE) }
        )
    }

    if (state.showReplaceConfirmDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissReplaceConfirm,
            title = { Text("Remplacer toutes les données ?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Toutes les données actuelles de l'appareil (établissement, classes, élèves, enseignants et photos) seront supprimées et remplacées par le contenu de cette sauvegarde. Cette action est irréversible."
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmRestore(BackupRestoreMode.REPLACE) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_replace_backup_button")
                ) {
                    Text("Remplacer tout")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissReplaceConfirm) {
                    Text("Annuler")
                }
            }
        )
    }

    if (showExportPasswordDialog) {
        BackupPasswordExportDialog(
            onDismiss = { showExportPasswordDialog = false },
            onConfirmPassword = { pwd ->
                showExportPasswordDialog = false
                pendingExportPassword = pwd
                exportBackupLauncher.launch(viewModel.suggestedBackupFileName())
            },
            onProceedWithoutPassword = {
                showExportPasswordDialog = false
                pendingExportPassword = null
                exportBackupLauncher.launch(viewModel.suggestedBackupFileName())
            }
        )
    }

    if (showDrivePasswordDialog) {
        BackupPasswordExportDialog(
            title = "Mot de passe Google Drive",
            description = "Ce mot de passe sera stocké chiffré sur l'appareil (Android Keystore) et utilisé pour chiffrer en AES-256 les archives ZIP envoyées sur Google Drive.",
            allowWithoutPassword = false,
            onDismiss = { showDrivePasswordDialog = false },
            onConfirmPassword = { pwd ->
                showDrivePasswordDialog = false
                viewModel.setDriveBackupPassword(pwd)
            }
        )
    }

    if (state.passwordPromptUri != null) {
        BackupPasswordPromptDialog(
            errorMessage = state.passwordPromptError,
            onDismiss = viewModel::dismissImportPasswordPrompt,
            onSubmit = viewModel::submitImportPassword
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isSettingsMode) "Paramètres de l'école" else "Inscription de l'école",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { innerPadding ->
        if (state.isLoading || profile == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (state.isBackupBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (isSettingsMode) {
                    GoogleDriveSyncCard(
                        driveState = state.driveSyncState,
                        schoolName = profile.name,
                        isConnecting = state.isDriveConnecting,
                        onConnectClick = {
                            viewModel.connectGoogleDrive(hostActivity) { pendingIntent ->
                                driveAuthLauncher.launch(
                                    IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                )
                            }
                        },
                        onSyncNowClick = viewModel::syncDriveNow,
                        onDisconnectClick = viewModel::disconnectGoogleDrive
                    )
                    BackupAndRestoreCard(
                        lastBackupAt = state.lastBackupAt,
                        isBusy = state.isBackupBusy,
                        onExportClick = {
                            showExportPasswordDialog = true
                        },
                        onImportClick = {
                            importBackupLauncher.launch(
                                arrayOf("application/zip", "application/x-zip-compressed", "*/*")
                            )
                        }
                    )
                    AppSecuritySettingsCard(
                        securityPrefs = state.securityPrefs,
                        canUseDeviceLock = canUseDeviceLock,
                        onToggleAppLock = viewModel::setAppLockEnabled,
                        onToggleFlagSecure = viewModel::setFlagSecureEnabled,
                        onSetDrivePasswordClick = { showDrivePasswordDialog = true },
                        onClearDrivePasswordClick = { viewModel.setDriveBackupPassword(null) }
                    )
                    Effects3dSettingsCard(
                        prefs = state.card3dPrefs,
                        onToggleEnabled = viewModel::setEffects3dEnabled,
                        onToggleSensorTilt = viewModel::setSensorTiltEnabled,
                        onToggleGlossSheen = viewModel::setGlossSheenEnabled,
                        onSensitivityChange = viewModel::setEffects3dSensitivity
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Configurez votre établissement une seule fois : toutes vos données restent stockées en sécurité sur cet appareil (sans compte ni connexion).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    importBackupLauncher.launch(
                                        arrayOf("application/zip", "application/x-zip-compressed", "*/*")
                                    )
                                },
                                enabled = !state.isBackupBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_import_backup_button")
                            ) {
                                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Restaurer depuis une sauvegarde ZIP")
                            }
                        }
                    }
                }

                // 1. Identité et logo
                SectionCard(title = "1. Identité & Logo de l'établissement") {
                    OutlinedTextField(
                        value = profile.name,
                        onValueChange = { v -> viewModel.updateProfile { it.copy(name = v) } },
                        label = { Text("Nom de l'école *") },
                        placeholder = { Text("Ex. Lycée d'Excellence Jean Moulin") },
                        leadingIcon = { Icon(Icons.Default.Apartment, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("school_name_input")
                    )

                    OutlinedTextField(
                        value = profile.motto,
                        onValueChange = { v -> viewModel.updateProfile { it.copy(motto = v) } },
                        label = { Text("Devise / slogan principal") },
                        placeholder = { Text("Ex. Discipline • Travail • Réussite") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("school_motto_input")
                    )

                    OutlinedTextField(
                        value = profile.secondarySlogan,
                        onValueChange = { v -> viewModel.updateProfile { it.copy(secondarySlogan = v) } },
                        label = { Text("Slogan secondaire (verso)") },
                        placeholder = { Text("Ex. Apprendre aujourd'hui, réussir demain.") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("school_secondary_slogan_input")
                    )

                    // Logo upload + aperçu
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.size(84.dp)
                        ) {
                            if (!profile.logoPath.isNullOrBlank() && File(profile.logoPath).exists()) {
                                Image(
                                    painter = rememberAsyncImagePainter(File(profile.logoPath)),
                                    contentDescription = "Logo de l'école",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(6.dp)
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Image,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Logo officiel de l'école *",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Format PNG ou JPG. Ce logo est le seul qui figurera sur vos cartes scolaires.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                onClick = {
                                    logoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("upload_logo_button")
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (profile.logoPath.isNullOrBlank()) "Importer le logo" else "Changer le logo")
                            }
                        }
                    }

                    // Pays
                    val selectedCountry = CountryCatalog.findByCode(profile.countryCode)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCountryDialog = true }
                            .testTag("country_selector")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Default.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(text = selectedCountry.flagEmoji, style = MaterialTheme.typography.titleLarge)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pays (drapeau automatique sur la carte)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = selectedCountry.nameFr,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text("Modifier", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                // 2. Coordonnées & Direction
                SectionCard(title = "2. Coordonnées, Direction & Année scolaire") {
                    OutlinedTextField(
                        value = profile.cityAddress,
                        onValueChange = { v -> viewModel.updateProfile { it.copy(cityAddress = v) } },
                        label = { Text("Ville / Adresse *") },
                        placeholder = { Text("Ex. Abidjan, Cocody Angré") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("school_address_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = profile.phones,
                            onValueChange = { v -> viewModel.updateProfile { it.copy(phones = v) } },
                            label = { Text("Téléphone(s) *") },
                            placeholder = { Text("+225 07 00 00 00") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("school_phones_input")
                        )
                        OutlinedTextField(
                            value = profile.academicYear,
                            onValueChange = { v -> viewModel.updateProfile { it.copy(academicYear = v) } },
                            label = { Text("Année scolaire *") },
                            placeholder = { Text(AcademicYearDefaults.currentAcademicYear()) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.75f)
                                .testTag("academic_year_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = profile.email,
                            onValueChange = { v -> viewModel.updateProfile { it.copy(email = v) } },
                            label = { Text("E-mail de contact") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = profile.website,
                            onValueChange = { v -> viewModel.updateProfile { it.copy(website = v) } },
                            label = { Text("Site web (optionnel)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = profile.directorName,
                            onValueChange = { v -> viewModel.updateProfile { it.copy(directorName = v) } },
                            label = { Text("Nom du directeur / directrice *") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("director_name_input")
                        )
                        OutlinedTextField(
                            value = profile.directorTitle,
                            onValueChange = { v -> viewModel.updateProfile { it.copy(directorTitle = v) } },
                            label = { Text("Fonction") },
                            placeholder = { Text("Le Proviseur") },
                            singleLine = true,
                            modifier = Modifier.weight(0.85f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = profile.matriculePrefix,
                            onValueChange = { v -> viewModel.updateProfile { it.copy(matriculePrefix = v) } },
                            label = { Text("Préfixe élèves") },
                            placeholder = { Text(AcademicYearDefaults.defaultMatriculePrefix()) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = profile.teacherMatriculePrefix,
                            onValueChange = { v -> viewModel.updateProfile { it.copy(teacherMatriculePrefix = v) } },
                            label = { Text("Préfixe enseignants") },
                            placeholder = { Text(AcademicYearDefaults.defaultTeacherMatriculePrefix()) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Durées de validité des cartes (élèves : 1 an, enseignants : 2 ans par défaut)
                    var studentYearsText by remember(profile.schoolId, profile.studentCardValidityYears) {
                        mutableStateOf(profile.studentCardValidityYears.toString())
                    }
                    var teacherYearsText by remember(profile.schoolId, profile.teacherCardValidityYears) {
                        mutableStateOf(profile.teacherCardValidityYears.toString())
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = studentYearsText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(2)
                                studentYearsText = digits
                                val parsed = digits.toIntOrNull()
                                if (parsed != null && parsed in CardValidityUtils.MIN_VALIDITY_YEARS..CardValidityUtils.MAX_VALIDITY_YEARS) {
                                    viewModel.updateProfile { it.copy(studentCardValidityYears = parsed) }
                                }
                            },
                            label = { Text("Durée de validité des cartes élèves (années)") },
                            placeholder = { Text("1") },
                            singleLine = true,
                            isError = studentYearsText.toIntOrNull()?.let {
                                it !in CardValidityUtils.MIN_VALIDITY_YEARS..CardValidityUtils.MAX_VALIDITY_YEARS
                            } ?: true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("student_validity_years_input")
                        )
                        OutlinedTextField(
                            value = teacherYearsText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(2)
                                teacherYearsText = digits
                                val parsed = digits.toIntOrNull()
                                if (parsed != null && parsed in CardValidityUtils.MIN_VALIDITY_YEARS..CardValidityUtils.MAX_VALIDITY_YEARS) {
                                    viewModel.updateProfile { it.copy(teacherCardValidityYears = parsed) }
                                }
                            },
                            label = { Text("Durée de validité des cartes enseignants (années)") },
                            placeholder = { Text("2") },
                            singleLine = true,
                            isError = teacherYearsText.toIntOrNull()?.let {
                                it !in CardValidityUtils.MIN_VALIDITY_YEARS..CardValidityUtils.MAX_VALIDITY_YEARS
                            } ?: true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("teacher_validity_years_input")
                        )
                    }

                    // Signature / Cachet optionnel
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .width(124.dp)
                                .height(54.dp)
                        ) {
                            if (!profile.signaturePath.isNullOrBlank() && File(profile.signaturePath).exists()) {
                                Image(
                                    painter = rememberAsyncImagePainter(File(profile.signaturePath)),
                                    contentDescription = "Signature ou cachet de la direction",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(4.dp)
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Aucune signature",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Signature ou cachet (optionnel)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        signaturePicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                ) {
                                    Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Importer")
                                }
                                if (!profile.signaturePath.isNullOrBlank()) {
                                    IconButton(onClick = viewModel::removeSignature) {
                                        Icon(Icons.Default.Delete, contentDescription = "Supprimer la signature")
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Niveaux et classes
                SectionCard(
                    title = "3. Niveaux et classes (${state.classrooms.size})",
                    trailingAction = {
                        FilledTonalButton(
                            onClick = { showAddClassDialog = true },
                            modifier = Modifier.testTag("add_classroom_setup_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Ajouter")
                        }
                    }
                ) {
                    if (state.classrooms.isEmpty()) {
                        Text(
                            text = "Aucune classe créée pour le moment. Ajoutez au moins une classe (ex. 6ème A, Terminale S1).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.classrooms.forEach { classroom ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = classroom.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (classroom.level.isNotBlank()) {
                                                Text(
                                                    text = "Niveau : ${classroom.level}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        IconButton(onClick = { editingClassroom = classroom }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Renommer ${classroom.name}")
                                        }
                                        IconButton(onClick = { viewModel.deleteClassroom(classroom) }) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Supprimer ${classroom.name}",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Choix du modèle de carte & Couleurs avec aperçu en direct
                SectionCard(title = "4. Modèle de carte & Couleurs (aperçu en direct)") {
                    val activeTemplate = CardTemplateType.fromString(profile.cardTemplate)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CardTemplateType.entries.forEach { template ->
                            val selected = template == activeTemplate
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        viewModel.updateProfile { it.copy(cardTemplate = template.name) }
                                    }
                                    .testTag("template_${template.name.lowercase()}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = template.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (selected) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = "Sélectionné",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = template.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Textes personnalisables des bandeaux (Classique) et photo optionnelle du bâtiment (Moderne)
                    OutlinedTextField(
                        value = profile.footerExcellenceText,
                        onValueChange = { v -> viewModel.updateProfile { it.copy(footerExcellenceText = v) } },
                        label = { Text("Texte bandeau bas recto (Modèle Classique)") },
                        placeholder = { Text("Ensemble pour une éducation d'excellence") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("school_footer_excellence_input")
                    )

                    OutlinedTextField(
                        value = profile.footerBottomSlogan,
                        onValueChange = { v -> viewModel.updateProfile { it.copy(footerBottomSlogan = v) } },
                        label = { Text("Slogan bandeau bas verso (Modèle Classique)") },
                        placeholder = { Text("Une école, un avenir meilleur.") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("school_footer_bottom_slogan_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .width(108.dp)
                                .height(68.dp)
                        ) {
                            if (!profile.buildingPhotoPath.isNullOrBlank() && File(profile.buildingPhotoPath).exists()) {
                                Image(
                                    painter = rememberAsyncImagePainter(File(profile.buildingPhotoPath)),
                                    contentDescription = "Photo du bâtiment de l'école",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "Aucun bâtiment",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Photo du bâtiment de l'école (optionnel)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "Affichée en filigrane flouté à gauche au verso du modèle Moderne.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        buildingPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("upload_building_photo_button")
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (profile.buildingPhotoPath.isNullOrBlank()) "Importer" else "Changer")
                                }
                                if (!profile.buildingPhotoPath.isNullOrBlank()) {
                                    IconButton(
                                        onClick = viewModel::removeBuildingPhoto,
                                        modifier = Modifier.testTag("remove_building_photo_button")
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Supprimer la photo du bâtiment")
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Palettes harmonisées (adaptables à votre logo)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SchoolCardColorPresets.forEach { preset ->
                            val isSelected = profile.primaryColorHex.equals(preset.primaryHex, ignoreCase = true) &&
                                profile.accentColorHex.equals(preset.accentHex, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.clickable {
                                    viewModel.updateProfile {
                                        it.copy(
                                            primaryColorHex = preset.primaryHex,
                                            accentColorHex = preset.accentHex
                                        )
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(Color(android.graphics.Color.parseColor(preset.primaryHex)))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(Color(android.graphics.Color.parseColor(preset.accentHex)))
                                    )
                                    Text(text = preset.label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    // Couleurs individuelles personnalisables
                    val primaryOptions = listOf("#0F2744", "#1E3A5F", "#6B1D2F", "#0F4C3A", "#1D4ED8", "#1E293B", "#312E81", "#7C2D12")
                    val accentOptions = listOf("#D4AF37", "#E0B43C", "#F59E0B", "#94A3B8", "#10B981", "#EF4444", "#38BDF8", "#F43F5E")

                    Text(text = "Couleur principale :", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        primaryOptions.forEach { hex ->
                            val selected = profile.primaryColorHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(android.graphics.Color.parseColor(hex)))
                                    .border(if (selected) 3.dp else 1.dp, if (selected) Color.White else Color.Gray, CircleShape)
                                    .clickable { viewModel.updateProfile { it.copy(primaryColorHex = hex) } }
                            )
                        }
                    }

                    Text(text = "Couleur d'accent (cartes élèves) :", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        accentOptions.forEach { hex ->
                            val selected = profile.accentColorHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(android.graphics.Color.parseColor(hex)))
                                    .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                                    .clickable { viewModel.updateProfile { it.copy(accentColorHex = hex) } }
                            )
                        }
                    }

                    Text(text = "Couleur d'accent (cartes professionnelles enseignants) :", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TeacherAccentColorPresets.colors.forEach { (hex, label) ->
                            val selected = profile.teacherAccentColorHex.equals(hex, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.clickable {
                                    viewModel.updateProfile { it.copy(teacherAccentColorHex = hex) }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(Color(android.graphics.Color.parseColor(hex)))
                                    )
                                    Text(text = label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Text(
                        text = "Aperçu en direct (format CR80 85,6 × 54 mm)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (state.previewRectoBitmap != null && state.previewVersoBitmap != null) {
                        Cr80FlipCard(
                            rectoBitmap = state.previewRectoBitmap!!,
                            versoBitmap = state.previewVersoBitmap!!,
                            isBackShown = state.previewBack,
                            onToggleFlip = viewModel::togglePreviewSide,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 460.dp)
                                .align(Alignment.CenterHorizontally)
                        )
                    }
                }

                AnimatedVisibility(visible = state.errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                AnimatedVisibility(visible = state.successMessage != null) {
                    Surface(
                        color = Color(0xFFDCFCE7),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.successMessage.orEmpty(),
                            color = Color(0xFF15803D),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                Button(
                    onClick = { viewModel.saveSchoolSetup(onSetupCompleted) },
                    enabled = !state.isSaving,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("save_school_setup_button")
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(
                            text = if (isSettingsMode) "Enregistrer les modifications" else "Valider et accéder au tableau de bord",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScopeContent.() -> Unit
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
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                trailingAction?.invoke()
            }
            ColumnScopeContent(this).content()
        }
    }
}

private data class CropDialogParams(
    val title: String,
    val aspectRatio: Float,
    val outputWidth: Int,
    val outputHeight: Int,
    val preserveTransparency: Boolean
)

private class ColumnScopeContent(private val delegate: androidx.compose.foundation.layout.ColumnScope) :
    androidx.compose.foundation.layout.ColumnScope by delegate

@Composable
fun ClassroomFormDialog(
    title: String,
    initialLevel: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (level: String, name: String) -> Unit
) {
    var level by remember { mutableStateOf(initialLevel) }
    var name by remember { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = level,
                    onValueChange = { level = it },
                    label = { Text("Niveau (ex. Terminale, 6ème, CM2)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom de la classe * (ex. Terminale S1)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("classroom_name_dialog_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(level, name) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("classroom_confirm_dialog_button")
            ) {
                Text("Valider")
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
private fun BackupAndRestoreCard(
    lastBackupAt: Long,
    isBusy: Boolean,
    onExportClick: () -> Unit,
    onImportClick: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("dd/MM/yyyy à HH:mm", Locale.FRANCE) }
    val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
    val elapsedMs = if (lastBackupAt > 0L) (System.currentTimeMillis() - lastBackupAt).coerceAtLeast(0L) else Long.MAX_VALUE
    val needsReminder = lastBackupAt <= 0L || elapsedMs > sevenDaysMs
    val lastDateText = remember(lastBackupAt) {
        if (lastBackupAt > 0L) formatter.format(Date(lastBackupAt)) else "Jamais effectuée"
    }

    SectionCard(
        title = "Sauvegarde et restauration",
        trailingAction = {
            Icon(Icons.Default.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    ) {
        Text(
            text = "Vos données restent 100 % sur cet appareil. Exportez régulièrement un fichier ZIP complet (école, classes, élèves, enseignants et photos) pour ne rien perdre en cas de changement ou de réinitialisation du téléphone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (needsReminder) StatusWarningContainer else StatusSuccessContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (needsReminder) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = if (needsReminder) StatusWarning else StatusSuccess,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (lastBackupAt <= 0L) {
                            "Aucune sauvegarde enregistrée"
                        } else {
                            "Dernière sauvegarde : $lastDateText"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (needsReminder) StatusWarning else StatusSuccess
                    )
                    if (needsReminder) {
                        val daysAgo = (elapsedMs / (24L * 60L * 60L * 1000L)).toInt()
                        val reminderMsg = if (lastBackupAt <= 0L) {
                            "Rappel : créez une première sauvegarde ZIP dès maintenant."
                        } else {
                            "Rappel : votre dernière sauvegarde date de $daysAgo jour(s). Exportez une nouvelle copie."
                        }
                        Text(
                            text = reminderMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusWarning
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onExportClick,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("export_backup_button")
            ) {
                Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Exporter la sauvegarde", maxLines = 1)
            }
            FilledTonalButton(
                onClick = onImportClick,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("import_backup_button")
            ) {
                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Importer une sauvegarde", maxLines = 1)
            }
        }
    }
}

@Composable
private fun BackupSummaryRestoreDialog(
    summary: BackupSummary,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onRequestReplace: () -> Unit,
    onMerge: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("dd/MM/yyyy à HH:mm", Locale.FRANCE) }
    val dateLabel = remember(summary.exportedAt) {
        if (summary.exportedAt > 0L) formatter.format(Date(summary.exportedAt)) else "Inconnue"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Contenu de la sauvegarde", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = summary.schoolName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Date : $dateLabel • Année : ${summary.academicYear}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text("• ${summary.classroomCount} classe(s)", style = MaterialTheme.typography.bodySmall)
                        Text("• ${summary.studentCount} élève(s)", style = MaterialTheme.typography.bodySmall)
                        Text("• ${summary.teacherCount} enseignant(s)", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "• ${summary.photoCount} photo(s) • Logo : ${if (summary.hasLogo) "Oui" else "Non"} • Signature : ${if (summary.hasSignature) "Oui" else "Non"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Text(
                    text = "Choisissez comment restaurer cette sauvegarde :",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                Button(
                    onClick = onRequestReplace,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("restore_replace_button")
                ) {
                    Text("Remplacer toutes les données")
                }

                FilledTonalButton(
                    onClick = onMerge,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("restore_merge_button")
                ) {
                    Text("Fusionner (sans doublons)")
                }

                Text(
                    text = "La fusion ajoute les nouvelles classes, élèves et enseignants en ignorant les matricules déjà présents.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text("Annuler")
            }
        }
    )
}

@Composable
private fun GoogleDriveSyncCard(
    driveState: DriveSyncStatusInfo,
    schoolName: String,
    isConnecting: Boolean,
    onConnectClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onDisconnectClick: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("dd/MM/yyyy à HH:mm", Locale.FRANCE) }
    val lastSyncLabel = remember(driveState.lastSyncedAt) {
        if (driveState.lastSyncedAt > 0L) formatter.format(Date(driveState.lastSyncedAt))
        else "Jamais synchronisé"
    }
    val folderDisplayName = remember(schoolName) {
        "Cartes scolaires – ${schoolName.trim().ifBlank { "Mon École" }}"
    }
    val isBusy = isConnecting || driveState.status == DriveConnectionStatus.SYNCING

    val (statusLabel, badgeBg, badgeFg, statusIcon) = when (driveState.status) {
        DriveConnectionStatus.CONNECTED -> Quad(
            "Connecté",
            StatusSuccessContainer,
            StatusSuccess,
            Icons.Default.CloudDone
        )
        DriveConnectionStatus.SYNCING -> Quad(
            "Synchronisation…",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary,
            Icons.Default.CloudSync
        )
        DriveConnectionStatus.ERROR -> Quad(
            "Erreur",
            StatusErrorContainer,
            StatusError,
            Icons.Default.ErrorOutline
        )
        DriveConnectionStatus.DISCONNECTED -> Quad(
            "Non connecté",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.CloudOff
        )
    }

    SectionCard(
        title = "Google Drive (optionnel)",
        trailingAction = {
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeBg
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg
                    )
                }
            }
        }
    ) {
        Text(
            text = "L'application reste 100 % locale. Vous pouvez connecter un compte Google du téléphone pour copier automatiquement dans « $folderDisplayName » vos sauvegardes ZIP, cartes PDF par classe et cartes enseignants.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (driveState.isConnected) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Compte connecté : ${driveState.accountLabel}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Dernière synchronisation : $lastSyncLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Sous-dossiers Drive : Sauvegarde (ZIP) • Cartes (PDF) • Enseignants (PDF)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (driveState.status == DriveConnectionStatus.ERROR &&
            (!driveState.errorFrenchExplanation.isNullOrBlank() || !driveState.errorRawMessage.isNullOrBlank())
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StatusErrorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!driveState.errorFrenchExplanation.isNullOrBlank()) {
                        Text(
                            text = driveState.errorFrenchExplanation,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = StatusError
                        )
                    }
                    if (!driveState.errorRawMessage.isNullOrBlank()) {
                        Text(
                            text = "Détail Google : ${driveState.errorRawMessage}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusError.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        if (!driveState.isConnected) {
            Button(
                onClick = onConnectClick,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("connect_drive_button")
            ) {
                Icon(Icons.Default.CloudQueue, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Connecter Google Drive")
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onSyncNowClick,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sync_drive_now_button")
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Synchroniser maintenant", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onDisconnectClick,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("disconnect_drive_button")
                ) {
                    Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Se déconnecter", maxLines = 1)
                }
            }
            if (driveState.status == DriveConnectionStatus.ERROR) {
                FilledTonalButton(
                    onClick = onConnectClick,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("reconnect_drive_button")
                ) {
                    Icon(Icons.Default.CloudQueue, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Autoriser à nouveau Google Drive")
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}


