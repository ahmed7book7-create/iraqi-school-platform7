package com.iraqischool.platform.local.model

import com.iraqischool.platform.local.security.SchoolCapabilities

/**
 * Minimal student directory projection permitted for financial browsing (`PRINCIPAL` & `ACCOUNTANT`).
 *
 * Intentionally excludes ALL sensitive academic, attendance, grades, guardian, phone, DOB, and address
 * fields so `ACCOUNTANT` can browse financial records hierarchically without granting `STUDENT_MANAGEMENT`.
 */
data class FinancialStudentDirectoryRef(
  val studentId: String,
  val studentCode: String,
  val fullName: String,
  val academicYearId: String,
  val gradeLevelId: String,
  val sectionId: String,
  val isArchived: Boolean,
)

/**
 * Counts of invoices grouped by status derived from actual posted `RECEIPT` vouchers.
 * Cancelled invoices are excluded from active totals and tracked separately in [cancelledCount]
 * for audit clarity.
 */
data class InvoiceStatusBreakdown(
  val paidCount: Int = 0,
  val partialCount: Int = 0,
  val unpaidCount: Int = 0,
  val waivedCount: Int = 0,
  val cancelledCount: Int = 0,
) {
  val activeCount: Int
    get() = paidCount + partialCount + unpaidCount + waivedCount

  operator fun plus(other: InvoiceStatusBreakdown): InvoiceStatusBreakdown = InvoiceStatusBreakdown(
    paidCount = paidCount + other.paidCount,
    partialCount = partialCount + other.partialCount,
    unpaidCount = unpaidCount + other.unpaidCount,
    waivedCount = waivedCount + other.waivedCount,
    cancelledCount = cancelledCount + other.cancelledCount,
  )

  companion object {
    val EMPTY = InvoiceStatusBreakdown()
  }
}

/**
 * Exact integer IQD financial rollup shared across School, Grade, Section, and Student levels.
 *
 * Formulas:
 * - Only non-cancelled invoices contribute to monetary totals and [studentsWithRecordsCount].
 * - [netDueIqd] comes directly from `invoice.netAmountIqd` (discounts are NOT deducted twice).
 * - [paidIqd] is summed strictly from unique `POSTED` `RECEIPT` vouchers linked to each active invoice.
 * - [remainingIqd] is summed per active invoice as `(invoice.netAmountIqd - paidForInvoice).coerceAtLeast(0L)`.
 * - [collectionRatePercent] = `paidIqd / netDueIqd * 100.0`, or `null` when [activeInvoicesCount] == 0
 *   or [netDueIqd] <= 0L so the UI displays `"لا توجد بيانات مالية"` instead of a misleading `0.0%`.
 */
data class FinancialMoneyRollup(
  val studentsWithRecordsCount: Int = 0,
  val activeInvoicesCount: Int = 0,
  val grossIqd: Long = 0L,
  val discountIqd: Long = 0L,
  val netDueIqd: Long = 0L,
  val paidIqd: Long = 0L,
  val remainingIqd: Long = 0L,
  val collectionRatePercent: Double? = null,
  val statusBreakdown: InvoiceStatusBreakdown = InvoiceStatusBreakdown.EMPTY,
) {
  val hasData: Boolean
    get() = activeInvoicesCount > 0

  val dominantStatus: InvoiceStatus?
    get() = when {
      activeInvoicesCount == 0 -> null
      statusBreakdown.waivedCount == activeInvoicesCount && paidIqd == 0L -> InvoiceStatus.WAIVED
      remainingIqd == 0L && (statusBreakdown.paidCount + statusBreakdown.waivedCount) == activeInvoicesCount -> InvoiceStatus.PAID
      paidIqd > 0L -> InvoiceStatus.PARTIALLY_PAID
      else -> InvoiceStatus.UNPAID
    }

  companion object {
    val EMPTY = FinancialMoneyRollup()
  }
}

/**
 * Financial directory row for a single student inside a section (or unassigned bucket).
 * Tapping this row opens the existing P-01 `StudentFinancialStatementScreen`.
 */
data class StudentFinancialDirectoryRow(
  val studentId: String,
  val studentName: String,
  val studentCode: String,
  val gradeLevelId: String?,
  val gradeLevelNameAr: String,
  val sectionId: String?,
  val sectionNameAr: String,
  val academicYearId: String?,
  val isArchived: Boolean,
  val isMissingStudentRecord: Boolean = false,
  val money: FinancialMoneyRollup,
)

/**
 * Financial summary for one section (شعبة) with drill-down list of students.
 */
data class SectionFinancialOverview(
  val sectionId: String,
  val sectionNameAr: String,
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val academicYearId: String,
  val academicYearLabel: String,
  val isArchived: Boolean,
  val money: FinancialMoneyRollup,
  val students: List<StudentFinancialDirectoryRow>,
)

/**
 * Financial summary for one grade level (صف) aggregating its sections without duplication.
 */
data class GradeFinancialOverview(
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val stageType: String,
  val sortOrder: Int,
  val isArchived: Boolean,
  val money: FinancialMoneyRollup,
  val sections: List<SectionFinancialOverview>,
)

/**
 * Snapshot for the Phase 3B Hierarchical Financial Overview (`School -> Grade -> Section -> Student`).
 *
 * Strictly guarantees:
 * - `sum(grades.money) + unassignedMoney == schoolMoney` for every monetary metric and count.
 * - Standalone vouchers (`invoiceId == null`) are exposed separately and never mixed with invoice payments.
 * - Invoices are grouped by each student's **current** placement (`gradeLevelId`, `sectionId`) because
 *   the current schema (v9) does not store a historical grade/section snapshot on invoice rows.
 */
data class HierarchicalFinancialOverviewSnapshot(
  val schoolType: SchoolType,
  val capabilities: SchoolCapabilities,
  val selectedAcademicYearId: String?,
  val selectedAcademicYearLabel: String,
  val availableYears: List<LocalAcademicYear>,
  val hasLegacyTuitionHistory: Boolean,
  val standaloneReceiptsIqd: Long = 0L,
  val standaloneReceiptsCount: Int = 0,
  val standalonePaymentsIqd: Long = 0L,
  val standalonePaymentsCount: Int = 0,
  val reversedVouchersCount: Int = 0,
  val schoolMoney: FinancialMoneyRollup = FinancialMoneyRollup.EMPTY,
  val grades: List<GradeFinancialOverview> = emptyList(),
  val unassignedStudents: List<StudentFinancialDirectoryRow> = emptyList(),
  val unassignedMoney: FinancialMoneyRollup = FinancialMoneyRollup.EMPTY,
  val placementNoteAr: String = CURRENT_PLACEMENT_NOTE_AR,
) {
  val isTuitionOverviewEnabled: Boolean
    get() = capabilities.tuitionReportsEnabled

  val hasAnyRecords: Boolean
    get() = schoolMoney.hasData || schoolMoney.statusBreakdown.cancelledCount > 0

  companion object {
    const val CURRENT_PLACEMENT_NOTE_AR =
      "يتم تجميع الفواتير حسب الصف والشعبة الحالية للطالب لعدم وجود سجل تموضع تاريخي داخل الفاتورة في النسخة الترويجية الحالية."
  }
}
