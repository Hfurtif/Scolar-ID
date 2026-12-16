package com.example.data.model

/**
 * Ligne extraite lors de l'import collectif (PDF, Excel .xlsx ou CSV)
 * pour vérification et correction avant enregistrement définitif.
 */
data class ImportCandidate(
    val tempId: String,
    val lastName: String,
    val firstName: String,
    val birthDateAndPlace: String,
    val matricule: String,
    val parentContact: String,
    val isDuplicateInBatch: Boolean = false,
    val isDuplicateInSchool: Boolean = false
) {
    val missingFields: List<String>
        get() = buildList {
            if (lastName.isBlank()) add("Nom")
            if (firstName.isBlank()) add("Prénom")
            if (birthDateAndPlace.isBlank()) add("Naissance")
            if (matricule.isBlank()) add("Matricule")
            if (parentContact.isBlank()) add("Contact parents")
        }

    val hasIssues: Boolean
        get() = missingFields.isNotEmpty() || isDuplicateInBatch || isDuplicateInSchool
}

data class ClassroomSummary(
    val classroom: ClassroomEntity,
    val studentCount: Int,
    val completeCardsCount: Int,
    val missingPhotosCount: Int
)

data class DashboardStats(
    val totalStudents: Int = 0,
    val totalClasses: Int = 0,
    val generatedCardsCount: Int = 0,
    val incompleteCardsCount: Int = 0
)

enum class DriveSyncStatus(val label: String) {
    SYNCED("Synchronisé"),
    PENDING("En attente de synchronisation"),
    SYNCING("Synchronisation avec Drive..."),
    NEEDS_REAUTH("Autorisation Drive requise")
}

data class DriveSyncUiState(
    val status: DriveSyncStatus = DriveSyncStatus.PENDING,
    val isOnline: Boolean = true,
    val pendingUploadsCount: Int = 0,
    val lastSyncedAt: Long = 0L,
    val accountEmail: String = "",
    val errorMessage: String? = null
)

data class GoogleUserSession(
    val schoolId: String,
    val email: String,
    val displayName: String
)
