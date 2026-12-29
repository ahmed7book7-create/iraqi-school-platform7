package com.iraqischool.platform

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.ui.LocalAppContainer
import com.iraqischool.platform.local.ui.LocalFoundationViewModel
import com.iraqischool.platform.local.ui.rememberLocalAppRouterState
import com.iraqischool.platform.local.ui.analytics.AnalyticsDataQualityScreen
import com.iraqischool.platform.local.ui.analytics.AnalyticsDataQualityViewModel
import com.iraqischool.platform.local.ui.analytics.AnalyticsTab
import com.iraqischool.platform.local.ui.attendance.AttendanceScreen
import com.iraqischool.platform.local.ui.attendance.AttendanceViewModel
import com.iraqischool.platform.local.ui.calendar.CalendarTasksScreen
import com.iraqischool.platform.local.ui.calendar.CalendarTasksTab
import com.iraqischool.platform.local.ui.calendar.CalendarTasksViewModel
import com.iraqischool.platform.local.ui.education.EducationalToolTab
import com.iraqischool.platform.local.ui.education.EducationalToolsScreen
import com.iraqischool.platform.local.ui.education.EducationalToolsViewModel
import com.iraqischool.platform.local.ui.finance.FinancialScreen
import com.iraqischool.platform.local.ui.finance.FinancialTab
import com.iraqischool.platform.local.ui.finance.FinancialViewModel
import com.iraqischool.platform.local.ui.grades.GradesExamsScreen
import com.iraqischool.platform.local.ui.grades.GradesExamsViewModel
import com.iraqischool.platform.local.ui.office.DigitalOfficeScreen
import com.iraqischool.platform.local.ui.office.DigitalOfficeTab
import com.iraqischool.platform.local.ui.office.DigitalOfficeViewModel
import com.iraqischool.platform.local.ui.school.SchoolAdminScreen
import com.iraqischool.platform.local.ui.school.SchoolAdminViewModel
import com.iraqischool.platform.local.ui.screens.LocalDemoShellScreen
import com.iraqischool.platform.local.ui.students.StudentAcademicProfileScreen
import com.iraqischool.platform.local.ui.students.StudentAcademicProfileViewModel
import com.iraqischool.platform.local.ui.students.StudentManagementScreen
import com.iraqischool.platform.local.ui.students.StudentManagementViewModel
import com.iraqischool.platform.local.ui.teachers.TeacherManagementScreen
import com.iraqischool.platform.local.ui.teachers.TeacherManagementViewModel
import com.iraqischool.platform.ui.AppContainer
import com.iraqischool.platform.ui.IraqiSchoolAppNav
import com.iraqischool.platform.ui.MainViewModel
import com.iraqischool.platform.ui.theme.IraqiSchoolPlatformTheme

