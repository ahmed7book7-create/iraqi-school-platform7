package com.iraqischool.platform.local.data.seed

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAttendanceRecordEntity
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalExamEntity
import com.iraqischool.platform.local.data.db.LocalSeedMetadataEntity
import com.iraqischool.platform.local.data.db.LocalStudentGradeEntity
import com.iraqischool.platform.local.data.db.P23SeedDao
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.ExamType
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Idempotent P2.3 demo seeder populating synthetic attendance entries and sample exams/grades
 * connected strictly to the P2.2 Iraqi demo school records.
 */
class P23AcademicRecordsDemoSeeder(
  private val seedDao: P23SeedDao,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {
  private val mutex = Mutex()

  suspend fun ensureSeeded(schoolId: String): Boolean = mutex.withLock {
    val yearId = seedDao.findCurrentAcademicYearId(schoolId) ?: return@withLock false
    val now = nowEpochMsProvider()

    val attendance = listOf(
      LocalAttendanceRecordEntity("att_demo_01", schoolId, yearId, "grade_demo_p1", "sec_demo_p1_a", "std_demo_01", "2026-12-20", AttendanceStatus.PRESENT.name, "", IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_02", schoolId, yearId, "grade_demo_p1", "sec_demo_p1_a", "std_demo_02", "2026-12-20", AttendanceStatus.LATE.name, "تأخر 10 دقائق", IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_03", schoolId, yearId, "grade_demo_p1", "sec_demo_p1_b", "std_demo_03", "2026-12-20", AttendanceStatus.ABSENT.name, "غياب دون عذر مسبق", IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_04", schoolId, yearId, "grade_demo_p6", "sec_demo_p6_a", "std_demo_04", "2026-12-20", AttendanceStatus.EXCUSED.name, "إجازة مرضية مصدّقة", IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_05", schoolId, yearId, "grade_demo_i1", "sec_demo_i1_a", "std_demo_05", "2026-12-20", AttendanceStatus.PRESENT.name, "", IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_06", schoolId, yearId, "grade_demo_i1", "sec_demo_i1_a", "std_demo_06", "2026-12-20", AttendanceStatus.PRESENT.name, "", IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_07", schoolId, yearId, "grade_demo_i1", "sec_demo_i1_a", "std_demo_05", "2026-12-21", AttendanceStatus.PRESENT.name, "", IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_08", schoolId, yearId, "grade_demo_i1", "sec_demo_i1_a", "std_demo_06", "2026-12-21", AttendanceStatus.ABSENT.name, "", IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_09", schoolId, yearId, "grade_demo_s4", "sec_demo_s4_a", "std_demo_08", "2026-12-21", AttendanceStatus.PRESENT.name, "", IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
    )

    val exams = listOf(
      LocalExamEntity(
        id = "exam_demo_math_locked",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_math",
        title = "الشهر الأول - الرياضيات",
        examType = ExamType.MONTHLY.name,
        examDateIso = "2026-11-15",
        maxScore = 100.0,
        passingScore = 50.0,
        workflowStatus = GradeWorkflowStatus.APPROVED_LOCKED.name,
        isArchived = false,
        approvedByProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
        approvedByRole = SchoolRole.PRINCIPAL.name,
        approvedAtEpochMs = now,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalExamEntity(
        id = "exam_demo_arab_review",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = "grade_demo_p1",
        sectionId = "sec_demo_p1_a",
        subjectId = "subj_demo_arab",
        title = "نصف السنة - اللغة العربية",
        examType = ExamType.MID_TERM.name,
        examDateIso = "2026-12-10",
        maxScore = 100.0,
        passingScore = 50.0,
        workflowStatus = GradeWorkflowStatus.UNDER_REVIEW.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalExamEntity(
        id = "exam_demo_sci_draft",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = "grade_demo_i1",
        sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_sci",
        title = "اختبار يومي - العلوم",
        examType = ExamType.DAILY_QUIZ.name,
        examDateIso = "2026-12-19",
        maxScore = 20.0,
        passingScore = 10.0,
        workflowStatus = GradeWorkflowStatus.DRAFT.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )

    val grades = listOf(
      LocalStudentGradeEntity("grd_demo_01", schoolId, "exam_demo_math_locked", "std_demo_05", 88.0, "أداء ممتاز", true, IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, now, now),
      LocalStudentGradeEntity("grd_demo_02", schoolId, "exam_demo_math_locked", "std_demo_06", 74.0, "", true, IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, now, now),
      LocalStudentGradeEntity("grd_demo_03", schoolId, "exam_demo_arab_review", "std_demo_01", 91.0, "مشاركة متميزة", false, IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, now, now),
      LocalStudentGradeEntity("grd_demo_04", schoolId, "exam_demo_arab_review", "std_demo_02", 46.0, "يحتاج متابعة إضافية", false, IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, now, now),
      LocalStudentGradeEntity("grd_demo_05", schoolId, "exam_demo_sci_draft", "std_demo_05", 17.5, "", false, IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID, SchoolRole.TEACHER.name, now, now),
    )

    val seedMeta = LocalSeedMetadataEntity(
      seedKey = SEED_KEY_P23_V1,
      schoolId = schoolId,
      seedRevision = 1,
      seededAtEpochMs = now,
    )
    val audit = LocalAuditLogEntity(
      id = "audit_seed_p23_v1",
      schoolId = schoolId,
      actorProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
      actorRole = SchoolRole.PRINCIPAL.name,
      module = "P23_FOUNDATION",
      action = "SEED_ATTENDANCE_AND_GRADES",
      allowed = true,
      summaryAr = "تمت تهيئة سجلات تجريبية لمرة واحدة: 9 سجلات حضور، 3 امتحانات (مسودة/مراجعة/معتمد ومقفل)، و5 درجات.",
      createdAtEpochMs = now,
    )

    seedDao.seedP23RecordsIfAbsent(
      seedMeta = seedMeta,
      attendanceRecords = attendance,
      exams = exams,
      grades = grades,
      auditLog = audit,
    )
  }

  companion object {
    const val SEED_KEY_P23_V1 = "iraqi_demo_p23_records_seed_v1"
  }
}
