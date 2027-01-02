package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.AttendanceDao
import com.iraqischool.platform.local.data.db.CalendarEventDao
import com.iraqischool.platform.local.data.db.DigitalOfficeDao
import com.iraqischool.platform.local.data.db.EducationalToolsDao
import com.iraqischool.platform.local.data.db.FinanceDao
import com.iraqischool.platform.local.data.db.GradesExamsDao
import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalAttendanceRecordEntity
import com.iraqischool.platform.local.data.db.LocalBankQuestionEntity
import com.iraqischool.platform.local.data.db.LocalCalendarEventEntity
import com.iraqischool.platform.local.data.db.LocalClassroomNoteEntity
import com.iraqischool.platform.local.data.db.LocalExamEntity
import com.iraqischool.platform.local.data.db.LocalFinanceCategoryEntity
import com.iraqischool.platform.local.data.db.LocalFinancialVoucherEntity
import com.iraqischool.platform.local.data.db.LocalLessonPlanEntity
import com.iraqischool.platform.local.data.db.LocalOfficeDocumentEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolTaskEntity
import com.iraqischool.platform.local.data.db.LocalSectionEntity
import com.iraqischool.platform.local.data.db.LocalSeedMetadataEntity
import com.iraqischool.platform.local.data.db.LocalStudentEntity
import com.iraqischool.platform.local.data.db.LocalStudentInvoiceEntity
import com.iraqischool.platform.local.data.db.LocalTeacherAssignmentEntity
import com.iraqischool.platform.local.data.db.LocalTeacherEntity
import com.iraqischool.platform.local.data.db.SchoolStructureDao
import com.iraqischool.platform.local.data.db.SchoolTaskDao
import com.iraqischool.platform.local.data.db.StudentDao
import com.iraqischool.platform.local.data.db.TeacherDao
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.DashboardAlertItem
import com.iraqischool.platform.local.model.DashboardAttendanceSummary
import com.iraqischool.platform.local.model.DashboardEducationSummary
import com.iraqischool.platform.local.model.DashboardFinanceSummary
import com.iraqischool.platform.local.model.DashboardGradesSummary
import com.iraqischool.platform.local.model.DashboardOfficeSummary
import com.iraqischool.platform.local.model.DashboardPeopleSummary
import com.iraqischool.platform.local.model.DashboardSystemSummary
import com.iraqischool.platform.local.model.DashboardTasksSummary
import com.iraqischool.platform.local.model.FinanceCategoryModel
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.FinancialVoucherModel
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.LocalDashboardSnapshot
import com.iraqischool.platform.local.model.OfficeDocumentStatus
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.model.StudentInvoiceModel
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.security.CalendarTasksPermissionRules
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.security.SchoolTypePolicy
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.security.TeacherScopeResolver
import com.iraqischool.platform.ui.components.StatusTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

/**
 * Read-only, strictly role-scoped Repository for the Home Operational Dashboard (P1.3).
 *
 * Defense-in-depth RBAC guarantees:
 * 1. EVERY source Room Flow is subscribed ONLY if [LocalPermissionPolicy.canViewModule] allows
 *    the active role to view that module; otherwise `flowOf(emptyList())` is used and the table
 *    is NEVER queried.
 * 2. [SchoolRole.FINANCIAL_MANAGEMENT] is strictly restricted to [SchoolRole.PRINCIPAL] and
 *    [SchoolRole.ACCOUNTANT].
 * 3. [SchoolRole.TECH_ADMIN] NEVER receives student, attendance, grade, financial, educational,
 *    or confidential office document data.
 * 4. All aggregation executes off the Main Thread via `.flowOn(Dispatchers.Default)`.
 */
