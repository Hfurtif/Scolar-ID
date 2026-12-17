package com.example.ui.navigation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Class
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.model.DriveSyncUiState
import com.example.data.model.SyncConflictResolution
import com.example.data.remote.DriveAuthorizationOutcome
import com.example.di.AppContainer
import com.example.ui.components.DriveSyncConflictDialog
import com.example.ui.screens.auth.AuthScreen
import com.example.ui.screens.auth.AuthViewModel
import com.example.ui.screens.cards.ClassCardsScreen
import com.example.ui.screens.cards.ClassCardsViewModel
import com.example.ui.screens.classes.ClassesScreen
import com.example.ui.screens.classes.ClassesViewModel
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.dashboard.DashboardViewModel
import com.example.ui.screens.onboarding.SchoolSetupScreen
import com.example.ui.screens.onboarding.SchoolSetupViewModel
import com.example.ui.screens.students.BatchImportScreen
import com.example.ui.screens.students.BatchImportViewModel
import com.example.ui.screens.students.StudentFormScreen
import com.example.ui.screens.students.StudentFormViewModel
import com.example.ui.screens.teachers.TeacherBatchImportScreen
import com.example.ui.screens.teachers.TeacherBatchImportViewModel
import com.example.ui.screens.teachers.TeacherFormScreen
import com.example.ui.screens.teachers.TeacherFormViewModel
import com.example.ui.screens.teachers.TeachersScreen
import com.example.ui.screens.teachers.TeachersViewModel
import kotlinx.coroutines.launch

object AppRoutes {
    const val DASHBOARD = "dashboard"
    const val CLASSES = "classes"
    const val TEACHERS = "teachers"
    const val SETTINGS = "settings"
    const val CLASS_CARDS = "class_cards/{classroomId}"
    const val STUDENT_FORM = "student_form?classroomId={classroomId}&studentId={studentId}"
    const val BATCH_IMPORT = "batch_import/{classroomId}"
    const val TEACHER_FORM = "teacher_form?teacherId={teacherId}"
    const val TEACHER_BATCH_IMPORT = "teacher_batch_import"

