package com.iraqischool.platform.local.data.seed

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalBankQuestionEntity
import com.iraqischool.platform.local.data.db.LocalClassroomNoteEntity
import com.iraqischool.platform.local.data.db.LocalFinanceCategoryEntity
import com.iraqischool.platform.local.data.db.LocalFinancialVoucherEntity
import com.iraqischool.platform.local.data.db.LocalLessonPlanEntity
import com.iraqischool.platform.local.data.db.LocalSeedMetadataEntity
import com.iraqischool.platform.local.data.db.LocalStudentInvoiceEntity
import com.iraqischool.platform.local.data.db.P25SeedDao
import com.iraqischool.platform.local.model.AssessmentNoteCategory
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.LessonPlanStatus
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.QuestionDifficulty
import com.iraqischool.platform.local.model.QuestionType
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Idempotent P2.5 demo seeder for:
 * - Section 7: Financial Management (IQD categories, student tuition invoices, posted & reversed vouchers).
 * - Section 8: Educational Tools (lesson plans, question bank, classroom assessment notes).
 */
class P25DemoSeeder(
  private val seedDao: P25SeedDao,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {
  private val mutex = Mutex()

  suspend fun ensureSeeded(schoolId: String): Boolean = mutex.withLock {
    val yearId = seedDao.findCurrentAcademicYearId(schoolId) ?: return@withLock false
    val profiles = seedDao.listActiveProfiles(schoolId)
    if (profiles.isEmpty()) return@withLock false

    fun profileFor(role: SchoolRole) =
      profiles.firstOrNull { it.roleName == role.name } ?: profiles.first()

    val principal = profileFor(SchoolRole.PRINCIPAL)
    val accountant = profileFor(SchoolRole.ACCOUNTANT)
    val teacher = profileFor(SchoolRole.TEACHER)
    val now = nowEpochMsProvider()

    val categories = listOf(
      LocalFinanceCategoryEntity("fcat_tuition", schoolId, "FEE-101", "الأقساط الدراسية", FinanceCategoryType.TUITION_FEE.name, "الأقساط السنوية والفصلية للطلبة", false, true, now, now),
      LocalFinanceCategoryEntity("fcat_transport", schoolId, "FEE-102", "أجور النقل المدرسي", FinanceCategoryType.TUITION_FEE.name, "بدل خطوط النقل المدرسي", false, true, now, now),
      LocalFinanceCategoryEntity("fcat_donation", schoolId, "INC-201", "إيرادات أخرى ومنح", FinanceCategoryType.INCOME.name, "دعم ومنح وإيرادات نشاطات المدرسة", false, true, now, now),
      LocalFinanceCategoryEntity("fcat_utilities", schoolId, "EXP-301", "الكهرباء والمولدة والماء", FinanceCategoryType.EXPENSE.name, "فواتير الخدمات وتشغيل المولدة", false, true, now, now),
      LocalFinanceCategoryEntity("fcat_supplies", schoolId, "EXP-302", "القرطاسية والمستلزمات", FinanceCategoryType.EXPENSE.name, "أوراق ووسائل إيضاح ومستلزمات صفية", false, true, now, now),
    )

    val invoices = listOf(
      LocalStudentInvoiceEntity(
        id = "inv_demo_01", schoolId = schoolId, academicYearId = yearId,
        studentId = "std_demo_01", categoryId = "fcat_tuition",
        invoiceNumber = "INV-2026-001", title = "القسط الدراسي الأول - الصف الأول الابتدائي",
        dueDateIso = "2026-10-15", grossAmountIqd = 750_000L, discountIqd = 50_000L, netAmountIqd = 700_000L,
        status = InvoiceStatus.PAID.name, cancelReasonAr = null,
        isArchived = false, isDemoData = true,
        createdByProfileId = accountant.id, createdByRole = accountant.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalStudentInvoiceEntity(
        id = "inv_demo_02", schoolId = schoolId, academicYearId = yearId,
        studentId = "std_demo_05", categoryId = "fcat_tuition",
        invoiceNumber = "INV-2026-002", title = "القسط الدراسي الأول - الأول المتوسط",
        dueDateIso = "2026-12-28", grossAmountIqd = 900_000L, discountIqd = 0L, netAmountIqd = 900_000L,
        status = InvoiceStatus.PARTIALLY_PAID.name, cancelReasonAr = null,
        isArchived = false, isDemoData = true,
        createdByProfileId = accountant.id, createdByRole = accountant.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalStudentInvoiceEntity(
        id = "inv_demo_03", schoolId = schoolId, academicYearId = yearId,
        studentId = "std_demo_06", categoryId = "fcat_transport",
        invoiceNumber = "INV-2026-003", title = "أجور النقل المدرسي للفصل الأول",
        dueDateIso = "2026-12-30", grossAmountIqd = 300_000L, discountIqd = 0L, netAmountIqd = 300_000L,
        status = InvoiceStatus.UNPAID.name, cancelReasonAr = null,
        isArchived = false, isDemoData = true,
        createdByProfileId = principal.id, createdByRole = principal.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
    )

    val vouchers = listOf(
      LocalFinancialVoucherEntity(
        id = "vch_demo_rcv_01", schoolId = schoolId, academicYearId = yearId,
        voucherNumber = "RCV-2026-001", voucherType = VoucherType.RECEIPT.name,
        categoryId = "fcat_tuition", invoiceId = "inv_demo_01", studentId = "std_demo_01",
        partyName = "ولي أمر الطالب (دفع كامل)", amountIqd = 700_000L,
        paymentMethod = PaymentMethod.CASH.name, transactionDateIso = "2026-10-12",
        referenceNote = "تسديد القسط الأول بعد الخصم", status = VoucherStatus.POSTED.name,
        reversedByVoucherId = null, reversesVoucherId = null, reversalReasonAr = null,
        isArchived = false, isDemoData = true,
        createdByProfileId = accountant.id, createdByRole = accountant.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalFinancialVoucherEntity(
        id = "vch_demo_rcv_02", schoolId = schoolId, academicYearId = yearId,
        voucherNumber = "RCV-2026-002", voucherType = VoucherType.RECEIPT.name,
        categoryId = "fcat_tuition", invoiceId = "inv_demo_02", studentId = "std_demo_05",
        partyName = "ولي أمر الطالب (دفعة أولى)", amountIqd = 400_000L,
        paymentMethod = PaymentMethod.BANK_TRANSFER.name, transactionDateIso = "2026-11-05",
        referenceNote = "دفعة أولى يدوية من قسط الأول المتوسط", status = VoucherStatus.POSTED.name,
        reversedByVoucherId = null, reversesVoucherId = null, reversalReasonAr = null,
        isArchived = false, isDemoData = true,
        createdByProfileId = accountant.id, createdByRole = accountant.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalFinancialVoucherEntity(
        id = "vch_demo_inc_03", schoolId = schoolId, academicYearId = yearId,
        voucherNumber = "RCV-2026-003", voucherType = VoucherType.RECEIPT.name,
        categoryId = "fcat_donation", invoiceId = null, studentId = null,
        partyName = "إيراد معرض الأنشطة العلمية", amountIqd = 250_000L,
        paymentMethod = PaymentMethod.CASH.name, transactionDateIso = "2026-12-01",
        referenceNote = "دعم مجتمعي للأنشطة المدرسية", status = VoucherStatus.POSTED.name,
        reversedByVoucherId = null, reversesVoucherId = null, reversalReasonAr = null,
        isArchived = false, isDemoData = true,
        createdByProfileId = principal.id, createdByRole = principal.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalFinancialVoucherEntity(
        id = "vch_demo_pay_01", schoolId = schoolId, academicYearId = yearId,
        voucherNumber = "PAY-2026-001", voucherType = VoucherType.PAYMENT.name,
        categoryId = "fcat_utilities", invoiceId = null, studentId = null,
        partyName = "مجهز وقود المولدة", amountIqd = 320_000L,
        paymentMethod = PaymentMethod.CASH.name, transactionDateIso = "2026-12-08",
        referenceNote = "تجهيز كاز لشهر كانون الأول", status = VoucherStatus.POSTED.name,
        reversedByVoucherId = null, reversesVoucherId = null, reversalReasonAr = null,
        isArchived = false, isDemoData = true,
        createdByProfileId = accountant.id, createdByRole = accountant.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalFinancialVoucherEntity(
        id = "vch_demo_pay_02", schoolId = schoolId, academicYearId = yearId,
        voucherNumber = "PAY-2026-002", voucherType = VoucherType.PAYMENT.name,
        categoryId = "fcat_supplies", invoiceId = null, studentId = null,
        partyName = "مكتبة النهضة للقرطاسية", amountIqd = 130_000L,
        paymentMethod = PaymentMethod.CHEQUE.name, transactionDateIso = "2026-12-12",
        referenceNote = "أوراق طباعة ومستلزمات امتحانات", status = VoucherStatus.POSTED.name,
        reversedByVoucherId = null, reversesVoucherId = null, reversalReasonAr = null,
        isArchived = false, isDemoData = true,
        createdByProfileId = accountant.id, createdByRole = accountant.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
    )

    val lessonPlans = listOf(
      LocalLessonPlanEntity(
        id = "lp_demo_01", schoolId = schoolId, academicYearId = yearId,
        gradeLevelId = "grade_demo_i1", subjectId = "subj_demo_math", sectionId = "sec_demo_i1_a",
        title = "المعادلات الخطية ذات المتغير الواحد", unitName = "الفصل الثالث: الجبر",
        lessonDateIso = "2026-12-22", durationMinutes = 45,
        objectives = "أن يميّز الطالب المعادلة الخطية ويحلّها بخطوات مرتبة.",
        activities = "شرح تفاعلي على السبورة + حل مجموعات ثنائية لثلاث مسائل تطبيقية.",
        homework = "حل التمارين 1 إلى 5 من صفحة 64.", status = LessonPlanStatus.READY.name,
        isArchived = false, isDemoData = true,
        createdByProfileId = teacher.id, createdByRole = teacher.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalLessonPlanEntity(
        id = "lp_demo_02", schoolId = schoolId, academicYearId = yearId,
        gradeLevelId = "grade_demo_p1", subjectId = "subj_demo_arab", sectionId = "sec_demo_p1_a",
        title = "حرف الباء ومواضعه في الكلمة", unitName = "الوحدة الأولى: القراءة الأولية",
        lessonDateIso = "2026-12-20", durationMinutes = 40,
        objectives = "أن يقرأ الطالب ويكتب حرف الباء في أول ووسط وآخر الكلمة.",
        activities = "بطاقات مصورة وتكوين كلمات مألوفة على الدفتر.",
        homework = "كتابة 5 كلمات تحتوي حرف الباء.", status = LessonPlanStatus.DELIVERED.name,
        isArchived = false, isDemoData = true,
        createdByProfileId = teacher.id, createdByRole = teacher.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
    )

    val questions = listOf(
      LocalBankQuestionEntity(
        id = "qb_demo_01", schoolId = schoolId, academicYearId = yearId,
        gradeLevelId = "grade_demo_i1", subjectId = "subj_demo_math",
        questionText = "ما قيمة س في المعادلة: 2س + 4 = 12؟",
        questionType = QuestionType.MULTIPLE_CHOICE.name, difficulty = QuestionDifficulty.EASY.name,
        optionsText = "2 | 4 | 6 | 8", correctAnswer = "4", marks = 2.0,
        isArchived = false, isDemoData = true,
        createdByProfileId = teacher.id, createdByRole = teacher.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalBankQuestionEntity(
        id = "qb_demo_02", schoolId = schoolId, academicYearId = yearId,
        gradeLevelId = "grade_demo_i1", subjectId = "subj_demo_sci",
        questionText = "يتحول الماء من الحالة السائلة إلى الغازية عند درجة الغليان (100 مئوية).",
        questionType = QuestionType.TRUE_FALSE.name, difficulty = QuestionDifficulty.EASY.name,
        optionsText = "صح | خطأ", correctAnswer = "صح", marks = 1.0,
        isArchived = false, isDemoData = true,
        createdByProfileId = teacher.id, createdByRole = teacher.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalBankQuestionEntity(
        id = "qb_demo_03", schoolId = schoolId, academicYearId = yearId,
        gradeLevelId = "grade_demo_p6", subjectId = "subj_demo_arab",
        questionText = "عرّف الفاعل وأعطِ مثالاً مضبوطاً بالشكل من إنشائك.",
        questionType = QuestionType.SHORT_ANSWER.name, difficulty = QuestionDifficulty.MEDIUM.name,
        optionsText = "", correctAnswer = "اسم مرفوع يدل على من قام بالفعل، مثل: كتبَ الطالبُ الدرسَ.", marks = 4.0,
        isArchived = false, isDemoData = true,
        createdByProfileId = teacher.id, createdByRole = teacher.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
    )

    val notes = listOf(
      LocalClassroomNoteEntity(
        id = "cn_demo_01", schoolId = schoolId, academicYearId = yearId,
        gradeLevelId = "grade_demo_i1", sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_math", studentId = "std_demo_05",
        noteDateIso = "2026-12-20", category = AssessmentNoteCategory.EXCELLENCE.name,
        rating = 5, observation = "استيعاب سريع وحل متميز للمسائل الإضافية.",
        recommendedAction = "إشراكه في مسابقة الرياضيات المدرسية.",
        isArchived = false, isDemoData = true,
        createdByProfileId = teacher.id, createdByRole = teacher.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalClassroomNoteEntity(
        id = "cn_demo_02", schoolId = schoolId, academicYearId = yearId,
        gradeLevelId = "grade_demo_i1", sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_sci", studentId = "std_demo_06",
        noteDateIso = "2026-12-21", category = AssessmentNoteCategory.FOLLOW_UP.name,
        rating = 2, observation = "يحتاج إلى مراجعة إضافية في خطوات التجربة العملية.",
        recommendedAction = "جلسة تقوية قصيرة خلال الدرس القادم وإشعار ولي الأمر.",
        isArchived = false, isDemoData = true,
        createdByProfileId = teacher.id, createdByRole = teacher.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
    )

    val seedMeta = LocalSeedMetadataEntity(
      seedKey = SEED_KEY_P25_V1,
      schoolId = schoolId,
      seedRevision = 1,
      seededAtEpochMs = now,
    )
    val audit = LocalAuditLogEntity(
      id = "audit_seed_p25_v1",
      schoolId = schoolId,
      actorProfileId = principal.id,
      actorRole = principal.roleName,
      module = "P25_FOUNDATION",
      action = "SEED_FINANCE_AND_EDU_TOOLS",
      allowed = true,
      summaryAr = "تمت تهيئة البيانات التجريبية لمرة واحدة: 5 بنود مالية، 3 فواتير أقساط، 5 سندات (د.ع)، خطتا درس، 3 أسئلة، وملاحظتا تقييم صفي.",
      createdAtEpochMs = now,
    )

    seedDao.seedP25IfAbsent(
      seedMeta = seedMeta,
      categories = categories,
      invoices = invoices,
      vouchers = vouchers,
      lessonPlans = lessonPlans,
      questions = questions,
      notes = notes,
      auditLog = audit,
    )
  }

  companion object {
    const val SEED_KEY_P25_V1 = "iraqi_demo_p25_finance_edu_seed_v1"
  }
}
