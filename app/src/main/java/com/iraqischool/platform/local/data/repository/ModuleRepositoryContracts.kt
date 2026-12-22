package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.local.model.SchoolModule

/**
 * Base contract implemented by each independent module repository in P2.2–P2.6.
 * Keeping every section behind its own repository contract prevents feature bloat
 * in MainViewModel or a monolithic school repository.
 */
interface LocalModuleRepository {
  val module: SchoolModule
}

/**
 * Extension contracts reserved for the 10 approved sections (implemented in P2.2–P2.6).
 * Deliberately minimal in P2.1 — zero fake CRUD methods or mock data.
 */
interface SchoolManagementRepositoryContract : LocalModuleRepository {
  override val module: SchoolModule get() = SchoolModule.SCHOOL_MANAGEMENT
}

interface StudentManagementRepositoryContract : LocalModuleRepository {
  override val module: SchoolModule get() = SchoolModule.STUDENT_MANAGEMENT
}

interface TeacherManagementRepositoryContract : LocalModuleRepository {
  override val module: SchoolModule get() = SchoolModule.TEACHER_MANAGEMENT
}

interface AttendanceRepositoryContract : LocalModuleRepository {
  override val module: SchoolModule get() = SchoolModule.ATTENDANCE_ABSENCE
}

interface GradesExamsRepositoryContract : LocalModuleRepository {
  override val module: SchoolModule get() = SchoolModule.GRADES_EXAMS
}

interface CalendarTasksRepositoryContract : LocalModuleRepository {
  override val module: SchoolModule get() = SchoolModule.CALENDAR_TASKS
}

interface FinancialManagementRepositoryContract : LocalModuleRepository {
  override val module: SchoolModule get() = SchoolModule.FINANCIAL_MANAGEMENT
}

interface EducationalToolsRepositoryContract : LocalModuleRepository {
  override val module: SchoolModule get() = SchoolModule.EDUCATIONAL_TOOLS
}

interface DigitalOfficeRepositoryContract : LocalModuleRepository {
  override val module: SchoolModule get() = SchoolModule.DIGITAL_OFFICE
}

interface AnalyticsDataQualityRepositoryContract : LocalModuleRepository {
  override val module: SchoolModule get() = SchoolModule.ANALYTICS_DATA_QUALITY
}
