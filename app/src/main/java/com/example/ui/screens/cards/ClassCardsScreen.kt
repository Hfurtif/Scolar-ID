package com.example.ui.screens.cards

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Image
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
import com.example.data.model.StudentEntity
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
fun ClassCardsScreen(
    viewModel: ClassCardsViewModel,
    onNavigateBack: () -> Unit,
    onAddStudentClick: () -> Unit,
    onEditStudentClick: (String) -> Unit,
    onImportListClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingFileToSave by remember { mutableStateOf<File?>(null) }
    var showExportClassOptions by remember { mutableStateOf(false) }
    var showClassIssueDateDialog by remember { mutableStateOf(false) }
    var studentToRenew by remember { mutableStateOf<StudentEntity?>(null) }
    var confirmDeleteStudent by remember { mutableStateOf<StudentEntity?>(null) }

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

    // Rapport d'importation de photos en lot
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

    // Renouvellement individuel d'une carte élève (ne modifie aucun autre champ)
    if (studentToRenew != null) {
        val target = studentToRenew!!
        val validityYears = CardValidityUtils.clampValidityYears(
            state.school?.studentCardValidityYears ?: CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS,
            CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS
        )
        CardDateEditDialog(
            title = "Renouveler la carte",
            subtitle = "Nouvelle date d'émission pour ${target.lastName} ${target.firstName}. Les autres informations ne seront pas modifiées.",
            confirmLabel = "Renouveler",
            validityYears = validityYears,
            onDismiss = { studentToRenew = null },
            onConfirm = { newIssue, newExpiry ->
                viewModel.renewStudentCard(target, newIssue, newExpiry)
                studentToRenew = null
            }
        )
    }

    // Modification de la date d'émission pour toute la classe
    if (showClassIssueDateDialog) {
        val validityYears = CardValidityUtils.clampValidityYears(
            state.school?.studentCardValidityYears ?: CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS,
            CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS
        )
        CardDateEditDialog(
            title = "Date d'émission (classe)",
            subtitle = "Applique cette date d'émission et recalcule la date de validité pour tous les élèves (${state.allStudents.size}) de la classe.",
            confirmLabel = "Appliquer à la classe",
            validityYears = validityYears,
            onDismiss = { showClassIssueDateDialog = false },
            onConfirm = { newIssue, newExpiry ->
                viewModel.updateClassroomIssueDate(newIssue, newExpiry)
                showClassIssueDateDialog = false
            }
        )
    }

    // Confirmation de suppression élève
    if (confirmDeleteStudent != null) {
        val target = confirmDeleteStudent!!
        AlertDialog(
            onDismissRequest = { confirmDeleteStudent = null },
            title = { Text("Supprimer ${target.lastName} ${target.firstName} ?") },
            text = { Text("Cette action supprimera définitivement l'élève et sa carte scolaire.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteStudent(target)
                        confirmDeleteStudent = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Supprimer")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteStudent = null }) { Text("Annuler") }
            }
        )
    }

    // Choix Enregistrer / Partager pour l'export classe PDF ou PNG ZIP
    if (showExportClassOptions) {
        AlertDialog(
            onDismissRequest = { showExportClassOptions = false },
            title = { Text("Exporter toutes les cartes", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Le PDF A4 regroupe jusqu'à 8 cartes CR80 par page avec traits de coupe et alignement recto-verso.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(
                        onClick = {
                            showExportClassOptions = false
                            viewModel.exportAllClassPdf { file, name ->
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
                            showExportClassOptions = false
                            viewModel.exportAllClassPdf(saveToDevice = null)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Partager / Imprimer le PDF")
                    }
                    OutlinedButton(
                        onClick = {
                            showExportClassOptions = false
                            viewModel.exportAllClassPngZip { file, name ->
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
                            showExportClassOptions = false
                            viewModel.exportAllClassPngZip(saveToDevice = null)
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
                TextButton(onClick = { showExportClassOptions = false }) { Text("Fermer") }
            }
        )
    }

    // Aperçu recto/verso en grand d'un élève
    if (state.selectedCardDetail != null) {
        val detail = state.selectedCardDetail!!
        Dialog(
            onDismissRequest = viewModel::dismissStudentDetail,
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
                                text = "${detail.student.lastName} ${detail.student.firstName}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Matricule : ${detail.student.matricule}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val detailValidityYears = CardValidityUtils.clampValidityYears(
                                state.school?.studentCardValidityYears ?: CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS,
                                CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS
                            )
                            val (detailIssue, detailExpiry) = CardValidityUtils.resolveDates(
                                issueDate = detail.student.issueDate,
                                expiryDate = detail.student.expiryDate,
                                createdAtMillis = detail.student.createdAt,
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
                        IconButton(onClick = viewModel::dismissStudentDetail) {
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
                                viewModel.exportSingleStudentPdf { file, name ->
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
                            onClick = { viewModel.exportSingleStudentPdf(saveToDevice = null) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Partager PDF")
                        }
                        OutlinedButton(
                            onClick = viewModel::exportSingleStudentPngs,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PNG")
                        }
                    }

                    FilledTonalButton(
                        onClick = { studentToRenew = detail.student },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("renew_student_card_button")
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
                                val id = detail.student.id
                                viewModel.dismissStudentDetail()
                                onEditStudentClick(id)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Modifier / Photo")
                        }
                        OutlinedButton(
                            onClick = { confirmDeleteStudent = detail.student },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Supprimer l'élève", modifier = Modifier.size(18.dp))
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
                            text = state.classroom?.name ?: "Cartes de la classe",
                            fontWeight = FontWeight.Bold
                        )
                        val boysCount = state.allStudents.count { it.sex.equals("M", ignoreCase = true) }
                        val girlsCount = state.allStudents.count { it.sex.equals("F", ignoreCase = true) }
                        Text(
                            text = "${state.allStudents.size} élève(s) • $boysCount garçon(s) • $girlsCount fille(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showExportClassOptions = true },
                        enabled = state.allStudents.isNotEmpty()
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Exporter toutes les cartes")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddStudentClick,
                modifier = Modifier.testTag("class_cards_add_student_fab")
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = "Ajouter un élève")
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

            // Barre d'outils : Recherche, filtre photo manquante, actions collectives
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::onSearchQueryChanged,
                    placeholder = { Text("Rechercher par nom ou matricule...") },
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
                        .testTag("cards_search_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.onlyMissingPhotos,
                        onClick = viewModel::toggleMissingPhotosFilter,
                        label = { Text("Photo manquante") },
                        leadingIcon = {
                            Icon(Icons.Default.FilterAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                    FilledTonalButton(
                        onClick = onImportListClick,
                        modifier = Modifier.testTag("import_list_button")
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
                        enabled = state.allStudents.isNotEmpty()
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Photos en lot")
                    }
                    OutlinedButton(
                        onClick = { showClassIssueDateDialog = true },
                        enabled = state.allStudents.isNotEmpty(),
                        modifier = Modifier.testTag("class_issue_date_button")
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Date d'émission (classe)")
                    }
                    Button(
                        onClick = { showExportClassOptions = true },
                        enabled = state.allStudents.isNotEmpty(),
                        modifier = Modifier.testTag("download_all_cards_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Télécharger toutes les cartes")
                    }
                }
            }

            if (state.filteredStudents.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.Badge,
                    title = if (state.allStudents.isEmpty()) "Aucun élève dans cette classe" else "Aucun résultat",
                    subtitle = if (state.allStudents.isEmpty()) {
                        "Ajoutez un élève individuellement ou importez une liste PDF, Excel ou CSV."
                    } else {
                        "Modifiez votre recherche ou désactivez le filtre « Photo manquante »."
                    },
                    actionLabel = if (state.allStudents.isEmpty()) "Ajouter un élève" else null,
                    onActionClick = if (state.allStudents.isEmpty()) onAddStudentClick else null,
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
                    items(state.filteredStudents, key = { it.id }) { student ->
                        StudentCardGridItem(
                            student = student,
                            school = state.school,
                            classroomName = state.classroom?.name.orEmpty(),
                            cardRenderer = viewModel.cardRenderer,
                            onClick = { viewModel.openStudentDetail(student) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentCardGridItem(
    student: StudentEntity,
    school: SchoolProfileEntity?,
    classroomName: String,
    cardRenderer: com.example.domain.card.CardBitmapRenderer,
    onClick: () -> Unit
) {
    val thumbBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = student.id,
        key2 = student.updatedAt,
        key3 = school?.updatedAt
    ) {
        if (school != null) {
            value = withContext(Dispatchers.Default) {
                cardRenderer.renderRecto(school, student, classroomName, clipRoundedCorners = true)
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
                        contentDescription = "Miniature carte de ${student.lastName} ${student.firstName}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }

            val itemValidityYears = CardValidityUtils.clampValidityYears(
                school?.studentCardValidityYears ?: CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS,
                CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS
            )
            val (_, itemExpiry) = CardValidityUtils.resolveDates(
                issueDate = student.issueDate,
                expiryDate = student.expiryDate,
                createdAtMillis = student.createdAt,
                validityYears = itemValidityYears
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${student.lastName} ${student.firstName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${student.matricule}${if (student.sex.isNotBlank()) " • Sexe : ${student.sex}" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    if (!student.isCardComplete) {
                        val missingInfoOnly = !student.photoPath.isNullOrBlank()
                        val badgeLabel = when {
                            missingInfoOnly -> "Carte incomplète"
                            student.lastName.isBlank() ||
                                student.firstName.isBlank() ||
                                student.birthDateAndPlace.isBlank() ||
                                student.parentContact.isBlank() -> "Carte incomplète"
                            else -> "Photo manquante"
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