    fun classCards(classroomId: String): String = "class_cards/${Uri.encode(classroomId)}"
    fun studentForm(classroomId: String? = null, studentId: String? = null): String {
        val c = Uri.encode(classroomId.orEmpty())
        val s = Uri.encode(studentId.orEmpty())
        return "student_form?classroomId=$c&studentId=$s"
    }
    fun batchImport(classroomId: String): String = "batch_import/${Uri.encode(classroomId)}"
    fun teacherForm(teacherId: String? = null): String =
        "teacher_form?teacherId=${Uri.encode(teacherId.orEmpty())}"
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val topLevelDestinations = listOf(
    TopLevelDestination(AppRoutes.DASHBOARD, "Accueil", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    TopLevelDestination(AppRoutes.CLASSES, "Classes", Icons.Filled.Class, Icons.Outlined.Class),
    TopLevelDestination(AppRoutes.TEACHERS, "Enseignants", Icons.Filled.Badge, Icons.Outlined.Badge),
    TopLevelDestination(AppRoutes.SETTINGS, "Paramètres", Icons.Filled.Settings, Icons.Outlined.Settings)
)

private const val LOADING_SENTINEL = "__SCOLARID_LOADING__"

@Composable
fun ScolarIdRoot(container: AppContainer) {
    val activeSchoolId by container.repository.activeSchoolId
        .collectAsStateWithLifecycle(initialValue = LOADING_SENTINEL)

    when (val schoolId = activeSchoolId) {
        LOADING_SENTINEL -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        null -> {
            val authVm: AuthViewModel = viewModel(
                key = "auth_vm",
                factory = viewModelFactory {
                    initializer { AuthViewModel(container.repository, container.googleAuthHelper) }
                }
            )
            AuthScreen(viewModel = authVm)
        }
        else -> {
            key(schoolId) {
                SchoolSessionHost(container = container, schoolId = schoolId)
            }
        }
    }
}

@Composable
private fun SchoolSessionHost(
    container: AppContainer,
    schoolId: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val syncState by container.repository.syncState.collectAsStateWithLifecycle()
    val profile by container.repository.observeSchoolProfile(schoolId)
        .collectAsStateWithLifecycle(initialValue = null)

    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        container.googleAuthHelper.parseAuthorizationResultFromIntent(result.data)
            .onSuccess { token ->
                scope.launch {
                    container.repository.syncWithDriveNow(schoolId, explicitAccessToken = token)
                }
            }
    }

    var showConflictDialog by remember(syncState.conflict) {
        mutableStateOf(syncState.conflict != null)
    }

    val onSyncClick: () -> Unit = remember(schoolId, context, syncState.conflict) {
        {
            if (syncState.conflict != null) {
                showConflictDialog = true
            } else {
                scope.launch {
                    when (val outcome = container.googleAuthHelper.requestDriveAccess(context)) {
                        is DriveAuthorizationOutcome.Authorized -> {
                            container.repository.syncWithDriveNow(
                                schoolId = schoolId,
                                explicitAccessToken = outcome.accessToken
                            )
                        }
                        is DriveAuthorizationOutcome.NeedsResolution -> {
                            driveConsentLauncher.launch(
                                IntentSenderRequest.Builder(outcome.pendingIntent.intentSender).build()
                            )
                        }
                        is DriveAuthorizationOutcome.Error -> {
                            container.repository.syncWithDriveNow(schoolId)
                        }
                    }
                }
            }
        }
    }

    if (showConflictDialog && syncState.conflict != null) {
        DriveSyncConflictDialog(
            conflict = syncState.conflict!!,
            onKeepLocalOverwriteDrive = {
                showConflictDialog = false
                scope.launch {
                    container.repository.resolveDriveConflict(
                        schoolId = schoolId,
                        resolution = SyncConflictResolution.KEEP_LOCAL_OVERWRITE_DRIVE
                    )
                }
            },
            onLoadDriveOverwriteLocal = {
                showConflictDialog = false
                scope.launch {
                    container.repository.resolveDriveConflict(
                        schoolId = schoolId,
                        resolution = SyncConflictResolution.LOAD_DRIVE_OVERWRITE_LOCAL
                    )
                }
            },
            onDismiss = { showConflictDialog = false }
        )
    }

    // Lancer une synchronisation au démarrage de session (silencieuse si hors ligne)
    LaunchedEffect(schoolId) {
        container.driveSyncManager.triggerBackgroundSync(schoolId)
    }

    if (profile == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (!profile!!.isSetupComplete) {
        val setupVm: SchoolSetupViewModel = viewModel(
            key = "onboarding_$schoolId",
            factory = viewModelFactory {
                initializer {
                    SchoolSetupViewModel(container.repository, container.cardRenderer, schoolId)
                }
            }
        )
        SchoolSetupScreen(
            viewModel = setupVm,
            syncState = syncState,
            onSyncClick = onSyncClick,
            isSettingsMode = false
        )
        return
    }

    AuthenticatedMainShell(
        container = container,
        schoolId = schoolId,
        syncState = syncState,
        onSyncClick = onSyncClick
    )
}

@Composable
private fun AuthenticatedMainShell(
    container: AppContainer,
    schoolId: String,
    syncState: DriveSyncUiState,
    onSyncClick: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isTopLevelRoute = topLevelDestinations.any { dest ->
        currentDestination?.hierarchy?.any { it.route == dest.route } == true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavigationRail && isTopLevelRoute) {
                    NavigationBar {
                        topLevelDestinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail && isTopLevelRoute) {
                    NavigationRail {
                        topLevelDestinations.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppRoutes.DASHBOARD,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(AppRoutes.DASHBOARD) {
                        val vm: DashboardViewModel = viewModel(
                            key = "dashboard_$schoolId",
                            factory = viewModelFactory {
                                initializer { DashboardViewModel(container.repository, schoolId) }
                            }
                        )
                        DashboardScreen(
                            viewModel = vm,
                            syncState = syncState,
                            onSyncClick = onSyncClick,
                            onAddStudentClick = { classId ->
                                navController.navigate(AppRoutes.studentForm(classroomId = classId))
                            },
                            onOpenClassesTab = {
                                navController.navigate(AppRoutes.CLASSES) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenTeachersTab = {
                                navController.navigate(AppRoutes.TEACHERS) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenClassCards = { classId ->
                                navController.navigate(AppRoutes.classCards(classId))
                            }
                        )
                    }

                    composable(AppRoutes.CLASSES) {
                        val vm: ClassesViewModel = viewModel(
                            key = "classes_$schoolId",
                            factory = viewModelFactory {
                                initializer { ClassesViewModel(container.repository, schoolId) }
                            }
                        )
                        ClassesScreen(
                            viewModel = vm,
                            syncState = syncState,
                            onSyncClick = onSyncClick,
                            onOpenClassCards = { classId ->
                                navController.navigate(AppRoutes.classCards(classId))
                            },
                            onAddStudentToClass = { classId ->
                                navController.navigate(AppRoutes.studentForm(classroomId = classId))
                            },
                            onImportClassList = { classId ->
                                navController.navigate(AppRoutes.batchImport(classId))
                            }
                        )
                    }

                    composable(AppRoutes.SETTINGS) {
                        val vm: SchoolSetupViewModel = viewModel(
                            key = "settings_$schoolId",
                            factory = viewModelFactory {
                                initializer {
                                    SchoolSetupViewModel(container.repository, container.cardRenderer, schoolId)
                                }
                            }
                        )
                        SchoolSetupScreen(
                            viewModel = vm,
                            syncState = syncState,
                            onSyncClick = onSyncClick,
                            isSettingsMode = true
                        )
                    }

                    composable(
                        route = AppRoutes.CLASS_CARDS,
                        arguments = listOf(navArgument("classroomId") { type = NavType.StringType })
                    ) { entry ->
                        val classroomId = entry.arguments?.getString("classroomId").orEmpty()
                        val vm: ClassCardsViewModel = viewModel(
                            key = "class_cards_${schoolId}_$classroomId",
                            factory = viewModelFactory {
                                initializer {
                                    ClassCardsViewModel(
                                        repository = container.repository,
                                        cardRenderer = container.cardRenderer,
                                        cardExportManager = container.cardExportManager,
                                        parser = container.studentImportParser,
                                        schoolId = schoolId,
                                        classroomId = classroomId
                                    )
                                }
                            }
                        )
                        ClassCardsScreen(
                            viewModel = vm,
                            onNavigateBack = { navController.popBackStack() },
                            onAddStudentClick = {
                                navController.navigate(AppRoutes.studentForm(classroomId = classroomId))
                            },
                            onEditStudentClick = { studentId ->
                                navController.navigate(
                                    AppRoutes.studentForm(classroomId = classroomId, studentId = studentId)
                                )
                            },
                            onImportListClick = {
                                navController.navigate(AppRoutes.batchImport(classroomId))
                            }
                        )
                    }

                    composable(
                        route = AppRoutes.STUDENT_FORM,
                        arguments = listOf(
                            navArgument("classroomId") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                            navArgument("studentId") {
                                type = NavType.StringType
                                defaultValue = ""
                            }
                        )
                    ) { entry ->
                        val classArg = entry.arguments?.getString("classroomId")?.takeIf { it.isNotBlank() }
                        val studentArg = entry.arguments?.getString("studentId")?.takeIf { it.isNotBlank() }
                        val vm: StudentFormViewModel = viewModel(
                            key = "student_form_${schoolId}_${classArg}_${studentArg}",
                            factory = viewModelFactory {
                                initializer {
                                    StudentFormViewModel(
                                        repository = container.repository,
                                        cardRenderer = container.cardRenderer,
                                        cardExportManager = container.cardExportManager,
                                        schoolId = schoolId,
                                        initialClassroomId = classArg,
                                        editingStudentId = studentArg
                                    )
                                }
                            }
                        )
                        StudentFormScreen(
                            viewModel = vm,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = AppRoutes.BATCH_IMPORT,
                        arguments = listOf(navArgument("classroomId") { type = NavType.StringType })
                    ) { entry ->
                        val classroomId = entry.arguments?.getString("classroomId").orEmpty()
                        val vm: BatchImportViewModel = viewModel(
                            key = "batch_import_${schoolId}_$classroomId",
                            factory = viewModelFactory {
                                initializer {
                                    BatchImportViewModel(
                                        repository = container.repository,
                                        parser = container.studentImportParser,
                                        schoolId = schoolId,
                                        classroomId = classroomId
                                    )
                                }
                            }
                        )
                        BatchImportScreen(
                            viewModel = vm,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    composable(AppRoutes.TEACHERS) {
                        val vm: TeachersViewModel = viewModel(
                            key = "teachers_$schoolId",
                            factory = viewModelFactory {
                                initializer {
                                    TeachersViewModel(
                                        repository = container.repository,
                                        cardRenderer = container.cardRenderer,
                                        cardExportManager = container.cardExportManager,
                                        parser = container.studentImportParser,
                                        schoolId = schoolId
                                    )
                                }
                            }
                        )
                        TeachersScreen(
                            viewModel = vm,
                            syncState = syncState,
                            onSyncClick = onSyncClick,
                            onAddTeacherClick = {
                                navController.navigate(AppRoutes.teacherForm())
                            },
                            onEditTeacherClick = { teacherId ->
                                navController.navigate(AppRoutes.teacherForm(teacherId))
                            },
                            onImportListClick = {
                                navController.navigate(AppRoutes.TEACHER_BATCH_IMPORT)
                            }
                        )
                    }

                    composable(
                        route = AppRoutes.TEACHER_FORM,
                        arguments = listOf(
                            navArgument("teacherId") {
                                type = NavType.StringType
                                defaultValue = ""
                            }
                        )
                    ) { entry ->
                        val teacherArg = entry.arguments?.getString("teacherId")?.takeIf { it.isNotBlank() }
                        val vm: TeacherFormViewModel = viewModel(
                            key = "teacher_form_${schoolId}_${teacherArg}",
                            factory = viewModelFactory {
                                initializer {
                                    TeacherFormViewModel(
                                        repository = container.repository,
                                        cardRenderer = container.cardRenderer,
                                        cardExportManager = container.cardExportManager,
                                        schoolId = schoolId,
                                        editingTeacherId = teacherArg
                                    )
                                }
                            }
                        )
                        TeacherFormScreen(
                            viewModel = vm,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    composable(AppRoutes.TEACHER_BATCH_IMPORT) {
                        val vm: TeacherBatchImportViewModel = viewModel(
                            key = "teacher_batch_import_$schoolId",
                            factory = viewModelFactory {
                                initializer {
                                    TeacherBatchImportViewModel(
                                        repository = container.repository,
                                        parser = container.studentImportParser,
                                        schoolId = schoolId
                                    )
                                }
                            }
                        )
                        TeacherBatchImportScreen(
                            viewModel = vm,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
