package com.iraqischool.platform.local.model

import com.iraqischool.platform.local.security.SchoolCapabilities

/**
 * Strictly read-only per-student financial ledger model for the local promotional prototype.
 *
 * Totals are derived directly from non-cancelled invoices belonging to [studentId] and
 * their linked posted `RECEIPT` vouchers, matching [IqdMoneyUtils.computeReport] conventions
 * so school-wide and per-student numbers never drift or double-count.
 */
data class StudentFinancialStatement(
  val studentId: String,
  val studentName: String,
  val studentCode: String,
  val schoolType: SchoolType,
  val capabilities: SchoolCapabilities,
  val isGovernmentLegacyArchive: Boolean,
  val totalGrossIqd: Long = 0L,
  val totalDiscountIqd: Long = 0L,
  val totalNetDueIqd: Long = 0L,
  val totalPaidIqd: Long = 0L,
  val totalRemainingIqd: Long = 0L,
  val invoices: List<StudentInvoiceModel> = emptyList(),
  val vouchers: List<FinancialVoucherModel> = emptyList(),
) {
  val canRecordPayments: Boolean
    get() = capabilities.studentInvoicesEnabled && !isGovernmentLegacyArchive

  val isTuitionUnavailableForGovernment: Boolean
    get() = !capabilities.studentInvoicesEnabled && !isGovernmentLegacyArchive
}

/**
 * Builds an exact integer IQD [StudentFinancialStatement] for a single [studentId]
 * from already-loaded school invoices and vouchers.
 *
 * Guarantees:
 * - Only invoices where `invoice.studentId == studentId` are included.
 * - Cancelled invoices remain visible in [StudentFinancialStatement.invoices] for audit clarity
 *   but are excluded from financial due/paid/remaining totals (matching `IqdMoneyUtils.computeReport`).
 * - Vouchers are deduplicated by `id` across both `studentId` match and `invoiceId` match.
 * - Reversed vouchers remain visible for audit transparency; invoice `paidIqd` already counts
 *   only `POSTED` `RECEIPT` vouchers.
 * - For `GOVERNMENT` schools without legacy tuition history, returns zeroed totals and empty lists
 *   so no private tuition concepts leak into government schools.
 */
fun buildStudentFinancialStatement(
  studentId: String,
  studentName: String,
  studentCode: String,
  allInvoices: List<StudentInvoiceModel>,
  allVouchers: List<FinancialVoucherModel>,
  schoolType: SchoolType,
  capabilities: SchoolCapabilities,
): StudentFinancialStatement {
  val studentInvoices = allInvoices
    .filter { it.studentId == studentId }
    .sortedWith(compareByDescending<StudentInvoiceModel> { it.dueDateIso }.thenByDescending { it.invoiceNumber })

  val studentInvoiceIds = studentInvoices.map { it.id }.toSet()
  val studentVouchers = allVouchers
    .filter { v ->
      v.studentId == studentId || (v.invoiceId != null && v.invoiceId in studentInvoiceIds)
    }
    .distinctBy { it.id }
    .sortedWith(compareByDescending<FinancialVoucherModel> { it.transactionDateIso }.thenByDescending { it.voucherNumber })

  val isGovNoHistory = !capabilities.studentInvoicesEnabled && studentInvoices.isEmpty() && studentVouchers.isEmpty()
  if (isGovNoHistory) {
    return StudentFinancialStatement(
      studentId = studentId,
      studentName = studentName,
      studentCode = studentCode,
      schoolType = schoolType,
      capabilities = capabilities,
      isGovernmentLegacyArchive = false,
    )
  }

  val isGovLegacyArchive = !capabilities.studentInvoicesEnabled &&
    (studentInvoices.isNotEmpty() || studentVouchers.isNotEmpty())

  val activeInvoices = studentInvoices.filter { it.status != InvoiceStatus.CANCELLED }
  val totalGross = activeInvoices.fold(0L) { acc, inv -> acc + inv.grossAmountIqd }
  val totalDiscount = activeInvoices.fold(0L) { acc, inv -> acc + inv.discountIqd }
  val totalNetDue = activeInvoices.fold(0L) { acc, inv -> acc + inv.netAmountIqd }
  val totalPaid = activeInvoices.fold(0L) { acc, inv -> acc + inv.paidIqd }
  val totalRemaining = activeInvoices.fold(0L) { acc, inv -> acc + inv.remainingIqd }

  return StudentFinancialStatement(
    studentId = studentId,
    studentName = studentName,
    studentCode = studentCode,
    schoolType = schoolType,
    capabilities = capabilities,
    isGovernmentLegacyArchive = isGovLegacyArchive,
    totalGrossIqd = totalGross,
    totalDiscountIqd = totalDiscount,
    totalNetDueIqd = totalNetDue,
    totalPaidIqd = totalPaid,
    totalRemainingIqd = totalRemaining,
    invoices = studentInvoices,
    vouchers = studentVouchers,
  )
}
