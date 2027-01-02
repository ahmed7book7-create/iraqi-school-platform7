package com.iraqischool.platform.local.model

import com.iraqischool.platform.core.model.SchoolRole
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

// ============================================================
// Section 7: Financial Management Models (IQD Exact Integer)
// ============================================================

enum class FinanceCategoryType(val labelAr: String) {
  INCOME("إيرادات"),
  EXPENSE("مصروفات"),
  TUITION_FEE("رسوم وأقساط"),
}

enum class VoucherType(val labelAr: String) {
  RECEIPT("سند قبض"),
  PAYMENT("سند صرف"),
  REVERSAL("قيد عكسي"),
}

enum class VoucherStatus(val labelAr: String) {
  POSTED("معتمد ومُرحّل"),
  REVERSED("معكوس محاسبياً"),
}

enum class PaymentMethod(val labelAr: String) {
  CASH("نقداً"),
  BANK_TRANSFER("تحويل مصرفي (سجل يدوي)"),
  CHEQUE("صك"),
}

enum class InvoiceStatus(val labelAr: String) {
  UNPAID("غير مسددة"),
  PARTIALLY_PAID("مسددة جزئياً"),
  PAID("مسددة بالكامل"),
  WAIVED("معفاة بخصم كامل"),
  CANCELLED("ملغاة"),
}

data class FinanceCategoryModel(
  val id: String,
  val schoolId: String,
  val code: String,
  val nameAr: String,
  val categoryType: FinanceCategoryType,
  val description: String,
  val isArchived: Boolean,
  val isDemoData: Boolean,
)

data class StudentInvoiceModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val academicYearLabel: String,
  val studentId: String,
  val studentName: String,
  val studentCode: String,
  val categoryId: String,
  val categoryNameAr: String,
  val invoiceNumber: String,
  val title: String,
  val dueDateIso: String,
  val grossAmountIqd: Long,
  val discountIqd: Long,
  val netAmountIqd: Long,
  val paidIqd: Long,
  val remainingIqd: Long,
  val status: InvoiceStatus,
  val cancelReasonAr: String?,
  val isArchived: Boolean,
  val isDemoData: Boolean,
)

data class FinancialVoucherModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val academicYearLabel: String,
  val voucherNumber: String,
  val voucherType: VoucherType,
  val categoryId: String,
  val categoryNameAr: String,
  val invoiceId: String?,
  val invoiceNumber: String?,
  val studentId: String?,
  val studentName: String?,
  val partyName: String,
  val amountIqd: Long,
  val paymentMethod: PaymentMethod,
  val transactionDateIso: String,
  val referenceNote: String,
  val status: VoucherStatus,
  val reversedByVoucherId: String?,
  val reversesVoucherId: String?,
  val reversalReasonAr: String?,
  val isArchived: Boolean,
  val createdByRole: SchoolRole,
  val isDemoData: Boolean,
)

data class CategoryFinancialTotal(
  val categoryId: String,
  val categoryNameAr: String,
  val categoryType: FinanceCategoryType,
  val postedTotalIqd: Long,
  val entriesCount: Int,
)

data class TuitionFinanceSummary(
  val totalInvoicedNetIqd: Long = 0L,
  val totalCollectedOnInvoicesIqd: Long = 0L,
  val totalOutstandingIqd: Long = 0L,
)

data class FinancialReportSummary(
  val totalRevenueIqd: Long = 0L,
  val totalExpensesIqd: Long = 0L,
  val netBalanceIqd: Long = 0L,
  val totalInvoicedNetIqd: Long = 0L,
  val totalCollectedOnInvoicesIqd: Long = 0L,
  val totalOutstandingIqd: Long = 0L,
  val activeVouchersCount: Int = 0,
  val reversedVouchersCount: Int = 0,
  val categoryTotals: List<CategoryFinancialTotal> = emptyList(),
  val tuitionSummary: TuitionFinanceSummary? = null,
)

/**
 * Exact integer IQD currency validator and formatter.
 * Avoids floating-point rounding drift completely while strictly rejecting negatives,
 * non-numeric values, decimals on IQD, NaN/Infinity, and overflow.
 */
