package com.iraqischool.platform.local.ui

import android.content.Context
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.AnalyticsDataQualityRepository
import com.iraqischool.platform.local.data.repository.AttendanceRepository
import com.iraqischool.platform.local.data.repository.CalendarRepository
import com.iraqischool.platform.local.data.repository.DigitalOfficeRepository
import com.iraqischool.platform.local.data.repository.EducationalToolsRepository
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.GradesExamsRepository
import com.iraqischool.platform.local.data.repository.LocalDashboardRepository
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.repository.RoomLocalTransactionRunner
import com.iraqischool.platform.local.data.repository.SchoolAdminRepository
import com.iraqischool.platform.local.data.repository.SchoolTaskRepository
import com.iraqischool.platform.local.data.repository.StudentAcademicProfileRepository
import com.iraqischool.platform.local.data.repository.StudentManagementRepository
import com.iraqischool.platform.local.data.repository.TeacherManagementRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.local.session.LocalSessionManager
import com.iraqischool.platform.local.session.LocalUiPreferencesManager

/**
 * Dedicated manual Dependency Injection container for the Local-First layer (P2.1+).
 *
 * Strictly isolated from [com.iraqischool.platform.ui.AppContainer]:
 * - Holds NO reference to Firebase, Credential Manager, `DraftDatabase`, or `LocalDraftWiper`.
 */
class LocalAppContainer(context: Context) {
  private val appContext: Context = context.applicationContext

  val localDatabase: LocalSchoolDatabase = LocalSchoolDatabase.getInstance(appContext)

  private val transactionRunner: RoomLocalTransactionRunner = RoomLocalTransactionRunner(localDatabase)

  val seeder: IraqiDemoSchoolSeeder = IraqiDemoSchoolSeeder(localDatabase.localSchoolDao())

  val p22AcademicSeeder: P22AcademicDemoSeeder = P22AcademicDemoSeeder(localDatabase.p22SeedDao())

  val p23RecordsSeeder: P23AcademicRecordsDemoSeeder = P23AcademicRecordsDemoSeeder(localDatabase.p23SeedDao())

  val p24CalendarTasksSeeder: P24CalendarTasksDemoSeeder = P24CalendarTasksDemoSeeder(localDatabase.p24SeedDao())

  val p25DemoSeeder: P25DemoSeeder = P25DemoSeeder(localDatabase.p25SeedDao())

  val p26DemoSeeder: P26DemoSeeder = P26DemoSeeder(localDatabase.p26SeedDao())

  val p32TeacherLinksSeeder: P32TeacherLinksDemoSeeder = P32TeacherLinksDemoSeeder(localDatabase)

  val teacherScopeResolver: TeacherScopeResolver = TeacherScopeResolver(
    schoolDao = localDatabase.localSchoolDao(),
    teacherDao = localDatabase.teacherDao(),
  )

  val sessionManager: LocalSessionManager = LocalSessionManager(appContext)

  val uiPreferencesManager: LocalUiPreferencesManager = LocalUiPreferencesManager(appContext)

  val foundationRepository: LocalSchoolFoundationRepository = LocalSchoolFoundationRepository(
    dao = localDatabase.localSchoolDao(),
    seeder = seeder,
  )

  val schoolAdminRepository: SchoolAdminRepository = SchoolAdminRepository(
    schoolDao = localDatabase.localSchoolDao(),
    structureDao = localDatabase.schoolStructureDao(),
    teacherDao = localDatabase.teacherDao(),
    studentDao = localDatabase.studentDao(),
    teacherScopeResolver = teacherScopeResolver,
  )

  val teacherRepository: TeacherManagementRepository = TeacherManagementRepository(
    schoolDao = localDatabase.localSchoolDao(),
    structureDao = localDatabase.schoolStructureDao(),
    teacherDao = localDatabase.teacherDao(),
  )

  val studentRepository: StudentManagementRepository = StudentManagementRepository(
    schoolDao = localDatabase.localSchoolDao(),
    structureDao = localDatabase.schoolStructureDao(),
    studentDao = localDatabase.studentDao(),
    teacherScopeResolver = teacherScopeResolver,
    enrollmentDao = localDatabase.studentEnrollmentDao(),
    changeLogDao = localDatabase.academicChangeLogDao(),
    transactionRunner = transactionRunner,
  )

