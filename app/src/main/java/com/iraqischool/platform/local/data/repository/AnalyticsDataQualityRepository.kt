package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.AttendanceDao
import com.iraqischool.platform.local.data.db.CalendarEventDao
import com.iraqischool.platform.local.data.db.DigitalOfficeDao
import com.iraqischool.platform.local.data.db.EducationalToolsDao
import com.iraqischool.platform.local.data.db.FinanceDao
import com.iraqischool.platform.local.data.db.GradesExamsDao
import com.iraqischool.platform.local.data.db.LocalAttendanceRecordEntity
import com.iraqischool.platform.local.data.db.LocalBankQuestionEntity
import com.iraqischool.platform.local.data.db.LocalCalendarEventEntity
import com.iraqischool.platform.local.data.db.LocalClassroomNoteEntity
import com.iraqischool.platform.local.data.db.LocalExamEntity
import com.iraqischool.platform.local.data.db.LocalFinanceCategoryEntity
import com.iraqischool.platform.local.data.db.LocalFinancialVoucherEntity
import com.iraqischool.platform.local.data.db.LocalLessonPlanEntity
import com.iraqischool.platform.local.data.db.LocalOfficeAttachmentEntity
import com.iraqischool.platform.local.data.db.LocalOfficeDocumentEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalSchoolTaskEntity
import com.iraqischool.platform.local.data.db.LocalStudentEntity
import com.iraqischool.platform.local.data.db.LocalStudentGradeEntity
import com.iraqischool.platform.local.data.db.LocalStudentInvoiceEntity
import com.iraqischool.platform.local.data.db.LocalTeacherAssignmentEntity
import com.iraqischool.platform.local.data.db.LocalTeacherEntity
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.SchoolTaskDao
import com.iraqischool.platform.local.data.db.StudentDao
import com.iraqischool.platform.local.data.db.TeacherDao
import com.iraqischool.platform.local.model.AnalyticsDataQualitySnapshot
import com.iraqischool.platform.local.model.AttendanceMetrics
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.DataQualityIssue
import com.iraqischool.platform.local.model.DataQualitySeverity
import com.iraqischool.platform.local.model.EducationalToolsMetrics
import com.iraqischool.platform.local.model.FinanceCategoryModel
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.FinancialVoucherModel
import com.iraqischool.platform.local.model.GradesMetrics
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.OfficeDocumentStatus
import com.iraqischool.platform.local.model.OfficeMetrics
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.SchoolStructureMetrics
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.StudentMetrics
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.model.TasksEventsMetrics
import com.iraqischool.platform.local.model.TeacherMetrics
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.data.analytics.HierarchicalAcademicAnalyticsCalculator
import com.iraqischool.platform.local.model.HierarchicalAcademicAnalyticsSnapshot
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.security.TeacherScopeResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.util.Locale

/**
 * Live, zero-duplication Repository for Section 10 (`ANALYTICS_DATA_QUALITY`).
 *
 * Security Guarantees (STRICT source-module RBAC):
 * - Entry requires `VIEW` on [SchoolModule.ANALYTICS_DATA_QUALITY] (`PRINCIPAL`, `VICE_PRINCIPAL`, `TECH_ADMIN`).
 * - EVERY source flow is ONLY subscribed if the actor holds `VIEW` on that source module.
 *   Unauthorized modules emit `emptyList()`, produce `null` metrics, and contribute ZERO data-quality issues.
 *   - `FINANCIAL_MANAGEMENT` metrics & issues -> `PRINCIPAL` ONLY (`VICE_PRINCIPAL` & `TECH_ADMIN` receive `null`).
 *   - `STUDENT_MANAGEMENT` / `ATTENDANCE_ABSENCE` / `GRADES_EXAMS` / `EDUCATIONAL_TOOLS` -> `null` for `TECH_ADMIN`.
 *   - Confidential `DIGITAL_OFFICE` counts -> `PRINCIPAL` & `VICE_PRINCIPAL` only.
 */
