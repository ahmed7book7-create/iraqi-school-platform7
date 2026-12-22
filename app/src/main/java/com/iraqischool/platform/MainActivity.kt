package com.iraqischool.platform

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.ui.LocalAppContainer
import com.iraqischool.platform.local.ui.LocalFoundationViewModel
import com.iraqischool.platform.local.ui.analytics.AnalyticsDataQualityScreen
import com.iraqischool.platform.local.ui.analytics.AnalyticsDataQualityViewModel
import com.iraqischool.platform.local.ui.attendance.AttendanceScreen
import com.iraqischool.platform.local.ui.attendance.AttendanceViewModel
import com.iraqischool.platform.local.ui.calendar.CalendarTasksScreen
import com.iraqischool.platform.local.ui.calendar.CalendarTasksViewModel
import com.iraqischool.platform.local.ui.education.EducationalToolsScreen
import com.iraqischool.platform.local.ui.education.EducationalToolsViewModel
import com.iraqischool.platform.local.ui.finance.FinancialScreen
import com.iraqischool.platform.local.ui.finance.FinancialViewModel
import com.iraqischool.platform.local.ui.grades.GradesExamsScreen
import com.iraqischool.platform.local.ui.grades.GradesExamsViewModel
import com.iraqischool.platform.local.ui.office.DigitalOfficeScreen
import com.iraqischool.platform.local.ui.office.DigitalOfficeViewModel
import com.iraqischool.platform.local.ui.school.SchoolAdminScreen
import com.iraqischool.platform.local.ui.school.SchoolAdminViewModel
import com.iraqischool.platform.local.ui.screens.LocalDemoShellScreen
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
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        IraqiSchoolPlatformTheme {
          var showLegacyCloudFlow by rememberSaveable { mutableStateOf(false) }
          var activeModuleName by rememberSaveable { mutableStateOf<String?>(null) }

          if (showLegacyCloudFlow) {
            BackHandler { showLegacyCloudFlow = false }
            val mainViewModel: MainViewModel = viewModel(
              factory = MainViewModel.Factory(legacyCloudContainer),
            )
            IraqiSchoolAppNav(viewModel = mainViewModel)
          } else {
            val activeModule = activeModuleName?.let { name ->
              SchoolModule.entries.firstOrNull { it.name == name }
            }
            when (activeModule) {
              SchoolModule.SCHOOL_MANAGEMENT -> {
                val vm: SchoolAdminViewModel = viewModel(factory = SchoolAdminViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                SchoolAdminScreen(
                  state = state,
                  onBackClick = { activeModuleName = null },
                  viewModel = vm,
                )
              }
              SchoolModule.TEACHER_MANAGEMENT -> {
                val vm: TeacherManagementViewModel = viewModel(factory = TeacherManagementViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                TeacherManagementScreen(
                  state = state,
                  onBackClick = { activeModuleName = null },
                  viewModel = vm,
                )
              }
              SchoolModule.STUDENT_MANAGEMENT -> {
                val vm: StudentManagementViewModel = viewModel(factory = StudentManagementViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                StudentManagementScreen(
                  state = state,
                  onBackClick = { activeModuleName = null },
                  viewModel = vm,
                )
              }
              SchoolModule.ATTENDANCE_ABSENCE -> {
                val vm: AttendanceViewModel = viewModel(factory = AttendanceViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                AttendanceScreen(
                  state = state,
                  onBackClick = { activeModuleName = null },
                  viewModel = vm,
                )
              }
              SchoolModule.GRADES_EXAMS -> {
                val vm: GradesExamsViewModel = viewModel(factory = GradesExamsViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                GradesExamsScreen(
                  state = state,
                  onBackClick = { activeModuleName = null },
                  viewModel = vm,
                )
              }
              SchoolModule.CALENDAR_TASKS -> {
                val vm: CalendarTasksViewModel = viewModel(factory = CalendarTasksViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                CalendarTasksScreen(
                  state = state,
                  onBackClick = { activeModuleName = null },
                  viewModel = vm,
                )
              }
              SchoolModule.FINANCIAL_MANAGEMENT -> {
                val vm: FinancialViewModel = viewModel(factory = FinancialViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                FinancialScreen(
                  state = state,
                  onBackClick = { activeModuleName = null },
                  viewModel = vm,
                )
              }
              SchoolModule.EDUCATIONAL_TOOLS -> {
                val vm: EducationalToolsViewModel = viewModel(factory = EducationalToolsViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                EducationalToolsScreen(
                  state = state,
                  onBackClick = { activeModuleName = null },
                  viewModel = vm,
                )
              }
              SchoolModule.DIGITAL_OFFICE -> {
                val vm: DigitalOfficeViewModel = viewModel(factory = DigitalOfficeViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                DigitalOfficeScreen(
                  state = state,
                  onBackClick = { activeModuleName = null },
                  viewModel = vm,
                )
              }
              SchoolModule.ANALYTICS_DATA_QUALITY -> {
                val vm: AnalyticsDataQualityViewModel = viewModel(factory = AnalyticsDataQualityViewModel.Factory(localContainer))
                val state by vm.uiState.collectAsStateWithLifecycle()
                AnalyticsDataQualityScreen(
                  state = state,
                  onBackClick = { activeModuleName = null },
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
                  onUpdateSchoolProfile = localViewModel::updateSchoolProfile,
                  onAddAcademicYear = localViewModel::addAcademicYear,
                  onOpenModule = { module ->
                    if (module.isImplementedInP21) activeModuleName = module.name
                  },
                  onTestGuard = localViewModel::testRepositoryGuard,
                  onOpenLegacyCloudFlow = { showLegacyCloudFlow = true },
                  onDismissBanner = localViewModel::dismissBanner,
                )
              }
            }
          }
        }
      }
    }
  }
}
