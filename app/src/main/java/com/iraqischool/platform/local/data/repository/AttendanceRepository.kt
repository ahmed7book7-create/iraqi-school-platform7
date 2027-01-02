package com.iraqischool.platform.local.data.repository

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
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.security.TeacherScopeResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

data class BulkAttendanceEntry(
  val studentId: String,
  val status: AttendanceStatus,
  val note: String = "",
)

data class BulkAttendanceResult(
  val insertedCount: Int,
  val skippedExistingCount: Int,
)

/**
 * Operational repository for Section 4: Attendance & Absence Management.
 * Enforces [LocalAuthorizationGuard] AND fail-closed [TeacherScopeResolver] isolation on ALL reads,
 * creates, updates, and deletes, validates cross-entity school/year/grade/section/student consistency,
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
  private val teacherScopeResolver: TeacherScopeResolver? = null,
  private val transactionRunner: LocalTransactionRunner = DirectLocalTransactionRunner,
) : AttendanceRepositoryContract {

  fun observeAttendanceRecords(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String? = null,
  ): Flow<LocalRepositoryResult<List<AttendanceRecordModel>>> {
    val decision = authGuard.check(actorRole, SchoolModule.ATTENDANCE_ABSENCE, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }

    val scopeFlow = TeacherScopeResolver.observeOrFailClosed(
      resolver = teacherScopeResolver,
      schoolId = schoolId,
      actorRole = actorRole,
      actorProfileId = actorProfileId,
    )

    val lookupsFlow = combine(
      schoolDao.observeAcademicYears(schoolId),
      structureDao.observeGradeLevels(schoolId),
      structureDao.observeSections(schoolId),
      studentDao.observeStudents(schoolId),
    ) { years, grades, sections, students ->
      LookupBundle(years, grades, sections, students)
    }

    return combine(
      scopeFlow,
      attendanceDao.observeAttendanceRecords(schoolId),
      lookupsFlow,
    ) { scope, records, lookups ->
      if (scope is TeacherScope.EmptyBlockedScope) {
        return@combine LocalRepositoryResult.Denied(
          TeacherScopeResolver.toDenied(SchoolModule.ATTENDANCE_ABSENCE, ModuleAction.VIEW, scope),
        )
      }

      val scopedRecords = if (scope is TeacherScope.Scoped) {
        records.filter { scope.allowsSection(it.sectionId, it.academicYearId) }
      } else {
        records
      }
      val scopedStudents = if (scope is TeacherScope.Scoped) {
        lookups.students.filter { scope.allowsSection(it.sectionId, it.academicYearId) }
      } else {
        lookups.students
      }

      val yearMap = lookups.years.associateBy { it.id }
      val gradeMap = lookups.grades.associateBy { it.id }
      val sectionMap = lookups.sections.associateBy { it.id }
      val studentMap = scopedStudents.associateBy { it.id }

      LocalRepositoryResult.Success(
        scopedRecords.map { r ->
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
    val scope = resolveWriteScopeOrDeny(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)
    if (scope is LocalRepositoryResult.Denied) return scope
    val teacherScope = (scope as? LocalRepositoryResult.Success)?.data

    val cleanDate = attendanceDateIso.trim()
    if (!LocalDateValidator.isValidIsoDate(cleanDate)) {
      return LocalRepositoryResult.ValidationError("صيغة التاريخ غير صالحة. استخدم YYYY-MM-DD.")
    }

    return runSafeDbWrite(
      operation = "recordAttendance",
      onConstraint = {
        LocalRepositoryResult.ValidationError("سجل حضور الطالب مسجل مسبقاً لهذا اليوم ($cleanDate).")
      },
    ) {
      val section = structureDao.getSectionById(schoolId, sectionId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("الشعبة المحددة غير موجودة أو تتبع مدرسة أخرى.")
      if (teacherScope != null && !teacherScope.allowsSection(section.id, section.academicYearId)) {
        val denied = TeacherScopeResolver.toOutOfScopeDenied(
          SchoolModule.ATTENDANCE_ABSENCE,
          ModuleAction.CREATE,
          "لا يُسمح بتسجيل الحضور لشعبة خارج نطاق إسناد المعلم أو لعام دراسي غير حالي.",
        )
        audit(schoolId, actorProfileId, actorRole, "RECORD_ATTENDANCE", false, denied.reasonAr)
        return@runSafeDbWrite LocalRepositoryResult.Denied(denied)
      }
      if (section.isArchived) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن تسجيل الحضور في شعبة مؤرشفة.")
      }
      if (expectedAcademicYearId != null && section.academicYearId != expectedAcademicYearId) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("العام الدراسي غير متوافق مع عام الشعبة المحددة.")
      }
      if (expectedGradeLevelId != null && section.gradeLevelId != expectedGradeLevelId) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("الصف الدراسي غير متوافق مع صف الشعبة المحددة.")
      }

      val student = studentDao.getStudentById(schoolId, studentId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("الطالب المحدد غير موجود أو يتبع مدرسة أخرى.")
      if (student.isArchived) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن تسجيل حضور لطالب مؤرشف.")
      }
      if (student.sectionId != section.id) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("الطالب لا ينتمي إلى الشعبة المحددة.")
      }
      if (student.gradeLevelId != section.gradeLevelId || student.academicYearId != section.academicYearId) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("بيانات صف الطالب أو عامه الدراسي غير متوافقة مع الشعبة.")
      }

      val existing = attendanceDao.findByStudentAndDate(schoolId, student.id, cleanDate)
      if (existing != null) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("تم تسجيل حضور الطالب «${student.fullName}» مسبقاً بتاريخ $cleanDate.")
      }

      val id = "att_${idGenerator()}"
      val now = nowEpochMsProvider()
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
    }
  }

  /**
   * Atomically records attendance for multiple unrecorded students in a single section and date.
   * Reuses [AttendanceDao.insertRecords] inside [transactionRunner], enforces RBAC and fail-closed
   * [TeacherScopeResolver] scope, rejects duplicate students within the same request, and NEVER
   * overwrites pre-existing records for that date (existing records are counted as skipped).
   */
  suspend fun recordAttendanceBatch(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    sectionId: String,
    attendanceDateIso: String,
    entries: List<BulkAttendanceEntry>,
    expectedAcademicYearId: String? = null,
    expectedGradeLevelId: String? = null,
  ): LocalRepositoryResult<BulkAttendanceResult> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)?.let { return it }
    val scope = resolveWriteScopeOrDeny(schoolId, actorRole, actorProfileId, ModuleAction.CREATE)
    if (scope is LocalRepositoryResult.Denied) return scope
    val teacherScope = (scope as? LocalRepositoryResult.Success)?.data

    val cleanDate = attendanceDateIso.trim()
    if (!LocalDateValidator.isValidIsoDate(cleanDate)) {
      return LocalRepositoryResult.ValidationError("صيغة التاريخ غير صالحة. استخدم YYYY-MM-DD.")
    }
    if (entries.isEmpty()) {
      return LocalRepositoryResult.ValidationError("يرجى اختيار طالب واحد على الأقل لحفظ الحضور الجماعي.")
    }
    val seenStudentIds = HashSet<String>(entries.size)
    for (entry in entries) {
      if (entry.studentId.isBlank()) {
        return LocalRepositoryResult.ValidationError("معرّف أحد الطلاب غير صالح.")
      }
      if (!seenStudentIds.add(entry.studentId)) {
        return LocalRepositoryResult.ValidationError("توجد سجلات مكررة للطالب نفسه ضمن دفعة الحفظ.")
      }
    }

    var auditAction: String? = null
    var auditSummary: String? = null
    var auditAllowed = true

    val result = runSafeDbWrite(
      operation = "recordAttendanceBatch",
      onConstraint = {
        LocalRepositoryResult.ValidationError("تعذر حفظ الدفعة بسبب وجود سجل حضور مسجل مسبقاً بتاريخ $cleanDate.")
      },
    ) {
      transactionRunner.run {
        val section = structureDao.getSectionById(schoolId, sectionId)
          ?: return@run LocalRepositoryResult.ValidationError("الشعبة المحددة غير موجودة أو تتبع مدرسة أخرى.")
        if (teacherScope != null && !teacherScope.allowsSection(section.id, section.academicYearId)) {
          val denied = TeacherScopeResolver.toOutOfScopeDenied(
            SchoolModule.ATTENDANCE_ABSENCE,
            ModuleAction.CREATE,
            "لا يُسمح بتسجيل الحضور الجماعي لشعبة خارج نطاق إسناد المعلم أو لعام دراسي غير حالي.",
          )
          auditAction = "RECORD_ATTENDANCE_BATCH"
          auditAllowed = false
          auditSummary = denied.reasonAr
          return@run LocalRepositoryResult.Denied(denied)
        }
        if (section.isArchived) {
          return@run LocalRepositoryResult.ValidationError("لا يمكن تسجيل الحضور في شعبة مؤرشفة.")
        }
        if (expectedAcademicYearId != null && section.academicYearId != expectedAcademicYearId) {
          return@run LocalRepositoryResult.ValidationError("العام الدراسي غير متوافق مع عام الشعبة المحددة.")
        }
        if (expectedGradeLevelId != null && section.gradeLevelId != expectedGradeLevelId) {
          return@run LocalRepositoryResult.ValidationError("الصف الدراسي غير متوافق مع صف الشعبة المحددة.")
        }

        val now = nowEpochMsProvider()
        val toInsert = mutableListOf<LocalAttendanceRecordEntity>()
        var skippedExisting = 0

        for (entry in entries) {
          val student = studentDao.getStudentById(schoolId, entry.studentId)
            ?: return@run LocalRepositoryResult.ValidationError("أحد الطلاب المحددين غير موجود أو يتبع مدرسة أخرى.")
          if (student.isArchived) {
            return@run LocalRepositoryResult.ValidationError("لا يمكن تسجيل حضور للطالب المؤرشف «${student.fullName}».")
          }
          if (student.sectionId != section.id) {
            return@run LocalRepositoryResult.ValidationError("الطالب «${student.fullName}» لا ينتمي إلى الشعبة المحددة.")
          }
          if (student.gradeLevelId != section.gradeLevelId || student.academicYearId != section.academicYearId) {
            return@run LocalRepositoryResult.ValidationError("بيانات صف أو عام الطالب «${student.fullName}» غير متوافقة مع الشعبة.")
          }
          val existing = attendanceDao.findByStudentAndDate(schoolId, student.id, cleanDate)
          if (existing != null) {
            skippedExisting += 1
            continue
          }
          toInsert += LocalAttendanceRecordEntity(
            id = "att_${idGenerator()}",
            schoolId = schoolId,
            academicYearId = section.academicYearId,
            gradeLevelId = section.gradeLevelId,
            sectionId = section.id,
            studentId = student.id,
            attendanceDateIso = cleanDate,
            status = entry.status.name,
            note = entry.note.trim(),
            recordedByProfileId = actorProfileId,
            recordedByRole = actorRole.name,
            isDemoData = false,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
          )
        }

        if (toInsert.isNotEmpty()) {
          attendanceDao.insertRecords(toInsert)
        }
        auditAction = "RECORD_ATTENDANCE_BATCH"
        auditAllowed = true
        auditSummary = buildString {
          append("حفظ حضور جماعي لشعبة ${section.nameAr} بتاريخ $cleanDate: ")
          append("أُضيف ${toInsert.size} سجل")
          if (skippedExisting > 0) {
            append(" وتُرك $skippedExisting سجل مسجل مسبقاً دون استبدال")
          }
          append(".")
        }
        LocalRepositoryResult.Success(
          BulkAttendanceResult(
            insertedCount = toInsert.size,
            skippedExistingCount = skippedExisting,
          ),
        )
      }
    }

    val act = auditAction
    val sum = auditSummary
    if (act != null && sum != null) {
      audit(schoolId, actorProfileId, actorRole, act, auditAllowed, sum)
    }
    return result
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
    val scope = resolveWriteScopeOrDeny(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE)
    if (scope is LocalRepositoryResult.Denied) return scope
    val teacherScope = (scope as? LocalRepositoryResult.Success)?.data

    return runSafeDbWrite(operation = "updateAttendanceRecord") {
      val existing = attendanceDao.getRecordById(schoolId, recordId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("سجل الحضور غير موجود.")
      if (teacherScope != null && !teacherScope.allowsSection(existing.sectionId, existing.academicYearId)) {
        val denied = TeacherScopeResolver.toOutOfScopeDenied(
          SchoolModule.ATTENDANCE_ABSENCE,
          ModuleAction.UPDATE,
          "لا يُسمح بتعديل سجل حضور خارج نطاق إسناد المعلم أو لعام دراسي غير حالي.",
        )
        audit(schoolId, actorProfileId, actorRole, "UPDATE_ATTENDANCE", false, denied.reasonAr)
        return@runSafeDbWrite LocalRepositoryResult.Denied(denied)
      }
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
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun deleteAttendanceRecord(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    recordId: String,
  ): LocalRepositoryResult<Unit> {
    denyIfNotAllowed(schoolId, actorRole, actorProfileId, ModuleAction.DELETE)?.let { return it }
    return runSafeDbWrite(operation = "deleteAttendanceRecord") {
      val existing = attendanceDao.getRecordById(schoolId, recordId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("سجل الحضور غير موجود.")
      val deletedRows = attendanceDao.deleteRecord(schoolId, recordId)
      if (deletedRows == 0) {
        return@runSafeDbWrite LocalRepositoryResult.NotFound("سجل الحضور غير موجود.")
      }
      audit(
        schoolId = schoolId,
        actorProfileId = actorProfileId,
        actorRole = actorRole,
        action = "DELETE_ATTENDANCE",
        allowed = true,
        summaryAr = "حذف سجل حضور (${existing.id}) بتاريخ ${existing.attendanceDateIso} للحالة «${AttendanceStatus.fromWire(existing.status).labelAr}».",
      )
      LocalRepositoryResult.Success(Unit)
    }
  }

  private suspend fun resolveWriteScopeOrDeny(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
  ): LocalRepositoryResult<TeacherScope.Scoped?> {
    if (actorRole != SchoolRole.TEACHER) return LocalRepositoryResult.Success(null)
    return when (
      val resolved = TeacherScopeResolver.resolveOrFailClosed(
        resolver = teacherScopeResolver,
        schoolId = schoolId,
        actorRole = actorRole,
        actorProfileId = actorProfileId,
      )
    ) {
      is TeacherScope.EmptyBlockedScope -> {
        val denied = TeacherScopeResolver.toDenied(SchoolModule.ATTENDANCE_ABSENCE, action, resolved)
        audit(schoolId, actorProfileId, actorRole, action.name, false, denied.reasonAr)
        LocalRepositoryResult.Denied(denied)
      }
      is TeacherScope.Scoped -> {
        if (!resolved.canWrite) {
          val denied = TeacherScopeResolver.toReadOnlyDenied(SchoolModule.ATTENDANCE_ABSENCE, action)
          audit(schoolId, actorProfileId, actorRole, action.name, false, denied.reasonAr)
          LocalRepositoryResult.Denied(denied)
        } else {
          LocalRepositoryResult.Success(resolved)
        }
      }
      is TeacherScope.FullSchoolScope,
      is TeacherScope.RoleWithoutTeacherScope -> LocalRepositoryResult.Success(null)
    }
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
    safeAuditWrite(operation = "attendanceAudit:$action") {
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
  }

  private data class LookupBundle(
    val years: List<com.iraqischool.platform.local.data.db.LocalAcademicYearEntity>,
    val grades: List<com.iraqischool.platform.local.data.db.LocalGradeLevelEntity>,
    val sections: List<com.iraqischool.platform.local.data.db.LocalSectionEntity>,
    val students: List<com.iraqischool.platform.local.data.db.LocalStudentEntity>,
  )
}
