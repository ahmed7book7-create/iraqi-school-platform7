package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.analytics.HierarchicalFinancialOverviewCalculator
import com.iraqischool.platform.local.data.db.FinanceDao
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalFinanceCategoryEntity
import com.iraqischool.platform.local.data.db.LocalFinancialVoucherEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalStudentInvoiceEntity
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.StudentDao
import com.iraqischool.platform.local.model.FinanceCategoryModel
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.FinancialReportSummary
import com.iraqischool.platform.local.model.FinancialStudentDirectoryRef
import com.iraqischool.platform.local.model.FinancialVoucherModel
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.HierarchicalFinancialOverviewSnapshot
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.LocalDateValidator
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.security.SchoolCapabilities
import com.iraqischool.platform.local.security.SchoolTypePolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.util.Locale
import java.util.UUID

data class BillingStudentOption(
  val id: String,
  val studentCode: String,
  val fullName: String,
)

data class FinancialSnapshot(
  val categories: List<FinanceCategoryModel>,
  val invoices: List<StudentInvoiceModel>,
  val vouchers: List<FinancialVoucherModel>,
  val report: FinancialReportSummary,
  val billingStudents: List<BillingStudentOption> = emptyList(),
  val schoolType: SchoolType = SchoolType.PRIVATE,
  val capabilities: SchoolCapabilities = SchoolTypePolicy.capabilitiesFor(SchoolType.PRIVATE),
  val hasLegacyTuitionHistory: Boolean = false,
)

/**
 * Local-First Repository for Section 7 (`FINANCIAL_MANAGEMENT`).
 *
 * Security & Accounting Guarantees:
 * - Strictly restricted to [SchoolRole.PRINCIPAL] and [SchoolRole.ACCOUNTANT].
 *   Every read & write denies ALL other roles (including [SchoolRole.TECH_ADMIN]) inside the Repository layer.
 * - Uses exact integer IQD (`Long`) — zero floating-point rounding drift.
 * - Posted vouchers are NEVER hard-deleted; corrections use atomic documented reversals (`REVERSAL`).
 * - Every sensitive action and denied access attempt is recorded in `local_audit_logs`.
 */
