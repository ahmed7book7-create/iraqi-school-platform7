package com.iraqischool.platform.local.data.analytics

import com.iraqischool.platform.local.model.FinancialMoneyRollup
import com.iraqischool.platform.local.model.FinancialStudentDirectoryRef
import com.iraqischool.platform.local.model.FinancialVoucherModel
import com.iraqischool.platform.local.model.GradeFinancialOverview
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.HierarchicalFinancialOverviewSnapshot
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.InvoiceStatusBreakdown
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.model.SectionFinancialOverview
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentFinancialDirectoryRow
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.security.SchoolCapabilities
import com.iraqischool.platform.local.ui.workspace.GradeOrderingHelper

/**
 * Pure, deterministic calculator for Phase 3B — Hierarchical Financial Overview.
 *
 * Guarantees exact reconciliation with both `IqdMoneyUtils.computeReport` and P-01
 * `buildStudentFinancialStatement`:
 * 1. Exact integer IQD (`Long`) for all monetary amounts; zero floating-point drift.
 * 2. Invoices and vouchers are deduplicated by `id` before any calculation.
 * 3. `paidIqd` per invoice comes strictly from unique `POSTED` `RECEIPT` vouchers with
 *    `voucher.invoiceId == invoice.id`. `PAYMENT`, `REVERSAL`, `REVERSED`, and standalone
 *    (`invoiceId == null`) vouchers are NEVER added to invoice payments.
 * 4. `CANCELLED` invoices are excluded from all due/discount/gross/paid/remaining sums,
 *    `studentsWithRecordsCount`, and `PAID`/`PARTIALLY_PAID`/`UNPAID` counts (tracked
 *    separately in `statusBreakdown.cancelledCount`).
 * 5. Active invoice status (`PAID` / `PARTIALLY_PAID` / `UNPAID`) is derived via
 *    [IqdMoneyUtils.computeInvoiceStatus] from actual `netAmountIqd` vs `paidIqd`,
 *    never blindly trusting a stale stored status string.
 * 6. Discounts are NOT deducted twice: `netAmountIqd` is read directly as stored.
 * 7. Collection rate is `null` when `activeInvoicesCount == 0` or `netDueIqd <= 0L`.
 * 8. Grade/Section rollups group invoices by each student's **current** `gradeLevelId`
 *    and `sectionId` (no historical snapshot exists in DB v9). Any invoice whose student
 *    or current section cannot be matched goes to `unassignedStudents` so
 *    `sum(grades.money) + unassignedMoney == schoolMoney` ALWAYS holds.
 * 9. When `!capabilities.tuitionReportsEnabled` (`GOVERNMENT`), returns an empty tuition
 *    overview with zero fake fees, dues, or student billing rows.
 */
object HierarchicalFinancialOverviewCalculator {

  private data class EvaluatedInvoice(
    val invoice: StudentInvoiceModel,
    val grossIqd: Long,
    val discountIqd: Long,
    val netDueIqd: Long,
    val paidIqd: Long,
    val remainingIqd: Long,
    val derivedStatus: InvoiceStatus,
  ) {
    val isCancelled: Boolean
      get() = derivedStatus == InvoiceStatus.CANCELLED
  }

