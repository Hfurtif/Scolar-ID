package com.example.ui.screens.classes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ClassroomEntity
import com.example.data.model.ClassroomSummary
import com.example.data.repository.SchoolRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ClassesUiState(
    val summaries: List<ClassroomSummary> = emptyList(),
    val errorMessage: String? = null
)

class ClassesViewModel(
    private val repository: SchoolRepository,
    private val schoolId: String
) : ViewModel() {

    private val _error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ClassesUiState> = combine(
        repository.observeClassroomSummaries(schoolId),
        _error
    ) { summaries, err ->
        ClassesUiState(summaries = summaries, errorMessage = err)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ClassesUiState()
    )

    fun createClassroom(level: String, name: String) {
        viewModelScope.launch {
            repository.createClassroom(schoolId, level, name)
                .onFailure { _error.value = it.message }
                .onSuccess { _error.value = null }
        }
    }

    fun renameClassroom(classroom: ClassroomEntity, level: String, name: String) {
        viewModelScope.launch {
            repository.renameClassroom(schoolId, classroom, level, name)
                .onFailure { _error.value = it.message }
                .onSuccess { _error.value = null }
        }
    }

    fun deleteClassroom(classroom: ClassroomEntity) {
        viewModelScope.launch {
            repository.deleteClassroom(schoolId, classroom)
                .onFailure { _error.value = it.message }
                .onSuccess { _error.value = null }
        }
    }

    fun clearError() {
        _error.value = null
    }
}
