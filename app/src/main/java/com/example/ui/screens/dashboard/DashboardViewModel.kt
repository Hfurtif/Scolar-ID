package com.example.ui.screens.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.drive.DriveSyncCoordinator
import com.example.data.drive.DriveSyncStatusInfo
import com.example.data.model.ClassroomSummary
import com.example.data.model.DashboardStats
import com.example.data.model.SchoolProfileEntity
import com.example.data.repository.SchoolRepository
import com.example.security.TrialManager
import com.example.security.TrialStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class DashboardUiState(
    val profile: SchoolProfileEntity? = null,
    val stats: DashboardStats = DashboardStats(),
    val classSummaries: List<ClassroomSummary> = emptyList(),
    val driveSyncState: DriveSyncStatusInfo = DriveSyncStatusInfo(),
    val trialStatus: TrialStatus? = null,
    val isLoading: Boolean = true
)

class DashboardViewModel(
    repository: SchoolRepository,
    schoolId: String,
    driveSyncCoordinator: DriveSyncCoordinator? = null,
    trialManager: TrialManager? = null
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = combine(
        repository.observeSchoolProfile(schoolId),
        repository.observeDashboardStats(schoolId),
        repository.observeClassroomSummaries(schoolId),
        driveSyncCoordinator?.driveSyncState ?: flowOf(DriveSyncStatusInfo()),
        trialManager?.status ?: flowOf<TrialStatus?>(null)
    ) { profile, stats, summaries, driveState, trialStatus ->
        DashboardUiState(
            profile = profile,
            stats = stats,
            classSummaries = summaries,
            driveSyncState = driveState,
            trialStatus = trialStatus,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DashboardUiState()
    )
}