object IqdMoneyUtils {
  private const val MAX_SINGLE_AMOUNT_IQD = 100_000_000_000L // 100 billion IQD safety ceiling
  private val GROUPING_FORMAT = DecimalFormat("#,###", DecimalFormatSymbols(Locale.US))

  fun parsePositiveIqd(raw: String): Long? {
    val cleaned = raw.trim().replace(",", "").replace(" ", "")
    if (cleaned.isEmpty()) return null
    val value = cleaned.toLongOrNull() ?: return null
    if (value <= 0L || value > MAX_SINGLE_AMOUNT_IQD) return null
    return value
  }

  fun parseNonNegativeIqd(raw: String): Long? {
    val cleaned = raw.trim().replace(",", "").replace(" ", "")
    if (cleaned.isEmpty()) return 0L
    val value = cleaned.toLongOrNull() ?: return null
    if (value < 0L || value > MAX_SINGLE_AMOUNT_IQD) return null
    return value
  }

  fun isValidPositiveAmount(amountIqd: Long): Boolean =
    amountIqd in 1L..MAX_SINGLE_AMOUNT_IQD

  fun isValidDiscount(grossIqd: Long, discountIqd: Long): Boolean =
    isValidPositiveAmount(grossIqd) && discountIqd in 0L..grossIqd

  fun safeAdd(a: Long, b: Long): Long = Math.addExact(a, b)

  fun computeInvoiceStatus(
    netAmountIqd: Long,
    paidIqd: Long,
    isCancelled: Boolean,
  ): InvoiceStatus = when {
    isCancelled -> InvoiceStatus.CANCELLED
    netAmountIqd <= 0L && paidIqd <= 0L -> InvoiceStatus.WAIVED
    paidIqd <= 0L -> InvoiceStatus.UNPAID
    paidIqd >= netAmountIqd -> InvoiceStatus.PAID
    else -> InvoiceStatus.PARTIALLY_PAID
  }

  fun computeReport(
    categories: List<FinanceCategoryModel>,
    invoices: List<StudentInvoiceModel>,
    vouchers: List<FinancialVoucherModel>,
    includeTuitionMetrics: Boolean = true,
  ): FinancialReportSummary {
    val tuitionCategoryIds = if (includeTuitionMetrics) {
      emptySet()
    } else {
      categories.filter { it.categoryType == FinanceCategoryType.TUITION_FEE }.map { it.id }.toSet()
    }
    val scopedCategories = if (includeTuitionMetrics) {
      categories
    } else {
      categories.filter { it.categoryType != FinanceCategoryType.TUITION_FEE }
    }
    val scopedVouchers = if (includeTuitionMetrics) {
      vouchers
    } else {
      vouchers.filter { it.invoiceId == null && it.categoryId !in tuitionCategoryIds }
    }

    val postedReceipts = scopedVouchers.filter { it.voucherType == VoucherType.RECEIPT && it.status == VoucherStatus.POSTED }
    val postedPayments = scopedVouchers.filter { it.voucherType == VoucherType.PAYMENT && it.status == VoucherStatus.POSTED }
    val totalRevenue = postedReceipts.fold(0L) { acc, v -> acc + v.amountIqd }
    val totalExpenses = postedPayments.fold(0L) { acc, v -> acc + v.amountIqd }

    val tuitionSummary = if (includeTuitionMetrics) {
      val activeInvoices = invoices.filter { it.status != InvoiceStatus.CANCELLED }
      TuitionFinanceSummary(
        totalInvoicedNetIqd = activeInvoices.fold(0L) { acc, i -> acc + i.netAmountIqd },
        totalCollectedOnInvoicesIqd = activeInvoices.fold(0L) { acc, i -> acc + i.paidIqd },
        totalOutstandingIqd = activeInvoices.fold(0L) { acc, i -> acc + i.remainingIqd },
      )
    } else {
      null
    }

    val catTotals = scopedCategories.mapNotNull { cat ->
      val matching = scopedVouchers.filter {
        it.categoryId == cat.id &&
          it.status == VoucherStatus.POSTED &&
          it.voucherType != VoucherType.REVERSAL
      }
      if (matching.isEmpty()) null else CategoryFinancialTotal(
        categoryId = cat.id,
        categoryNameAr = cat.nameAr,
        categoryType = cat.categoryType,
        postedTotalIqd = matching.fold(0L) { acc, v -> acc + v.amountIqd },
        entriesCount = matching.size,
      )
    }.sortedByDescending { it.postedTotalIqd }

    return FinancialReportSummary(
      totalRevenueIqd = totalRevenue,
      totalExpensesIqd = totalExpenses,
      netBalanceIqd = totalRevenue - totalExpenses,
      totalInvoicedNetIqd = tuitionSummary?.totalInvoicedNetIqd ?: 0L,
      totalCollectedOnInvoicesIqd = tuitionSummary?.totalCollectedOnInvoicesIqd ?: 0L,
      totalOutstandingIqd = tuitionSummary?.totalOutstandingIqd ?: 0L,
      activeVouchersCount = scopedVouchers.count { it.status == VoucherStatus.POSTED && it.voucherType != VoucherType.REVERSAL },
      reversedVouchersCount = scopedVouchers.count { it.status == VoucherStatus.REVERSED },
      categoryTotals = catTotals,
      tuitionSummary = tuitionSummary,
    )
  }

