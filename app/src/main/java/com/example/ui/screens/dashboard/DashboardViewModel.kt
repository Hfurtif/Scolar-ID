package com.example.ui.screens.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ClassroomSummary
import com.example.data.model.DashboardStats
import com.example.data.model.SchoolProfileEntity
import com.example.data.repository.SchoolRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class DashboardUiState(
    val profile: SchoolProfileEntity? = null,
    val stats: DashboardStats = DashboardStats(),
    val classSummaries: List<ClassroomSummary> = emptyList(),
    val isLoading: Boolean = true
)

class DashboardViewModel(
    repository: SchoolRepository,
    schoolId: String
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = combine(
        repository.observeSchoolProfile(schoolId),
        repository.observeDashboardStats(schoolId),
        repository.observeClassroomSummaries(schoolId)
    ) { profile, stats, summaries ->
        DashboardUiState(
            profile = profile,
            stats = stats,
            classSummaries = summaries,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DashboardUiState()
    )
}