  fun compute(
    schoolType: SchoolType,
    capabilities: SchoolCapabilities,
    academicYears: List<LocalAcademicYear>,
    selectedAcademicYearId: String?,
    grades: List<GradeLevelModel>,
    sections: List<SectionModel>,
    students: List<FinancialStudentDirectoryRef>,
    invoices: List<StudentInvoiceModel>,
    vouchers: List<FinancialVoucherModel>,
    hasLegacyTuitionHistory: Boolean,
  ): HierarchicalFinancialOverviewSnapshot {
    val orderedYears = academicYears.sortedWith(
      compareByDescending<LocalAcademicYear> { it.isCurrent }
        .thenBy { it.isArchived }
        .thenByDescending { it.startDateIso },
    )
    val effectiveYearId = selectedAcademicYearId?.takeIf { id -> orderedYears.any { it.id == id } }
    val yearLabel = effectiveYearId
      ?.let { id -> orderedYears.firstOrNull { it.id == id }?.label ?: id }
      ?: "جميع الأعوام الدراسية"

    val uniqueVouchers = vouchers.distinctBy { it.id }
    val scopedVouchers = if (effectiveYearId == null) {
      uniqueVouchers
    } else {
      uniqueVouchers.filter { it.academicYearId == effectiveYearId }
    }

    val standalonePostedReceipts = scopedVouchers.filter {
      it.invoiceId == null &&
        it.voucherType == VoucherType.RECEIPT &&
        it.status == VoucherStatus.POSTED
    }
    val standalonePostedPayments = scopedVouchers.filter {
      it.invoiceId == null &&
        it.voucherType == VoucherType.PAYMENT &&
        it.status == VoucherStatus.POSTED
    }
    val reversedCount = scopedVouchers.count { it.status == VoucherStatus.REVERSED }

    // Strict school-type guard: GOVERNMENT schools never show hierarchical tuition overviews.
    if (!capabilities.tuitionReportsEnabled) {
      return HierarchicalFinancialOverviewSnapshot(
        schoolType = schoolType,
        capabilities = capabilities,
        selectedAcademicYearId = effectiveYearId,
        selectedAcademicYearLabel = yearLabel,
        availableYears = orderedYears,
        hasLegacyTuitionHistory = hasLegacyTuitionHistory,
        standaloneReceiptsIqd = standalonePostedReceipts.fold(0L) { acc, v -> acc + v.amountIqd },
        standaloneReceiptsCount = standalonePostedReceipts.size,
        standalonePaymentsIqd = standalonePostedPayments.fold(0L) { acc, v -> acc + v.amountIqd },
        standalonePaymentsCount = standalonePostedPayments.size,
        reversedVouchersCount = reversedCount,
        schoolMoney = FinancialMoneyRollup.EMPTY,
        grades = emptyList(),
        unassignedStudents = emptyList(),
        unassignedMoney = FinancialMoneyRollup.EMPTY,
      )
    }

    // Paid map strictly built from ALL deduplicated posted RECEIPT vouchers linked to an invoice,
    // ensuring consistency with FinancialRepository and P-01 buildStudentFinancialStatement
    // even if a receipt was posted under a different academicYearId tag.
    val paidByInvoiceId: Map<String, Long> = uniqueVouchers
      .filter {
        it.invoiceId != null &&
          it.voucherType == VoucherType.RECEIPT &&
          it.status == VoucherStatus.POSTED
      }
      .groupBy { it.invoiceId!! }
      .mapValues { (_, list) -> list.fold(0L) { acc, v -> acc + v.amountIqd } }

    val uniqueInvoices = invoices.distinctBy { it.id }
    val scopedInvoices = if (effectiveYearId == null) {
      uniqueInvoices
    } else {
      uniqueInvoices.filter { it.academicYearId == effectiveYearId }
    }

    val evaluatedInvoices = scopedInvoices.map { inv ->
      val actualPaid = paidByInvoiceId[inv.id] ?: 0L
      val isCancelled = inv.status == InvoiceStatus.CANCELLED
      val remaining = if (isCancelled) 0L else (inv.netAmountIqd - actualPaid).coerceAtLeast(0L)
      val derivedStatus = IqdMoneyUtils.computeInvoiceStatus(
        netAmountIqd = inv.netAmountIqd,
        paidIqd = actualPaid,
        isCancelled = isCancelled,
      )
      EvaluatedInvoice(
        invoice = inv,
        grossIqd = inv.grossAmountIqd,
        discountIqd = inv.discountIqd,
        netDueIqd = inv.netAmountIqd,
        paidIqd = actualPaid,
        remainingIqd = remaining,
        derivedStatus = derivedStatus,
      )
    }

    val invoicesByStudentId = evaluatedInvoices.groupBy { it.invoice.studentId }
    val studentById = students.associateBy { it.studentId }
    val gradeById = grades.associateBy { it.id }
    val sectionById = sections.associateBy { it.id }

    // Decide which sections belong in the browsable hierarchy for this view.
    val candidateSections = sections.filter { sec ->
      effectiveYearId == null || sec.academicYearId == effectiveYearId
    }
    val candidateSectionIds = candidateSections.map { it.id }.toSet()

    // Assign every evaluated invoice's studentId to EXACTLY ONE bucket:
    // either a matching (grade, section) present in candidateSections, or `unassigned`.
    val studentIdsBySectionId = mutableMapOf<String, MutableSet<String>>()
    val unassignedStudentIds = linkedSetOf<String>()

    // 1. First include active non-archived directory students inside their current section
    //    (so accountants can also browse students with zero invoices in that year).
    for (st in students) {
      if (!st.isArchived && st.sectionId in candidateSectionIds && st.gradeLevelId in gradeById) {
        studentIdsBySectionId.getOrPut(st.sectionId) { linkedSetOf() }.add(st.studentId)
      }
    }

    // 2. Place every student who actually has invoices in this scope into EXACTLY ONE place:
    //    their current section if present and consistent, otherwise unassigned.
    for (studentId in invoicesByStudentId.keys) {
      val st = studentById[studentId]
      val targetSec = st?.let { sectionById[it.sectionId] }
      val targetGrade = st?.let { gradeById[it.gradeLevelId] }
      val placedInCandidate = st != null &&
        targetSec != null &&
        targetGrade != null &&
        targetSec.id in candidateSectionIds &&
        targetSec.gradeLevelId == targetGrade.id

      if (placedInCandidate) {
        studentIdsBySectionId.getOrPut(st!!.sectionId) { linkedSetOf() }.add(studentId)
      } else {
        unassignedStudentIds.add(studentId)
      }
    }

    val orderedGrades = GradeOrderingHelper.sortGradeLevels(grades)
    val sectionsByGradeId = GradeOrderingHelper.sortSections(candidateSections).groupBy { it.gradeLevelId }

    val gradeOverviews = orderedGrades.mapNotNull { grade ->
      val gradeSections = sectionsByGradeId[grade.id].orEmpty()
      val sectionOverviews = gradeSections.map { sec ->
        val secStudentIds = studentIdsBySectionId[sec.id].orEmpty()
        val rows = secStudentIds.map { sid ->
          val st = studentById[sid]
          val stInvoices = invoicesByStudentId[sid].orEmpty()
          StudentFinancialDirectoryRow(
            studentId = sid,
            studentName = st?.fullName ?: stInvoices.firstOrNull()?.invoice?.studentName ?: sid,
            studentCode = st?.studentCode ?: stInvoices.firstOrNull()?.invoice?.studentCode.orEmpty(),
            gradeLevelId = grade.id,
            gradeLevelNameAr = grade.nameAr,
            sectionId = sec.id,
            sectionNameAr = sec.nameAr,
            academicYearId = sec.academicYearId,
            isArchived = st?.isArchived ?: false,
            isMissingStudentRecord = st == null,
            money = rollup(stInvoices),
          )
        }.sortedWith(
          compareBy<StudentFinancialDirectoryRow>(
            { !it.money.hasData },
            { it.isArchived },
            { it.studentName },
            { it.studentCode },
          ),
        )

        val sectionInvoices = secStudentIds.flatMap { invoicesByStudentId[it].orEmpty() }
        SectionFinancialOverview(
          sectionId = sec.id,
          sectionNameAr = sec.nameAr,
          gradeLevelId = grade.id,
          gradeLevelNameAr = grade.nameAr,
          academicYearId = sec.academicYearId,
          academicYearLabel = sec.academicYearLabel,
          isArchived = sec.isArchived,
          money = rollup(sectionInvoices),
          students = rows,
        )
      }

      val hasVisibleSections = sectionOverviews.any { !it.isArchived || it.money.hasData || it.money.statusBreakdown.cancelledCount > 0 }
      if (grade.isArchived && !hasVisibleSections) {
        return@mapNotNull null
      }
      val gradeInvoices = sectionOverviews.flatMap { sec ->
        sec.students.flatMap { invoicesByStudentId[it.studentId].orEmpty() }
      }
      GradeFinancialOverview(
        gradeLevelId = grade.id,
        gradeLevelNameAr = grade.nameAr,
        stageType = grade.stageType,
        sortOrder = grade.sortOrder,
        isArchived = grade.isArchived,
        money = rollup(gradeInvoices),
        sections = sectionOverviews,
      )
    }

    val unassignedRows = unassignedStudentIds.map { sid ->
      val st = studentById[sid]
      val stInvoices = invoicesByStudentId[sid].orEmpty()
      val currentGradeName = st?.let { gradeById[it.gradeLevelId]?.nameAr } ?: "غير مصنف"
      val currentSectionName = st?.let { sectionById[it.sectionId]?.nameAr } ?: "خارج الشُعب الحالية"
      StudentFinancialDirectoryRow(
        studentId = sid,
        studentName = st?.fullName ?: stInvoices.firstOrNull()?.invoice?.studentName ?: sid,
        studentCode = st?.studentCode ?: stInvoices.firstOrNull()?.invoice?.studentCode.orEmpty(),
        gradeLevelId = st?.gradeLevelId,
        gradeLevelNameAr = currentGradeName,
        sectionId = st?.sectionId,
        sectionNameAr = currentSectionName,
        academicYearId = st?.academicYearId,
        isArchived = st?.isArchived ?: false,
        isMissingStudentRecord = st == null,
        money = rollup(stInvoices),
      )
    }.sortedWith(compareBy<StudentFinancialDirectoryRow>({ it.studentName }, { it.studentCode }))

    val unassignedInvoices = unassignedStudentIds.flatMap { invoicesByStudentId[it].orEmpty() }
    val unassignedMoney = rollup(unassignedInvoices)
    val schoolMoney = rollup(evaluatedInvoices)

    return HierarchicalFinancialOverviewSnapshot(
      schoolType = schoolType,
      capabilities = capabilities,
      selectedAcademicYearId = effectiveYearId,
      selectedAcademicYearLabel = yearLabel,
      availableYears = orderedYears,
      hasLegacyTuitionHistory = hasLegacyTuitionHistory,
      standaloneReceiptsIqd = standalonePostedReceipts.fold(0L) { acc, v -> acc + v.amountIqd },
      standaloneReceiptsCount = standalonePostedReceipts.size,
      standalonePaymentsIqd = standalonePostedPayments.fold(0L) { acc, v -> acc + v.amountIqd },
      standalonePaymentsCount = standalonePostedPayments.size,
      reversedVouchersCount = reversedCount,
      schoolMoney = schoolMoney,
      grades = gradeOverviews,
      unassignedStudents = unassignedRows,
      unassignedMoney = unassignedMoney,
    )
  }

