package com.example.ui.screens.students

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.data.model.ImportCandidate
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchImportScreen(
    viewModel: BatchImportViewModel,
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
        EditCandidateDialog(
            candidate = current,
            onDismiss = { editingCandidate = null },
            onSave = { updated ->
                viewModel.updateCandidate(updated)
                editingCandidate = null
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Importer la liste", fontWeight = FontWeight.Bold)
                        if (state.classroomName.isNotBlank()) {
                            Text(
                                text = "Classe : ${state.classroomName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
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
            // Carte de sélection de fichier (PDF / Excel .xlsx / CSV)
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
                        text = "Colonnes recommandées : Nom ; Prénom ; Date et lieu de naissance ; Matricule ; Contact des parents",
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
                            modifier = Modifier.testTag("pick_import_file_button")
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
                        Text("Extraction des élèves en cours...")
                    }
                }
            } else if (state.candidates.isNotEmpty()) {
                // Bandeau de synthèse + action auto-matricule
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (state.issueCount == 0) StatusSuccessContainer else StatusWarningContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (state.issueCount == 0) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = if (state.issueCount == 0) StatusSuccess else StatusWarning,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (state.issueCount == 0) {
                                    "${state.candidates.size} élève(s) prêt(s)"
                                } else {
                                    "${state.issueCount} ligne(s) à corriger (${state.duplicateCount} doublon(s), ${state.missingCount} incomplet(s))"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.issueCount == 0) StatusSuccess else StatusWarning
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

                // Tableau de vérification éditable
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.candidates, key = { it.tempId }) { item ->
                        val borderColor = when {
                            item.isDuplicateInBatch || item.isDuplicateInSchool -> StatusError
                            item.missingFields.isNotEmpty() -> StatusWarning
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        }
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(if (item.hasIssues) 1.5.dp else 1.dp, borderColor),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingCandidate = item }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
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
                                        text = "Mat. : ${item.matricule.ifBlank { "Manquant" }} • Naiss. : ${item.birthDateAndPlace.ifBlank { "Manquante" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Parents : ${item.parentContact.ifBlank { "Manquant" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.isDuplicateInSchool) {
                                        Text(
                                            text = "Doublon : ce matricule existe déjà dans l'école",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StatusError
                                        )
                                    } else if (item.isDuplicateInBatch) {
                                        Text(
                                            text = "Doublon : ce matricule apparaît plusieurs fois dans le fichier",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StatusError
                                        )
                                    }
                                    if (item.missingFields.isNotEmpty()) {
                                        Text(
                                            text = "Champs manquants : ${item.missingFields.joinToString(", ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StatusWarning
                                        )
                                    }
                                }
                                IconButton(onClick = { editingCandidate = item }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Corriger cette ligne")
                                }
                                IconButton(onClick = { viewModel.removeCandidate(item.tempId) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Retirer cette ligne", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = { viewModel.confirmImport(onNavigateBack) },
                    enabled = !state.isImporting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("confirm_batch_import_button")
                ) {
                    if (state.isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Valider et générer ${state.candidates.size} carte(s)")
                    }
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EditCandidateDialog(
    candidate: ImportCandidate,
    onDismiss: () -> Unit,
    onSave: (ImportCandidate) -> Unit
) {
    var lastName by remember { mutableStateOf(candidate.lastName) }
    var firstName by remember { mutableStateOf(candidate.firstName) }
    var birth by remember { mutableStateOf(candidate.birthDateAndPlace) }
    var matricule by remember { mutableStateOf(candidate.matricule) }
    var contact by remember { mutableStateOf(candidate.parentContact) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Corriger l'élève", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = lastName, onValueChange = { lastName = it }, label = { Text("Nom") }, singleLine = true)
                OutlinedTextField(value = firstName, onValueChange = { firstName = it }, label = { Text("Prénom") }, singleLine = true)
                OutlinedTextField(value = birth, onValueChange = { birth = it }, label = { Text("Date et lieu de naissance") }, singleLine = true)
                OutlinedTextField(value = matricule, onValueChange = { matricule = it }, label = { Text("Matricule") }, singleLine = true)
                OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Contact des parents") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        candidate.copy(
                            lastName = lastName,
                            firstName = firstName,
                            birthDateAndPlace = birth,
                            matricule = matricule,
                            parentContact = contact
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
