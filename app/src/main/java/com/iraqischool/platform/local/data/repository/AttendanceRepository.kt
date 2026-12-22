package com.iraqischool.platform.local.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.AttendanceDao
import com.iraqischool.platform.local.data.db.LocalAttendanceRecordEntity
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.StudentDao
import com.iraqischool.platform.local.model.AttendanceRecordModel
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.LocalDateValidator
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

/**
 * Operational repository for Section 4: Attendance & Absence Management.
 * Enforces [LocalAuthorizationGuard] on ALL reads, creates, updates, and deletes,
 * validates cross-entity school/year/grade/section/student consistency,
 * prevents duplicate student attendance on the same day, and records audit logs.
 */
class AttendanceRepository(
  private val schoolDao: LocalSchoolDao,
  private val structureDao: SchoolStructureDao,
  private val studentDao: StudentDao,
  private val attendanceDao: AttendanceDao,
  private val authGuard: LocalAuthorizationGuard = DefaultLocalAuthorizationGuard,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
  private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : AttendanceRepositoryContract {

  fun observeAttendanceRecords(
    schoolId: String,
    actorRole: SchoolRole,
  ): Flow<LocalRepositoryResult<List<AttendanceRecordModel>>> {
    val decision = authGuard.check(actorRole, SchoolModule.ATTENDANCE_ABSENCE, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }

    val lookupsFlow = combine(
      schoolDao.observeAcademicYears(schoolId),
      structureDao.observeGradeLevels(schoolId),
      structureDao.observeSections(schoolId),
      studentDao.observeStudents(schoolId),
    ) { years, grades, sections, students ->
      LookupBundle(years, grades, sections, students)
    }

    return combine(
      attendanceDao.observeAttendanceRecords(schoolId),
      lookupsFlow,
    ) { records, lookups ->
      val yearMap = lookups.years.associateBy { it.id }
      val gradeMap = lookups.grades.associateBy { it.id }
      val sectionMap = lookups.sections.associateBy { it.id }
      val studentMap = lookups.students.associateBy { it.id }

      LocalRepositoryResult.Success(
        records.map { r ->
          val gradeName = gradeMap[r.gradeLevelId]?.nameAr ?: "غير محدد"
          val sectionName = sectionMap[r.sectionId]?.nameAr ?: "غير محدد"
          val student = studentMap[r.studentId]
          AttendanceRecordModel(
            id = r.id,
            schoolId = r.schoolId,
            academicYearId = r.academicYearId,
            academicYearLabel = yearMap[r.academicYearId]?.label ?: "غير محدد",
            gradeLevelId = r.gradeLevelId,
            gradeLevelNameAr = gradeName,
            sectionId = r.sectionId,
            sectionDisplayLabel = "$gradeName — شعبة $sectionName",
            studentId = r.studentId,
            studentCode = student?.studentCode ?: "—",
            studentName = student?.fullName ?: "طالب غير معروف",
            attendanceDateIso = r.attendanceDateIso,
            status = AttendanceStatus.fromWire(r.status),
            note = r.note,
            recordedByRole = r.recordedByRole,
            isDemoData = r.isDemoData,
          )
        }
      )
    }
  }

  suspend fun recordAttendance(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    sectionId: String,
    studentId: String,
    attendanceDateIso: String,
    status: AttendanceStatus,
    note: String = "",
    expectedAcademicYearId: String? = null,
    expectedGradeLevelId: String? = null,
  ): LocalRepositoryResult<String> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)?.let { return it }
    val cleanDate = attendanceDateIso.trim()
    if (!LocalDateValidator.isValidIsoDate(cleanDate)) {
      return LocalRepositoryResult.ValidationError("صيغة التاريخ غير صالحة. استخدم YYYY-MM-DD.")
    }

    val section = structureDao.getSectionById(schoolId, sectionId)
      ?: return LocalRepositoryResult.ValidationError("الشعبة المحددة غير موجودة أو تتبع مدرسة أخرى.")
    if (section.isArchived) {
      return LocalRepositoryResult.ValidationError("لا يمكن تسجيل الحضور في شعبة مؤرشفة.")
    }
    if (expectedAcademicYearId != null && section.academicYearId != expectedAcademicYearId) {
      return LocalRepositoryResult.ValidationError("العام الدراسي غير متوافق مع عام الشعبة المحددة.")
    }
    if (expectedGradeLevelId != null && section.gradeLevelId != expectedGradeLevelId) {
      return LocalRepositoryResult.ValidationError("الصف الدراسي غير متوافق مع صف الشعبة المحددة.")
    }

    val student = studentDao.getStudentById(schoolId, studentId)
      ?: return LocalRepositoryResult.ValidationError("الطالب المحدد غير موجود أو يتبع مدرسة أخرى.")
    if (student.isArchived) {
      return LocalRepositoryResult.ValidationError("لا يمكن تسجيل حضور لطالب مؤرشف.")
    }
    if (student.sectionId != section.id) {
      return LocalRepositoryResult.ValidationError("الطالب لا ينتمي إلى الشعبة المحددة.")
    }
    if (student.gradeLevelId != section.gradeLevelId || student.academicYearId != section.academicYearId) {
      return LocalRepositoryResult.ValidationError("بيانات صف الطالب أو عامه الدراسي غير متوافقة مع الشعبة.")
    }

    val existing = attendanceDao.findByStudentAndDate(schoolId, student.id, cleanDate)
    if (existing != null) {
      return LocalRepositoryResult.ValidationError("تم تسجيل حضور الطالب «${student.fullName}» مسبقاً بتاريخ $cleanDate.")
    }

    val id = "att_${idGenerator()}"
    val now = nowEpochMsProvider()
    return try {
      attendanceDao.insertRecord(
        LocalAttendanceRecordEntity(
          id = id,
          schoolId = schoolId,
          academicYearId = section.academicYearId,
          gradeLevelId = section.gradeLevelId,
          sectionId = section.id,
          studentId = student.id,
          attendanceDateIso = cleanDate,
          status = status.name,
          note = note.trim(),
          recordedByProfileId = actorProfileId,
          recordedByRole = actorRole.name,
          isDemoData = false,
          createdAtEpochMs = now,
          updatedAtEpochMs = now,
        )
      )
      audit(
        schoolId = schoolId,
        actorProfileId = actorProfileId,
        actorRole = actorRole,
        action = "RECORD_ATTENDANCE",
        allowed = true,
        summaryAr = "تسجيل حالة «${status.labelAr}» للطالب ${student.fullName} بتاريخ $cleanDate.",
      )
      LocalRepositoryResult.Success(id)
    } catch (_: SQLiteConstraintException) {
      LocalRepositoryResult.ValidationError("سجل حضور الطالب مسجل مسبقاً لهذا اليوم ($cleanDate).")
    }
  }

  suspend fun updateAttendanceRecord(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    recordId: String,
    newStatus: AttendanceStatus,
    note: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)?.let { return it }
    val existing = attendanceDao.getRecordById(schoolId, recordId)
      ?: return LocalRepositoryResult.NotFound("سجل الحضور غير موجود.")
    attendanceDao.updateRecord(
      existing.copy(
        status = newStatus.name,
        note = note.trim(),
        recordedByProfileId = actorProfileId,
        recordedByRole = actorRole.name,
        updatedAtEpochMs = nowEpochMsProvider(),
      )
    )
    audit(
      schoolId = schoolId,
      actorProfileId = actorProfileId,
      actorRole = actorRole,
      action = "UPDATE_ATTENDANCE",
      allowed = true,
      summaryAr = "تعديل سجل الحضور (${existing.attendanceDateIso}) إلى «${newStatus.labelAr}».",
    )
    return LocalRepositoryResult.Success(Unit)
  }

  suspend fun deleteAttendanceRecord(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    recordId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.DELETE)?.let { return it }
    val existing = attendanceDao.getRecordById(schoolId, recordId)
      ?: return LocalRepositoryResult.NotFound("سجل الحضور غير موجود.")
    attendanceDao.deleteRecord(schoolId, recordId)
    audit(
      schoolId = schoolId,
      actorProfileId = actorProfileId,
      actorRole = actorRole,
      action = "DELETE_ATTENDANCE",
      allowed = true,
      summaryAr = "حذف سجل حضور بتاريخ ${existing.attendanceDateIso} للطالب (${existing.studentId}).",
    )
    return LocalRepositoryResult.Success(Unit)
  }

  private suspend fun denyIfNotAllowed(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
  ): LocalRepositoryResult.Denied? {
    val decision = authGuard.check(actorRole, SchoolModule.ATTENDANCE_ABSENCE, action)
    if (decision is LocalAccessDecision.Denied) {
      audit(schoolId, actorProfileId, actorRole, action.name, false, decision.reasonAr)
      return LocalRepositoryResult.Denied(decision)
    }
    return null
  }

  private suspend fun audit(
    schoolId: String,
    actorProfileId: String,
    actorRole: SchoolRole,
    action: String,
    allowed: Boolean,
    summaryAr: String,
  ) {
    schoolDao.insertAuditLog(
      LocalAuditLogEntity(
        id = "audit_${idGenerator()}",
        schoolId = schoolId,
        actorProfileId = actorProfileId,
        actorRole = actorRole.name,
        module = SchoolModule.ATTENDANCE_ABSENCE.name,
        action = action,
        allowed = allowed,
        summaryAr = summaryAr,
        createdAtEpochMs = nowEpochMsProvider(),
      )
    )
  }

  private data class LookupBundle(
    val years: List<com.iraqischool.platform.local.data.db.LocalAcademicYearEntity>,
    val grades: List<com.iraqischool.platform.local.data.db.LocalGradeLevelEntity>,
    val sections: List<com.iraqischool.platform.local.data.db.LocalSectionEntity>,
    val students: List<com.iraqischool.platform.local.data.db.LocalStudentEntity>,
  )
}
