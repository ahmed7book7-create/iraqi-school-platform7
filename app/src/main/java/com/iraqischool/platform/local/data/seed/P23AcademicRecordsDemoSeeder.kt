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
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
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
    val today = DemoSeedDates.todayIso(now)
    val yesterday = DemoSeedDates.offset(today, -1)
    val yearWindow = DemoSeedDates.currentIraqiAcademicYear(today)

    val baseAttendance = listOf(
      LocalAttendanceRecordEntity("att_demo_01", schoolId, yearId, "grade_demo_p1", "sec_demo_p1_a", "std_demo_01", yesterday, AttendanceStatus.PRESENT.name, "", IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_02", schoolId, yearId, "grade_demo_p1", "sec_demo_p1_a", "std_demo_02", yesterday, AttendanceStatus.LATE.name, "تأخر 10 دقائق", IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_03", schoolId, yearId, "grade_demo_p1", "sec_demo_p1_b", "std_demo_03", yesterday, AttendanceStatus.ABSENT.name, "غياب دون عذر مسبق", IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_04", schoolId, yearId, "grade_demo_p6", "sec_demo_p6_a", "std_demo_04", yesterday, AttendanceStatus.EXCUSED.name, "إجازة مرضية مصدّقة", IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_05", schoolId, yearId, "grade_demo_i1", "sec_demo_i1_a", "std_demo_05", yesterday, AttendanceStatus.PRESENT.name, "", IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_06", schoolId, yearId, "grade_demo_i1", "sec_demo_i1_a", "std_demo_06", yesterday, AttendanceStatus.PRESENT.name, "", IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_07", schoolId, yearId, "grade_demo_i1", "sec_demo_i1_a", "std_demo_05", today, AttendanceStatus.PRESENT.name, "", IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_08", schoolId, yearId, "grade_demo_i1", "sec_demo_i1_a", "std_demo_06", today, AttendanceStatus.ABSENT.name, "", IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
      LocalAttendanceRecordEntity("att_demo_09", schoolId, yearId, "grade_demo_s4", "sec_demo_s4_a", "std_demo_08", today, AttendanceStatus.PRESENT.name, "", IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID, SchoolRole.TEACHER.name, true, now, now),
    )

    val existingAttendanceKeys = baseAttendance.mapTo(mutableSetOf()) { it.studentId to it.attendanceDateIso }
    val activeRoster = listOf(
      Triple("std_demo_01", "grade_demo_p1", "sec_demo_p1_a"),
      Triple("std_demo_02", "grade_demo_p1", "sec_demo_p1_a"),
      Triple("std_demo_03", "grade_demo_p1", "sec_demo_p1_b"),
      Triple("std_demo_04", "grade_demo_p6", "sec_demo_p6_a"),
      Triple("std_demo_05", "grade_demo_i1", "sec_demo_i1_a"),
      Triple("std_demo_06", "grade_demo_i1", "sec_demo_i1_a"),
      Triple("std_demo_08", "grade_demo_s4", "sec_demo_s4_a"),
      Triple("std_demo_09", "grade_demo_p1", "sec_demo_p1_b"),
      Triple("std_demo_10", "grade_demo_p2", "sec_demo_p2_a"),
      Triple("std_demo_11", "grade_demo_p2", "sec_demo_p2_a"),
      Triple("std_demo_12", "grade_demo_p3", "sec_demo_p3_a"),
      Triple("std_demo_13", "grade_demo_p3", "sec_demo_p3_a"),
      Triple("std_demo_14", "grade_demo_p4", "sec_demo_p4_a"),
      Triple("std_demo_15", "grade_demo_p4", "sec_demo_p4_a"),
      Triple("std_demo_16", "grade_demo_p5", "sec_demo_p5_a"),
      Triple("std_demo_17", "grade_demo_p5", "sec_demo_p5_a"),
    )
    val clampedYesterday = DemoSeedDates.clampIso(yesterday, yearWindow.startDateIso, yearWindow.endDateIso)
    val clampedToday = DemoSeedDates.clampIso(today, yearWindow.startDateIso, yearWindow.endDateIso)
    val historyDates = (2L..9L)
      .map { DemoSeedDates.clampIso(DemoSeedDates.offset(today, -it), yearWindow.startDateIso, yearWindow.endDateIso) }
      .distinct()
      .filter { it != yesterday && it != today }
    val allTargetDates = (historyDates + listOf(clampedYesterday, clampedToday)).distinct()

    val expandedAttendance = mutableListOf<LocalAttendanceRecordEntity>()
    var autoIdx = 10
    allTargetDates.forEachIndexed { dayIdx, dateIso ->
      activeRoster.forEachIndexed { studentIdx, (studentId, gradeId, sectionId) ->
        if ((studentId to dateIso) in existingAttendanceKeys) return@forEachIndexed
        val status = when {
          studentId == "std_demo_03" && dayIdx in setOf(1, 5) -> AttendanceStatus.ABSENT
          studentId == "std_demo_15" && dayIdx in setOf(2, 6, 9) -> AttendanceStatus.ABSENT
          studentId == "std_demo_13" && dayIdx == 4 -> AttendanceStatus.LATE
          studentId == "std_demo_02" && dayIdx == 3 -> AttendanceStatus.LATE
          studentId == "std_demo_04" && dayIdx == 2 -> AttendanceStatus.EXCUSED
          studentId == "std_demo_11" && dayIdx == 7 -> AttendanceStatus.ABSENT
          studentId == "std_demo_16" && dayIdx == 5 -> AttendanceStatus.EXCUSED
          (dayIdx + studentIdx) % 13 == 0 -> AttendanceStatus.LATE
          else -> AttendanceStatus.PRESENT
        }
        val note = when (status) {
          AttendanceStatus.LATE -> "تأخر صباحي تجريبي"
          AttendanceStatus.ABSENT -> "غياب تجريبي للمتابعة"
          AttendanceStatus.EXCUSED -> "إجازة مصدّقة تجريبية"
          AttendanceStatus.PRESENT -> ""
        }
        val isMathTeacherSection = sectionId == "sec_demo_i1_a" || sectionId == "sec_demo_s4_a"
        val recorderProfileId = if (isMathTeacherSection) {
          IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID
        } else {
          IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID
        }
        val recorderRole = if (isMathTeacherSection) {
          SchoolRole.TEACHER.name
        } else {
          SchoolRole.VICE_PRINCIPAL.name
        }
        expandedAttendance += LocalAttendanceRecordEntity(
          id = "att_demo_%03d".format(autoIdx++),
          schoolId = schoolId,
          academicYearId = yearId,
          gradeLevelId = gradeId,
          sectionId = sectionId,
          studentId = studentId,
          attendanceDateIso = dateIso,
          status = status.name,
          note = note,
          recordedByProfileId = recorderProfileId,
          recordedByRole = recorderRole,
          isDemoData = true,
          createdAtEpochMs = now,
          updatedAtEpochMs = now,
        )
        existingAttendanceKeys += (studentId to dateIso)
      }
    }
    val attendance = baseAttendance + expandedAttendance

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
        academicTerm = AcademicTerm.TERM_1.name,
        examDateIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, -28), yearWindow.startDateIso, yearWindow.endDateIso),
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
        academicTerm = AcademicTerm.MID_YEAR.name,
        examDateIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, -10), yearWindow.startDateIso, yearWindow.endDateIso),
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
        academicTerm = AcademicTerm.TERM_1.name,
        examDateIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, -14), yearWindow.startDateIso, yearWindow.endDateIso),
        maxScore = 20.0,
        passingScore = 10.0,
        workflowStatus = GradeWorkflowStatus.DRAFT.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalExamEntity(
        id = "exam_demo_p1b_isl_locked",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = "grade_demo_p1",
        sectionId = "sec_demo_p1_b",
        subjectId = "subj_demo_isl",
        title = "الشهر الأول - التربية الإسلامية",
        examType = ExamType.MONTHLY.name,
        academicTerm = AcademicTerm.TERM_1.name,
        examDateIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, -26), yearWindow.startDateIso, yearWindow.endDateIso),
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
        id = "exam_demo_p2a_math_locked",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = "grade_demo_p2",
        sectionId = "sec_demo_p2_a",
        subjectId = "subj_demo_math",
        title = "الشهر الأول - الرياضيات (الثاني الابتدائي)",
        examType = ExamType.MONTHLY.name,
        academicTerm = AcademicTerm.TERM_1.name,
        examDateIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, -25), yearWindow.startDateIso, yearWindow.endDateIso),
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
        id = "exam_demo_p3a_math_locked",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = "grade_demo_p3",
        sectionId = "sec_demo_p3_a",
        subjectId = "subj_demo_math",
        title = "الشهر الأول - الرياضيات (الثالث الابتدائي)",
        examType = ExamType.MONTHLY.name,
        academicTerm = AcademicTerm.TERM_1.name,
        examDateIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, -24), yearWindow.startDateIso, yearWindow.endDateIso),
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
        id = "exam_demo_p4a_isl_locked",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = "grade_demo_p4",
        sectionId = "sec_demo_p4_a",
        subjectId = "subj_demo_isl",
        title = "الشهر الأول - التربية الإسلامية (الرابع الابتدائي)",
        examType = ExamType.MONTHLY.name,
        academicTerm = AcademicTerm.TERM_1.name,
        examDateIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, -23), yearWindow.startDateIso, yearWindow.endDateIso),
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
        id = "exam_demo_p5a_sci_locked",
        schoolId = schoolId,
        academicYearId = yearId,
        gradeLevelId = "grade_demo_p5",
        sectionId = "sec_demo_p5_a",
        subjectId = "subj_demo_sci",
        title = "الشهر الأول - العلوم العامة (الخامس الابتدائي)",
        examType = ExamType.MONTHLY.name,
        academicTerm = AcademicTerm.TERM_1.name,
        examDateIso = DemoSeedDates.clampIso(DemoSeedDates.offset(today, -22), yearWindow.startDateIso, yearWindow.endDateIso),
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
    )

    val grades = listOf(
      LocalStudentGradeEntity("grd_demo_01", schoolId, "exam_demo_math_locked", "std_demo_05", 88.0, "أداء ممتاز", true, IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID, SchoolRole.TEACHER.name, now, now),
      LocalStudentGradeEntity("grd_demo_02", schoolId, "exam_demo_math_locked", "std_demo_06", 74.0, "", true, IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID, SchoolRole.TEACHER.name, now, now),
      LocalStudentGradeEntity("grd_demo_03", schoolId, "exam_demo_arab_review", "std_demo_01", 91.0, "مشاركة متميزة", false, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
      LocalStudentGradeEntity("grd_demo_04", schoolId, "exam_demo_arab_review", "std_demo_02", 46.0, "يحتاج متابعة إضافية", false, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
      LocalStudentGradeEntity("grd_demo_05", schoolId, "exam_demo_sci_draft", "std_demo_05", 17.5, "", false, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
      LocalStudentGradeEntity("grd_demo_06", schoolId, "exam_demo_p1b_isl_locked", "std_demo_03", 82.0, "إتقان جيد للآداب", true, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
      LocalStudentGradeEntity("grd_demo_07", schoolId, "exam_demo_p1b_isl_locked", "std_demo_09", 64.0, "", true, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
      LocalStudentGradeEntity("grd_demo_08", schoolId, "exam_demo_p2a_math_locked", "std_demo_10", 94.0, "أداء متميز", true, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
      LocalStudentGradeEntity("grd_demo_09", schoolId, "exam_demo_p2a_math_locked", "std_demo_11", 58.0, "تحسن مستمر", true, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
      LocalStudentGradeEntity("grd_demo_10", schoolId, "exam_demo_p3a_math_locked", "std_demo_12", 79.0, "", true, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
      LocalStudentGradeEntity("grd_demo_11", schoolId, "exam_demo_p3a_math_locked", "std_demo_13", 42.0, "يحتاج خطة تقوية في العمليات الحسابية", true, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
      LocalStudentGradeEntity("grd_demo_12", schoolId, "exam_demo_p4a_isl_locked", "std_demo_14", 90.0, "حفظ وفهم ممتاز", true, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
      LocalStudentGradeEntity("grd_demo_13", schoolId, "exam_demo_p4a_isl_locked", "std_demo_15", 48.0, "دون درجة النجاح؛ يحتاج متابعة", true, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
      LocalStudentGradeEntity("grd_demo_14", schoolId, "exam_demo_p5a_sci_locked", "std_demo_16", 86.0, "مشاركة علمية مميزة", true, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
      LocalStudentGradeEntity("grd_demo_15", schoolId, "exam_demo_p5a_sci_locked", "std_demo_17", 71.0, "", true, IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, SchoolRole.VICE_PRINCIPAL.name, now, now),
    )

    val seedMeta = LocalSeedMetadataEntity(
      seedKey = SEED_KEY_P23_V1,
      schoolId = schoolId,
      seedRevision = SEED_REVISION,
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
      summaryAr = "تمت تهيئة سجلات تجريبية لمرة واحدة: ${attendance.size} سجل حضور، ${exams.size} امتحانات (6 معتمد ومقفل، 1 قيد المراجعة، 1 مسودة)، و${grades.size} درجة.",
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
    const val SEED_REVISION = 3
  }
}