class FinancialRepository(
  private val schoolDao: LocalSchoolDao,
  private val studentDao: StudentDao,
  private val financeDao: FinanceDao,
  private val structureDao: SchoolStructureDao? = null,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) : FinancialManagementRepositoryContract {

  fun observeFinancialSnapshot(
    schoolId: String,
    actorRole: SchoolRole,
  ): Flow<LocalRepositoryResult<FinancialSnapshot>> {
    val decision = LocalPermissionPolicy.evaluate(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }
    return combine(
      schoolDao.observeSchoolById(schoolId),
      combine(
        financeDao.observeCategories(schoolId),
        financeDao.observeInvoices(schoolId),
        financeDao.observeVouchers(schoolId),
        schoolDao.observeAcademicYears(schoolId),
        studentDao.observeStudents(schoolId),
      ) { catEntities, invEntities, vchEntities, years, students ->
        FinanceRawBundle(catEntities, invEntities, vchEntities, years, students)
      },
    ) { schoolEntity, raw ->
      val caps = if (schoolEntity != null) {
        SchoolTypePolicy.resolveOrNull(schoolEntity.schoolType)
      } else {
        null
      }
      if (caps == null) {
        return@combine LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(
            role = actorRole,
            module = SchoolModule.FINANCIAL_MANAGEMENT,
            action = ModuleAction.VIEW,
            reasonAr = SchoolTypePolicy.SCHOOL_TYPE_UNKNOWN_REASON_AR,
          ),
        )
      }
      val catEntities = raw.categories
      val invEntities = raw.invoices
      val vchEntities = raw.vouchers
      val years = raw.years
      val students = raw.students
      val yearMap = years.associateBy { it.id }
      val studentMap = students.associateBy { it.id }
      val catMap = catEntities.associateBy { it.id }
      val invMap = invEntities.associateBy { it.id }

      val categories = catEntities.map { c ->
        FinanceCategoryModel(
          id = c.id,
          schoolId = c.schoolId,
          code = c.code,
          nameAr = c.nameAr,
          categoryType = runCatching { FinanceCategoryType.valueOf(c.categoryType) }.getOrDefault(FinanceCategoryType.INCOME),
          description = c.description,
          isArchived = c.isArchived,
          isDemoData = c.isDemoData,
        )
      }

      val paidByInvoice = vchEntities
        .filter { it.invoiceId != null && it.voucherType == VoucherType.RECEIPT.name && it.status == VoucherStatus.POSTED.name }
        .groupBy { it.invoiceId!! }
        .mapValues { (_, list) -> list.fold(0L) { acc, v -> acc + v.amountIqd } }

      val invoices = invEntities.map { inv ->
        val student = studentMap[inv.studentId]
        val paid = paidByInvoice[inv.id] ?: 0L
        val isCancelled = inv.status == InvoiceStatus.CANCELLED.name
        val remaining = if (isCancelled) 0L else (inv.netAmountIqd - paid).coerceAtLeast(0L)
        val derivedStatus = IqdMoneyUtils.computeInvoiceStatus(
          netAmountIqd = inv.netAmountIqd,
          paidIqd = paid,
          isCancelled = isCancelled,
        )
        StudentInvoiceModel(
          id = inv.id,
          schoolId = inv.schoolId,
          academicYearId = inv.academicYearId,
          academicYearLabel = yearMap[inv.academicYearId]?.label ?: inv.academicYearId,
          studentId = inv.studentId,
          studentName = student?.fullName ?: inv.studentId,
          studentCode = student?.studentCode ?: "",
          categoryId = inv.categoryId,
          categoryNameAr = catMap[inv.categoryId]?.nameAr ?: inv.categoryId,
          invoiceNumber = inv.invoiceNumber,
          title = inv.title,
          dueDateIso = inv.dueDateIso,
          grossAmountIqd = inv.grossAmountIqd,
          discountIqd = inv.discountIqd,
          netAmountIqd = inv.netAmountIqd,
          paidIqd = paid,
          remainingIqd = remaining,
          status = derivedStatus,
          cancelReasonAr = inv.cancelReasonAr,
          isArchived = inv.isArchived,
          isDemoData = inv.isDemoData,
        )
      }

      val vouchers = vchEntities.map { v ->
        FinancialVoucherModel(
          id = v.id,
          schoolId = v.schoolId,
          academicYearId = v.academicYearId,
          academicYearLabel = yearMap[v.academicYearId]?.label ?: v.academicYearId,
          voucherNumber = v.voucherNumber,
          voucherType = runCatching { VoucherType.valueOf(v.voucherType) }.getOrDefault(VoucherType.RECEIPT),
          categoryId = v.categoryId,
          categoryNameAr = catMap[v.categoryId]?.nameAr ?: v.categoryId,
          invoiceId = v.invoiceId,
          invoiceNumber = v.invoiceId?.let { invMap[it]?.invoiceNumber },
          studentId = v.studentId,
          studentName = v.studentId?.let { studentMap[it]?.fullName },
          partyName = v.partyName,
          amountIqd = v.amountIqd,
          paymentMethod = runCatching { PaymentMethod.valueOf(v.paymentMethod) }.getOrDefault(PaymentMethod.CASH),
          transactionDateIso = v.transactionDateIso,
          referenceNote = v.referenceNote,
          status = runCatching { VoucherStatus.valueOf(v.status) }.getOrDefault(VoucherStatus.POSTED),
          reversedByVoucherId = v.reversedByVoucherId,
          reversesVoucherId = v.reversesVoucherId,
          reversalReasonAr = v.reversalReasonAr,
          isArchived = v.isArchived,
          createdByRole = runCatching { SchoolRole.valueOf(v.createdByRole) }.getOrDefault(SchoolRole.ACCOUNTANT),
          isDemoData = v.isDemoData,
        )
      }

      val billingStudents = if (caps.studentInvoicesEnabled) {
        students
          .filter { !it.isArchived }
          .map { BillingStudentOption(id = it.id, studentCode = it.studentCode, fullName = it.fullName) }
      } else {
        emptyList()
      }
      val hasLegacyTuitionHistory = !caps.tuitionFeesEnabled && (
        invoices.isNotEmpty() || categories.any { it.categoryType == FinanceCategoryType.TUITION_FEE }
        )
      val report = IqdMoneyUtils.computeReport(
        categories = categories,
        invoices = invoices,
        vouchers = vouchers,
        includeTuitionMetrics = caps.tuitionReportsEnabled,
      )
      LocalRepositoryResult.Success(
        FinancialSnapshot(
          categories = categories,
          invoices = invoices,
          vouchers = vouchers,
          report = report,
          billingStudents = billingStudents,
          schoolType = caps.schoolType,
          capabilities = caps,
          hasLegacyTuitionHistory = hasLegacyTuitionHistory,
        ),
      )
    }
  }

  /**
   * Observes a single student's read-only financial statement by reusing
   * [observeFinancialSnapshot] without duplicating SQL or payment calculation logic.
   *
   * Strictly enforces [SchoolModule.FINANCIAL_MANAGEMENT] VIEW permissions (only PRINCIPAL
   * and ACCOUNTANT) and [SchoolTypePolicy].
   */
  fun observeStudentFinancialStatement(
    schoolId: String,
    actorRole: SchoolRole,
    studentId: String,
  ): Flow<LocalRepositoryResult<com.iraqischool.platform.local.model.StudentFinancialStatement>> {
    val decision = LocalPermissionPolicy.evaluate(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }
    return combine(
      observeFinancialSnapshot(schoolId, actorRole),
      studentDao.observeStudents(schoolId),
    ) { snapshotRes, students ->
      when (snapshotRes) {
        is LocalRepositoryResult.Success -> {
          val snap = snapshotRes.data
          val student = students.firstOrNull { it.id == studentId }
          val fallbackInvoice = snap.invoices.firstOrNull { it.studentId == studentId }
          val resolvedName = student?.fullName ?: fallbackInvoice?.studentName
          val resolvedCode = student?.studentCode ?: fallbackInvoice?.studentCode.orEmpty()
          if (resolvedName == null) {
            LocalRepositoryResult.NotFound("تعذّر العثور على سجل الطالب المطلوب.")
          } else {
            LocalRepositoryResult.Success(
              com.iraqischool.platform.local.model.buildStudentFinancialStatement(
                studentId = studentId,
                studentName = resolvedName,
                studentCode = resolvedCode,
                allInvoices = snap.invoices,
                allVouchers = snap.vouchers,
                schoolType = snap.schoolType,
                capabilities = snap.capabilities,
              ),
            )
          }
        }
        is LocalRepositoryResult.Denied -> snapshotRes
        is LocalRepositoryResult.NotFound -> snapshotRes
        is LocalRepositoryResult.ValidationError -> snapshotRes
        is LocalRepositoryResult.Failure -> snapshotRes
      }
    }
  }

  /**
   * Observes the Phase 3B hierarchical financial overview (`School -> Grade -> Section -> Student`)
   * by reusing [observeFinancialSnapshot] and [HierarchicalFinancialOverviewCalculator].
   *
   * Security & Scope Guarantees:
   * - Enforces `FINANCIAL_MANAGEMENT VIEW` (`PRINCIPAL` and `ACCOUNTANT` only).
   * - Projects ONLY minimal student directory fields ([FinancialStudentDirectoryRef]) without
   *   granting `STUDENT_MANAGEMENT` or exposing academic, attendance, grades, or guardian data.
   * - Enforces [SchoolTypePolicy]: `GOVERNMENT` schools receive an empty tuition overview.
   */
  fun observeHierarchicalFinancialOverview(
    schoolId: String,
    actorRole: SchoolRole,
    selectedAcademicYearId: String? = null,
  ): Flow<LocalRepositoryResult<HierarchicalFinancialOverviewSnapshot>> {
    val decision = LocalPermissionPolicy.evaluate(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }
    val gradesFlow = structureDao?.observeGradeLevels(schoolId) ?: flowOf(emptyList())
    val sectionsFlow = structureDao?.observeSections(schoolId) ?: flowOf(emptyList())
    return combine(
      observeFinancialSnapshot(schoolId, actorRole),
      schoolDao.observeAcademicYears(schoolId),
      gradesFlow,
      sectionsFlow,
      studentDao.observeStudents(schoolId),
    ) { snapshotRes, yearEntities, gradeEntities, sectionEntities, studentEntities ->
      when (snapshotRes) {
        is LocalRepositoryResult.Success -> {
          val snap = snapshotRes.data
          val yearModels = yearEntities.map { y ->
            LocalAcademicYear(
              id = y.id,
              schoolId = y.schoolId,
              label = y.label,
              startDateIso = y.startDateIso,
              endDateIso = y.endDateIso,
              isCurrent = y.isCurrent,
              isArchived = y.isArchived,
              createdAtEpochMs = y.createdAtEpochMs,
            )
          }
          val yearLabelById = yearModels.associate { it.id to it.label }
          val gradeModels = gradeEntities.map { g ->
            GradeLevelModel(
              id = g.id,
              schoolId = g.schoolId,
              nameAr = g.nameAr,
              stageType = g.stageType,
              sortOrder = g.sortOrder,
              isArchived = g.isArchived,
            )
          }
          val gradeNameById = gradeModels.associate { it.id to it.nameAr }
          val sectionModels = sectionEntities.map { s ->
            SectionModel(
              id = s.id,
              schoolId = s.schoolId,
              academicYearId = s.academicYearId,
              academicYearLabel = yearLabelById[s.academicYearId] ?: s.academicYearId,
              gradeLevelId = s.gradeLevelId,
              gradeLevelNameAr = gradeNameById[s.gradeLevelId] ?: s.gradeLevelId,
              nameAr = s.nameAr,
              capacity = s.capacity,
              roomLabel = s.roomLabel,
              isArchived = s.isArchived,
            )
          }
          val directoryRefs = studentEntities.map { st ->
            FinancialStudentDirectoryRef(
              studentId = st.id,
              studentCode = st.studentCode,
              fullName = st.fullName,
              academicYearId = st.academicYearId,
              gradeLevelId = st.gradeLevelId,
              sectionId = st.sectionId,
              isArchived = st.isArchived,
            )
          }
          LocalRepositoryResult.Success(
            HierarchicalFinancialOverviewCalculator.compute(
              schoolType = snap.schoolType,
              capabilities = snap.capabilities,
              academicYears = yearModels,
              selectedAcademicYearId = selectedAcademicYearId,
              grades = gradeModels,
              sections = sectionModels,
              students = directoryRefs,
              invoices = snap.invoices,
              vouchers = snap.vouchers,
              hasLegacyTuitionHistory = snap.hasLegacyTuitionHistory,
            ),
          )
        }
        is LocalRepositoryResult.Denied -> snapshotRes
        is LocalRepositoryResult.NotFound -> snapshotRes
        is LocalRepositoryResult.ValidationError -> snapshotRes
        is LocalRepositoryResult.Failure -> snapshotRes
      }
    }
  }

  suspend fun createCategory(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    code: String,
    nameAr: String,
    categoryType: FinanceCategoryType,
    description: String = "",
  ): LocalRepositoryResult<String> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.CREATE, "CREATE_FIN_CATEGORY")?.let { return it }
    val cleanCode = code.trim().uppercase(Locale.ROOT)
    val cleanName = nameAr.trim()
    if (cleanCode.length < 2 || cleanName.length < 2) {
      return LocalRepositoryResult.ValidationError("يرجى إدخال رمز واسم واضحين للبند المالي.")
    }
    return runSafeDbWrite(
      operation = "createCategory",
      onConstraint = { LocalRepositoryResult.ValidationError("رمز البند المالي «$cleanCode» مستخدم مسبقاً.") },
    ) {
      val caps = resolveCapabilitiesOrDeny(schoolId, actorRole, actorProfileId, ModuleAction.CREATE, "CREATE_FIN_CATEGORY")
        ?: return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.CREATE, SchoolTypePolicy.SCHOOL_TYPE_UNKNOWN_REASON_AR),
        )
      if (!caps.isCategoryTypeAllowedForNewEntries(categoryType)) {
        audit(schoolId, actorProfileId, actorRole, "CREATE_FIN_CATEGORY_BLOCKED_BY_SCHOOL_TYPE", false, SchoolTypePolicy.TUITION_CATEGORY_DISABLED_REASON_AR)
        return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.CREATE, SchoolTypePolicy.TUITION_CATEGORY_DISABLED_REASON_AR),
        )
      }
      if (financeDao.getCategoryByCode(schoolId, cleanCode) != null) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("رمز البند المالي «$cleanCode» مستخدم مسبقاً.")
      }
      val now = nowEpochMsProvider()
      val id = "fcat_${UUID.randomUUID().toString().take(10)}"
      financeDao.insertCategory(
        LocalFinanceCategoryEntity(
          id = id,
          schoolId = schoolId,
          code = cleanCode,
          nameAr = cleanName,
          categoryType = categoryType.name,
          description = description.trim(),
          isArchived = false,
          isDemoData = false,
          createdAtEpochMs = now,
          updatedAtEpochMs = now,
        ),
      )
      audit(schoolId, actorProfileId, actorRole, "CREATE_FIN_CATEGORY", true, "إنشاء بند مالي «$cleanName» ($cleanCode).")
      LocalRepositoryResult.Success(id)
    }
  }

  suspend fun createInvoice(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    academicYearId: String,
    studentId: String,
    categoryId: String,
    title: String,
    dueDateIso: String,
    grossAmountIqd: Long,
    discountIqd: Long = 0L,
  ): LocalRepositoryResult<String> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.CREATE, "CREATE_INVOICE")?.let { return it }
    if (title.trim().length < 2) {
      return LocalRepositoryResult.ValidationError("يرجى إدخال عنوان واضح للفاتورة أو القسط.")
    }
    if (!LocalDateValidator.isValidIsoDate(dueDateIso.trim())) {
      return LocalRepositoryResult.ValidationError("صيغة تاريخ الاستحقاق غير صالحة (YYYY-MM-DD).")
    }
    if (!IqdMoneyUtils.isValidPositiveAmount(grossAmountIqd)) {
      return LocalRepositoryResult.ValidationError("مبلغ الفاتورة يجب أن يكون أكبر من الصفر وبالدينار العراقي الصحيح.")
    }
    if (!IqdMoneyUtils.isValidDiscount(grossAmountIqd, discountIqd)) {
      return LocalRepositoryResult.ValidationError("الخصم يجب أن يكون صفراً أو أكثر ولا يتجاوز المبلغ الإجمالي.")
    }
    return runSafeDbWrite(operation = "createInvoice") {
      val caps = resolveCapabilitiesOrDeny(schoolId, actorRole, actorProfileId, ModuleAction.CREATE, "CREATE_INVOICE")
        ?: return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.CREATE, SchoolTypePolicy.SCHOOL_TYPE_UNKNOWN_REASON_AR),
        )
      if (!caps.studentInvoicesEnabled) {
        audit(schoolId, actorProfileId, actorRole, "CREATE_INVOICE_BLOCKED_BY_SCHOOL_TYPE", false, SchoolTypePolicy.TUITION_DISABLED_REASON_AR)
        return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.CREATE, SchoolTypePolicy.TUITION_DISABLED_REASON_AR),
        )
      }
      schoolDao.getAcademicYearById(schoolId, academicYearId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("العام الدراسي المحدد غير موجود في هذه المدرسة.")
      studentDao.getStudentById(schoolId, studentId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("الطالب المحدد غير موجود في هذه المدرسة.")
      val cat = financeDao.getCategoryById(schoolId, categoryId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("البند المالي المحدد غير موجود.")
      if (cat.categoryType != FinanceCategoryType.TUITION_FEE.name) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("فواتير الطلبة يجب أن ترتبط ببند من نوع «رسوم وأقساط».")
      }

      val net = grossAmountIqd - discountIqd
      val now = nowEpochMsProvider()
      val seq = financeDao.countInvoices(schoolId) + 1
      val invoiceNumber = "INV-${dueDateIso.take(4)}-${seq.toString().padStart(3, '0')}-${UUID.randomUUID().toString().take(3).uppercase(Locale.ROOT)}"
      val id = "inv_${UUID.randomUUID().toString().take(10)}"
      financeDao.insertInvoice(
        LocalStudentInvoiceEntity(
          id = id,
          schoolId = schoolId,
          academicYearId = academicYearId,
          studentId = studentId,
          categoryId = categoryId,
          invoiceNumber = invoiceNumber,
          title = title.trim(),
          dueDateIso = dueDateIso.trim(),
          grossAmountIqd = grossAmountIqd,
          discountIqd = discountIqd,
          netAmountIqd = net,
          status = IqdMoneyUtils.computeInvoiceStatus(net, 0L, false).name,
          cancelReasonAr = null,
          isArchived = false,
          isDemoData = false,
          createdByProfileId = actorProfileId,
          createdByRole = actorRole.name,
          createdAtEpochMs = now,
          updatedAtEpochMs = now,
        ),
      )
      audit(schoolId, actorProfileId, actorRole, "CREATE_INVOICE", true, "إنشاء فاتورة $invoiceNumber بصافي ${IqdMoneyUtils.formatIqd(net)}.")
      LocalRepositoryResult.Success(id)
    }
  }

  suspend fun recordInvoicePayment(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    invoiceId: String,
    amountIqd: Long,
    paymentMethod: PaymentMethod,
    transactionDateIso: String,
    partyName: String,
    referenceNote: String = "",
  ): LocalRepositoryResult<String> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.CREATE, "RECORD_INVOICE_PAYMENT")?.let { return it }
    if (!IqdMoneyUtils.isValidPositiveAmount(amountIqd)) {
      return LocalRepositoryResult.ValidationError("مبلغ الدفعة يجب أن يكون موجباً أكبر من الصفر.")
    }
    if (!LocalDateValidator.isValidIsoDate(transactionDateIso.trim())) {
      return LocalRepositoryResult.ValidationError("صيغة تاريخ السند غير صالحة (YYYY-MM-DD).")
    }
    return runSafeDbWrite(operation = "recordInvoicePayment") {
      val caps = resolveCapabilitiesOrDeny(schoolId, actorRole, actorProfileId, ModuleAction.CREATE, "RECORD_INVOICE_PAYMENT")
        ?: return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.CREATE, SchoolTypePolicy.SCHOOL_TYPE_UNKNOWN_REASON_AR),
        )
      if (!caps.studentInvoicesEnabled) {
        audit(schoolId, actorProfileId, actorRole, "RECORD_PAYMENT_BLOCKED_BY_SCHOOL_TYPE", false, SchoolTypePolicy.TUITION_DISABLED_REASON_AR)
        return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.CREATE, SchoolTypePolicy.TUITION_DISABLED_REASON_AR),
        )
      }
      val invoice = financeDao.getInvoiceById(schoolId, invoiceId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("الفاتورة المطلوبة غير موجودة.")
      if (invoice.status == InvoiceStatus.CANCELLED.name) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن تسجيل دفعة على فاتورة ملغاة.")
      }
      val alreadyPaid = financeDao.sumPostedPaymentsForInvoice(schoolId, invoiceId)
      if (invoice.netAmountIqd <= 0L && alreadyPaid <= 0L) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("هذه الفاتورة معفاة بخصم كامل (صافي المستحق صفر) ولا تتطلب دفعة.")
      }
      val remaining = (invoice.netAmountIqd - alreadyPaid).coerceAtLeast(0L)
      if (remaining == 0L) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("هذه الفاتورة مسددة بالكامل ولا يوجد مبلغ متبقٍ.")
      }
      if (amountIqd > remaining) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("مبلغ الدفعة (${IqdMoneyUtils.formatIqd(amountIqd)}) يتجاوز المتبقي (${IqdMoneyUtils.formatIqd(remaining)}).")
      }

      val now = nowEpochMsProvider()
      val seq = financeDao.countVouchers(schoolId) + 1
      val vchNum = "RCV-${transactionDateIso.take(4)}-${seq.toString().padStart(3, '0')}-${UUID.randomUUID().toString().take(3).uppercase(Locale.ROOT)}"
      val id = "vch_${UUID.randomUUID().toString().take(10)}"
      val newPaid = IqdMoneyUtils.safeAdd(alreadyPaid, amountIqd)
      val newStatus = IqdMoneyUtils.computeInvoiceStatus(invoice.netAmountIqd, newPaid, false)

      val entity = LocalFinancialVoucherEntity(
        id = id,
        schoolId = schoolId,
        academicYearId = invoice.academicYearId,
        voucherNumber = vchNum,
        voucherType = VoucherType.RECEIPT.name,
        categoryId = invoice.categoryId,
        invoiceId = invoice.id,
        studentId = invoice.studentId,
        partyName = partyName.trim().ifBlank { "ولي أمر الطالب" },
        amountIqd = amountIqd,
        paymentMethod = paymentMethod.name,
        transactionDateIso = transactionDateIso.trim(),
        referenceNote = referenceNote.trim(),
        status = VoucherStatus.POSTED.name,
        reversedByVoucherId = null,
        reversesVoucherId = null,
        reversalReasonAr = null,
        isArchived = false,
        isDemoData = false,
        createdByProfileId = actorProfileId,
        createdByRole = actorRole.name,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      )
      financeDao.postInvoicePaymentAtomically(entity, newStatus.name, now)
      audit(schoolId, actorProfileId, actorRole, "RECORD_INVOICE_PAYMENT", true, "سند قبض $vchNum بمبلغ ${IqdMoneyUtils.formatIqd(amountIqd)} للفاتورة ${invoice.invoiceNumber} (الحالة الجديدة: ${newStatus.labelAr}).")
      LocalRepositoryResult.Success(id)
    }
  }

  suspend fun createGeneralVoucher(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    academicYearId: String,
    voucherType: VoucherType,
    categoryId: String,
    partyName: String,
    amountIqd: Long,
    paymentMethod: PaymentMethod,
    transactionDateIso: String,
    referenceNote: String = "",
  ): LocalRepositoryResult<String> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.CREATE, "CREATE_VOUCHER")?.let { return it }
    if (voucherType == VoucherType.REVERSAL) {
      return LocalRepositoryResult.ValidationError("القيود العكسية تُنشأ فقط عبر إجراء «عكس السند الموثق».")
    }
    if (!IqdMoneyUtils.isValidPositiveAmount(amountIqd)) {
      return LocalRepositoryResult.ValidationError("مبلغ السند يجب أن يكون أكبر من الصفر.")
    }
    if (!LocalDateValidator.isValidIsoDate(transactionDateIso.trim())) {
      return LocalRepositoryResult.ValidationError("صيغة تاريخ السند غير صالحة (YYYY-MM-DD).")
    }
    if (partyName.trim().length < 2) {
      return LocalRepositoryResult.ValidationError("يرجى إدخال اسم الجهة أو المستلم/الدافع.")
    }
    return runSafeDbWrite(operation = "createGeneralVoucher") {
      val caps = resolveCapabilitiesOrDeny(schoolId, actorRole, actorProfileId, ModuleAction.CREATE, "CREATE_VOUCHER")
        ?: return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.CREATE, SchoolTypePolicy.SCHOOL_TYPE_UNKNOWN_REASON_AR),
        )
      schoolDao.getAcademicYearById(schoolId, academicYearId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("العام الدراسي غير موجود.")
      val cat = financeDao.getCategoryById(schoolId, categoryId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("البند المالي غير موجود.")
      if (voucherType == VoucherType.PAYMENT && cat.categoryType != FinanceCategoryType.EXPENSE.name) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("سند الصرف يجب أن يرتبط ببند من نوع «مصروفات».")
      }
      if (voucherType == VoucherType.RECEIPT && cat.categoryType == FinanceCategoryType.EXPENSE.name) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("سند القبض لا يمكن ربطه ببند مصروفات.")
      }
      if (cat.categoryType == FinanceCategoryType.TUITION_FEE.name && !caps.tuitionFeesEnabled) {
        audit(schoolId, actorProfileId, actorRole, "CREATE_VOUCHER_BLOCKED_BY_SCHOOL_TYPE", false, SchoolTypePolicy.TUITION_VOUCHER_DISABLED_REASON_AR)
        return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.CREATE, SchoolTypePolicy.TUITION_VOUCHER_DISABLED_REASON_AR),
        )
      }

      val now = nowEpochMsProvider()
      val seq = financeDao.countVouchers(schoolId) + 1
      val prefix = if (voucherType == VoucherType.RECEIPT) "RCV" else "PAY"
      val vchNum = "$prefix-${transactionDateIso.take(4)}-${seq.toString().padStart(3, '0')}-${UUID.randomUUID().toString().take(3).uppercase(Locale.ROOT)}"
      val id = "vch_${UUID.randomUUID().toString().take(10)}"
      financeDao.insertVoucher(
        LocalFinancialVoucherEntity(
          id = id,
          schoolId = schoolId,
          academicYearId = academicYearId,
          voucherNumber = vchNum,
          voucherType = voucherType.name,
          categoryId = categoryId,
          invoiceId = null,
          studentId = null,
          partyName = partyName.trim(),
          amountIqd = amountIqd,
          paymentMethod = paymentMethod.name,
          transactionDateIso = transactionDateIso.trim(),
          referenceNote = referenceNote.trim(),
          status = VoucherStatus.POSTED.name,
          reversedByVoucherId = null,
          reversesVoucherId = null,
          reversalReasonAr = null,
          isArchived = false,
          isDemoData = false,
          createdByProfileId = actorProfileId,
          createdByRole = actorRole.name,
          createdAtEpochMs = now,
          updatedAtEpochMs = now,
        ),
      )
      audit(schoolId, actorProfileId, actorRole, "CREATE_VOUCHER", true, "تسجيل ${voucherType.labelAr} $vchNum بمبلغ ${IqdMoneyUtils.formatIqd(amountIqd)} ($partyName).")
      LocalRepositoryResult.Success(id)
    }
  }

  /**
   * Documented reversal replacing hard deletion of posted accounting entries.
   */
  suspend fun reverseVoucher(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    voucherId: String,
    reasonAr: String,
  ): LocalRepositoryResult<String> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE, "REVERSE_VOUCHER")?.let { return it }
    val cleanReason = reasonAr.trim()
    if (cleanReason.length < 5) {
      return LocalRepositoryResult.ValidationError("يجب توثيق سبب العكس المحاسبي (5 أحرف على الأقل).")
    }
    return runSafeDbWrite(operation = "reverseVoucher") {
      val original = financeDao.getVoucherById(schoolId, voucherId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("السند المطلوب غير موجود.")
      if (original.voucherType == VoucherType.REVERSAL.name) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن عكس قيد عكسي.")
      }
      if (original.status == VoucherStatus.REVERSED.name) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("هذا السند معكوس مسبقاً ولا يمكن عكسه مرة أخرى.")
      }

      val now = nowEpochMsProvider()
      val seq = financeDao.countVouchers(schoolId) + 1
      val revNum = "REV-${original.transactionDateIso.take(4)}-${seq.toString().padStart(3, '0')}-${UUID.randomUUID().toString().take(3).uppercase(Locale.ROOT)}"
      val revId = "vch_${UUID.randomUUID().toString().take(10)}"

      val recomputedInvoiceStatus = original.invoiceId?.let { invId ->
        val inv = financeDao.getInvoiceById(schoolId, invId) ?: return@let null
        val currentPaid = financeDao.sumPostedPaymentsForInvoice(schoolId, invId)
        val adjustedPaid = (currentPaid - original.amountIqd).coerceAtLeast(0L)
        IqdMoneyUtils.computeInvoiceStatus(inv.netAmountIqd, adjustedPaid, inv.status == InvoiceStatus.CANCELLED.name).name
      }

      val reversalEntity = LocalFinancialVoucherEntity(
        id = revId,
        schoolId = schoolId,
        academicYearId = original.academicYearId,
        voucherNumber = revNum,
        voucherType = VoucherType.REVERSAL.name,
        categoryId = original.categoryId,
        invoiceId = original.invoiceId,
        studentId = original.studentId,
        partyName = original.partyName,
        amountIqd = original.amountIqd,
        paymentMethod = original.paymentMethod,
        transactionDateIso = original.transactionDateIso,
        referenceNote = "قيد عكسي للسند ${original.voucherNumber}: $cleanReason",
        status = VoucherStatus.POSTED.name,
        reversedByVoucherId = null,
        reversesVoucherId = original.id,
        reversalReasonAr = cleanReason,
        isArchived = false,
        isDemoData = false,
        createdByProfileId = actorProfileId,
        createdByRole = actorRole.name,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      )
      financeDao.reverseVoucherAtomically(
        originalId = original.id,
        reversalEntry = reversalEntity,
        reasonAr = cleanReason,
        recomputedInvoiceStatus = recomputedInvoiceStatus,
        nowEpochMs = now,
      )
      audit(schoolId, actorProfileId, actorRole, "REVERSE_VOUCHER", true, "عكس السند ${original.voucherNumber} بقيد عكسي $revNum (${IqdMoneyUtils.formatIqd(original.amountIqd)}) — السبب: $cleanReason")
      LocalRepositoryResult.Success(revId)
    }
  }

  /**
   * Explicitly refuses hard-deleting posted accounting entries to preserve full auditability.
   */
  suspend fun attemptDeleteVoucher(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    voucherId: String,
  ): LocalRepositoryResult<Unit> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.DELETE, "DELETE_VOUCHER")?.let { return it }
    audit(schoolId, actorProfileId, actorRole, "DELETE_VOUCHER_BLOCKED", false, "منع حذف السند $voucherId حفاظاً على الأثر المحاسبي؛ يجب استخدام العكس الموثق.")
    return LocalRepositoryResult.ValidationError("ممنوع حذف السندات المالية المعتمدة نهائياً؛ استخدم إجراء «عكس السند الموثق» للحفاظ على الأثر المحاسبي.")
  }

  suspend fun cancelInvoice(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    invoiceId: String,
    reasonAr: String,
  ): LocalRepositoryResult<Unit> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE, "CANCEL_INVOICE")?.let { return it }
    val cleanReason = reasonAr.trim()
    if (cleanReason.length < 5) {
      return LocalRepositoryResult.ValidationError("يجب ذكر سبب إلغاء الفاتورة (5 أحرف على الأقل).")
    }
    return runSafeDbWrite(operation = "cancelInvoice") {
      val caps = resolveCapabilitiesOrDeny(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE, "CANCEL_INVOICE")
        ?: return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.UPDATE, SchoolTypePolicy.SCHOOL_TYPE_UNKNOWN_REASON_AR),
        )
      if (!caps.studentInvoicesEnabled && actorRole != SchoolRole.PRINCIPAL) {
        val reason = "في المدرسة الحكومية يُسمح للمدير فقط بإلغاء الفاتورة التاريخية غير المدفوعة مع توثيق السبب."
        audit(schoolId, actorProfileId, actorRole, "CANCEL_LEGACY_INVOICE_DENIED", false, reason)
        return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.UPDATE, reason),
        )
      }
      val inv = financeDao.getInvoiceById(schoolId, invoiceId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("الفاتورة المطلوبة غير موجودة.")
      if (inv.status == InvoiceStatus.CANCELLED.name) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("الفاتورة ملغاة مسبقاً.")
      }
      if (financeDao.countPostedPaymentsForInvoice(schoolId, invoiceId) > 0) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يمكن إلغاء فاتورة مرتبطة بدفعات معتمدة؛ اعكس سندات القبض المرتبطة أولاً.")
      }
      financeDao.cancelInvoice(schoolId, invoiceId, InvoiceStatus.CANCELLED.name, cleanReason, nowEpochMsProvider())
      val actionLabel = if (caps.studentInvoicesEnabled) "CANCEL_INVOICE" else "CANCEL_LEGACY_INVOICE"
      val prefix = if (caps.studentInvoicesEnabled) "إلغاء الفاتورة" else "إلغاء الفاتورة التاريخية"
      audit(schoolId, actorProfileId, actorRole, actionLabel, true, "$prefix ${inv.invoiceNumber} — السبب: $cleanReason")
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun setInvoiceArchived(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    invoiceId: String,
    archived: Boolean,
  ): LocalRepositoryResult<Unit> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.ARCHIVE, "ARCHIVE_INVOICE")?.let { return it }
    return runSafeDbWrite(operation = "setInvoiceArchived") {
      val inv = financeDao.getInvoiceById(schoolId, invoiceId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("الفاتورة المطلوبة غير موجودة.")
      val alreadyPaid = financeDao.sumPostedPaymentsForInvoice(schoolId, invoiceId)
      val effectiveStatus = IqdMoneyUtils.computeInvoiceStatus(
        netAmountIqd = inv.netAmountIqd,
        paidIqd = alreadyPaid,
        isCancelled = inv.status == InvoiceStatus.CANCELLED.name,
      )
      if (archived && effectiveStatus !in setOf(InvoiceStatus.PAID, InvoiceStatus.WAIVED, InvoiceStatus.CANCELLED)) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("لا يجوز أرشفة فاتورة ما زالت غير مسددة أو مسددة جزئياً.")
      }
      financeDao.setInvoiceArchived(schoolId, invoiceId, archived, nowEpochMsProvider())
      audit(schoolId, actorProfileId, actorRole, "ARCHIVE_INVOICE", true, "${if (archived) "أرشفة" else "استعادة"} الفاتورة ${inv.invoiceNumber}.")
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun setVoucherArchived(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    voucherId: String,
    archived: Boolean,
  ): LocalRepositoryResult<Unit> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.ARCHIVE, "ARCHIVE_VOUCHER")?.let { return it }
    return runSafeDbWrite(operation = "setVoucherArchived") {
      val vch = financeDao.getVoucherById(schoolId, voucherId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("السند المطلوب غير موجود.")
      financeDao.setVoucherArchived(schoolId, voucherId, archived, nowEpochMsProvider())
      audit(schoolId, actorProfileId, actorRole, "ARCHIVE_VOUCHER", true, "${if (archived) "أرشفة" else "استعادة"} السند ${vch.voucherNumber}.")
      LocalRepositoryResult.Success(Unit)
    }
  }

  private suspend fun checkAccess(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
    auditAction: String,
  ): LocalRepositoryResult.Denied? {
    val decision = LocalPermissionPolicy.evaluate(actorRole, SchoolModule.FINANCIAL_MANAGEMENT, action)
    if (decision is LocalAccessDecision.Denied) {
      audit(schoolId, actorProfileId, actorRole, auditAction, false, decision.reasonAr)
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
    safeAuditWrite(operation = "financeAudit:$action") {
      schoolDao.insertAuditLog(
        LocalAuditLogEntity(
          id = "audit_${UUID.randomUUID().toString().take(12)}",
          schoolId = schoolId,
          actorProfileId = actorProfileId,
          actorRole = actorRole.name,
          module = SchoolModule.FINANCIAL_MANAGEMENT.name,
          action = action,
          allowed = allowed,
          summaryAr = summaryAr,
          createdAtEpochMs = nowEpochMsProvider(),
        ),
      )
    }
  }

  private suspend fun resolveCapabilitiesOrDeny(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
    auditAction: String,
  ): SchoolCapabilities? {
    val school = schoolDao.getSchoolById(schoolId)
    val caps = school?.let { SchoolTypePolicy.resolveOrNull(it.schoolType) }
    if (caps == null) {
      audit(schoolId, actorProfileId, actorRole, "${auditAction}_UNKNOWN_SCHOOL_TYPE", false, SchoolTypePolicy.SCHOOL_TYPE_UNKNOWN_REASON_AR)
    }
    return caps
  }

  private data class FinanceRawBundle(
    val categories: List<LocalFinanceCategoryEntity>,
    val invoices: List<LocalStudentInvoiceEntity>,
    val vouchers: List<LocalFinancialVoucherEntity>,
    val years: List<com.iraqischool.platform.local.data.db.LocalAcademicYearEntity>,
    val students: List<com.iraqischool.platform.local.data.db.LocalStudentEntity>,
  )
}
