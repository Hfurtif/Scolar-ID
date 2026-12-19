package com.example.ui.screens.teachers

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import com.example.data.model.TeacherRolePresets
import com.example.ui.components.CardValidityDateFields
import com.example.ui.components.Cr80FlipCard
import com.example.ui.components.ImageCropDialog
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TeacherFormScreen(
    viewModel: TeacherFormViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var roleDropdownExpanded by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var cameraPermissionDeniedMessage by remember { mutableStateOf<String?>(null) }
    var pendingPdfFile by remember { mutableStateOf<File?>(null) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val file = pendingPdfFile
        if (uri != null && file != null) {
            viewModel.copyExportToUri(file, uri)
        }
        pendingPdfFile = null
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.onPhotoPicked(it) }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            viewModel.onPhotoPicked(uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionDeniedMessage = null
            val (uri, _) = viewModel.createCameraUri()
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionDeniedMessage = "L'autorisation caméra est nécessaire pour prendre une photo. Vous pouvez aussi utiliser « Importer une photo »."
        }
    }

    if (state.pendingCropBitmap != null) {
        ImageCropDialog(
            sourceBitmap = state.pendingCropBitmap!!,
            title = "Recadrer la photo (portrait)",
            targetAspectRatio = 3f / 4f,
            outputWidth = 480,
            outputHeight = 640,
            preserveTransparency = false,
            onDismiss = viewModel::dismissCrop,
            onCropConfirmed = viewModel::confirmPhotoCrop
        )
    }

    if (state.generatedPreview != null) {
        val preview = state.generatedPreview!!
        Dialog(
            onDismissRequest = viewModel::dismissGeneratedPreview,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 520.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Carte professionnelle générée",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${preview.teacher.lastName} ${preview.teacher.firstName} • ${preview.teacher.role}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Cr80FlipCard(
                        rectoBitmap = preview.rectoBitmap,
                        versoBitmap = preview.versoBitmap,
                        isBackShown = preview.isBackShown,
                        onToggleFlip = viewModel::toggleGeneratedCardSide,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.prepareSaveGeneratedPdf { file, name ->
                                    pendingPdfFile = file
                                    savePdfLauncher.launch(name)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("PDF")
                        }
                        OutlinedButton(
                            onClick = viewModel::shareGeneratedPdf,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Partager")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!state.isEditMode) {
                            FilledTonalButton(
                                onClick = viewModel::resetForAnotherTeacher,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Autre enseignant")
                            }
                        }
                        Button(
                            onClick = {
                                viewModel.dismissGeneratedPreview()
                                onNavigateBack()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Terminer")
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (state.isEditMode) "Modifier l'enseignant" else "Ajouter un enseignant",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Photo portrait 3:4
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary),
                            modifier = Modifier.size(width = 96.dp, height = 128.dp)
                        ) {
                            if (!state.photoPath.isNullOrBlank() && File(state.photoPath).exists()) {
                                Image(
                                    painter = rememberAsyncImagePainter(File(state.photoPath)),
                                    contentDescription = "Photo professionnelle",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Photo professionnelle (portrait 3:4)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Prenez une photo directe ou importez un portrait avec recadrage intégré.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        val (uri, _) = viewModel.createCameraUri()
                                        pendingCameraUri = uri
                                        takePictureLauncher.launch(uri)
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("take_teacher_photo_button")
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Prendre une photo")
                            }
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pick_teacher_photo_button")
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Importer une photo")
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = cameraPermissionDeniedMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = cameraPermissionDeniedMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Champs enseignant / personnel
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = state.lastName,
                            onValueChange = viewModel::onLastNameChanged,
                            label = { Text("NOM *") },
                            placeholder = { Text("Ex. DIALLO") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("teacher_lastname_input")
                        )

                        OutlinedTextField(
                            value = state.firstName,
                            onValueChange = viewModel::onFirstNameChanged,
                            label = { Text("PRÉNOM(S) *") },
                            placeholder = { Text("Ex. Mamadou") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("teacher_firstname_input")
                        )

                        OutlinedTextField(
                            value = state.birthDateAndPlace,
                            onValueChange = viewModel::onBirthChanged,
                            label = { Text("DATE ET LIEU DE NAISSANCE *") },
                            placeholder = { Text("Ex. 12/03/1984 à Dakar") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("teacher_birth_input")
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "SEXE (optionnel)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilterChip(
                                    selected = state.sex == "M",
                                    onClick = {
                                        viewModel.onSexChanged(if (state.sex == "M") "" else "M")
                                    },
                                    label = { Text("Masculin (M)") },
                                    modifier = Modifier.testTag("teacher_sex_m_chip")
                                )
                                FilterChip(
                                    selected = state.sex == "F",
                                    onClick = {
                                        viewModel.onSexChanged(if (state.sex == "F") "" else "F")
                                    },
                                    label = { Text("Féminin (F)") },
                                    modifier = Modifier.testTag("teacher_sex_f_chip")
                                )
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = roleDropdownExpanded,
                            onExpandedChange = { roleDropdownExpanded = !roleDropdownExpanded }
                        ) {
                            OutlinedTextField(
                                value = state.selectedRolePreset,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("FONCTION *") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = roleDropdownExpanded) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("teacher_role_selector")
                            )
                            ExposedDropdownMenu(
                                expanded = roleDropdownExpanded,
                                onDismissRequest = { roleDropdownExpanded = false }
                            ) {
                                TeacherRolePresets.roles.forEach { role ->
                                    DropdownMenuItem(
                                        text = { Text(role) },
                                        onClick = {
                                            viewModel.onRolePresetSelected(role)
                                            roleDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        if (state.selectedRolePreset.equals("Autre", ignoreCase = true)) {
                            OutlinedTextField(
                                value = state.customRoleText,
                                onValueChange = viewModel::onCustomRoleChanged,
                                label = { Text("Préciser la fonction *") },
                                placeholder = { Text("Ex. Conseiller pédagogique") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = state.subjects,
                            onValueChange = viewModel::onSubjectsChanged,
                            label = { Text("MATIÈRE(S) ENSEIGNÉE(S)") },
                            placeholder = { Text("Ex. Mathématiques, Physique-Chimie") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("teacher_subjects_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Génération automatique du matricule",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Switch(
                                checked = state.autoMatriculeEnabled,
                                onCheckedChange = viewModel::toggleAutoMatricule
                            )
                        }

                        if (state.autoMatriculeEnabled) {
                            OutlinedTextField(
                                value = state.matriculePrefix,
                                onValueChange = viewModel::onPrefixChanged,
                                label = { Text("Préfixe professionnel configurable") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = state.matricule,
                            onValueChange = viewModel::onMatriculeChanged,
                            label = { Text("MATRICULE / N° PROFESSIONNEL *") },
                            trailingIcon = {
                                IconButton(onClick = { viewModel.regenerateMatricule() }) {
                                    Icon(Icons.Default.Autorenew, contentDescription = "Générer un nouveau matricule")
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("teacher_matricule_input")
                        )

                        OutlinedTextField(
                            value = state.phone,
                            onValueChange = viewModel::onPhoneChanged,
                            label = { Text("TÉLÉPHONE *") },
                            placeholder = { Text("Ex. +221 77 123 45 67") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("teacher_phone_input")
                        )

                        OutlinedTextField(
                            value = state.startDate,
                            onValueChange = viewModel::onStartDateChanged,
                            label = { Text("DATE DE DÉBUT DE SERVICE (optionnel)") },
                            placeholder = { Text("Ex. 01/10/2018") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("teacher_start_date_input")
                        )

                        CardValidityDateFields(
                            issueDate = state.issueDate,
                            expiryDate = state.expiryDate,
                            validityYears = state.validityYears,
                            onIssueDateChanged = viewModel::onIssueDateChanged,
                            onExpiryDateChanged = viewModel::onExpiryDateChanged
                        )
                    }
                }

                AnimatedVisibility(visible = state.errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = viewModel::saveAndGenerateCard,
                    enabled = !state.isSaving,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("save_teacher_button")
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Default.Badge, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (state.isEditMode) "Mettre à jour la carte pro" else "Valider et générer la carte pro")
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
