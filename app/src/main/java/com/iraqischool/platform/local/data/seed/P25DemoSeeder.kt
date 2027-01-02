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
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.LessonPlanStatus
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.QuestionDifficulty
import com.iraqischool.platform.local.model.QuestionType
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Idempotent P2.5 demo seeder for:
 * - Section 7: Financial Management (IQD categories, student tuition invoices, posted IQD vouchers).
 * - Section 8: Educational Tools (lesson plans, question bank, classroom assessment notes).
 */
class P25DemoSeeder(
  private val seedDao: P25SeedDao,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {
  private val mutex = Mutex()

  suspend fun ensureSeeded(
    schoolId: String,
    schoolType: SchoolType = SchoolType.PRIVATE,
  ): Boolean = mutex.withLock {
    val yearId = seedDao.findCurrentAcademicYearId(schoolId) ?: return@withLock false
    val profiles = seedDao.listActiveProfiles(schoolId)
    if (profiles.isEmpty()) return@withLock false

    fun profileFor(role: SchoolRole) =
      profiles.firstOrNull { it.roleName == role.name } ?: profiles.first()

    val principal = profileFor(SchoolRole.PRINCIPAL)
    val vicePrincipal = profileFor(SchoolRole.VICE_PRINCIPAL)
    val accountant = profileFor(SchoolRole.ACCOUNTANT)
    val teacher = profileFor(SchoolRole.TEACHER)
    val arabicTeacher = profiles.firstOrNull { it.id == P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID } ?: teacher
    val now = nowEpochMsProvider()
    val today = DemoSeedDates.todayIso(now)
    val isPrivate = schoolType == SchoolType.PRIVATE

    val categories = if (isPrivate) {
      listOf(
        LocalFinanceCategoryEntity("fcat_tuition", schoolId, "FEE-101", "الأقساط الدراسية", FinanceCategoryType.TUITION_FEE.name, "الأقساط السنوية والفصلية للطلبة", false, true, now, now),
        LocalFinanceCategoryEntity("fcat_transport", schoolId, "FEE-102", "أجور النقل المدرسي", FinanceCategoryType.TUITION_FEE.name, "بدل خطوط النقل المدرسي", false, true, now, now),
        LocalFinanceCategoryEntity("fcat_donation", schoolId, "INC-201", "إيرادات أخرى ومنح", FinanceCategoryType.INCOME.name, "دعم ومنح وإيرادات نشاطات المدرسة", false, true, now, now),
        LocalFinanceCategoryEntity("fcat_utilities", schoolId, "EXP-301", "الكهرباء والمولدة والماء", FinanceCategoryType.EXPENSE.name, "فواتير الخدمات وتشغيل المولدة", false, true, now, now),
        LocalFinanceCategoryEntity("fcat_supplies", schoolId, "EXP-302", "القرطاسية والمستلزمات", FinanceCategoryType.EXPENSE.name, "أوراق ووسائل إيضاح ومستلزمات صفية", false, true, now, now),
      )
    } else {
      listOf(
        LocalFinanceCategoryEntity("fcat_donation", schoolId, "INC-201", "المنح والدعم والإيرادات العامة", FinanceCategoryType.INCOME.name, "دعم ومنح تشغيلية وإيرادات نشاطات المدرسة", false, true, now, now),
        LocalFinanceCategoryEntity("fcat_utilities", schoolId, "EXP-301", "الكهرباء والمولدة والماء", FinanceCategoryType.EXPENSE.name, "فواتير الخدمات وتشغيل المولدة", false, true, now, now),
        LocalFinanceCategoryEntity("fcat_supplies", schoolId, "EXP-302", "القرطاسية والمستلزمات", FinanceCategoryType.EXPENSE.name, "أوراق ووسائل إيضاح ومستلزمات صفية", false, true, now, now),
      )
    }

    val invoices = if (isPrivate) {
      listOf(
        LocalStudentInvoiceEntity(
          id = "inv_demo_01", schoolId = schoolId, academicYearId = yearId,
          studentId = "std_demo_01", categoryId = "fcat_tuition",
          invoiceNumber = "INV-2026-001", title = "القسط الدراسي الأول - الصف الأول الابتدائي",
          dueDateIso = DemoSeedDates.offset(today, -20), grossAmountIqd = 750_000L, discountIqd = 50_000L, netAmountIqd = 700_000L,
          status = InvoiceStatus.PAID.name, cancelReasonAr = null,
          isArchived = false, isDemoData = true,
          createdByProfileId = accountant.id, createdByRole = accountant.roleName,
          createdAtEpochMs = now, updatedAtEpochMs = now,
        ),
        LocalStudentInvoiceEntity(
          id = "inv_demo_02", schoolId = schoolId, academicYearId = yearId,
          studentId = "std_demo_05", categoryId = "fcat_tuition",
          invoiceNumber = "INV-2026-002", title = "القسط الدراسي الأول - الأول المتوسط",
          dueDateIso = DemoSeedDates.offset(today, 5), grossAmountIqd = 900_000L, discountIqd = 0L, netAmountIqd = 900_000L,
          status = InvoiceStatus.PARTIALLY_PAID.name, cancelReasonAr = null,
          isArchived = false, isDemoData = true,
          createdByProfileId = accountant.id, createdByRole = accountant.roleName,
          createdAtEpochMs = now, updatedAtEpochMs = now,
        ),
        LocalStudentInvoiceEntity(
          id = "inv_demo_03", schoolId = schoolId, academicYearId = yearId,
          studentId = "std_demo_06", categoryId = "fcat_transport",
          invoiceNumber = "INV-2026-003", title = "أجور النقل المدرسي للفصل الأول",
          dueDateIso = DemoSeedDates.offset(today, -2), grossAmountIqd = 300_000L, discountIqd = 0L, netAmountIqd = 300_000L,
          status = InvoiceStatus.UNPAID.name, cancelReasonAr = null,
          isArchived = false, isDemoData = true,
          createdByProfileId = principal.id, createdByRole = principal.roleName,
          createdAtEpochMs = now, updatedAtEpochMs = now,
        ),
        LocalStudentInvoiceEntity(
          id = "inv_demo_04", schoolId = schoolId, academicYearId = yearId,
          studentId = "std_demo_10", categoryId = "fcat_tuition",
          invoiceNumber = "INV-2026-004",
          title = "القسط الدراسي الأول - الصف الثاني الابتدائي (إعفاء كامل بمنحة تفوق - تجريبي)",
          dueDateIso = DemoSeedDates.offset(today, -15), grossAmountIqd = 600_000L, discountIqd = 600_000L, netAmountIqd = 0L,
          status = InvoiceStatus.WAIVED.name, cancelReasonAr = null,
          isArchived = false, isDemoData = true,
          createdByProfileId = principal.id, createdByRole = principal.roleName,
          createdAtEpochMs = now, updatedAtEpochMs = now,
        ),
        LocalStudentInvoiceEntity(
          id = "inv_demo_05", schoolId = schoolId, academicYearId = yearId,
          studentId = "std_demo_14", categoryId = "fcat_transport",
          invoiceNumber = "INV-2026-005", title = "أجور النقل المدرسي للفصل الأول - الصف الرابع الابتدائي",
          dueDateIso = DemoSeedDates.offset(today, -14), grossAmountIqd = 350_000L, discountIqd = 0L, netAmountIqd = 350_000L,
          status = InvoiceStatus.CANCELLED.name,
          cancelReasonAr = "إلغاء تجريبي لانتقال الطالبة للسكن قرب المدرسة قبل بدء الخدمة",
          isArchived = false, isDemoData = true,
          createdByProfileId = principal.id, createdByRole = principal.roleName,
          createdAtEpochMs = now, updatedAtEpochMs = now,
        ),
        LocalStudentInvoiceEntity(
          id = "inv_demo_06", schoolId = schoolId, academicYearId = yearId,
          studentId = "std_demo_08", categoryId = "fcat_tuition",
          invoiceNumber = "INV-2026-006", title = "القسط الدراسي الأول - الصف الرابع العلمي",
          dueDateIso = DemoSeedDates.offset(today, -16), grossAmountIqd = 1_100_000L, discountIqd = 100_000L, netAmountIqd = 1_000_000L,
          status = InvoiceStatus.PAID.name, cancelReasonAr = null,
          isArchived = false, isDemoData = true,
          createdByProfileId = accountant.id, createdByRole = accountant.roleName,
          createdAtEpochMs = now, updatedAtEpochMs = now,
        ),
        LocalStudentInvoiceEntity(
          id = "inv_demo_07", schoolId = schoolId, academicYearId = yearId,
          studentId = "std_demo_12", categoryId = "fcat_tuition",
          invoiceNumber = "INV-2026-007", title = "القسط الدراسي الثاني - الصف الثالث الابتدائي",
          dueDateIso = DemoSeedDates.offset(today, 12), grossAmountIqd = 650_000L, discountIqd = 0L, netAmountIqd = 650_000L,
          status = InvoiceStatus.UNPAID.name, cancelReasonAr = null,
          isArchived = false, isDemoData = true,
          createdByProfileId = accountant.id, createdByRole = accountant.roleName,
          createdAtEpochMs = now, updatedAtEpochMs = now,
        ),
      )
    } else {
      emptyList()
    }

    val fuelDateIso = DemoSeedDates.offset(today, -12)
    val fuelMonthAr = CalendarDateUtils.monthTitleArOrNull(fuelDateIso)
    val fuelReferenceNote = if (fuelMonthAr != null) {
      "تجهيز كاز المولدة لشهر $fuelMonthAr"
    } else {
      "تجهيز كاز المولدة للتشغيل المدرسي"
    }
    val reversedVoucherDateIso = DemoSeedDates.offset(today, -9)
    val reversalReasonDemoAr = "تكرار تسجيل مبلغ المطبعة (مثال توضيحي تجريبي للعكس المحاسبي)"

    val generalVouchers = listOf(
      LocalFinancialVoucherEntity(
        id = "vch_demo_inc_03", schoolId = schoolId, academicYearId = yearId,
        voucherNumber = "RCV-2026-003", voucherType = VoucherType.RECEIPT.name,
        categoryId = "fcat_donation", invoiceId = null, studentId = null,
        partyName = "رعاية مسبقة لمعرض الأنشطة العلمية", amountIqd = 250_000L,
        paymentMethod = PaymentMethod.CASH.name, transactionDateIso = DemoSeedDates.offset(today, -18),
        referenceNote = "دعم مجتمعي مسبق (عربون رعاية) لتجهيز معرض الأنشطة العلمية القادم", status = VoucherStatus.POSTED.name,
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
        paymentMethod = PaymentMethod.CASH.name, transactionDateIso = fuelDateIso,
        referenceNote = fuelReferenceNote, status = VoucherStatus.POSTED.name,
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
        paymentMethod = PaymentMethod.CHEQUE.name, transactionDateIso = DemoSeedDates.offset(today, -6),
        referenceNote = "أوراق طباعة ومستلزمات امتحانات", status = VoucherStatus.POSTED.name,
        reversedByVoucherId = null, reversesVoucherId = null, reversalReasonAr = null,
        isArchived = false, isDemoData = true,
        createdByProfileId = accountant.id, createdByRole = accountant.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalFinancialVoucherEntity(
        id = "vch_demo_pay_03", schoolId = schoolId, academicYearId = yearId,
        voucherNumber = "PAY-2026-003", voucherType = VoucherType.PAYMENT.name,
        categoryId = "fcat_supplies", invoiceId = null, studentId = null,
        partyName = "مطبعة دجلة (سند تجريبي معكوس)", amountIqd = 95_000L,
        paymentMethod = PaymentMethod.CASH.name, transactionDateIso = reversedVoucherDateIso,
        referenceNote = "شراء مستلزمات امتحانية — أُلغي القيد بعكس موثق لتصحيح التكرار (تجريبي)",
        status = VoucherStatus.REVERSED.name,
        reversedByVoucherId = "vch_demo_rev_01", reversesVoucherId = null,
        reversalReasonAr = reversalReasonDemoAr,
        isArchived = false, isDemoData = true,
        createdByProfileId = accountant.id, createdByRole = accountant.roleName,
        createdAtEpochMs = now - 80_000, updatedAtEpochMs = now - 40_000,
      ),
      LocalFinancialVoucherEntity(
        id = "vch_demo_rev_01", schoolId = schoolId, academicYearId = yearId,
        voucherNumber = "REV-2026-001", voucherType = VoucherType.REVERSAL.name,
        categoryId = "fcat_supplies", invoiceId = null, studentId = null,
        partyName = "مطبعة دجلة (سند تجريبي معكوس)", amountIqd = 95_000L,
        paymentMethod = PaymentMethod.CASH.name, transactionDateIso = reversedVoucherDateIso,
        referenceNote = "قيد عكسي للسند PAY-2026-003: $reversalReasonDemoAr",
        status = VoucherStatus.POSTED.name,
        reversedByVoucherId = null, reversesVoucherId = "vch_demo_pay_03",
        reversalReasonAr = reversalReasonDemoAr,
        isArchived = false, isDemoData = true,
        createdByProfileId = principal.id, createdByRole = principal.roleName,
        createdAtEpochMs = now - 40_000, updatedAtEpochMs = now - 40_000,
      ),
    )

    val vouchers = if (isPrivate) {
      listOf(
        LocalFinancialVoucherEntity(
          id = "vch_demo_rcv_01", schoolId = schoolId, academicYearId = yearId,
          voucherNumber = "RCV-2026-001", voucherType = VoucherType.RECEIPT.name,
          categoryId = "fcat_tuition", invoiceId = "inv_demo_01", studentId = "std_demo_01",
          partyName = "ولي أمر الطالب (دفع كامل)", amountIqd = 700_000L,
          paymentMethod = PaymentMethod.CASH.name, transactionDateIso = DemoSeedDates.offset(today, -23),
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
          paymentMethod = PaymentMethod.BANK_TRANSFER.name, transactionDateIso = DemoSeedDates.offset(today, -10),
          referenceNote = "دفعة أولى يدوية من قسط الأول المتوسط", status = VoucherStatus.POSTED.name,
          reversedByVoucherId = null, reversesVoucherId = null, reversalReasonAr = null,
          isArchived = false, isDemoData = true,
          createdByProfileId = accountant.id, createdByRole = accountant.roleName,
          createdAtEpochMs = now, updatedAtEpochMs = now,
        ),
        LocalFinancialVoucherEntity(
          id = "vch_demo_rcv_04", schoolId = schoolId, academicYearId = yearId,
          voucherNumber = "RCV-2026-004", voucherType = VoucherType.RECEIPT.name,
          categoryId = "fcat_tuition", invoiceId = "inv_demo_06", studentId = "std_demo_08",
          partyName = "ولي أمر الطالبة (دفع كامل)", amountIqd = 1_000_000L,
          paymentMethod = PaymentMethod.BANK_TRANSFER.name, transactionDateIso = DemoSeedDates.offset(today, -16),
          referenceNote = "تسديد القسط الأول للصف الرابع العلمي بعد خصم الأخوة", status = VoucherStatus.POSTED.name,
          reversedByVoucherId = null, reversesVoucherId = null, reversalReasonAr = null,
          isArchived = false, isDemoData = true,
          createdByProfileId = accountant.id, createdByRole = accountant.roleName,
          createdAtEpochMs = now, updatedAtEpochMs = now,
        ),
      ) + generalVouchers
    } else {
      generalVouchers
    }

    val lessonPlans = listOf(
      LocalLessonPlanEntity(
        id = "lp_demo_01", schoolId = schoolId, academicYearId = yearId,
        gradeLevelId = "grade_demo_i1", subjectId = "subj_demo_math", sectionId = "sec_demo_i1_a",
        title = "المعادلات الخطية ذات المتغير الواحد", unitName = "الفصل الثالث: الجبر",
        lessonDateIso = DemoSeedDates.offset(today, 1), durationMinutes = 45,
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
        lessonDateIso = DemoSeedDates.offset(today, -1), durationMinutes = 40,
        objectives = "أن يقرأ الطالب ويكتب حرف الباء في أول ووسط وآخر الكلمة.",
        activities = "بطاقات مصورة وتكوين كلمات مألوفة على الدفتر.",
        homework = "كتابة 5 كلمات تحتوي حرف الباء.", status = LessonPlanStatus.DELIVERED.name,
        isArchived = false, isDemoData = true,
        createdByProfileId = arabicTeacher.id, createdByRole = arabicTeacher.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalLessonPlanEntity(
        id = "lp_demo_03", schoolId = schoolId, academicYearId = yearId,
        gradeLevelId = "grade_demo_p4", subjectId = "subj_demo_isl", sectionId = "sec_demo_p4_a",
        title = "آداب التعامل واحترام الوالدين", unitName = "الوحدة الثانية: السيرة والأخلاق",
        lessonDateIso = DemoSeedDates.offset(today, 2), durationMinutes = 40,
        objectives = "أن يذكر الطالب ثلاثة من آداب التعامل اليومي مع الوالدين.",
        activities = "قراءة قصة تربوية قصيرة ونقاش صفي موجّه.",
        homework = "كتابة موقف عملي يعبّر عن برّ الوالدين.", status = LessonPlanStatus.READY.name,
        isArchived = false, isDemoData = true,
        createdByProfileId = vicePrincipal.id, createdByRole = vicePrincipal.roleName,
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
        createdByProfileId = vicePrincipal.id, createdByRole = vicePrincipal.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalBankQuestionEntity(
        id = "qb_demo_03", schoolId = schoolId, academicYearId = yearId,
        gradeLevelId = "grade_demo_p6", subjectId = "subj_demo_arab",
        questionText = "عرّف الفاعل وأعطِ مثالاً مضبوطاً بالشكل من إنشائك.",
        questionType = QuestionType.SHORT_ANSWER.name, difficulty = QuestionDifficulty.MEDIUM.name,
        optionsText = "", correctAnswer = "اسم مرفوع يدل على من قام بالفعل، مثل: كتبَ الطالبُ الدرسَ.", marks = 4.0,
        isArchived = false, isDemoData = true,
        createdByProfileId = arabicTeacher.id, createdByRole = arabicTeacher.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
      LocalBankQuestionEntity(
        id = "qb_demo_04", schoolId = schoolId, academicYearId = yearId,
        gradeLevelId = "grade_demo_p1", subjectId = "subj_demo_isl",
        questionText = "كم عدد أركان الإسلام التي يتعلمها الطالب في الصف الأول الابتدائي؟",
        questionType = QuestionType.MULTIPLE_CHOICE.name, difficulty = QuestionDifficulty.EASY.name,
        optionsText = "ثلاثة | أربعة | خمسة | ستة", correctAnswer = "خمسة", marks = 2.0,
        isArchived = false, isDemoData = true,
        createdByProfileId = vicePrincipal.id, createdByRole = vicePrincipal.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
    )

    val notes = listOf(
      LocalClassroomNoteEntity(
        id = "cn_demo_01", schoolId = schoolId, academicYearId = yearId,
        gradeLevelId = "grade_demo_i1", sectionId = "sec_demo_i1_a",
        subjectId = "subj_demo_math", studentId = "std_demo_05",
        noteDateIso = DemoSeedDates.offset(today, -1), category = AssessmentNoteCategory.EXCELLENCE.name,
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
        noteDateIso = today, category = AssessmentNoteCategory.FOLLOW_UP.name,
        rating = 2, observation = "يحتاج إلى مراجعة إضافية في خطوات التجربة العملية.",
        recommendedAction = "جلسة تقوية قصيرة خلال الدرس القادم وإشعار ولي الأمر.",
        isArchived = false, isDemoData = true,
        createdByProfileId = vicePrincipal.id, createdByRole = vicePrincipal.roleName,
        createdAtEpochMs = now, updatedAtEpochMs = now,
      ),
    )

    val seedMeta = LocalSeedMetadataEntity(
      seedKey = SEED_KEY_P25_V1,
      schoolId = schoolId,
      seedRevision = SEED_REVISION,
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
      summaryAr = if (isPrivate) {
        "تمت تهيئة البيانات التجريبية لمرة واحدة (مدرسة أهلية): ${categories.size} بنود مالية، ${invoices.size} فواتير أقساط، ${vouchers.size} سندات (تشمل زوج عكس محاسبي موثق، د.ع)، ${lessonPlans.size} خطط درس، ${questions.size} أسئلة، وملاحظتا تقييم صفي."
      } else {
        "تمت تهيئة البيانات التجريبية لمرة واحدة (مدرسة حكومية): ${categories.size} بنود مالية عامة دون أقساط، 0 فواتير، ${vouchers.size} سندات عامة (تشمل زوج عكس محاسبي موثق، د.ع)، ${lessonPlans.size} خطط درس، ${questions.size} أسئلة، وملاحظتا تقييم صفي."
      },
      createdAtEpochMs = now,
    )

    val seeded = seedDao.seedP25IfAbsent(
      seedMeta = seedMeta,
      categories = categories,
      invoices = invoices,
      vouchers = vouchers,
      lessonPlans = lessonPlans,
      questions = questions,
      notes = notes,
      auditLog = audit,
    )
    if (seeded) {
      seedDao.insertAuditLog(
        LocalAuditLogEntity(
          id = SYNTHETIC_REVERSAL_AUDIT_ID,
          schoolId = schoolId,
          actorProfileId = principal.id,
          actorRole = principal.roleName,
          module = "FINANCIAL_MANAGEMENT",
          action = "REVERSE_VOUCHER",
          allowed = true,
          summaryAr = "[مثال تجريبي مصطنع] عكس السند PAY-2026-003 بقيد عكسي REV-2026-001 (95,000 د.ع) — لتوضيح آلية التصحيح المحاسبي دون حذف السندات.",
          createdAtEpochMs = now - 40_000,
        ),
      )
    }
    seeded
  }

  companion object {
    const val SEED_KEY_P25_V1 = "iraqi_demo_p25_finance_edu_seed_v1"
    const val SEED_REVISION = 4
    const val SYNTHETIC_REVERSAL_AUDIT_ID = "audit_demo_synth_fin_reversal"
  }
}