class AnalyticsDataQualityRepository(
  private val schoolDao: LocalSchoolDao,
  private val structureDao: SchoolStructureDao,
  private val teacherDao: TeacherDao,
  private val studentDao: StudentDao,
  private val attendanceDao: AttendanceDao,
  private val gradesDao: GradesExamsDao,
  private val calendarDao: CalendarEventDao,
  private val taskDao: SchoolTaskDao,
  private val financeDao: FinanceDao,
  private val toolsDao: EducationalToolsDao,
  private val officeDao: DigitalOfficeDao,
  private val todayIsoProvider: () -> String = { CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()) },
  private val teacherScopeResolver: TeacherScopeResolver = TeacherScopeResolver(schoolDao, teacherDao),
) : AnalyticsDataQualityRepositoryContract {

  fun observeAnalytics(
    schoolId: String,
    actorRole: SchoolRole,
  ): Flow<LocalRepositoryResult<AnalyticsDataQualitySnapshot>> {
    val decision = LocalPermissionPolicy.evaluate(actorRole, SchoolModule.ANALYTICS_DATA_QUALITY, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }

    val allowSchool = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.SCHOOL_MANAGEMENT)
    val allowTeachers = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.TEACHER_MANAGEMENT)
    val allowStudents = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.STUDENT_MANAGEMENT)
    val allowAttendance = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.ATTENDANCE_ABSENCE)
    val allowGrades = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.GRADES_EXAMS)
    val allowCalendar = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.CALENDAR_TASKS)
    val allowFinance = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.FINANCIAL_MANAGEMENT)
    val allowEdu = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.EDUCATIONAL_TOOLS)
    val allowOffice = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.DIGITAL_OFFICE)
    val allowConfidentialOffice = actorRole in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)

    val restrictedTitles = buildList {
      if (!allowSchool) add(SchoolModule.SCHOOL_MANAGEMENT.titleAr)
      if (!allowTeachers) add(SchoolModule.TEACHER_MANAGEMENT.titleAr)
      if (!allowStudents) add(SchoolModule.STUDENT_MANAGEMENT.titleAr)
      if (!allowAttendance) add(SchoolModule.ATTENDANCE_ABSENCE.titleAr)
      if (!allowGrades) add(SchoolModule.GRADES_EXAMS.titleAr)
      if (!allowCalendar) add(SchoolModule.CALENDAR_TASKS.titleAr)
      if (!allowFinance) add(SchoolModule.FINANCIAL_MANAGEMENT.titleAr)
      if (!allowEdu) add(SchoolModule.EDUCATIONAL_TOOLS.titleAr)
      if (!allowOffice) add(SchoolModule.DIGITAL_OFFICE.titleAr)
    }

    val coreFlow = combine(
      if (allowSchool) schoolDao.observeAcademicYears(schoolId) else flowOf(emptyList()),
      if (allowSchool) structureDao.observeGradeLevels(schoolId) else flowOf(emptyList()),
      if (allowSchool) structureDao.observeSections(schoolId) else flowOf(emptyList()),
      if (allowSchool) structureDao.observeSubjects(schoolId) else flowOf(emptyList()),
      if (allowTeachers) teacherDao.observeTeachers(schoolId) else flowOf(emptyList()),
    ) { years, grades, sections, subjects, teachers ->
      CorePart(years, grades, sections, subjects, teachers)
    }

    val academicFlow = combine(
      if (allowTeachers) teacherDao.observeAssignments(schoolId) else flowOf(emptyList()),
      if (allowStudents) studentDao.observeStudents(schoolId) else flowOf(emptyList()),
      if (allowAttendance) attendanceDao.observeAttendanceRecords(schoolId) else flowOf(emptyList()),
      if (allowGrades) gradesDao.observeExams(schoolId) else flowOf(emptyList()),
      if (allowGrades) gradesDao.observeAllGrades(schoolId) else flowOf(emptyList()),
    ) { assignments, students, attendance, exams, grades ->
      AcademicPart(assignments, students, attendance, exams, grades)
    }

    val opsFlow = combine(
      if (allowCalendar) calendarDao.observeEvents(schoolId) else flowOf(emptyList()),
      if (allowCalendar) taskDao.observeTasks(schoolId) else flowOf(emptyList()),
      if (allowOffice) officeDao.observeDocuments(schoolId) else flowOf(emptyList()),
      if (allowOffice) officeDao.observeAttachments(schoolId) else flowOf(emptyList()),
    ) { events, tasks, docs, atts ->
      OpsPart(events, tasks, docs, atts)
    }

    val finFlow = combine(
      schoolDao.observeSchoolById(schoolId),
      if (allowFinance) financeDao.observeCategories(schoolId) else flowOf(emptyList()),
      if (allowFinance) financeDao.observeInvoices(schoolId) else flowOf(emptyList()),
      if (allowFinance) financeDao.observeVouchers(schoolId) else flowOf(emptyList()),
    ) { schoolEntity, cats, invs, vchs ->
      FinancePart(schoolEntity?.schoolType, cats, invs, vchs)
    }

    val eduFlow = combine(
      if (allowEdu) toolsDao.observeLessonPlans(schoolId) else flowOf(emptyList()),
      if (allowEdu) toolsDao.observeQuestions(schoolId) else flowOf(emptyList()),
      if (allowEdu) toolsDao.observeClassroomNotes(schoolId) else flowOf(emptyList()),
    ) { plans, qs, notes ->
      EduPart(plans, qs, notes)
    }

    return combine(coreFlow, academicFlow, opsFlow, finFlow, eduFlow) { core, acad, ops, fin, edu ->
      val resolvedCaps = com.iraqischool.platform.local.security.SchoolTypePolicy.resolveRestrictive(fin.schoolTypeRaw)
      val today = todayIsoProvider()
      val issues = mutableListOf<DataQualityIssue>()
      var demoCount = 0
      var operationalCount = 0

      fun tally(isDemo: Boolean) {
        if (isDemo) demoCount++ else operationalCount++
      }

      // 1. School Structure
      val activeSections = core.sections.filter { !it.isArchived }
      val activeSectionIds = activeSections.map { it.id }.toSet()
      val assignedSectionIds = acad.assignments.map { it.sectionId }.toSet()
      val sectionsWithoutTeachers = if (allowSchool && allowTeachers) {
        activeSections.count { it.id !in assignedSectionIds }
      } else 0
      val schoolMetrics = if (allowSchool) {
        SchoolStructureMetrics(
          academicYearsCount = core.years.size,
          activeGradeLevels = core.grades.count { !it.isArchived },
          activeSections = activeSections.size,
          activeSubjects = core.subjects.count { !it.isArchived },
          totalSectionCapacity = activeSections.sumOf { it.capacity },
          sectionsWithoutTeachers = sectionsWithoutTeachers,
        )
      } else null
      if (allowSchool && allowTeachers && sectionsWithoutTeachers > 0) {
        issues += DataQualityIssue(
          id = "dq_sections_no_teachers",
          sourceModule = SchoolModule.SCHOOL_MANAGEMENT,
          severity = DataQualitySeverity.WARNING,
          titleAr = "شعب نشطة دون إسناد معلمين",
          detailAr = "يوجد $sectionsWithoutTeachers شعبة نشطة لا يرتبط بها أي إسناد تدريسي حالياً.",
          count = sectionsWithoutTeachers,
        )
      }

      // 2. Teachers
      val teacherMetrics = if (allowTeachers) {
        core.teachers.forEach { tally(it.isDemoData) }
        val activeTeachers = core.teachers.filter { !it.isArchived && it.employmentStatus == "ACTIVE" }
        val assignedTeacherIds = acad.assignments.map { it.teacherId }.toSet()
        val unassigned = activeTeachers.count { it.id !in assignedTeacherIds }
        val missingContact = activeTeachers.count { it.phone.isBlank() || it.email.isBlank() }
        if (unassigned > 0) {
          issues += DataQualityIssue(
            id = "dq_teachers_unassigned",
            sourceModule = SchoolModule.TEACHER_MANAGEMENT,
            severity = DataQualitySeverity.WARNING,
            titleAr = "معلمون نشطون دون حصص مسندة",
            detailAr = "يوجد $unassigned معلماً نشطاً بدون أي إسناد لمادة أو شعبة.",
            count = unassigned,
          )
        }
        if (missingContact > 0) {
          issues += DataQualityIssue(
            id = "dq_teachers_missing_contact",
            sourceModule = SchoolModule.TEACHER_MANAGEMENT,
            severity = DataQualitySeverity.INFO,
            titleAr = "نقص بيانات اتصال المعلمين",
            detailAr = "يوجد $missingContact ملف معلم نشط يفتقد رقم الهاتف أو البريد الإلكتروني.",
            count = missingContact,
          )
        }
        TeacherMetrics(
          totalTeachers = core.teachers.size,
          activeTeachers = activeTeachers.size,
          archivedTeachers = core.teachers.count { it.isArchived },
          totalAssignments = acad.assignments.size,
          totalWeeklyPeriods = acad.assignments.sumOf { it.weeklyPeriods },
          unassignedActiveTeachers = unassigned,
          demoTeachersCount = core.teachers.count { it.isDemoData },
        )
      } else null

      // 3. Students (strictly omitted for TECH_ADMIN)
      val studentMetrics = if (allowStudents) {
        acad.students.forEach { tally(it.isDemoData) }
        val activeStudents = acad.students.filter { !it.isArchived && it.enrollmentStatus == "ACTIVE" }
        val sectionCounts = activeStudents.groupingBy { it.sectionId }.eachCount()
        val overCap = activeSections.count { (sectionCounts[it.id] ?: 0) > it.capacity }
        val missingGuardianPhone = activeStudents.count { it.guardianPhone.isBlank() }
        val duplicateNames = activeStudents
          .groupBy { "${it.sectionId}|${it.fullName.trim().lowercase(Locale.ROOT)}" }
          .count { it.value.size > 1 }
        if (overCap > 0) {
          issues += DataQualityIssue(
            id = "dq_sections_over_capacity",
            sourceModule = SchoolModule.STUDENT_MANAGEMENT,
            severity = DataQualitySeverity.CRITICAL,
            titleAr = "شعب تتجاوز السعة الاستيعابية",
            detailAr = "يوجد $overCap شعبة يتجاوز عدد طلابها النشطين السعة المعتمدة.",
            count = overCap,
          )
        }
        if (duplicateNames > 0) {
          issues += DataQualityIssue(
            id = "dq_students_duplicate_names",
            sourceModule = SchoolModule.STUDENT_MANAGEMENT,
            severity = DataQualitySeverity.CRITICAL,
            titleAr = "احتمال تكرار أسماء طلبة داخل نفس الشعبة",
            detailAr = "تم رصد $duplicateNames حالة تكرار لاسم طالب مطابق داخل نفس الشعبة.",
            count = duplicateNames,
          )
        }
        if (missingGuardianPhone > 0) {
          issues += DataQualityIssue(
            id = "dq_students_missing_phone",
            sourceModule = SchoolModule.STUDENT_MANAGEMENT,
            severity = DataQualitySeverity.WARNING,
            titleAr = "ملفات طلبة تفتقد هاتف ولي الأمر",
            detailAr = "يوجد $missingGuardianPhone طالباً نشطاً دون رقم تواصل مسجل لولي الأمر.",
            count = missingGuardianPhone,
          )
        }
        val avgPerSec = if (activeSections.isEmpty()) 0.0 else activeStudents.size.toDouble() / activeSections.size.toDouble()
        StudentMetrics(
          totalStudents = acad.students.size,
          activeStudents = activeStudents.size,
          archivedStudents = acad.students.count { it.isArchived },
          maleStudents = activeStudents.count { it.gender == "MALE" },
          femaleStudents = activeStudents.count { it.gender == "FEMALE" },
          avgStudentsPerActiveSection = avgPerSec,
          overCapacitySectionsCount = overCap,
          demoStudentsCount = acad.students.count { it.isDemoData },
        )
      } else null

      // 4. Attendance (strictly omitted for TECH_ADMIN)
      val attendanceMetrics = if (allowAttendance) {
        acad.attendance.forEach { tally(it.isDemoData) }
        val total = acad.attendance.size
        val present = acad.attendance.count { it.status == "PRESENT" }
        val absent = acad.attendance.count { it.status == "ABSENT" }
        val late = acad.attendance.count { it.status == "LATE" }
        val excused = acad.attendance.count { it.status == "EXCUSED" }
        val rate = if (total == 0) 0.0 else ((present + late).toDouble() * 100.0) / total.toDouble()

        if (allowStudents) {
          val studentSecMap = acad.students.associate { it.id to it.sectionId }
          val mismatched = acad.attendance.count { rec ->
            val currentSec = studentSecMap[rec.studentId]
            currentSec != null && currentSec != rec.sectionId
          }
          if (mismatched > 0) {
            issues += DataQualityIssue(
              id = "dq_attendance_section_drift",
              sourceModule = SchoolModule.ATTENDANCE_ABSENCE,
              severity = DataQualitySeverity.INFO,
              titleAr = "سجلات حضور تاريخية لشعب سابقة",
              detailAr = "يوجد $mismatched سجل حضور مسجل على شعبة تختلف عن الشعبة الحالية للطالب (بعد نقل الطالب).",
              count = mismatched,
            )
          }
        }
        AttendanceMetrics(total, present, absent, late, excused, rate)
      } else null

      // 5. Grades & Exams (strictly omitted for TECH_ADMIN)
      val gradesMetrics = if (allowGrades) {
        acad.exams.forEach { tally(it.isDemoData) }
        val activeExams = acad.exams.filter { !it.isArchived }
        val examMap = acad.exams.associateBy { it.id }
        val gradesByExam = acad.grades.groupBy { it.examId }
        val examsWithoutGrades = activeExams.count { (gradesByExam[it.id]?.size ?: 0) == 0 }
        val unlockedPastExams = activeExams.count { it.workflowStatus != "APPROVED_LOCKED" && it.examDateIso < today }
        if (examsWithoutGrades > 0) {
          issues += DataQualityIssue(
            id = "dq_exams_no_grades",
            sourceModule = SchoolModule.GRADES_EXAMS,
            severity = DataQualitySeverity.WARNING,
            titleAr = "امتحانات بدون درجات مرصودة",
            detailAr = "يوجد $examsWithoutGrades امتحاناً نشطاً لم تُرصد له أي درجة بعد.",
            count = examsWithoutGrades,
          )
        }
        if (unlockedPastExams > 0) {
          issues += DataQualityIssue(
            id = "dq_exams_unlocked_past",
            sourceModule = SchoolModule.GRADES_EXAMS,
            severity = DataQualitySeverity.INFO,
            titleAr = "امتحانات سابقة غير معتمدة نهائياً",
            detailAr = "يوجد $unlockedPastExams امتحاناً مضى تاريخه وما زال غير مقفل أو معتمد.",
            count = unlockedPastExams,
          )
        }
        var sumPct = 0.0
        var passed = 0
        var validGrades = 0
        acad.grades.forEach { g ->
          val ex = examMap[g.examId]
          if (ex != null && ex.maxScore > 0.0) {
            sumPct += (g.score * 100.0) / ex.maxScore
            if (g.score >= ex.passingScore) passed++
            validGrades++
          }
        }
        GradesMetrics(
          totalExams = activeExams.size,
          draftExams = activeExams.count { it.workflowStatus == "DRAFT" },
          approvedLockedExams = activeExams.count { it.workflowStatus == "APPROVED_LOCKED" },
          totalGradesRecorded = validGrades,
          averagePercentage = if (validGrades == 0) 0.0 else sumPct / validGrades,
          passRatePercent = if (validGrades == 0) 0.0 else (passed * 100.0) / validGrades,
        )
      } else null

      // 6. Calendar & Tasks
      val tasksMetrics = if (allowCalendar) {
        ops.events.forEach { tally(it.isDemoData) }
        ops.tasks.forEach { tally(it.isDemoData) }
        val openTasks = ops.tasks.filter {
          !it.isArchived && (it.status == TaskStatus.NEW.name || it.status == TaskStatus.IN_PROGRESS.name)
        }
        val overdue = openTasks.count { it.dueDateIso < today }
        if (overdue > 0) {
          issues += DataQualityIssue(
            id = "dq_tasks_overdue",
            sourceModule = SchoolModule.CALENDAR_TASKS,
            severity = DataQualitySeverity.WARNING,
            titleAr = "مهام تشغيلية متأخرة عن موعدها",
            detailAr = "يوجد $overdue مهمة مفتوحة تجاوزت تاريخ الاستحقاق ($today).",
            count = overdue,
          )
        }
        TasksEventsMetrics(
          totalTasks = ops.tasks.size,
          openTasks = openTasks.size,
          overdueTasks = overdue,
          completedTasks = ops.tasks.count { it.status == TaskStatus.COMPLETED.name },
          cancelledTasks = ops.tasks.count { it.status == TaskStatus.CANCELLED.name },
          activeEvents = ops.events.count { it.status == "ACTIVE" },
        )
      } else null

      // 7. Financial Management (strictly PRINCIPAL only inside Analytics!)
      val finMetrics = if (allowFinance) {
        val includeTuition = resolvedCaps.tuitionReportsEnabled
        if (includeTuition) {
          fin.invoices.forEach { tally(it.isDemoData) }
        }
        val tuitionCatIds = if (includeTuition) emptySet()
        else fin.categories.filter { it.categoryType == FinanceCategoryType.TUITION_FEE.name }.map { it.id }.toSet()
        val scopedVouchers = if (includeTuition) fin.vouchers
        else fin.vouchers.filter { it.invoiceId == null && it.categoryId !in tuitionCatIds }
        scopedVouchers.forEach { tally(it.isDemoData) }
        val catModels = fin.categories.map { c ->
          FinanceCategoryModel(
            c.id, c.schoolId, c.code, c.nameAr,
            runCatching { FinanceCategoryType.valueOf(c.categoryType) }.getOrDefault(FinanceCategoryType.INCOME),
            c.description, c.isArchived, c.isDemoData,
          )
        }
        val paidByInv = fin.vouchers
          .filter { it.invoiceId != null && it.voucherType == VoucherType.RECEIPT.name && it.status == VoucherStatus.POSTED.name }
          .groupBy { it.invoiceId!! }
          .mapValues { (_, list) -> list.fold(0L) { acc, v -> acc + v.amountIqd } }
        val invModels = if (includeTuition) {
          fin.invoices.map { i ->
            val paid = paidByInv[i.id] ?: 0L
            StudentInvoiceModel(
              i.id, i.schoolId, i.academicYearId, "", i.studentId, "", "", i.categoryId, "",
              i.invoiceNumber, i.title, i.dueDateIso, i.grossAmountIqd, i.discountIqd, i.netAmountIqd,
              paid, (i.netAmountIqd - paid).coerceAtLeast(0L),
              runCatching { InvoiceStatus.valueOf(i.status) }.getOrDefault(InvoiceStatus.UNPAID),
              i.cancelReasonAr, i.isArchived, i.isDemoData,
            )
          }
        } else {
          emptyList()
        }
        val vchModels = scopedVouchers.map { v ->
          FinancialVoucherModel(
            v.id, v.schoolId, v.academicYearId, "", v.voucherNumber,
            runCatching { VoucherType.valueOf(v.voucherType) }.getOrDefault(VoucherType.RECEIPT),
            v.categoryId, "", v.invoiceId, null, v.studentId, null, v.partyName, v.amountIqd,
            runCatching { PaymentMethod.valueOf(v.paymentMethod) }.getOrDefault(PaymentMethod.CASH),
            v.transactionDateIso, v.referenceNote,
            runCatching { VoucherStatus.valueOf(v.status) }.getOrDefault(VoucherStatus.POSTED),
            v.reversedByVoucherId, v.reversesVoucherId, v.reversalReasonAr,
            v.isArchived, runCatching { SchoolRole.valueOf(v.createdByRole) }.getOrDefault(SchoolRole.ACCOUNTANT),
            v.isDemoData,
          )
        }
        if (includeTuition) {
          val overdueInvoices = invModels.count {
            !it.isArchived && it.remainingIqd > 0L && it.status != InvoiceStatus.CANCELLED && it.dueDateIso < today
          }
          if (overdueInvoices > 0) {
            issues += DataQualityIssue(
              id = "dq_finance_overdue_invoices",
              sourceModule = SchoolModule.FINANCIAL_MANAGEMENT,
              severity = DataQualitySeverity.CRITICAL,
              titleAr = "فواتير أقساط متأخرة السداد",
              detailAr = "يوجد $overdueInvoices فاتورة مستحقة لم تُسدد بالكامل وتجاوزت تاريخ الاستحقاق.",
              count = overdueInvoices,
            )
          }
        }
        IqdMoneyUtils.computeReport(catModels, invModels, vchModels, includeTuitionMetrics = includeTuition)
      } else null

      // 8. Educational Tools (strictly omitted for TECH_ADMIN)
      val eduMetrics = if (allowEdu) {
        edu.plans.forEach { tally(it.isDemoData) }
        edu.questions.forEach { tally(it.isDemoData) }
        edu.notes.forEach { tally(it.isDemoData) }
        EducationalToolsMetrics(edu.plans.size, edu.questions.size, edu.notes.size)
      } else null

      // 9. Digital Office
      val officeMetrics = if (allowOffice) {
        val visibleDocs = ops.docs.filter { allowConfidentialOffice || !it.isConfidential }
        val visibleIds = visibleDocs.map { it.id }.toSet()
        visibleDocs.forEach { tally(it.isDemoData) }
        val visibleAtts = ops.atts.filter { it.documentId in visibleIds }
        val overdueDocs = visibleDocs.count {
          !it.isArchived &&
            it.status !in setOf(OfficeDocumentStatus.CLOSED.name, OfficeDocumentStatus.DISPATCHED.name, OfficeDocumentStatus.ARCHIVED.name) &&
            it.dueDateIso != null && it.dueDateIso < today
        }
        if (overdueDocs > 0) {
          issues += DataQualityIssue(
            id = "dq_office_overdue_docs",
            sourceModule = SchoolModule.DIGITAL_OFFICE,
            severity = DataQualitySeverity.WARNING,
            titleAr = "معاملات إدارية متأخرة الإنجاز",
            detailAr = "يوجد $overdueDocs معاملة في مكتب المدرسة الرقمي تجاوزت تاريخ المتابعة.",
            count = overdueDocs,
          )
        }
        OfficeMetrics(
          visibleDocuments = visibleDocs.size,
          draftDocuments = visibleDocs.count { it.status == OfficeDocumentStatus.DRAFT.name },
          pendingReviewDocuments = visibleDocs.count { it.status == OfficeDocumentStatus.IN_REVIEW.name },
          approvedOrDispatchedDocuments = visibleDocs.count {
            it.status == OfficeDocumentStatus.APPROVED.name || it.status == OfficeDocumentStatus.DISPATCHED.name
          },
          archivedDocuments = visibleDocs.count { it.isArchived || it.status == OfficeDocumentStatus.ARCHIVED.name },
          attachmentsCount = visibleAtts.size,
          confidentialCount = if (allowConfidentialOffice) ops.docs.count { it.isConfidential } else null,
        )
      } else null

      if (demoCount > 0) {
        issues += DataQualityIssue(
          id = "dq_demo_records_notice",
          sourceModule = SchoolModule.ANALYTICS_DATA_QUALITY,
          severity = DataQualitySeverity.INFO,
          titleAr = "سجلات منشأة آلياً مميّزة عن السجلات التشغيلية",
          detailAr = "تم رصد $demoCount سجلاً منشأً آلياً (`isDemoData = true`) مقابل $operationalCount سجلاً تشغيلياً مضافاً يدوياً.",
          count = demoCount,
        )
      }

      val penalty = issues.sumOf { it.severity.penalty }.coerceAtMost(100)
      val score = (100 - penalty).coerceIn(0, 100)

      LocalRepositoryResult.Success(
        AnalyticsDataQualitySnapshot(
          activeRole = actorRole,
          todayIso = today,
          dataQualityScore = score,
          schoolStructure = schoolMetrics,
          teachers = teacherMetrics,
          students = studentMetrics,
          attendance = attendanceMetrics,
          grades = gradesMetrics,
          financial = finMetrics,
          educationalTools = eduMetrics,
          tasksEvents = tasksMetrics,
          digitalOffice = officeMetrics,
          issues = issues.sortedBy { it.severity.ordinal },
          demoRecordsCount = demoCount,
          operationalRecordsCount = operationalCount,
          restrictedModuleTitlesAr = restrictedTitles,
          schoolType = resolvedCaps.schoolType,
          tuitionReportsEnabled = resolvedCaps.tuitionReportsEnabled,
        ),
      )
    }
  }

  /**
   * Phase 3A — Hierarchical Academic Analytics for Section 10 (`ANALYTICS_DATA_QUALITY`).
   *
   * Strictly enforces unchanged [LocalPermissionPolicy]:
   * - Requires `ANALYTICS_DATA_QUALITY VIEW` (`PRINCIPAL`, `VICE_PRINCIPAL`, `TECH_ADMIN`).
   * - `ADMIN_STAFF`, `ACCOUNTANT`, and `TEACHER` are denied here.
   * - `TECH_ADMIN` receives structure/teacher metadata only (ZERO students, attendance, or grades).
   */
  fun observeHierarchicalAcademicAnalytics(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String? = null,
    selectedAcademicYearId: String? = null,
  ): Flow<LocalRepositoryResult<HierarchicalAcademicAnalyticsSnapshot>> {
    val decision = LocalPermissionPolicy.evaluate(actorRole, SchoolModule.ANALYTICS_DATA_QUALITY, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }

    val allowSchool = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.SCHOOL_MANAGEMENT)
    val allowTeachers = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.TEACHER_MANAGEMENT)
    val allowStudents = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.STUDENT_MANAGEMENT)
    val allowAttendance = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.ATTENDANCE_ABSENCE)
    val allowGrades = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.GRADES_EXAMS)

    val coreFlow = combine(
      if (allowSchool) schoolDao.observeAcademicYears(schoolId) else flowOf(emptyList()),
      if (allowSchool) structureDao.observeGradeLevels(schoolId) else flowOf(emptyList()),
      if (allowSchool) structureDao.observeSections(schoolId) else flowOf(emptyList()),
      if (allowSchool) structureDao.observeSubjects(schoolId) else flowOf(emptyList()),
      if (allowTeachers) teacherDao.observeTeachers(schoolId) else flowOf(emptyList()),
    ) { years, grades, sections, subjects, teachers ->
      CorePart(years, grades, sections, subjects, teachers)
    }

    val academicFlow = combine(
      if (allowTeachers) teacherDao.observeAssignments(schoolId) else flowOf(emptyList()),
      if (allowStudents) studentDao.observeStudents(schoolId) else flowOf(emptyList()),
      if (allowAttendance) attendanceDao.observeAttendanceRecords(schoolId) else flowOf(emptyList()),
      if (allowGrades) gradesDao.observeExams(schoolId) else flowOf(emptyList()),
      if (allowGrades) gradesDao.observeAllGrades(schoolId) else flowOf(emptyList()),
    ) { assignments, students, attendance, exams, grades ->
      AcademicPart(assignments, students, attendance, exams, grades)
    }

    return combine(coreFlow, academicFlow) { core, acad ->
      LocalRepositoryResult.Success(
        HierarchicalAcademicAnalyticsCalculator.compute(
          years = core.years,
          selectedYearId = selectedAcademicYearId,
          grades = core.grades,
          sections = core.sections,
          subjects = core.subjects,
          teachers = core.teachers,
          assignments = acad.assignments,
          students = acad.students,
          attendanceRecords = acad.attendance,
          exams = acad.exams,
          gradeEntries = acad.grades,
          teacherScope = null,
          allowStudents = allowStudents,
          allowAttendance = allowAttendance,
          allowGrades = allowGrades,
          allowTeachers = allowTeachers,
        ),
      )
    }
  }

  /**
   * Phase 3A — Strictly scoped Teacher academic summary built from modules the Teacher IS
   * authorized to view (`SCHOOL_MANAGEMENT`, `STUDENT_MANAGEMENT`, `ATTENDANCE_ABSENCE`,
   * `GRADES_EXAMS`) without granting access to `ANALYTICS_DATA_QUALITY`.
   *
   * Enforces fail-closed [TeacherScopeResolver]:
   * - Unlinked, archived, transferred, or missing-profile teachers are denied immediately.
   * - Returns ONLY the teacher's assigned sections, assigned subjects, and current academic year.
   * - ZERO school-wide totals and ZERO other teachers' data.
   */
  fun observeTeacherScopedAcademicAnalytics(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String?,
  ): Flow<LocalRepositoryResult<HierarchicalAcademicAnalyticsSnapshot>> {
    if (actorRole != SchoolRole.TEACHER) {
      val denied = LocalAccessDecision.Denied(
        role = actorRole,
        module = SchoolModule.GRADES_EXAMS,
        action = ModuleAction.VIEW,
        reasonAr = "هذا المسار مخصص لملخص المعلم ضمن شعبه ومواده المسندة فقط.",
      )
      return flowOf(LocalRepositoryResult.Denied(denied))
    }

    val allowStudents = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.STUDENT_MANAGEMENT)
    val allowAttendance = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.ATTENDANCE_ABSENCE)
    val allowGrades = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.GRADES_EXAMS)
    val scopeFlow = teacherScopeResolver.observeScope(schoolId, actorRole, actorProfileId)

    val coreFlow = combine(
      schoolDao.observeAcademicYears(schoolId),
      structureDao.observeGradeLevels(schoolId),
      structureDao.observeSections(schoolId),
      structureDao.observeSubjects(schoolId),
      teacherDao.observeTeachers(schoolId),
    ) { years, grades, sections, subjects, teachers ->
      CorePart(years, grades, sections, subjects, teachers)
    }

    val academicFlow = combine(
      teacherDao.observeAssignments(schoolId),
      if (allowStudents) studentDao.observeStudents(schoolId) else flowOf(emptyList()),
      if (allowAttendance) attendanceDao.observeAttendanceRecords(schoolId) else flowOf(emptyList()),
      if (allowGrades) gradesDao.observeExams(schoolId) else flowOf(emptyList()),
      if (allowGrades) gradesDao.observeAllGrades(schoolId) else flowOf(emptyList()),
    ) { assignments, students, attendance, exams, grades ->
      AcademicPart(assignments, students, attendance, exams, grades)
    }

    return combine(scopeFlow, coreFlow, academicFlow) { scope, core, acad ->
      if (scope is TeacherScope.EmptyBlockedScope) {
        return@combine LocalRepositoryResult.Denied(
          TeacherScopeResolver.toDenied(SchoolModule.GRADES_EXAMS, ModuleAction.VIEW, scope),
        )
      }
      if (scope !is TeacherScope.Scoped) {
        return@combine LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(
            role = actorRole,
            module = SchoolModule.GRADES_EXAMS,
            action = ModuleAction.VIEW,
            reasonAr = "تعذّر تحديد نطاق المعلم بشكل موثوق.",
          ),
        )
      }

      LocalRepositoryResult.Success(
        HierarchicalAcademicAnalyticsCalculator.compute(
          years = core.years,
          selectedYearId = scope.academicYearId,
          grades = core.grades,
          sections = core.sections,
          subjects = core.subjects,
          teachers = core.teachers,
          assignments = acad.assignments,
          students = acad.students,
          attendanceRecords = acad.attendance,
          exams = acad.exams,
          gradeEntries = acad.grades,
          teacherScope = scope,
          allowStudents = allowStudents,
          allowAttendance = allowAttendance,
          allowGrades = allowGrades,
          allowTeachers = true,
        ),
      )
    }
  }

  private data class CorePart(
    val years: List<com.iraqischool.platform.local.data.db.LocalAcademicYearEntity>,
    val grades: List<com.iraqischool.platform.local.data.db.LocalGradeLevelEntity>,
    val sections: List<com.iraqischool.platform.local.data.db.LocalSectionEntity>,
    val subjects: List<com.iraqischool.platform.local.data.db.LocalSubjectEntity>,
    val teachers: List<LocalTeacherEntity>,
  )

  private data class AcademicPart(
    val assignments: List<LocalTeacherAssignmentEntity>,
    val students: List<LocalStudentEntity>,
    val attendance: List<LocalAttendanceRecordEntity>,
    val exams: List<LocalExamEntity>,
    val grades: List<LocalStudentGradeEntity>,
  )

  private data class OpsPart(
    val events: List<LocalCalendarEventEntity>,
    val tasks: List<LocalSchoolTaskEntity>,
    val docs: List<LocalOfficeDocumentEntity>,
    val atts: List<LocalOfficeAttachmentEntity>,
  )

  private data class FinancePart(
    val schoolTypeRaw: String?,
    val categories: List<LocalFinanceCategoryEntity>,
    val invoices: List<LocalStudentInvoiceEntity>,
    val vouchers: List<LocalFinancialVoucherEntity>,
  )

  private data class EduPart(
    val plans: List<LocalLessonPlanEntity>,
    val questions: List<LocalBankQuestionEntity>,
    val notes: List<LocalClassroomNoteEntity>,
  )
}
