package com.example.ui.screens.teachers

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ExistingStudentAction
import com.example.data.model.ImportCandidate
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TeacherBatchImportScreen(
    viewModel: TeacherBatchImportViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editingCandidate by remember { mutableStateOf<ImportCandidate?>(null) }

    val docPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.onFileSelected(it) }
    }

    if (editingCandidate != null) {
        val current = editingCandidate!!
        EditTeacherCandidateDialog(
            candidate = current,
            onDismiss = { editingCandidate = null },
            onSave = { updated ->
                viewModel.updateCandidate(updated)
                editingCandidate = null
            }
        )
    }

    if (state.showExistingConflictDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissExistingConflictDialog,
            title = { Text("Enseignants déjà enregistrés détectés", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${state.existingMatchCount} ligne(s) du fichier correspond(ent) déjà à des enseignants enregistrés (même nom, prénom et date de naissance).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Souhaitez-vous ignorer ces personnes ou mettre à jour leurs fiches existantes sans créer de doublon ?",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            viewModel.applyActionToAllExistingAndImport(ExistingStudentAction.IGNORE, onNavigateBack)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Ignorer les doublons existants")
                    }
                    FilledTonalButton(
                        onClick = {
                            viewModel.applyActionToAllExistingAndImport(ExistingStudentAction.UPDATE, onNavigateBack)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Mettre à jour leurs fiches")
                    }
                    OutlinedButton(
                        onClick = { viewModel.confirmImport(bypassExistingDialog = true, onSuccess = onNavigateBack) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Appliquer mes choix par ligne")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissExistingConflictDialog) {
                    Text("Annuler")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Importer des enseignants", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Personnel & corps enseignant",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Formats acceptés : PDF, Excel (.xlsx) ou CSV",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Colonnes acceptées : Nom et Prénoms (ou Nom ; Prénom) ; Sexe (M/F) ; Date et lieu de naissance ; Fonction ; Matière(s) ; Matricule ; Téléphone ; Date de début. Les lignes incomplètes seront importées comme « carte incomplète ».",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                docPickerLauncher.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "text/plain"
                                    )
                                )
                            },
                            modifier = Modifier.testTag("pick_teacher_import_file_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.selectedFileName == null) "Choisir un fichier" else "Autre fichier")
                        }
                        if (state.selectedFileName != null) {
                            Text(
                                text = state.selectedFileName!!,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = state.errorMessage != null) {
                Surface(
                    color = StatusErrorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        color = StatusError,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (state.isParsing) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator()
                        Text("Extraction des enseignants en cours...")
                    }
                }
            } else if (state.candidates.isNotEmpty()) {
                val hasNotices = state.hasBlockingErrors || state.existingMatchCount > 0 || state.incompleteCount > 0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = when {
                            state.hasBlockingErrors -> StatusErrorContainer
                            hasNotices -> StatusWarningContainer
                            else -> StatusSuccessContainer
                        },
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (!hasNotices) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = when {
                                    state.hasBlockingErrors -> StatusError
                                    hasNotices -> StatusWarning
                                    else -> StatusSuccess
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = buildString {
                                    append("${state.candidates.size} ligne(s)")
                                    if (state.existingMatchCount > 0) append(" • ${state.existingMatchCount} existant(s)")
                                    if (state.incompleteCount > 0) append(" • ${state.incompleteCount} incomplet(s)")
                                    if (state.blockingDuplicateCount > 0) append(" • ${state.blockingDuplicateCount} doublon(s)")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    state.hasBlockingErrors -> StatusError
                                    hasNotices -> StatusWarning
                                    else -> StatusSuccess
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    FilledTonalButton(onClick = viewModel::autoFillMissingMatricules) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Auto-matricules")
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.candidates, key = { it.tempId }) { item ->
                        val borderColor = when {
                            item.hasBlockingDuplicates -> StatusError
                            item.isExistingIdentityMatch || item.isIncomplete -> StatusWarning
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        }
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                if (item.hasBlockingDuplicates || item.isExistingIdentityMatch || item.isIncomplete) 1.5.dp else 1.dp,
                                borderColor
                            ),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingCandidate = item }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "${item.lastName.ifBlank { "[Nom ?]" }} ${item.firstName.ifBlank { "[Prénom ?]" }}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${item.role.ifBlank { "Fonction ?" }} • ${item.subjects.ifBlank { "Matière(s) ?" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Mat. : ${item.matricule.ifBlank { "Auto à l'import" }} • Naiss. : ${item.birthDateAndPlace.ifBlank { "Manquante" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Tél. : ${item.parentContact.ifBlank { "Manquant" }} • Sexe : ${item.sex.ifBlank { "Non précisé" }}${if (item.startDate.isNotBlank()) " • Début : ${item.startDate}" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { editingCandidate = item }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Corriger cette ligne")
                                    }
                                    IconButton(onClick = { viewModel.removeCandidate(item.tempId) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Retirer cette ligne", tint = MaterialTheme.colorScheme.error)
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "Sexe :",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    FilterChip(
                                        selected = item.sex == "M",
                                        onClick = {
                                            viewModel.updateCandidate(
                                                item.copy(sex = if (item.sex == "M") "" else "M")
                                            )
                                        },
                                        label = { Text("M (Masculin)") }
                                    )
                                    FilterChip(
                                        selected = item.sex == "F",
                                        onClick = {
                                            viewModel.updateCandidate(
                                                item.copy(sex = if (item.sex == "F") "" else "F")
                                            )
                                        },
                                        label = { Text("F (Féminin)") }
                                    )
                                }

                                if (item.isDuplicateInBatch) {
                                    Text(
                                        text = "Doublon : ce matricule apparaît plusieurs fois dans le fichier",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusError
                                    )
                                } else if (item.isDuplicateInSchool && !item.isExistingIdentityMatch) {
                                    Text(
                                        text = "Doublon : ce matricule existe déjà chez un autre enseignant",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusError
                                    )
                                }

                                if (item.isIncomplete) {
                                    Text(
                                        text = "Carte incomplète (${item.missingFields.joinToString(", ")}) — complétable après import",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusWarning
                                    )
                                }

                                if (item.isExistingIdentityMatch) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Enseignant déjà enregistré (Mat. ${item.existingMatricule.orEmpty()}) :",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = StatusWarning
                                        )
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilterChip(
                                                selected = item.existingAction == ExistingStudentAction.IGNORE,
                                                onClick = { viewModel.setExistingAction(item.tempId, ExistingStudentAction.IGNORE) },
                                                label = { Text("Ignorer") }
                                            )
                                            FilterChip(
                                                selected = item.existingAction == ExistingStudentAction.UPDATE,
                                                onClick = { viewModel.setExistingAction(item.tempId, ExistingStudentAction.UPDATE) },
                                                label = { Text("Mettre à jour") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { viewModel.confirmImport(onSuccess = onNavigateBack) },
                    enabled = !state.isImporting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("confirm_teacher_batch_import_button")
                ) {
                    if (state.isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Valider et importer (${state.candidates.size} ligne(s))")
                    }
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditTeacherCandidateDialog(
    candidate: ImportCandidate,
    onDismiss: () -> Unit,
    onSave: (ImportCandidate) -> Unit
) {
    var lastName by remember { mutableStateOf(candidate.lastName) }
    var firstName by remember { mutableStateOf(candidate.firstName) }
    var sex by remember { mutableStateOf(candidate.sex) }
    var birth by remember { mutableStateOf(candidate.birthDateAndPlace) }
    var role by remember { mutableStateOf(candidate.role) }
    var subjects by remember { mutableStateOf(candidate.subjects) }
    var matricule by remember { mutableStateOf(candidate.matricule) }
    var phone by remember { mutableStateOf(candidate.parentContact) }
    var startDate by remember { mutableStateOf(candidate.startDate) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Corriger l'enseignant", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = lastName, onValueChange = { lastName = it }, label = { Text("Nom") }, singleLine = true)
                OutlinedTextField(value = firstName, onValueChange = { firstName = it }, label = { Text("Prénom") }, singleLine = true)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Sexe (optionnel)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = sex == "M",
                            onClick = { sex = if (sex == "M") "" else "M" },
                            label = { Text("Masculin (M)") }
                        )
                        FilterChip(
                            selected = sex == "F",
                            onClick = { sex = if (sex == "F") "" else "F" },
                            label = { Text("Féminin (F)") }
                        )
                    }
                }
                OutlinedTextField(value = birth, onValueChange = { birth = it }, label = { Text("Date et lieu de naissance") }, singleLine = true)
                OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Fonction") }, singleLine = true)
                OutlinedTextField(value = subjects, onValueChange = { subjects = it }, label = { Text("Matière(s)") }, singleLine = true)
                OutlinedTextField(value = matricule, onValueChange = { matricule = it }, label = { Text("Matricule") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Téléphone") }, singleLine = true)
                OutlinedTextField(value = startDate, onValueChange = { startDate = it }, label = { Text("Date de début (optionnel)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        candidate.copy(
                            lastName = lastName,
                            firstName = firstName,
                            sex = sex,
                            birthDateAndPlace = birth,
                            role = role,
                            subjects = subjects,
                            matricule = matricule,
                            parentContact = phone,
                            startDate = startDate
                        )
                    )
                }
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        }
    )
}
