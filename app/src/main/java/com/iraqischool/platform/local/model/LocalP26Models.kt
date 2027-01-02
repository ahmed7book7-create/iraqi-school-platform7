package com.iraqischool.platform.local.model

import com.iraqischool.platform.core.model.SchoolRole

// ============================================================
// Section 9: Digital Office Models (`DIGITAL_OFFICE`)
// ============================================================

enum class OfficeDocumentType(val labelAr: String, val refPrefix: String) {
  INCOMING("وارد رسمي", "IN"),
  OUTGOING("صادر رسمي", "OUT"),
  CIRCULAR("تعميم داخلي", "CIR"),
  DECISION("قرار إداري", "DEC"),
  MEMO("مذكرة داخلية", "MEM"),
}

enum class OfficePriority(val labelAr: String, val sortWeight: Int) {
  URGENT("عاجل جداً", 0),
  HIGH("مهم", 1),
  NORMAL("اعتيادي", 2),
  LOW("منخفض", 3),
}

enum class OfficeDocumentStatus(val labelAr: String) {
  DRAFT("مسودة"),
  REGISTERED("مسجّل"),
  IN_REVIEW("قيد المراجعة"),
  APPROVED("معتمد"),
  DISPATCHED("صادر / موزّع"),
  CLOSED("مغلق"),
  ARCHIVED("مؤرشف"),
}

enum class OfficeWorkflowAction(val labelAr: String) {
  CREATED("إنشاء"),
  REGISTERED("تسجيل رقم كتاب"),
  SUBMITTED("إرسال للمراجعة"),
  REFERRED("إحالة لمسؤول"),
  APPROVED("اعتماد رسمي"),
  DISPATCHED("إصدار وتوزيع"),
  CLOSED("إغلاق المعاملة"),
  ARCHIVED("أرشفة"),
  RESTORED("استعادة من الأرشيف"),
  ATTACHMENT_ADDED("إضافة مرفق"),
}

data class OfficeDocumentModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val academicYearLabel: String,
  val referenceNumber: String,
  val documentType: OfficeDocumentType,
  val subject: String,
  val body: String,
  val counterparty: String,
  val documentDateIso: String,
  val dueDateIso: String?,
  val priority: OfficePriority,
  val status: OfficeDocumentStatus,
  val assignedProfileId: String?,
  val assignedName: String?,
  val isConfidential: Boolean,
  val isArchived: Boolean,
  val isDemoData: Boolean,
  val createdByRole: SchoolRole,
  val approvedByRole: SchoolRole?,
  val attachmentsCount: Int,
)

data class OfficeAttachmentModel(
  val id: String,
  val schoolId: String,
  val documentId: String,
  val documentRef: String,
  val documentSubject: String,
  val fileName: String,
  val mimeLabel: String,
  val storageRefNote: String,
  val sizeKb: Int,
  val addedByRole: SchoolRole,
  val isDemoData: Boolean,
  val createdAtEpochMs: Long,
)

data class OfficeWorkflowLogModel(
  val id: String,
  val documentId: String,
  val actionType: OfficeWorkflowAction,
  val fromStatus: OfficeDocumentStatus?,
  val toStatus: OfficeDocumentStatus,
  val noteAr: String,
  val actorRole: SchoolRole,
  val createdAtEpochMs: Long,
)

object OfficeWorkflowRules {
  fun allowedNextStatuses(
    current: OfficeDocumentStatus,
    actorRole: SchoolRole,
  ): List<OfficeDocumentStatus> {
    val canApprove = actorRole in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
    val canManage = canApprove || actorRole == SchoolRole.ADMIN_STAFF
    if (!canManage) return emptyList()
    return when (current) {
      OfficeDocumentStatus.DRAFT -> listOf(OfficeDocumentStatus.REGISTERED, OfficeDocumentStatus.IN_REVIEW)
      OfficeDocumentStatus.REGISTERED -> listOf(OfficeDocumentStatus.IN_REVIEW, OfficeDocumentStatus.CLOSED)
      OfficeDocumentStatus.IN_REVIEW -> buildList {
        if (canApprove) add(OfficeDocumentStatus.APPROVED)
        add(OfficeDocumentStatus.REGISTERED)
      }
      OfficeDocumentStatus.APPROVED -> listOf(OfficeDocumentStatus.DISPATCHED, OfficeDocumentStatus.CLOSED)
      OfficeDocumentStatus.DISPATCHED -> listOf(OfficeDocumentStatus.CLOSED)
      OfficeDocumentStatus.CLOSED -> if (canApprove) listOf(OfficeDocumentStatus.ARCHIVED) else emptyList()
      OfficeDocumentStatus.ARCHIVED -> if (canApprove) listOf(OfficeDocumentStatus.CLOSED) else emptyList()
    }
  }
}

