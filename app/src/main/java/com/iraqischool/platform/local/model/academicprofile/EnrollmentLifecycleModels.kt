package com.iraqischool.platform.local.model.academicprofile

/**
 * Pure Kotlin lifecycle models for student enrollments (local_student_enrollments in C4.2)
 * and subject ownership conflict reporting (Decision C).
 *
 * NOT wired to Room DB, DAOs, Repositories, or UI yet.
 */
enum class EnrollmentRecordStatus(
  val labelAr: String,
  val allowsIsCurrent: Boolean,
) {
  ACTIVE("قيد نشط", allowsIsCurrent = true),
  TRANSFERRED_OUT("منقول إلى شعبة / مدرسة أخرى", allowsIsCurrent = false),
  PROMOTED("مُرقّى لعام / صف جديد", allowsIsCurrent = false),
  WITHDRAWN("منسحب", allowsIsCurrent = false),
  GRADUATED("متخرج", allowsIsCurrent = false);

  companion object {
    fun fromWire(value: String?): EnrollmentRecordStatus =
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ACTIVE
  }
}

enum class EnrollmentTransitionAction(val labelAr: String) {
  ENROLL("تسجيل قيد جديد"),
  TRANSFER_SECTION("نقل شعبة داخل العام الدراسي"),
  PROMOTE_YEAR("ترقية إلى عام وصف دراسي جديد"),
  WITHDRAW("تسجيل انسحاب"),
  GRADUATE("تسجيل تخرج"),
  RE_ENROLL("إعادة قيد بسجل جديد"),
}

data class StudentEnrollmentRecord(
  val id: String,
  val schoolId: String,
  val studentId: String,
  val academicYearId: String,
  val academicYearLabel: String,
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val sectionId: String,
  val sectionNameAr: String,
  val status: EnrollmentRecordStatus,
  val startDateIso: String,
  val endDateIso: String?,
  val isCurrent: Boolean,
  val reasonAr: String,
  val recordedByProfileId: String,
  val recordedByRole: String,
  val createdAtEpochMs: Long,
) {
  init {
    if (isCurrent) {
      require(status.allowsIsCurrent) {
        "Only ACTIVE enrollment records may have isCurrent = true."
      }
      require(endDateIso == null) {
        "Current ACTIVE enrollment record must have endDateIso == null."
      }
    }
  }
}

/**
 * Pure transition validation rules enforcing append-only enrollment history.
 */
object EnrollmentLifecycleRules {

  fun isTransitionAllowed(
    currentStatus: EnrollmentRecordStatus?,
    action: EnrollmentTransitionAction,
  ): Boolean = when (currentStatus) {
    null -> action == EnrollmentTransitionAction.ENROLL
    EnrollmentRecordStatus.ACTIVE -> action in setOf(
      EnrollmentTransitionAction.TRANSFER_SECTION,
      EnrollmentTransitionAction.PROMOTE_YEAR,
      EnrollmentTransitionAction.WITHDRAW,
      EnrollmentTransitionAction.GRADUATE,
    )
    EnrollmentRecordStatus.TRANSFERRED_OUT,
    EnrollmentRecordStatus.PROMOTED,
    EnrollmentRecordStatus.WITHDRAWN,
    EnrollmentRecordStatus.GRADUATED,
    -> action == EnrollmentTransitionAction.RE_ENROLL
  }

  fun closingStatusFor(action: EnrollmentTransitionAction): EnrollmentRecordStatus? = when (action) {
    EnrollmentTransitionAction.TRANSFER_SECTION -> EnrollmentRecordStatus.TRANSFERRED_OUT
    EnrollmentTransitionAction.PROMOTE_YEAR -> EnrollmentRecordStatus.PROMOTED
    EnrollmentTransitionAction.WITHDRAW -> EnrollmentRecordStatus.WITHDRAWN
    EnrollmentTransitionAction.GRADUATE -> EnrollmentRecordStatus.GRADUATED
    EnrollmentTransitionAction.ENROLL,
    EnrollmentTransitionAction.RE_ENROLL,
    -> null
  }
}

/**
 * Decision C: Conflict record emitted when pre-flight audit detects more than one
 * teacher assigned to the same (schoolId, academicYearId, sectionId, subjectId).
 *
 * Systems MUST NOT auto-delete or auto-pick a single owner when this conflict exists.
 */
data class AssignmentOwnershipConflict(
  val schoolId: String,
  val academicYearId: String,
  val sectionId: String,
  val subjectId: String,
  val conflictingAssignmentIds: List<String>,
  val conflictingTeacherIds: List<String>,
) {
  init {
    require(conflictingTeacherIds.size > 1) {
      "AssignmentOwnershipConflict requires more than one conflicting teacher."
    }
  }
}