  fun formatIqd(amountIqd: Long): String {
    val sign = if (amountIqd < 0L) "-" else ""
    val absVal = if (amountIqd == Long.MIN_VALUE) 0L else kotlin.math.abs(amountIqd)
    return "$sign${GROUPING_FORMAT.format(absVal)} د.ع"
  }
}

// ============================================================
// Section 8: Educational Tools Models (3 Approved Tools Only)
// 1) Lesson Plans  2) Question Bank  3) Classroom Assessment Notes
// ============================================================

enum class LessonPlanStatus(val labelAr: String) {
  DRAFT("مسودة"),
  READY("جاهزة للتدريس"),
  DELIVERED("تم التدريس"),
}

enum class QuestionType(val labelAr: String) {
  MULTIPLE_CHOICE("اختيار من متعدد"),
  TRUE_FALSE("صح أو خطأ"),
  SHORT_ANSWER("إجابة قصيرة"),
  ESSAY("سؤال مقالي"),
}

enum class QuestionDifficulty(val labelAr: String) {
  EASY("سهل"),
  MEDIUM("متوسط"),
  HARD("صعب"),
}

enum class AssessmentNoteCategory(val labelAr: String) {
  PARTICIPATION("مشاركة صفية"),
  UNDERSTANDING("فهم واستيعاب"),
  BEHAVIOR("سلوك وانضباط"),
  FOLLOW_UP("متابعة علاجية"),
  EXCELLENCE("تميز وتفوق"),
}

data class LessonPlanModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val academicYearLabel: String,
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val subjectId: String,
  val subjectNameAr: String,
  val sectionId: String?,
  val sectionNameAr: String?,
  val title: String,
  val unitName: String,
  val lessonDateIso: String,
  val durationMinutes: Int,
  val objectives: String,
  val activities: String,
  val homework: String,
  val status: LessonPlanStatus,
  val isArchived: Boolean,
  val isDemoData: Boolean,
  val createdByRole: SchoolRole,
)

data class BankQuestionModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val subjectId: String,
  val subjectNameAr: String,
  val questionText: String,
  val questionType: QuestionType,
  val difficulty: QuestionDifficulty,
  val optionsText: String,
  val correctAnswer: String,
  val marks: Double,
  val isArchived: Boolean,
  val isDemoData: Boolean,
  val createdByRole: SchoolRole,
)

data class ClassroomAssessmentNoteModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val gradeLevelId: String,
  val gradeLevelNameAr: String,
  val sectionId: String,
  val sectionNameAr: String,
  val subjectId: String,
  val subjectNameAr: String,
  val studentId: String,
  val studentName: String,
  val studentCode: String,
  val noteDateIso: String,
  val category: AssessmentNoteCategory,
  val rating: Int,
  val observation: String,
  val recommendedAction: String,
  val isArchived: Boolean,
  val isDemoData: Boolean,
  val createdByRole: SchoolRole,
)