  private fun rollup(invoices: List<EvaluatedInvoice>): FinancialMoneyRollup {
    if (invoices.isEmpty()) return FinancialMoneyRollup.EMPTY

    var gross = 0L
    var discount = 0L
    var netDue = 0L
    var paid = 0L
    var remaining = 0L
    var paidCount = 0
    var partialCount = 0
    var unpaidCount = 0
    var waivedCount = 0
    var cancelledCount = 0
    val activeStudentIds = hashSetOf<String>()

    for (item in invoices) {
      if (item.isCancelled) {
        cancelledCount++
        continue
      }
      activeStudentIds.add(item.invoice.studentId)
      gross += item.grossIqd
      discount += item.discountIqd
      netDue += item.netDueIqd
      paid += item.paidIqd
      remaining += item.remainingIqd
      when (item.derivedStatus) {
        InvoiceStatus.PAID -> paidCount++
        InvoiceStatus.PARTIALLY_PAID -> partialCount++
        InvoiceStatus.UNPAID -> unpaidCount++
        InvoiceStatus.WAIVED -> waivedCount++
        InvoiceStatus.CANCELLED -> cancelledCount++
      }
    }

    val activeCount = paidCount + partialCount + unpaidCount + waivedCount
    val rate = if (activeCount == 0 || netDue <= 0L) {
      null
    } else {
      (paid.toDouble() / netDue.toDouble()) * 100.0
    }

    return FinancialMoneyRollup(
      studentsWithRecordsCount = activeStudentIds.size,
      activeInvoicesCount = activeCount,
      grossIqd = gross,
      discountIqd = discount,
      netDueIqd = netDue,
      paidIqd = paid,
      remainingIqd = remaining,
      collectionRatePercent = rate,
      statusBreakdown = InvoiceStatusBreakdown(
        paidCount = paidCount,
        partialCount = partialCount,
        unpaidCount = unpaidCount,
        waivedCount = waivedCount,
        cancelledCount = cancelledCount,
      ),
    )
  }
}
