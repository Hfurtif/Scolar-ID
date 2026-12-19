package com.example.ui.screens.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import com.example.data.drive.DriveConnectionStatus
import com.example.data.model.CardTemplateType
import com.example.data.model.CountryCatalog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.KpiStatCard
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onAddStudentClick: (String?) -> Unit,
    onOpenClassesTab: () -> Unit,
    onOpenTeachersTab: () -> Unit,
    onOpenClassCards: (String) -> Unit,
    onOpenSettingsTab: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profile = state.profile

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Tableau de bord",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // En-tête de l'établissement
            if (profile != null) {
                item {
                    val country = CountryCatalog.findByCode(profile.countryCode)
                    val template = CardTemplateType.fromString(profile.cardTemplate)
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (!profile.logoPath.isNullOrBlank() && File(profile.logoPath).exists()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White,
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    Image(
                                        painter = rememberAsyncImagePainter(File(profile.logoPath)),
                                        contentDescription = "Logo de ${profile.name}",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(6.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${country.flagEmoji} ${country.nameFr} • Année ${profile.academicYear}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    Text(
                                        text = "Modèle : ${template.displayName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bannière d'essai affichée uniquement pendant les 2 derniers jours
            val trial = state.trialStatus
            if (trial != null && trial.showExpiryBanner) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = StatusWarningContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_trial_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = StatusWarning,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Il reste ${trial.remainingDays} jour(s) d'essai",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = StatusWarning
                            )
                        }
                    }
                }
            }

            // Bannière non bloquante proposant Google Drive (ou signalant une erreur Drive)
            if (!state.driveSyncState.isConnected) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_drive_prompt_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Google Drive non connecté (optionnel)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = "Activez la sauvegarde automatique de vos données et PDF dans les Paramètres.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            TextButton(
                                onClick = onOpenSettingsTab,
                                modifier = Modifier.testTag("dashboard_connect_drive_shortcut")
                            ) {
                                Text("Connecter")
                            }
                        }
                    }
                }
            } else if (state.driveSyncState.status == DriveConnectionStatus.ERROR) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StatusErrorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = StatusError,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Synchronisation Google Drive en attente",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = StatusError
                                )
                                Text(
                                    text = state.driveSyncState.errorFrenchExplanation
                                        ?: "Ouvrez les Paramètres pour consulter le détail.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusError,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = onOpenSettingsTab) {
                                Text("Voir", color = StatusError)
                            }
                        }
                    }
                }
            }

            // Grille responsive de 4 KPIs
            item {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isWide = maxWidth >= 600.dp
                    val stats = state.stats
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            KpiStatCard(
                                title = "Élèves enregistrés",
                                value = stats.totalStudents.toString(),
                                icon = Icons.Default.Group,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                subtitle = "${stats.totalBoys} G • ${stats.totalGirls} F",
                                modifier = Modifier.weight(1f)
                            )
                            KpiStatCard(
                                title = "Classes",
                                value = stats.totalClasses.toString(),
                                icon = Icons.Default.Class,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            KpiStatCard(
                                title = "Cartes complètes",
                                value = stats.generatedCardsCount.toString(),
                                icon = Icons.Default.CheckCircle,
                                containerColor = StatusSuccessContainer,
                                contentColor = StatusSuccess,
                                modifier = Modifier.weight(1f)
                            )
                            KpiStatCard(
                                title = "Cartes incomplètes",
                                value = stats.incompleteCardsCount.toString(),
                                icon = Icons.Default.WarningAmber,
                                containerColor = StatusWarningContainer,
                                contentColor = StatusWarning,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            KpiStatCard(
                                title = "Cartes expirées",
                                value = stats.expiredCardsCount.toString(),
                                icon = Icons.Default.ErrorOutline,
                                containerColor = StatusErrorContainer,
                                contentColor = StatusError,
                                subtitle = "${stats.expiredStudentCardsCount} élève(s) • ${stats.expiredTeacherCardsCount} ens.",
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_expired_cards_kpi")
                            )
                            KpiStatCard(
                                title = "Expirent bientôt (< 30 j)",
                                value = stats.expiringSoonCardsCount.toString(),
                                icon = Icons.Default.WarningAmber,
                                containerColor = StatusWarningContainer,
                                contentColor = StatusWarning,
                                subtitle = "${stats.expiringSoonStudentCardsCount} élève(s) • ${stats.expiringSoonTeacherCardsCount} ens.",
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_expiring_soon_cards_kpi")
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                KpiStatCard(
                                    title = "Élèves enregistrés",
                                    value = stats.totalStudents.toString(),
                                    icon = Icons.Default.Group,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    subtitle = "${stats.totalBoys} G • ${stats.totalGirls} F",
                                    modifier = Modifier.weight(1f)
                                )
                                KpiStatCard(
                                    title = "Classes",
                                    value = stats.totalClasses.toString(),
                                    icon = Icons.Default.Class,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                KpiStatCard(
                                    title = "Cartes générées",
                                    value = stats.generatedCardsCount.toString(),
                                    icon = Icons.Default.CheckCircle,
                                    containerColor = StatusSuccessContainer,
                                    contentColor = StatusSuccess,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiStatCard(
                                    title = "Cartes incomplètes",
                                    value = stats.incompleteCardsCount.toString(),
                                    icon = Icons.Default.WarningAmber,
                                    containerColor = StatusWarningContainer,
                                    contentColor = StatusWarning,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                KpiStatCard(
                                    title = "Cartes expirées",
                                    value = stats.expiredCardsCount.toString(),
                                    icon = Icons.Default.ErrorOutline,
                                    containerColor = StatusErrorContainer,
                                    contentColor = StatusError,
                                    subtitle = "${stats.expiredStudentCardsCount} él. • ${stats.expiredTeacherCardsCount} ens.",
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("dashboard_expired_cards_kpi")
                                )
                                KpiStatCard(
                                    title = "Expirent bientôt (< 30 j)",
                                    value = stats.expiringSoonCardsCount.toString(),
                                    icon = Icons.Default.WarningAmber,
                                    containerColor = StatusWarningContainer,
                                    contentColor = StatusWarning,
                                    subtitle = "${stats.expiringSoonStudentCardsCount} él. • ${stats.expiringSoonTeacherCardsCount} ens.",
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("dashboard_expiring_soon_cards_kpi")
                                )
                            }
                        }
                    }
                }
            }

            // Actions rapides
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { onAddStudentClick(state.classSummaries.firstOrNull()?.classroom?.id) },
                        enabled = state.classSummaries.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("dashboard_add_student_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Nouvel élève")
                    }
                    FilledTonalButton(
                        onClick = onOpenClassesTab,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("dashboard_classes_button")
                    ) {
                        Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Cartes par classe")
                    }
                }
            }

            // Résumé Personnel & Enseignants
            item {
                val stats = state.stats
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenTeachersTab() }
                        .testTag("dashboard_teachers_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.School,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Personnel & Enseignants (${stats.totalTeachers})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${stats.completeTeacherCardsCount} carte(s) pro prête(s)" +
                                    if (stats.incompleteTeacherCardsCount > 0) " • ${stats.incompleteTeacherCardsCount} incomplète(s)" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (stats.incompleteTeacherCardsCount > 0) StatusWarning else StatusSuccess
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Ouvrir la section Enseignants",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Résumé par classe
            item {
                Text(
                    text = "Classes de l'établissement",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (state.classSummaries.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Default.Class,
                        title = "Aucune classe configurée",
                        subtitle = "Créez vos classes depuis l'onglet Classes ou les Paramètres pour commencer à enregistrer vos élèves.",
                        actionLabel = "Gérer les classes",
                        onActionClick = onOpenClassesTab
                    )
                }
            } else {
                items(state.classSummaries, key = { it.classroom.id }) { summary ->
                    val progress = if (summary.studentCount == 0) 0f
                    else summary.completeCardsCount.toFloat() / summary.studentCount.toFloat()

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenClassCards(summary.classroom.id) }
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = summary.classroom.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val classSub = buildString {
                                        if (summary.classroom.level.isNotBlank()) {
                                            append("Niveau : ${summary.classroom.level} • ")
                                        }
                                        append("${summary.boysCount} garçon(s) • ${summary.girlsCount} fille(s)")
                                    }
                                    Text(
                                        text = classSub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${summary.studentCount} élève(s)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Voir les cartes",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${summary.completeCardsCount} carte(s) prête(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusSuccess
                                )
                                if (summary.missingPhotosCount > 0) {
                                    Text(
                                        text = "${summary.missingPhotosCount} photo(s) manquante(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusWarning
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
