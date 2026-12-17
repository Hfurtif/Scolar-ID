package com.example.ui.screens.classes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ClassroomEntity
import com.example.data.model.DriveSyncUiState
import com.example.ui.components.DriveSyncStatusBanner
import com.example.ui.components.EmptyStateView
import com.example.ui.screens.onboarding.ClassroomFormDialog
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassesScreen(
    viewModel: ClassesViewModel,
    syncState: DriveSyncUiState,
    onSyncClick: () -> Unit,
    onOpenClassCards: (String) -> Unit,
    onAddStudentToClass: (String) -> Unit,
    onImportClassList: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingClassroom by remember { mutableStateOf<ClassroomEntity?>(null) }
    var deletingClassroom by remember { mutableStateOf<ClassroomEntity?>(null) }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    if (showCreateDialog) {
        ClassroomFormDialog(
            title = "Nouvelle classe",
            initialLevel = "",
            initialName = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { level, name ->
                viewModel.createClassroom(level, name)
                showCreateDialog = false
            }
        )
    }

    if (editingClassroom != null) {
        val target = editingClassroom!!
        ClassroomFormDialog(
            title = "Renommer la classe",
            initialLevel = target.level,
            initialName = target.name,
            onDismiss = { editingClassroom = null },
            onConfirm = { level, name ->
                viewModel.renameClassroom(target, level, name)
                editingClassroom = null
            }
        )
    }

    if (deletingClassroom != null) {
        val target = deletingClassroom!!
        AlertDialog(
            onDismissRequest = { deletingClassroom = null },
            title = { Text("Supprimer ${target.name} ?") },
            text = { Text("Tous les élèves et cartes enregistrés dans cette classe seront définitivement supprimés.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteClassroom(target)
                        deletingClassroom = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Supprimer")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingClassroom = null }) {
                    Text("Annuler")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Classes & Cartes", fontWeight = FontWeight.Bold) }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.testTag("add_classroom_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Créer une classe")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            DriveSyncStatusBanner(
                syncState = syncState,
                onSyncClick = onSyncClick,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            if (state.summaries.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.Class,
                    title = "Aucune classe enregistrée",
                    subtitle = "Ajoutez vos classes (ex. 6ème A, 3ème B, Terminale S1) pour y inscrire les élèves et générer leurs cartes.",
                    actionLabel = "Créer une classe",
                    onActionClick = { showCreateDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.summaries, key = { it.classroom.id }) { summary ->
                    val classroom = summary.classroom
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenClassCards(classroom.id) }
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = classroom.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val sub = buildString {
                                        if (classroom.level.isNotBlank()) append("Niveau : ${classroom.level} • ")
                                        append("${summary.studentCount} élève(s) • ${summary.boysCount} garçon(s) • ${summary.girlsCount} fille(s)")
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (summary.missingPhotosCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = StatusWarningContainer
                                    ) {
                                        Text(
                                            text = "${summary.missingPhotosCount} photo(s) manquante(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StatusWarning,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                IconButton(onClick = { editingClassroom = classroom }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Renommer ${classroom.name}")
                                }
                                IconButton(onClick = { deletingClassroom = classroom }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Supprimer ${classroom.name}",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { onOpenClassCards(classroom.id) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Cartes")
                                }
                                OutlinedButton(
                                    onClick = { onImportClassList(classroom.id) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Importer")
                                }
                                OutlinedButton(
                                    onClick = { onAddStudentToClass(classroom.id) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Élève")
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
