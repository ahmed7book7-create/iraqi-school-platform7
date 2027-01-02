package com.iraqischool.platform.local.security

import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.SchoolType

/**
 * Pure capability flags derived strictly from [SchoolType].
 *
 * Kept intentionally separate from [LocalPermissionPolicy] (RBAC):
 * - [LocalPermissionPolicy] answers: WHO may act on a module?
 * - [SchoolTypePolicy] answers: WHICH features are enabled for this school type?
 */
data class SchoolCapabilities(
  val schoolType: SchoolType,
  val financialModuleEnabled: Boolean = true,
  val generalIncomeAndExpensesEnabled: Boolean = true,
  val vouchersAndReversalsEnabled: Boolean = true,
  val tuitionFeesEnabled: Boolean,
  val studentInvoicesEnabled: Boolean,
  val tuitionDiscountsEnabled: Boolean,
  val installmentPlansEnabled: Boolean,
  val tuitionReportsEnabled: Boolean,
) {
  val allowedNewCategoryTypes: List<FinanceCategoryType>
    get() = if (tuitionFeesEnabled) {
      listOf(FinanceCategoryType.INCOME, FinanceCategoryType.EXPENSE, FinanceCategoryType.TUITION_FEE)
    } else {
      listOf(FinanceCategoryType.INCOME, FinanceCategoryType.EXPENSE)
    }

  fun isCategoryTypeAllowedForNewEntries(categoryType: FinanceCategoryType): Boolean =
    categoryType != FinanceCategoryType.TUITION_FEE || tuitionFeesEnabled
}

object SchoolTypePolicy {

  private val PRIVATE_CAPABILITIES = SchoolCapabilities(
    schoolType = SchoolType.PRIVATE,
    financialModuleEnabled = true,
    generalIncomeAndExpensesEnabled = true,
    vouchersAndReversalsEnabled = true,
    tuitionFeesEnabled = true,
    studentInvoicesEnabled = true,
    tuitionDiscountsEnabled = true,
    installmentPlansEnabled = true, // Reserved for future scheduled installment engine
    tuitionReportsEnabled = true,
  )

  private val GOVERNMENT_CAPABILITIES = SchoolCapabilities(
    schoolType = SchoolType.GOVERNMENT,
    financialModuleEnabled = true,
    generalIncomeAndExpensesEnabled = true,
    vouchersAndReversalsEnabled = true,
    tuitionFeesEnabled = false,
    studentInvoicesEnabled = false,
    tuitionDiscountsEnabled = false,
    installmentPlansEnabled = false,
    tuitionReportsEnabled = false,
  )

  fun capabilitiesFor(schoolType: SchoolType): SchoolCapabilities = when (schoolType) {
    SchoolType.PRIVATE -> PRIVATE_CAPABILITIES
    SchoolType.GOVERNMENT -> GOVERNMENT_CAPABILITIES
  }

  /**
   * Strict fail-closed resolver for database wire values.
   * Returns null if the persisted string is missing or unrecognized — callers enforcing writes
   * MUST reject operations when this returns null.
   */
  fun resolveOrNull(rawSchoolType: String?): SchoolCapabilities? {
    val parsed = SchoolType.fromWireValue(rawSchoolType) ?: return null
    return capabilitiesFor(parsed)
  }

  /**
   * Restrictive fail-closed fallback for UI read paths: unrecognized values degrade to GOVERNMENT
   * so tuition features are never accidentally unlocked.
   */
  fun resolveRestrictive(rawSchoolType: String?): SchoolCapabilities =
    resolveOrNull(rawSchoolType) ?: GOVERNMENT_CAPABILITIES

  const val TUITION_DISABLED_REASON_AR =
    "نظام الأقساط الدراسية وفواتير الطلاب معطّل لأن هذه المدرسة مهيأة كمدرسة حكومية."

  const val TUITION_CATEGORY_DISABLED_REASON_AR =
    "لا يمكن إنشاء بند «رسوم وأقساط» في المدرسة الحكومية؛ البنود المتاحة هي الإيرادات العامة والمصروفات فقط."

  const val TUITION_VOUCHER_DISABLED_REASON_AR =
    "لا يمكن تسجيل سند قبض جديد مرتبط ببند «رسوم وأقساط» في المدرسة الحكومية."

  const val SCHOOL_TYPE_UNKNOWN_REASON_AR =
    "تعذّر التحقق من نوع المدرسة في السجل المحلي؛ أُوقفت العملية حفاظاً على سلامة السياسة."
}