// ============================================================
// Section 10: Analytics & Data Quality Models (`ANALYTICS_DATA_QUALITY`)
// Every nullable section is omitted (`null`) inside the Repository if the
// active role lacks VIEW permission on that source module.
// ============================================================

enum class DataQualitySeverity(val labelAr: String, val penalty: Int) {
  CRITICAL("حرج", 15),
  WARNING("تحذير", 7),
  INFO("تنبيه معلوماتي", 2),
}

data class DataQualityIssue(
  val id: String,
  val sourceModule: SchoolModule,
  val severity: DataQualitySeverity,
  val titleAr: String,
  val detailAr: String,
  val count: Int,
)

data class SchoolStructureMetrics(
  val academicYearsCount: Int,
  val activeGradeLevels: Int,
  val activeSections: Int,
  val activeSubjects: Int,
  val totalSectionCapacity: Int,
  val sectionsWithoutTeachers: Int,
)

data class TeacherMetrics(
  val totalTeachers: Int,
  val activeTeachers: Int,
  val archivedTeachers: Int,
  val totalAssignments: Int,
  val totalWeeklyPeriods: Int,
  val unassignedActiveTeachers: Int,
  val demoTeachersCount: Int,
)

data class StudentMetrics(
  val totalStudents: Int,
  val activeStudents: Int,
  val archivedStudents: Int,
  val maleStudents: Int,
  val femaleStudents: Int,
  val avgStudentsPerActiveSection: Double,
  val overCapacitySectionsCount: Int,
  val demoStudentsCount: Int,
)

data class AttendanceMetrics(
  val totalRecords: Int,
  val presentCount: Int,
  val absentCount: Int,
  val lateCount: Int,
  val excusedCount: Int,
  val attendanceRatePercent: Double,
)

data class GradesMetrics(
  val totalExams: Int,
  val draftExams: Int,
  val approvedLockedExams: Int,
  val totalGradesRecorded: Int,
  val averagePercentage: Double,
  val passRatePercent: Double,
)

data class TasksEventsMetrics(
  val totalTasks: Int,
  val openTasks: Int,
  val overdueTasks: Int,
  val completedTasks: Int,
  val cancelledTasks: Int,
  val activeEvents: Int,
)

data class OfficeMetrics(
  val visibleDocuments: Int,
  val draftDocuments: Int,
  val pendingReviewDocuments: Int,
  val approvedOrDispatchedDocuments: Int,
  val archivedDocuments: Int,
  val attachmentsCount: Int,
  val confidentialCount: Int?,
)

data class EducationalToolsMetrics(
  val lessonPlansCount: Int,
  val questionsCount: Int,
  val classroomNotesCount: Int,
)

data class AnalyticsDataQualitySnapshot(
  val activeRole: SchoolRole,
  val todayIso: String,
  val dataQualityScore: Int,
  val schoolStructure: SchoolStructureMetrics?,
  val teachers: TeacherMetrics?,
  val students: StudentMetrics?,
  val attendance: AttendanceMetrics?,
  val grades: GradesMetrics?,
  val financial: FinancialReportSummary?,
  val educationalTools: EducationalToolsMetrics?,
  val tasksEvents: TasksEventsMetrics?,
  val digitalOffice: OfficeMetrics?,
  val issues: List<DataQualityIssue>,
  val demoRecordsCount: Int,
  val operationalRecordsCount: Int,
  val restrictedModuleTitlesAr: List<String>,
  val schoolType: SchoolType = SchoolType.PRIVATE,
  val tuitionReportsEnabled: Boolean = true,
)
