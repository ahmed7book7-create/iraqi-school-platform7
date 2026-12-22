package com.iraqischool.platform.local.model

/**
 * Pure Kotlin domain models for P2.2 (School Administration, Teacher Management, Student Management).
 * Zero Firebase dependencies.
 */
enum class TeacherEmploymentStatus(val labelAr: String) {
  ACTIVE("على رأس العمل"),
  ON_LEAVE("إجازة"),
  TRANSFERRED("منقول");

  companion object {
    fun fromWire(value: String?): TeacherEmploymentStatus =
      entries.firstOrNull { it.name == value } ?: ACTIVE
  }
}

enum class StudentGender(val labelAr: String) {
  MALE("ذكر"),
  FEMALE("أنثى");

  companion object {
    fun fromWire(value: String?): StudentGender =
      entries.firstOrNull { it.name == value } ?: MALE
  }
}

enum class StudentEnrollmentStatus(val labelAr: String) {
  ACTIVE("مستمر"),
  TRANSFERRED("منقول"),
  WITHDRAWN("منسحب"),
  GRADUATED("متخرج");

  companion object {
    fun fromWire(value: String?): StudentEnrollmentStatus =
      entries.firstOrNull { it.name == value } ?: ACTIVE
  }
}

data class GradeLevelModel(
  val id: String,
  val schoolId: String,
  val nameAr: String,
  val stageType: String,
  val sortOrder: Int,
  val isArchived: Boolean,
  val activeSectionCount: Int = 0,
  val activeStudentCount: Int = 0,
)

data class SectionModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val academicYearLabel: String,
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val nameAr: String,
  val capacity: Int,
  val roomLabel: String,
  val isArchived: Boolean,
  val activeStudentCount: Int = 0,
  val assignmentCount: Int = 0,
) {
  val displayLabel: String get() = "$gradeLevelNameAr — شعبة $nameAr"
}

data class SubjectModel(
  val id: String,
  val schoolId: String,
  val nameAr: String,
  val code: String,
  val weeklyHours: Int,
  val isArchived: Boolean,
  val assignmentCount: Int = 0,
)

data class TeacherModel(
  val id: String,
  val schoolId: String,
  val employeeCode: String,
  val fullName: String,
  val specialization: String,
  val phone: String,
  val email: String,
  val hireDateIso: String,
  val employmentStatus: TeacherEmploymentStatus,
  val isArchived: Boolean,
  val isDemoData: Boolean,
  val assignments: List<TeacherAssignmentModel> = emptyList(),
)

data class TeacherAssignmentModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val academicYearLabel: String,
  val teacherId: String,
  val teacherName: String,
  val sectionId: String,
  val sectionDisplayLabel: String,
  val subjectId: String,
  val subjectNameAr: String,
  val weeklyPeriods: Int,
)

data class StudentModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val academicYearLabel: String,
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val sectionId: String,
  val sectionNameAr: String,
  val studentCode: String,
  val fullName: String,
  val gender: StudentGender,
  val dateOfBirthIso: String,
  val guardianName: String,
  val guardianPhone: String,
  val address: String,
  val enrollmentStatus: StudentEnrollmentStatus,
  val notes: String,
  val isArchived: Boolean,
  val isDemoData: Boolean,
) {
  val sectionDisplayLabel: String get() = "$gradeLevelNameAr — شعبة $sectionNameAr"
}

data class SchoolAdminSnapshot(
  val school: LocalSchoolInfo,
  val academicYears: List<LocalAcademicYear>,
  val gradeLevels: List<GradeLevelModel>,
  val sections: List<SectionModel>,
  val subjects: List<SubjectModel>,
  val activeTeacherCount: Int,
  val activeStudentCount: Int,
)
