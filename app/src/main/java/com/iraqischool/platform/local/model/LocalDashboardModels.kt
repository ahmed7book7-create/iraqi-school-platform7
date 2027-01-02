package com.iraqischool.platform.local.model

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.ui.components.StatusTone

/**
 * Strictly read-only, role-scoped dashboard state models for P1.3.
 *
 * Security & honesty invariants:
 * - Any section a role is NOT authorized to view is strictly `null` (never zeroed).
 * - [DashboardAttendanceSummary.todayRatePercent] is `null` when [todayTotal] == 0
 *   so the UI distinguishes "no records today" from a real 0% rate.
 */
data class DashboardPeopleSummary(
  val activeStudents: Int? = null,
  val activeTeachers: Int? = null,
  val unassignedActiveTeachers: Int? = null,
)

data class DashboardAttendanceSummary(
  val todayTotal: Int,
  val todayPresent: Int,
  val todayLate: Int,
  val todayAbsent: Int,
  val todayExcused: Int,
  val todayRatePercent: Double?,
  val latestRecordedDateIso: String?,
)

data class DashboardGradesSummary(
  val activeExams: Int,
  val draftExams: Int,
  val underReviewExams: Int,
  val approvedLockedExams: Int,
) {
  val awaitingApprovalCount: Int get() = underReviewExams
  val openForEntryCount: Int get() = draftExams + underReviewExams
}

data class DashboardTasksSummary(
  val openTasks: Int,
  val overdueTasks: Int,
  val activeUpcomingEvents: Int,
  /**
   * Rev.2 denominator D for «صفر مهام متأخرة»:
   * non-archived tasks with status in {NEW, IN_PROGRESS, COMPLETED} (excludes ARCHIVED & CANCELLED).
   */
  val eligibleTasksCount: Int = openTasks,
)

data class DashboardFinanceSummary(
  val totalRevenueIqd: Long,
  val totalExpensesIqd: Long,
  val netBalanceIqd: Long,
  val totalOutstandingIqd: Long,
  val unpaidOrPartialInvoicesCount: Int,
  val overdueInvoicesCount: Int,
  /**
   * Rev.2 eligible invoices for «فترة مالية منضبطة»:
   * non-archived, non-cancelled invoices belonging strictly to the current non-archived academic year.
   */
  val activeInvoicesCount: Int = unpaidOrPartialInvoicesCount,
  val activeInvoicesUnpaidOrPartialCount: Int = unpaidOrPartialInvoicesCount,
  val activeInvoicesOverdueCount: Int = overdueInvoicesCount,
  val tuitionEnabled: Boolean = true,
)

data class DashboardOfficeSummary(
  val visibleDocuments: Int,
  val pendingReviewDocuments: Int,
  val overdueDocuments: Int,
  val confidentialExcluded: Boolean,
)

data class DashboardEducationSummary(
  val lessonPlansCount: Int,
  val questionsCount: Int,
  val classroomNotesCount: Int,
)

data class DashboardSystemSummary(
  val schemaVersion: Int,
  val academicYearsCount: Int,
  val activeSectionsCount: Int,
  val auditLogsCount: Int,
  val lastSeedKey: String?,
)

data class DashboardAlertItem(
  val id: String,
  val titleAr: String,
  val detailAr: String,
  val tone: StatusTone,
  val targetModule: SchoolModule,
  val targetTabIndex: Int? = null,
  val targetTabId: String? = null,
)

data class LocalDashboardSnapshot(
  val role: SchoolRole,
  val schoolId: String,
  val todayIso: String,
  val people: DashboardPeopleSummary? = null,
  val attendance: DashboardAttendanceSummary? = null,
  val grades: DashboardGradesSummary? = null,
  val tasks: DashboardTasksSummary? = null,
  val finance: DashboardFinanceSummary? = null,
  val office: DashboardOfficeSummary? = null,
  val education: DashboardEducationSummary? = null,
  val system: DashboardSystemSummary? = null,
  val alerts: List<DashboardAlertItem> = emptyList(),
  val schoolType: SchoolType = SchoolType.PRIVATE,
)

sealed interface LocalDashboardState {
  data object Loading : LocalDashboardState
  data class Ready(val snapshot: LocalDashboardSnapshot) : LocalDashboardState
  data class Error(val messageAr: String) : LocalDashboardState
}