class LocalDashboardRepository(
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
  private val todayIsoProvider: () -> String = {
    CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis())
  },
  private val teacherScopeResolver: TeacherScopeResolver? = null,
) {

  fun observeDashboard(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String? = null,
  ): Flow<LocalDashboardSnapshot> {
    val isTechAdmin = actorRole == SchoolRole.TECH_ADMIN
    val scopeFlow = TeacherScopeResolver.observeOrFailClosed(teacherScopeResolver, schoolId, actorRole, actorProfileId)

    val allowSchool = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.SCHOOL_MANAGEMENT)
    val allowTeachers = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.TEACHER_MANAGEMENT)
    val allowStudents = !isTechAdmin && LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.STUDENT_MANAGEMENT)
    val allowAttendance = !isTechAdmin && LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.ATTENDANCE_ABSENCE)
    val allowGrades = !isTechAdmin && LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.GRADES_EXAMS)
    val allowCalendar = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.CALENDAR_TASKS)
    val allowFinance = !isTechAdmin && LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.FINANCIAL_MANAGEMENT)
    val allowEdu = !isTechAdmin && LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.EDUCATIONAL_TOOLS)
    val allowOffice = LocalPermissionPolicy.canViewModule(actorRole, SchoolModule.DIGITAL_OFFICE)
    val allowConfidentialOffice = actorRole in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)

    val peopleFlow = combine(
      if (allowStudents) studentDao.observeStudents(schoolId) else flowOf(emptyList()),
      if (allowTeachers) teacherDao.observeTeachers(schoolId) else flowOf(emptyList()),
      if (allowTeachers) teacherDao.observeAssignments(schoolId) else flowOf(emptyList()),
    ) { students, teachers, assignments ->
      PeoplePart(students, teachers, assignments)
    }

    val academicFlow = combine(
      if (allowAttendance) attendanceDao.observeAttendanceRecords(schoolId) else flowOf(emptyList()),
      if (allowGrades) gradesDao.observeExams(schoolId) else flowOf(emptyList()),
      if (allowEdu) toolsDao.observeLessonPlans(schoolId) else flowOf(emptyList()),
      if (allowEdu) toolsDao.observeQuestions(schoolId) else flowOf(emptyList()),
      if (allowEdu) toolsDao.observeClassroomNotes(schoolId) else flowOf(emptyList()),
    ) { attendance, exams, plans, questions, notes ->
      AcademicPart(attendance, exams, plans, questions, notes)
    }

    val opsFlow = combine(
      if (allowCalendar) taskDao.observeTasks(schoolId) else flowOf(emptyList()),
      if (allowCalendar) calendarDao.observeEvents(schoolId) else flowOf(emptyList()),
      if (allowOffice) officeDao.observeDocuments(schoolId) else flowOf(emptyList()),
    ) { tasks, events, docs ->
      OpsPart(tasks, events, docs)
    }

    val finFlow = combine(
      schoolDao.observeSchoolById(schoolId),
      if (allowFinance) schoolDao.observeAcademicYears(schoolId) else flowOf(emptyList()),
      if (allowFinance) financeDao.observeCategories(schoolId) else flowOf(emptyList()),
      if (allowFinance) financeDao.observeInvoices(schoolId) else flowOf(emptyList()),
      if (allowFinance) financeDao.observeVouchers(schoolId) else flowOf(emptyList()),
    ) { schoolEntity, years, categories, invoices, vouchers ->
      FinancePart(
        schoolTypeRaw = schoolEntity?.schoolType,
        years = years,
        categories = categories,
        invoices = invoices,
        vouchers = vouchers,
      )
    }

    val systemFlow = if (isTechAdmin && allowSchool) {
      combine(
        schoolDao.observeAcademicYears(schoolId),
        structureDao.observeSections(schoolId),
        schoolDao.observeLatestSeedMetadata(),
        schoolDao.observeRecentAuditLogs(schoolId, limit = 1),
      ) { years, sections, seedMeta, _ ->
        SystemPart(years, sections, seedMeta)
      }.map { part ->
        val auditCount = schoolDao.countAuditLogs(schoolId)
        DashboardSystemSummary(
          schemaVersion = LocalSchoolDatabase.SCHEMA_VERSION,
          academicYearsCount = part.years.size,
          activeSectionsCount = part.sections.count { !it.isArchived },
          auditLogsCount = auditCount,
          lastSeedKey = part.seedMeta?.seedKey,
        )
      }
    } else {
      flowOf(null)
    }

    val scopeAndSystemFlow = combine(scopeFlow, systemFlow) { scope, sys ->
      scope to sys
    }

    return combine(
      scopeAndSystemFlow,
      peopleFlow,
      academicFlow,
      opsFlow,
      finFlow,
    ) { (scope, sys), people, academic, ops, fin ->
      val todayIso = todayIsoProvider()

      val resolvedCaps = SchoolTypePolicy.resolveRestrictive(fin.schoolTypeRaw)

      if (scope is TeacherScope.EmptyBlockedScope) {
        return@combine LocalDashboardSnapshot(
          role = actorRole,
          schoolId = schoolId,
          todayIso = todayIso,
          people = null,
          attendance = null,
          grades = null,
          tasks = null,
          finance = null,
          office = null,
          education = null,
          system = null,
          alerts = listOf(
            DashboardAlertItem(
              id = "alert_teacher_scope_blocked",
              titleAr = "حساب المعلم غير مقيّد بنطاق فعّال",
              detailAr = scope.messageAr,
              tone = StatusTone.WARNING,
              targetModule = SchoolModule.SCHOOL_MANAGEMENT,
            ),
          ),
          schoolType = resolvedCaps.schoolType,
        )
      }

      val scopedStudents = if (scope is TeacherScope.Scoped) {
        people.students.filter { scope.allowsSection(it.sectionId, it.academicYearId) }
      } else people.students

      val scopedAttendance = if (scope is TeacherScope.Scoped) {
        academic.attendance.filter { scope.allowsSection(it.sectionId, it.academicYearId) }
      } else academic.attendance

      val scopedExams = if (scope is TeacherScope.Scoped) {
        academic.exams.filter { scope.allowsPair(it.sectionId, it.subjectId, it.academicYearId) }
      } else academic.exams

      val scopedPlans = if (scope is TeacherScope.Scoped) {
        academic.plans.filter { p ->
          val sec = p.sectionId?.takeIf { it.isNotBlank() }
          if (sec != null) scope.allowsPair(sec, p.subjectId, p.academicYearId)
          else scope.allowsSubject(p.subjectId, p.academicYearId)
        }
      } else academic.plans

      val scopedQuestions = if (scope is TeacherScope.Scoped) {
        academic.questions.filter { scope.allowsSubject(it.subjectId, it.academicYearId) }
      } else academic.questions

      val scopedNotes = if (scope is TeacherScope.Scoped) {
        academic.notes.filter { scope.allowsPair(it.sectionId, it.subjectId, it.academicYearId) }
      } else academic.notes

      val scopedTasks = ops.tasks.filter { t ->
        val profileOk = CalendarTasksPermissionRules.canAccessTaskByProfile(
          actorRole = actorRole,
          actorProfileId = actorProfileId,
          assigneeProfileId = t.assigneeProfileId,
          createdByProfileId = t.createdByProfileId,
        )
        val yearOk = scope !is TeacherScope.Scoped ||
          t.academicYearId == null ||
          t.academicYearId == scope.academicYearId
        profileOk && yearOk
      }

      val scopedEvents = if (scope is TeacherScope.Scoped) {
        ops.events.filter { e ->
          e.academicYearId == scope.academicYearId &&
            (e.sectionId.isNullOrBlank() || e.sectionId in scope.assignedSectionIds)
        }
      } else ops.events

      val peopleSummary = if (allowStudents || allowTeachers) {
        val activeStudents = if (allowStudents) {
          scopedStudents.count { !it.isArchived && it.enrollmentStatus == "ACTIVE" }
        } else null
        val activeTeachersList = if (allowTeachers) {
          people.teachers.filter { !it.isArchived && it.employmentStatus == "ACTIVE" }
        } else null
        val unassignedCount = activeTeachersList?.let { active ->
          val assignedIds = people.assignments.map { it.teacherId }.toSet()
          active.count { it.id !in assignedIds }
        }
        DashboardPeopleSummary(
          activeStudents = activeStudents,
          activeTeachers = activeTeachersList?.size,
          unassignedActiveTeachers = unassignedCount,
        )
      } else null

      val attendanceSummary = if (allowAttendance) {
        val todayRecords = scopedAttendance.filter { it.attendanceDateIso == todayIso }
        val present = todayRecords.count { it.status == "PRESENT" }
        val late = todayRecords.count { it.status == "LATE" }
        val absent = todayRecords.count { it.status == "ABSENT" }
        val excused = todayRecords.count { it.status == "EXCUSED" }
        val total = todayRecords.size
        val rate = if (total == 0) null else (((present + late) * 1000.0) / total).roundToInt() / 10.0
        val latestDate = scopedAttendance.maxOfOrNull { it.attendanceDateIso }
        DashboardAttendanceSummary(
          todayTotal = total,
          todayPresent = present,
          todayLate = late,
          todayAbsent = absent,
          todayExcused = excused,
          todayRatePercent = rate,
          latestRecordedDateIso = latestDate,
        )
      } else null

      val gradesSummary = if (allowGrades) {
        val activeExams = scopedExams.filter { !it.isArchived }
        DashboardGradesSummary(
          activeExams = activeExams.size,
          draftExams = activeExams.count { it.workflowStatus == GradeWorkflowStatus.DRAFT.name },
          underReviewExams = activeExams.count { it.workflowStatus == GradeWorkflowStatus.UNDER_REVIEW.name },
          approvedLockedExams = activeExams.count { it.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED.name },
        )
      } else null

      val tasksSummary = if (allowCalendar) {
        val eligibleTasks = scopedTasks.filter {
          !it.isArchived && it.status in setOf(
            TaskStatus.NEW.name,
            TaskStatus.IN_PROGRESS.name,
            TaskStatus.COMPLETED.name,
          )
        }
        val openTasks = eligibleTasks.filter {
          it.status == TaskStatus.NEW.name || it.status == TaskStatus.IN_PROGRESS.name
        }
        val overdueTasks = openTasks.count { it.dueDateIso < todayIso }
        val upcomingEvents = scopedEvents.count { it.status == "ACTIVE" && it.startDateIso >= todayIso }
        DashboardTasksSummary(
          openTasks = openTasks.size,
          overdueTasks = overdueTasks,
          activeUpcomingEvents = upcomingEvents,
          eligibleTasksCount = eligibleTasks.size,
        )
      } else null

      val financeSummary = if (allowFinance) {
        computeFinanceSummary(fin, todayIso, resolvedCaps.tuitionReportsEnabled)
      } else null

      val officeSummary = if (allowOffice) {
        val visibleDocs = ops.docs.filter { allowConfidentialOffice || !it.isConfidential }
        val pendingReview = visibleDocs.count {
          !it.isArchived && it.status == OfficeDocumentStatus.IN_REVIEW.name
        }
        val overdueDocs = visibleDocs.count {
          !it.isArchived &&
            it.status !in setOf(
              OfficeDocumentStatus.CLOSED.name,
              OfficeDocumentStatus.DISPATCHED.name,
              OfficeDocumentStatus.ARCHIVED.name,
            ) &&
            it.dueDateIso != null && it.dueDateIso < todayIso
        }
        DashboardOfficeSummary(
          visibleDocuments = visibleDocs.size,
          pendingReviewDocuments = pendingReview,
          overdueDocuments = overdueDocs,
          confidentialExcluded = !allowConfidentialOffice,
        )
      } else null

      val eduSummary = if (allowEdu) {
        DashboardEducationSummary(
          lessonPlansCount = scopedPlans.count { !it.isArchived },
          questionsCount = scopedQuestions.count { !it.isArchived },
          classroomNotesCount = scopedNotes.count { !it.isArchived },
        )
      } else null

      val alerts = buildRoleAlerts(
        role = actorRole,
        people = peopleSummary,
        attendance = attendanceSummary,
        grades = gradesSummary,
        tasks = tasksSummary,
        finance = financeSummary,
        office = officeSummary,
      )

      LocalDashboardSnapshot(
        role = actorRole,
        schoolId = schoolId,
        todayIso = todayIso,
        people = peopleSummary,
        attendance = attendanceSummary,
        grades = gradesSummary,
        tasks = tasksSummary,
        finance = financeSummary,
        office = officeSummary,
        education = eduSummary,
        system = sys,
        alerts = alerts,
        schoolType = resolvedCaps.schoolType,
      )
    }.flowOn(Dispatchers.Default)
  }

  private fun computeFinanceSummary(
    fin: FinancePart,
    todayIso: String,
    tuitionReportsEnabled: Boolean,
  ): DashboardFinanceSummary {
    val catModels = fin.categories.map { c ->
      FinanceCategoryModel(
        id = c.id,
        schoolId = c.schoolId,
        code = c.code,
        nameAr = c.nameAr,
        categoryType = runCatching { FinanceCategoryType.valueOf(c.categoryType) }
          .getOrDefault(FinanceCategoryType.INCOME),
        description = c.description,
        isArchived = c.isArchived,
        isDemoData = c.isDemoData,
      )
    }
    val paidByInv = fin.vouchers
      .filter {
        it.invoiceId != null &&
          it.voucherType == VoucherType.RECEIPT.name &&
          it.status == VoucherStatus.POSTED.name
      }
      .groupBy { it.invoiceId!! }
      .mapValues { (_, list) -> list.fold(0L) { acc, v -> acc + v.amountIqd } }

    val invModels = if (tuitionReportsEnabled) {
      fin.invoices.map { i ->
        val paid = paidByInv[i.id] ?: 0L
        StudentInvoiceModel(
          id = i.id,
          schoolId = i.schoolId,
          academicYearId = i.academicYearId,
          academicYearLabel = "",
          studentId = i.studentId,
          studentName = "",
          studentCode = "",
          categoryId = i.categoryId,
          categoryNameAr = "",
          invoiceNumber = i.invoiceNumber,
          title = i.title,
          dueDateIso = i.dueDateIso,
          grossAmountIqd = i.grossAmountIqd,
          discountIqd = i.discountIqd,
          netAmountIqd = i.netAmountIqd,
          paidIqd = paid,
          remainingIqd = (i.netAmountIqd - paid).coerceAtLeast(0L),
          status = runCatching { InvoiceStatus.valueOf(i.status) }.getOrDefault(InvoiceStatus.UNPAID),
          cancelReasonAr = i.cancelReasonAr,
          isArchived = i.isArchived,
          isDemoData = i.isDemoData,
        )
      }
    } else {
      emptyList()
    }

    val vchModels = fin.vouchers.map { v ->
      FinancialVoucherModel(
        id = v.id,
        schoolId = v.schoolId,
        academicYearId = v.academicYearId,
        academicYearLabel = "",
        voucherNumber = v.voucherNumber,
        voucherType = runCatching { VoucherType.valueOf(v.voucherType) }.getOrDefault(VoucherType.RECEIPT),
        categoryId = v.categoryId,
        categoryNameAr = "",
        invoiceId = v.invoiceId,
        invoiceNumber = null,
        studentId = v.studentId,
        studentName = null,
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

    val report = IqdMoneyUtils.computeReport(
      categories = catModels,
      invoices = invModels,
      vouchers = vchModels,
      includeTuitionMetrics = tuitionReportsEnabled,
    )
    if (!tuitionReportsEnabled) {
      return DashboardFinanceSummary(
        totalRevenueIqd = report.totalRevenueIqd,
        totalExpensesIqd = report.totalExpensesIqd,
        netBalanceIqd = report.netBalanceIqd,
        totalOutstandingIqd = 0L,
        unpaidOrPartialInvoicesCount = 0,
        overdueInvoicesCount = 0,
        activeInvoicesCount = 0,
        activeInvoicesUnpaidOrPartialCount = 0,
        activeInvoicesOverdueCount = 0,
        tuitionEnabled = false,
      )
    }
    val activePayable = invModels.filter {
      !it.isArchived && it.status != InvoiceStatus.CANCELLED && it.remainingIqd > 0L
    }
    // Rev.2 scope for «فترة مالية منضبطة»: strictly current non-archived academic year, excluding archived & cancelled.
    val currentYearId = fin.years.firstOrNull { !it.isArchived && it.isCurrent }?.id
    val currentYearEligibleInvoices = if (currentYearId != null) {
      invModels.filter {
        !it.isArchived &&
          it.status != InvoiceStatus.CANCELLED &&
          it.academicYearId == currentYearId
      }
    } else {
      emptyList()
    }
    val currentYearPayable = currentYearEligibleInvoices.filter { it.remainingIqd > 0L }
    return DashboardFinanceSummary(
      totalRevenueIqd = report.totalRevenueIqd,
      totalExpensesIqd = report.totalExpensesIqd,
      netBalanceIqd = report.netBalanceIqd,
      totalOutstandingIqd = report.totalOutstandingIqd,
      unpaidOrPartialInvoicesCount = activePayable.size,
      overdueInvoicesCount = activePayable.count { it.dueDateIso < todayIso },
      activeInvoicesCount = currentYearEligibleInvoices.size,
      activeInvoicesUnpaidOrPartialCount = currentYearPayable.size,
      activeInvoicesOverdueCount = currentYearPayable.count { it.dueDateIso < todayIso },
      tuitionEnabled = true,
    )
  }

  private fun buildRoleAlerts(
    role: SchoolRole,
    people: DashboardPeopleSummary?,
    attendance: DashboardAttendanceSummary?,
    grades: DashboardGradesSummary?,
    tasks: DashboardTasksSummary?,
    finance: DashboardFinanceSummary?,
    office: DashboardOfficeSummary?,
  ): List<DashboardAlertItem> {
    val alerts = mutableListOf<DashboardAlertItem>()

    if (finance != null && finance.tuitionEnabled && finance.overdueInvoicesCount > 0) {
      alerts += DashboardAlertItem(
        id = "alert_overdue_invoices",
        titleAr = "فواتير متأخرة السداد",
        detailAr = "يوجد ${finance.overdueInvoicesCount} فاتورة تجاوزت تاريخ الاستحقاق ولم تُسدَّد بالكامل.",
        tone = StatusTone.ERROR,
        targetModule = SchoolModule.FINANCIAL_MANAGEMENT,
        targetTabId = "fin_tab_invoices",
      )
    }

    if (grades != null && role in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL) && grades.underReviewExams > 0) {
      alerts += DashboardAlertItem(
        id = "alert_exams_awaiting_approval",
        titleAr = "امتحانات بانتظار الاعتماد والقفل",
        detailAr = "يوجد ${grades.underReviewExams} امتحان قيد المراجعة جاهز للتدقيق والاعتماد.",
        tone = StatusTone.WARNING,
        targetModule = SchoolModule.GRADES_EXAMS,
      )
    } else if (grades != null && role == SchoolRole.TEACHER && grades.draftExams > 0) {
      alerts += DashboardAlertItem(
        id = "alert_teacher_draft_exams",
        titleAr = "امتحانات بانتظار استكمال الرصد",
        detailAr = "يوجد ${grades.draftExams} امتحان في حالة مسودة.",
        tone = StatusTone.INFO,
        targetModule = SchoolModule.GRADES_EXAMS,
      )
    }

    if (attendance != null && attendance.todayAbsent > 0) {
      alerts += DashboardAlertItem(
        id = "alert_today_absent",
        titleAr = "حالات غياب مسجلة اليوم",
        detailAr = "تم تسجيل ${attendance.todayAbsent} حالة غياب بتاريخ اليوم.",
        tone = StatusTone.WARNING,
        targetModule = SchoolModule.ATTENDANCE_ABSENCE,
      )
    } else if (attendance != null && attendance.todayTotal == 0 && role in setOf(
        SchoolRole.PRINCIPAL,
        SchoolRole.VICE_PRINCIPAL,
        SchoolRole.TEACHER,
      )
    ) {
      val detail = if (!attendance.latestRecordedDateIso.isNullOrBlank()) {
        "لم يُسجَّل حضور اليوم بعد. آخر تسجيل محفوظ بتاريخ ${attendance.latestRecordedDateIso}."
      } else {
        "لا توجد سجلات حضور مسجلة حتى الآن."
      }
      alerts += DashboardAlertItem(
        id = "alert_attendance_missing_today",
        titleAr = "لا توجد سجلات حضور اليوم",
        detailAr = detail,
        tone = StatusTone.INFO,
        targetModule = SchoolModule.ATTENDANCE_ABSENCE,
      )
    }

    if (tasks != null && tasks.overdueTasks > 0) {
      alerts += DashboardAlertItem(
        id = "alert_overdue_tasks",
        titleAr = "مهام متأخرة عن موعدها",
        detailAr = "يوجد ${tasks.overdueTasks} مهمة مفتوحة تجاوزت تاريخ الاستحقاق.",
        tone = StatusTone.WARNING,
        targetModule = SchoolModule.CALENDAR_TASKS,
        targetTabIndex = 1, // CalendarTasksTab.TASKS
      )
    }

    if (office != null && (office.overdueDocuments > 0 || office.pendingReviewDocuments > 0)) {
      val detail = buildString {
        if (office.pendingReviewDocuments > 0) append("${office.pendingReviewDocuments} معاملة قيد المراجعة")
        if (office.pendingReviewDocuments > 0 && office.overdueDocuments > 0) append("، و")
        if (office.overdueDocuments > 0) append("${office.overdueDocuments} معاملة متأخرة")
        append(".")
      }
      alerts += DashboardAlertItem(
        id = "alert_office_followup",
        titleAr = "معاملات إدارية تتطلب متابعة",
        detailAr = detail,
        tone = if (office.overdueDocuments > 0) StatusTone.WARNING else StatusTone.INFO,
        targetModule = SchoolModule.DIGITAL_OFFICE,
        targetTabIndex = 0, // DigitalOfficeTab.CORRESPONDENCE
      )
    }

    if (people?.unassignedActiveTeachers != null && people.unassignedActiveTeachers > 0 &&
      role in setOf(SchoolRole.PRINCIPAL, SchoolRole.TECH_ADMIN)
    ) {
      alerts += DashboardAlertItem(
        id = "alert_unassigned_teachers",
        titleAr = "معلمون نشطون دون إسناد تدريسي",
        detailAr = "يوجد ${people.unassignedActiveTeachers} معلم بدون إسناد لمادة أو شعبة.",
        tone = StatusTone.INFO,
        targetModule = SchoolModule.TEACHER_MANAGEMENT,
      )
    }

    return alerts
      .sortedBy {
        when (it.tone) {
          StatusTone.ERROR -> 0
          StatusTone.WARNING -> 1
          StatusTone.INFO -> 2
          else -> 3
        }
      }
      .take(4)
  }

  private data class PeoplePart(
    val students: List<LocalStudentEntity>,
    val teachers: List<LocalTeacherEntity>,
    val assignments: List<LocalTeacherAssignmentEntity>,
  )

  private data class AcademicPart(
    val attendance: List<LocalAttendanceRecordEntity>,
    val exams: List<LocalExamEntity>,
    val plans: List<LocalLessonPlanEntity>,
    val questions: List<LocalBankQuestionEntity>,
    val notes: List<LocalClassroomNoteEntity>,
  )

  private data class OpsPart(
    val tasks: List<LocalSchoolTaskEntity>,
    val events: List<LocalCalendarEventEntity>,
    val docs: List<LocalOfficeDocumentEntity>,
  )

  private data class FinancePart(
    val schoolTypeRaw: String?,
    val years: List<LocalAcademicYearEntity>,
    val categories: List<LocalFinanceCategoryEntity>,
    val invoices: List<LocalStudentInvoiceEntity>,
    val vouchers: List<LocalFinancialVoucherEntity>,
  )

  private data class SystemPart(
    val years: List<LocalAcademicYearEntity>,
    val sections: List<LocalSectionEntity>,
    val seedMeta: LocalSeedMetadataEntity?,
  )
}