class MainActivity : ComponentActivity() {
  private val localContainer: LocalAppContainer by lazy { LocalAppContainer(applicationContext) }
  private val legacyCloudContainer: AppContainer by lazy { AppContainer(applicationContext) }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val calmMode by localContainer.uiPreferencesManager.calmModeFlow.collectAsStateWithLifecycle(initialValue = false)
      val appScope = rememberCoroutineScope()
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme(calmMode = calmMode) {
          val router = rememberLocalAppRouterState()

          if (router.showLegacyCloudFlow) {
            BackHandler { router.closeLegacyCloudFlow() }
            val mainViewModel: MainViewModel = viewModel(
              factory = MainViewModel.Factory(legacyCloudContainer),
            )
            IraqiSchoolAppNav(viewModel = mainViewModel)
          } else {
            val activeRequest = router.activeModuleRequest
            val activeModule = activeRequest?.module
            when (activeModule) {
              SchoolModule.SCHOOL_MANAGEMENT -> {
                val vm: SchoolAdminViewModel = viewModel(factory = SchoolAdminViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                SchoolAdminScreen(
                  state = state,
                  onBackClick = { router.navigateBack() },
                  viewModel = vm,
                )
              }
              SchoolModule.TEACHER_MANAGEMENT -> {
                val vm: TeacherManagementViewModel = viewModel(factory = TeacherManagementViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                TeacherManagementScreen(
                  state = state,
                  onBackClick = { router.navigateBack() },
                  viewModel = vm,
                )
              }
              SchoolModule.STUDENT_MANAGEMENT -> {
                var selectedProfileStudentId by remember(activeRequest) { mutableStateOf<String?>(null) }
                val profileId = selectedProfileStudentId
                if (profileId != null) {
                  val profileVm: StudentAcademicProfileViewModel = viewModel(
                    key = "student_profile_$profileId",
                    factory = StudentAcademicProfileViewModel.Factory(localContainer, profileId),
                  )
                  val profileState by profileVm.uiState.collectAsStateWithLifecycle()
                  StudentAcademicProfileScreen(
                    state = profileState,
                    onSelectAcademicYear = profileVm::selectAcademicYear,
                    onBackClick = { selectedProfileStudentId = null },
                  )
                } else {
                  val vm: StudentManagementViewModel = viewModel(factory = StudentManagementViewModel.Factory(localContainer))
                  val state by vm.uiState.collectAsStateWithLifecycle()
                  StudentManagementScreen(
                    state = state,
                    onBackClick = { router.navigateBack() },
                    viewModel = vm,
                    onOpenAcademicProfile = { student -> selectedProfileStudentId = student.id },
                  )
                }
              }
              SchoolModule.ATTENDANCE_ABSENCE -> {
                val vm: AttendanceViewModel = viewModel(factory = AttendanceViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                AttendanceScreen(
                  state = state,
                  onBackClick = { router.navigateBack() },
                  viewModel = vm,
                )
              }
              SchoolModule.GRADES_EXAMS -> {
                val vm: GradesExamsViewModel = viewModel(factory = GradesExamsViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                GradesExamsScreen(
                  state = state,
                  onBackClick = { router.navigateBack() },
                  viewModel = vm,
                )
              }
              SchoolModule.CALENDAR_TASKS -> {
                val vm: CalendarTasksViewModel = viewModel(factory = CalendarTasksViewModel.Factory(localContainer))
                LaunchedEffect(activeRequest) {
                  activeRequest.initialTabIndex?.let { idx ->
                    CalendarTasksTab.entries.getOrNull(idx)?.let(vm::selectTab)
                  }
                }
                val state by vm.uiState.collectAsStateWithLifecycle()
                CalendarTasksScreen(
                  state = state,
                  onBackClick = { router.navigateBack() },
                  viewModel = vm,
                )
              }
              SchoolModule.FINANCIAL_MANAGEMENT -> {
                val vm: FinancialViewModel = viewModel(factory = FinancialViewModel.Factory(localContainer))
                LaunchedEffect(activeRequest) {
                  activeRequest.initialTabIndex?.let { idx ->
                    FinancialTab.entries.getOrNull(idx)?.let(vm::selectTab)
                  }
                }
                val state by vm.uiState.collectAsStateWithLifecycle()
                FinancialScreen(
                  state = state,
                  onBackClick = { router.navigateBack() },
                  viewModel = vm,
                )
              }
              SchoolModule.EDUCATIONAL_TOOLS -> {
                val vm: EducationalToolsViewModel = viewModel(factory = EducationalToolsViewModel.Factory(localContainer))
                LaunchedEffect(activeRequest) {
                  activeRequest.initialTabIndex?.let { idx ->
                    EducationalToolTab.entries.getOrNull(idx)?.let(vm::selectTab)
                  }
                }
                val state by vm.uiState.collectAsStateWithLifecycle()
                EducationalToolsScreen(
                  state = state,
                  onBackClick = { router.navigateBack() },
                  viewModel = vm,
                )
              }
              SchoolModule.DIGITAL_OFFICE -> {
                val vm: DigitalOfficeViewModel = viewModel(factory = DigitalOfficeViewModel.Factory(localContainer))
                LaunchedEffect(activeRequest) {
                  activeRequest.initialTabIndex?.let { idx ->
                    DigitalOfficeTab.entries.getOrNull(idx)?.let(vm::selectTab)
                  }
                }
                val state by vm.uiState.collectAsStateWithLifecycle()
                DigitalOfficeScreen(
                  state = state,
                  onBackClick = { router.navigateBack() },
                  viewModel = vm,
                )
              }
              SchoolModule.ANALYTICS_DATA_QUALITY -> {
                val vm: AnalyticsDataQualityViewModel = viewModel(factory = AnalyticsDataQualityViewModel.Factory(localContainer))
                LaunchedEffect(activeRequest) {
                  activeRequest.initialTabIndex?.let { idx ->
                    AnalyticsTab.entries.getOrNull(idx)?.let(vm::selectTab)
                  }
                }
                val state by vm.uiState.collectAsStateWithLifecycle()
                AnalyticsDataQualityScreen(
                  state = state,
                  onBackClick = { router.navigateBack() },
                  viewModel = vm,
                )
              }
              else -> {
                val localViewModel: LocalFoundationViewModel = viewModel(
                  factory = LocalFoundationViewModel.Factory(localContainer),
                )
                val uiState by localViewModel.uiState.collectAsStateWithLifecycle()
                LocalDemoShellScreen(
                  state = uiState,
                  onSelectRole = localViewModel::switchRole,
                  onSelectProfile = localViewModel::switchProfile,
                  onUpdateSchoolProfile = localViewModel::updateSchoolProfile,
                  onAddAcademicYear = localViewModel::addAcademicYear,
                  onUpdateSchoolProfileWithResult = { name, district, onSuccess, onFailure ->
                    localViewModel.updateSchoolProfile(name, district, onSuccess = onSuccess, onFailure = onFailure)
                  },
                  onAddAcademicYearWithResult = { label, start, end, onSuccess, onFailure ->
                    localViewModel.addAcademicYear(label, start, end, onSuccess = onSuccess, onFailure = onFailure)
                  },
                  onOpenModule = { module -> router.openModule(module) },
                  onOpenModuleRequest = { req ->
                    router.openModule(
                      module = req.module,
                      initialTabIndex = req.initialTabIndex,
                      filterEntityId = req.filterEntityId,
                      highlightEntityId = req.highlightEntityId,
                    )
                  },
                  onRetryDashboard = localViewModel::retryDashboard,
                  onTestGuard = localViewModel::testRepositoryGuard,
                  onOpenLegacyCloudFlow = { router.openLegacyCloudFlow() },
                  onDismissBanner = localViewModel::dismissBanner,
                  selectedTabKey = router.activeTab,
                  onSelectTabKey = { router.selectTab(it) },
                  calmMode = calmMode,
                  onToggleCalmMode = { enabled ->
                    appScope.launch { localContainer.uiPreferencesManager.setCalmModeEnabled(enabled) }
                  },
                )
              }
            }
          }
        }
      }
    }
  }
}
