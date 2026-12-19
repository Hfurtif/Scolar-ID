package com.example.ui.screens.teachers

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CardValidityUtils
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.TeacherAccentColorPresets
import com.example.data.model.TeacherEntity
import com.example.ui.components.CardDateEditDialog
import com.example.ui.components.CardValidityStatusBadge
import com.example.ui.components.Cr80FlipCard
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TeachersScreen(
    viewModel: TeachersViewModel,
    onAddTeacherClick: () -> Unit,
    onEditTeacherClick: (String) -> Unit,
    onImportListClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingFileToSave by remember { mutableStateOf<File?>(null) }
    var showExportAllOptions by remember { mutableStateOf(false) }
    var showAccentDialog by remember { mutableStateOf(false) }
    var teacherToRenew by remember { mutableStateOf<TeacherEntity?>(null) }
    var confirmDeleteTeacher by remember { mutableStateOf<TeacherEntity?>(null) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val file = pendingFileToSave
        if (uri != null && file != null) viewModel.copyFileToUri(file, uri)
        pendingFileToSave = null
    }

    val saveZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val file = pendingFileToSave
        if (uri != null && file != null) viewModel.copyFileToUri(file, uri)
        pendingFileToSave = null
    }

    val batchPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        viewModel.onBatchPhotosPicked(uris)
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    // Sélecteur rapide de couleur d'accent distincte pour les cartes enseignants
    if (showAccentDialog && state.school != null) {
        val currentHex = state.school!!.teacherAccentColorHex
        AlertDialog(
            onDismissRequest = { showAccentDialog = false },
            title = { Text("Couleur d'accent (cartes pro)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choisissez une couleur d'accent distincte de celle des élèves pour identifier immédiatement les cartes professionnelles du personnel.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TeacherAccentColorPresets.colors.forEach { (hex, label) ->
                        val selected = currentHex.equals(hex, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.updateTeacherAccentColor(hex)
                                    showAccentDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(android.graphics.Color.parseColor(hex)))
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(Icons.Default.Check, contentDescription = "Sélectionné", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccentDialog = false }) { Text("Fermer") }
            }
        )
    }

    if (state.batchPhotoReport != null) {
        val report = state.batchPhotoReport!!
        AlertDialog(
            onDismissRequest = viewModel::dismissBatchPhotoReport,
            title = { Text("Importation des photos en lot", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${report.matchedCount} photo(s) associée(s) automatiquement par matricule.")
                    if (report.unmatchedNames.isNotEmpty()) {
                        Text(
                            text = "Fichiers non associés (${report.unmatchedNames.size}) : ${report.unmatchedNames.take(5).joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = viewModel::dismissBatchPhotoReport) { Text("OK") }
            }
        )
    }

    // Renouvellement individuel d'une carte enseignant (ne modifie aucun autre champ)
    if (teacherToRenew != null) {
        val target = teacherToRenew!!
        val validityYears = CardValidityUtils.clampValidityYears(
            state.school?.teacherCardValidityYears ?: CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS,
            CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS
        )
        CardDateEditDialog(
            title = "Renouveler la carte",
            subtitle = "Nouvelle date d'émission pour ${target.lastName} ${target.firstName}. Les autres informations ne seront pas modifiées.",
            confirmLabel = "Renouveler",
            validityYears = validityYears,
            onDismiss = { teacherToRenew = null },
            onConfirm = { newIssue, newExpiry ->
                viewModel.renewTeacherCard(target, newIssue, newExpiry)
                teacherToRenew = null
            }
        )
    }

    if (confirmDeleteTeacher != null) {
        val target = confirmDeleteTeacher!!
        AlertDialog(
            onDismissRequest = { confirmDeleteTeacher = null },
            title = { Text("Supprimer ${target.lastName} ${target.firstName} ?") },
            text = { Text("Cette action supprimera définitivement l'enseignant et sa carte professionnelle.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTeacher(target)
                        confirmDeleteTeacher = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Supprimer")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteTeacher = null }) { Text("Annuler") }
            }
        )
    }

    if (showExportAllOptions) {
        AlertDialog(
            onDismissRequest = { showExportAllOptions = false },
            title = { Text("Exporter toutes les cartes pro", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Le PDF A4 regroupe jusqu'à 8 cartes CR80 par page avec traits de coupe et alignement recto-verso.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(
                        onClick = {
                            showExportAllOptions = false
                            viewModel.exportAllTeachersPdf { file, name ->
                                pendingFileToSave = file
                                savePdfLauncher.launch(name)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Enregistrer le PDF A4")
                    }
                    FilledTonalButton(
                        onClick = {
                            showExportAllOptions = false
                            viewModel.exportAllTeachersPdf(saveToDevice = null)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Partager / Imprimer le PDF")
                    }
                    OutlinedButton(
                        onClick = {
                            showExportAllOptions = false
                            viewModel.exportAllTeachersPngZip { file, name ->
                                pendingFileToSave = file
                                saveZipLauncher.launch(name)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Enregistrer en PNG (archive ZIP)")
                    }
                    OutlinedButton(
                        onClick = {
                            showExportAllOptions = false
                            viewModel.exportAllTeachersPngZip(saveToDevice = null)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Partager les PNG (ZIP)")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportAllOptions = false }) { Text("Fermer") }
            }
        )
    }

    if (state.selectedCardDetail != null) {
        val detail = state.selectedCardDetail!!
        Dialog(
            onDismissRequest = viewModel::dismissTeacherDetail,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 560.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${detail.teacher.lastName} ${detail.teacher.firstName}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${detail.teacher.role} • ${detail.teacher.matricule}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val detailValidityYears = CardValidityUtils.clampValidityYears(
                                state.school?.teacherCardValidityYears ?: CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS,
                                CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS
                            )
                            val (detailIssue, detailExpiry) = CardValidityUtils.resolveDates(
                                issueDate = detail.teacher.issueDate,
                                expiryDate = detail.teacher.expiryDate,
                                createdAtMillis = detail.teacher.createdAt,
                                validityYears = detailValidityYears
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Émise : $detailIssue • Valable : $detailExpiry",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                CardValidityStatusBadge(expiryDate = detailExpiry)
                            }
                        }
                        IconButton(onClick = viewModel::dismissTeacherDetail) {
                            Icon(Icons.Default.Close, contentDescription = "Fermer l'aperçu")
                        }
                    }

                    Cr80FlipCard(
                        rectoBitmap = detail.rectoBitmap,
                        versoBitmap = detail.versoBitmap,
                        isBackShown = detail.isBackShown,
                        onToggleFlip = viewModel::toggleDetailFlip,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                viewModel.exportSingleTeacherPdf { file, name ->
                                    pendingFileToSave = file
                                    savePdfLauncher.launch(name)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF")
                        }
                        FilledTonalButton(
                            onClick = { viewModel.exportSingleTeacherPdf(saveToDevice = null) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Partager PDF")
                        }
                        OutlinedButton(
                            onClick = viewModel::exportSingleTeacherPngs,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PNG")
                        }
                    }

                    FilledTonalButton(
                        onClick = { teacherToRenew = detail.teacher },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("renew_teacher_card_button")
                    ) {
                        Icon(Icons.Default.Autorenew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Renouveler la carte")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val id = detail.teacher.id
                                viewModel.dismissTeacherDetail()
                                onEditTeacherClick(id)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Modifier / Photo")
                        }
                        OutlinedButton(
                            onClick = { confirmDeleteTeacher = detail.teacher },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Supprimer l'enseignant", modifier = Modifier.size(18.dp))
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
                    Column {
                        Text(
                            text = "Enseignants",
                            fontWeight = FontWeight.Bold
                        )
                        val menCount = state.allTeachers.count { it.sex.equals("M", ignoreCase = true) }
                        val womenCount = state.allTeachers.count { it.sex.equals("F", ignoreCase = true) }
                        Text(
                            text = buildString {
                                append("${state.allTeachers.size} membre(s) du personnel")
                                if (menCount + womenCount > 0) append(" • $menCount H / $womenCount F")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showAccentDialog = true }) {
                        Icon(Icons.Default.Palette, contentDescription = "Couleur d'accent des cartes pro")
                    }
                    IconButton(
                        onClick = { showExportAllOptions = true },
                        enabled = state.allTeachers.isNotEmpty()
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Exporter toutes les cartes enseignants")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddTeacherClick,
                modifier = Modifier.testTag("teachers_add_fab")
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = "Ajouter un enseignant")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.isExporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::onSearchQueryChanged,
                    placeholder = { Text("Rechercher par nom, fonction, matière ou matricule...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Effacer la recherche")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("teachers_search_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.onlyIncompleteOrMissingPhoto,
                        onClick = viewModel::toggleIncompleteFilter,
                        label = { Text("Photo manquante / incomplète") },
                        leadingIcon = {
                            Icon(Icons.Default.FilterAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("teachers_filter_incomplete_chip")
                    )
                    FilledTonalButton(
                        onClick = onImportListClick,
                        modifier = Modifier.testTag("teachers_import_list_button")
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Importer la liste")
                    }
                    OutlinedButton(
                        onClick = {
                            batchPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = state.allTeachers.isNotEmpty(),
                        modifier = Modifier.testTag("teachers_batch_photos_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Photos en lot")
                    }
                    Button(
                        onClick = { showExportAllOptions = true },
                        enabled = state.allTeachers.isNotEmpty(),
                        modifier = Modifier.testTag("teachers_export_all_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tout exporter")
                    }
                }
            }

            if (state.filteredTeachers.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.Badge,
                    title = if (state.allTeachers.isEmpty()) "Aucun enseignant enregistré" else "Aucun résultat",
                    subtitle = if (state.allTeachers.isEmpty()) {
                        "Ajoutez les enseignants et le personnel administratif pour générer leurs cartes professionnelles recto-verso."
                    } else {
                        "Modifiez votre recherche ou désactivez le filtre « Photo manquante / incomplète »."
                    },
                    actionLabel = if (state.allTeachers.isEmpty()) "Ajouter un enseignant" else null,
                    onActionClick = if (state.allTeachers.isEmpty()) onAddTeacherClick else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 270.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.filteredTeachers, key = { it.id }) { teacher ->
                        TeacherCardGridItem(
                            teacher = teacher,
                            school = state.school,
                            cardRenderer = viewModel.cardRenderer,
                            onClick = { viewModel.openTeacherDetail(teacher) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TeacherCardGridItem(
    teacher: TeacherEntity,
    school: SchoolProfileEntity?,
    cardRenderer: com.example.domain.card.CardBitmapRenderer,
    onClick: () -> Unit
) {
    val thumbBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = teacher.id,
        key2 = teacher.updatedAt,
        key3 = school?.updatedAt
    ) {
        if (school != null) {
            value = withContext(Dispatchers.Default) {
                cardRenderer.renderTeacherRecto(school, teacher, clipRoundedCorners = true)
            }
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(85.6f / 54f)
                    .clip(RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap!!.asImageBitmap(),
                        contentDescription = "Miniature carte de ${teacher.lastName} ${teacher.firstName}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }

            val itemValidityYears = CardValidityUtils.clampValidityYears(
                school?.teacherCardValidityYears ?: CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS,
                CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS
            )
            val (_, itemExpiry) = CardValidityUtils.resolveDates(
                issueDate = teacher.issueDate,
                expiryDate = teacher.expiryDate,
                createdAtMillis = teacher.createdAt,
                validityYears = itemValidityYears
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${teacher.lastName} ${teacher.firstName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(teacher.role.ifBlank { "Enseignant" })
                            if (teacher.subjects.isNotBlank()) append(" • ${teacher.subjects}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${teacher.matricule}${if (teacher.sex.isNotBlank()) " • Sexe : ${teacher.sex}" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Valable jusqu'au : $itemExpiry",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CardValidityStatusBadge(expiryDate = itemExpiry)
                    if (!teacher.isCardComplete) {
                        val badgeLabel = if (teacher.photoPath.isNullOrBlank() &&
                            teacher.lastName.isNotBlank() &&
                            teacher.firstName.isNotBlank() &&
                            teacher.birthDateAndPlace.isNotBlank() &&
                            teacher.role.isNotBlank() &&
                            teacher.phone.isNotBlank()
                        ) {
                            "Photo manquante"
                        } else {
                            "Carte incomplète"
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = StatusWarningContainer
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusWarning,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