  val studentAcademicProfileRepository: StudentAcademicProfileRepository = StudentAcademicProfileRepository(
    schoolDao = localDatabase.localSchoolDao(),
    structureDao = localDatabase.schoolStructureDao(),
    teacherDao = localDatabase.teacherDao(),
    studentDao = localDatabase.studentDao(),
    enrollmentDao = localDatabase.studentEnrollmentDao(),
    attendanceDao = localDatabase.attendanceDao(),
    gradesDao = localDatabase.gradesExamsDao(),
    toolsDao = localDatabase.educationalToolsDao(),
    changeLogDao = localDatabase.academicChangeLogDao(),
    teacherScopeResolver = teacherScopeResolver,
  )

  val attendanceRepository: AttendanceRepository = AttendanceRepository(
    schoolDao = localDatabase.localSchoolDao(),
    structureDao = localDatabase.schoolStructureDao(),
    studentDao = localDatabase.studentDao(),
    attendanceDao = localDatabase.attendanceDao(),
    teacherScopeResolver = teacherScopeResolver,
    transactionRunner = transactionRunner,
  )

  val gradesExamsRepository: GradesExamsRepository = GradesExamsRepository(
    schoolDao = localDatabase.localSchoolDao(),
    structureDao = localDatabase.schoolStructureDao(),
    studentDao = localDatabase.studentDao(),
    gradesDao = localDatabase.gradesExamsDao(),
    teacherScopeResolver = teacherScopeResolver,
    enrollmentDao = localDatabase.studentEnrollmentDao(),
    changeLogDao = localDatabase.academicChangeLogDao(),
    transactionRunner = transactionRunner,
  )

  val calendarRepository: CalendarRepository = CalendarRepository(
    schoolDao = localDatabase.localSchoolDao(),
    structureDao = localDatabase.schoolStructureDao(),
    calendarDao = localDatabase.calendarEventDao(),
    gradesDao = localDatabase.gradesExamsDao(),
    teacherScopeResolver = teacherScopeResolver,
  )

  val schoolTaskRepository: SchoolTaskRepository = SchoolTaskRepository(
    schoolDao = localDatabase.localSchoolDao(),
    taskDao = localDatabase.schoolTaskDao(),
    teacherScopeResolver = teacherScopeResolver,
  )

  val financialRepository: FinancialRepository = FinancialRepository(
    schoolDao = localDatabase.localSchoolDao(),
    studentDao = localDatabase.studentDao(),
    financeDao = localDatabase.financeDao(),
    structureDao = localDatabase.schoolStructureDao(),
  )

  val educationalToolsRepository: EducationalToolsRepository = EducationalToolsRepository(
    schoolDao = localDatabase.localSchoolDao(),
    structureDao = localDatabase.schoolStructureDao(),
    studentDao = localDatabase.studentDao(),
    toolsDao = localDatabase.educationalToolsDao(),
    teacherScopeResolver = teacherScopeResolver,
  )

  val digitalOfficeRepository: DigitalOfficeRepository = DigitalOfficeRepository(
    schoolDao = localDatabase.localSchoolDao(),
    officeDao = localDatabase.digitalOfficeDao(),
  )

  val analyticsDataQualityRepository: AnalyticsDataQualityRepository = AnalyticsDataQualityRepository(
    schoolDao = localDatabase.localSchoolDao(),
    structureDao = localDatabase.schoolStructureDao(),
    teacherDao = localDatabase.teacherDao(),
    studentDao = localDatabase.studentDao(),
    attendanceDao = localDatabase.attendanceDao(),
    gradesDao = localDatabase.gradesExamsDao(),
    calendarDao = localDatabase.calendarEventDao(),
    taskDao = localDatabase.schoolTaskDao(),
    financeDao = localDatabase.financeDao(),
    toolsDao = localDatabase.educationalToolsDao(),
    officeDao = localDatabase.digitalOfficeDao(),
    teacherScopeResolver = teacherScopeResolver,
  )

  val dashboardRepository: LocalDashboardRepository = LocalDashboardRepository(
    schoolDao = localDatabase.localSchoolDao(),
    structureDao = localDatabase.schoolStructureDao(),
    teacherDao = localDatabase.teacherDao(),
    studentDao = localDatabase.studentDao(),
    attendanceDao = localDatabase.attendanceDao(),
    gradesDao = localDatabase.gradesExamsDao(),
    calendarDao = localDatabase.calendarEventDao(),
    taskDao = localDatabase.schoolTaskDao(),
    financeDao = localDatabase.financeDao(),
    toolsDao = localDatabase.educationalToolsDao(),
    officeDao = localDatabase.digitalOfficeDao(),
    teacherScopeResolver = teacherScopeResolver,
  )
}
