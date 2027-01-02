package com.iraqischool.platform.local.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.DashboardAttendanceSummary
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.LocalDashboardSnapshot
import com.iraqischool.platform.local.model.LocalDashboardState
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.local.ui.LocalModuleRegistry
import com.iraqischool.platform.local.ui.LocalModuleRequest
import com.iraqischool.platform.local.ui.ModuleCategory
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.DomainIconBadge
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.ProgressRing
import com.iraqischool.platform.ui.components.SectionHeader
import com.iraqischool.platform.ui.components.StandardErrorState
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.components.StandardStatusBadge
import com.iraqischool.platform.ui.components.StatusTone
import com.iraqischool.platform.ui.components.TactileCard
import com.iraqischool.platform.ui.theme.AppColors
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.util.Locale

private data class LiveKpiCardData(
  val id: String,
  val label: String,
  val value: String,
  val supportingText: String?,
  val tone: StatusTone,
  val domainCategory: ModuleCategory,
  val flatStyle: Boolean = false,
  val targetRequest: LocalModuleRequest,
)

private fun quickOpenTestTag(module: SchoolModule): String = when (module) {
  SchoolModule.SCHOOL_MANAGEMENT -> "quick_open_school_admin"
  SchoolModule.STUDENT_MANAGEMENT -> "quick_open_students"
  SchoolModule.TEACHER_MANAGEMENT -> "quick_open_teachers"
  SchoolModule.ATTENDANCE_ABSENCE -> "quick_open_attendance"
  SchoolModule.GRADES_EXAMS -> "quick_open_grades"
  SchoolModule.CALENDAR_TASKS -> "quick_open_calendar_tasks"
  SchoolModule.FINANCIAL_MANAGEMENT -> "quick_open_finance"
  SchoolModule.EDUCATIONAL_TOOLS -> "quick_open_edu_tools"
  SchoolModule.DIGITAL_OFFICE -> "quick_open_digital_office"
  SchoolModule.ANALYTICS_DATA_QUALITY -> "quick_open_analytics"
}

private fun formatAttendanceKpi(attendance: DashboardAttendanceSummary): Pair<String, String> {
  val rate = attendance.todayRatePercent
  if (rate == null || attendance.todayTotal == 0) {
    val note = if (!attendance.latestRecordedDateIso.isNullOrBlank()) {
      "لا توجد سجلات اليوم • آخر: ${attendance.latestRecordedDateIso}"
    } else {
      "لا توجد سجلات حضور"
    }
    return "—" to note
  }
  val formattedRate = String.format(Locale.US, "%.1f%%", rate)
  val excusedSuffix = if (attendance.todayExcused > 0) " • مجاز ${attendance.todayExcused} بالمقام" else ""
  val detail = "حاضر/متأخر ${attendance.todayPresent + attendance.todayLate} من ${attendance.todayTotal} سجل$excusedSuffix"
  return formattedRate to detail
}

private fun buildRoleKpis(snapshot: LocalDashboardSnapshot): List<LiveKpiCardData> {
  val role = snapshot.role
  val items = mutableListOf<LiveKpiCardData>()

  fun addIfAllowed(card: LiveKpiCardData) {
    if (LocalPermissionPolicy.canViewModule(role, card.targetRequest.module)) {
      items += card
    }
  }

  when (role) {
    SchoolRole.PRINCIPAL -> {
      // C3 Decision Center: cap executive KPI grid at 4 highest-signal metrics (teachers covered in progress card).
      snapshot.attendance?.let { att ->
        val (value, note) = formatAttendanceKpi(att)
        addIfAllowed(
          LiveKpiCardData(
            id = "attendance",
            label = "معدل الحضور اليوم",
            value = value,
            supportingText = note,
            tone = when {
              att.todayRatePercent == null -> StatusTone.NEUTRAL
              att.todayRatePercent >= 90.0 -> StatusTone.SUCCESS
              att.todayRatePercent >= 75.0 -> StatusTone.WARNING
              else -> StatusTone.ERROR
            },
            domainCategory = ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
            targetRequest = LocalModuleRequest(SchoolModule.ATTENDANCE_ABSENCE),
          ),
        )
      }
      snapshot.grades?.let { gr ->
        addIfAllowed(
          LiveKpiCardData(
            id = "grades",
            label = "بانتظار الاعتماد",
            value = gr.awaitingApprovalCount.toString(),
            supportingText = "مسودة ${gr.draftExams} • معتمد ${gr.approvedLockedExams}",
            tone = if (gr.awaitingApprovalCount > 0) StatusTone.WARNING else StatusTone.NEUTRAL,
            domainCategory = ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
            targetRequest = LocalModuleRequest(SchoolModule.GRADES_EXAMS),
          ),
        )
      }
      snapshot.tasks?.let { tk ->
        addIfAllowed(
          LiveKpiCardData(
            id = "tasks",
            label = "المهام المفتوحة بالمدرسة",
            value = tk.openTasks.toString(),
            supportingText = if (tk.overdueTasks > 0) "${tk.overdueTasks} متأخرة" else "لا توجد متأخرة",
            tone = if (tk.overdueTasks > 0) StatusTone.WARNING else StatusTone.NEUTRAL,
            domainCategory = ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
            targetRequest = LocalModuleRequest(SchoolModule.CALENDAR_TASKS, initialTabIndex = 1),
          ),
        )
      }
      snapshot.office?.let { off ->
        addIfAllowed(
          LiveKpiCardData(
            id = "office",
            label = "معاملات قيد المراجعة",
            value = off.pendingReviewDocuments.toString(),
            supportingText = if (off.overdueDocuments > 0) "${off.overdueDocuments} متأخرة" else "إجمالي ${off.visibleDocuments}",
            tone = if (off.overdueDocuments > 0) StatusTone.WARNING else StatusTone.INFO,
            domainCategory = ModuleCategory.ADMIN_FINANCE,
            targetRequest = LocalModuleRequest(SchoolModule.DIGITAL_OFFICE, initialTabIndex = 0),
          ),
        )
      }
    }

    SchoolRole.VICE_PRINCIPAL -> {
      snapshot.people?.activeStudents?.let { count ->
        addIfAllowed(
          LiveKpiCardData(
            id = "students",
            label = "الطلاب النشطون",
            value = count.toString(),
            supportingText = "المسجلون حالياً",
            tone = StatusTone.INFO,
            domainCategory = ModuleCategory.ACADEMIC_SCHOOL,
            targetRequest = LocalModuleRequest(SchoolModule.STUDENT_MANAGEMENT),
          ),
        )
      }
      snapshot.attendance?.let { att ->
        val (value, note) = formatAttendanceKpi(att)
        addIfAllowed(
          LiveKpiCardData(
            id = "attendance",
            label = "معدل الحضور اليوم",
            value = value,
            supportingText = note,
            tone = if (att.todayAbsent > 0) StatusTone.WARNING else StatusTone.NEUTRAL,
            domainCategory = ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
            targetRequest = LocalModuleRequest(SchoolModule.ATTENDANCE_ABSENCE),
          ),
        )
      }
      snapshot.grades?.let { gr ->
        addIfAllowed(
          LiveKpiCardData(
            id = "grades",
            label = "امتحانات للمراجعة",
            value = gr.awaitingApprovalCount.toString(),
            supportingText = "معتمد ومقفل: ${gr.approvedLockedExams}",
            tone = if (gr.awaitingApprovalCount > 0) StatusTone.WARNING else StatusTone.SUCCESS,
            domainCategory = ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
            targetRequest = LocalModuleRequest(SchoolModule.GRADES_EXAMS),
          ),
        )
      }
      snapshot.tasks?.let { tk ->
        addIfAllowed(
          LiveKpiCardData(
            id = "tasks",
            label = "المهام المفتوحة بالمدرسة",
            value = tk.openTasks.toString(),
            supportingText = "متأخرة ${tk.overdueTasks} • فعاليات ${tk.activeUpcomingEvents}",
            tone = if (tk.overdueTasks > 0) StatusTone.WARNING else StatusTone.INFO,
            domainCategory = ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
            targetRequest = LocalModuleRequest(SchoolModule.CALENDAR_TASKS, initialTabIndex = 1),
          ),
        )
      }
    }

    SchoolRole.TEACHER -> {
      snapshot.attendance?.let { att ->
        val (value, note) = formatAttendanceKpi(att)
        addIfAllowed(
          LiveKpiCardData(
            id = "attendance",
            label = "معدل الحضور اليوم",
            value = value,
            supportingText = note,
            tone = if (att.todayTotal == 0) StatusTone.NEUTRAL else StatusTone.SUCCESS,
            domainCategory = ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
            targetRequest = LocalModuleRequest(SchoolModule.ATTENDANCE_ABSENCE),
          ),
        )
      }
      snapshot.grades?.let { gr ->
        addIfAllowed(
          LiveKpiCardData(
            id = "grades",
            label = "امتحانات قيد الرصد",
            value = gr.openForEntryCount.toString(),
            supportingText = "مسودة ${gr.draftExams} • مراجعة ${gr.underReviewExams}",
            tone = if (gr.draftExams > 0) StatusTone.INFO else StatusTone.NEUTRAL,
            domainCategory = ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
            targetRequest = LocalModuleRequest(SchoolModule.GRADES_EXAMS),
          ),
        )
      }
      snapshot.education?.let { edu ->
        addIfAllowed(
          LiveKpiCardData(
            id = "edu_tools",
            label = "خطط الدروس",
            value = edu.lessonPlansCount.toString(),
            supportingText = "الأسئلة: ${edu.questionsCount} • ملاحظات: ${edu.classroomNotesCount}",
            tone = StatusTone.INFO,
            domainCategory = ModuleCategory.ACADEMIC_SCHOOL,
            targetRequest = LocalModuleRequest(SchoolModule.EDUCATIONAL_TOOLS, initialTabIndex = 0),
          ),
        )
      }
      snapshot.tasks?.let { tk ->
        addIfAllowed(
          LiveKpiCardData(
            id = "tasks",
            label = "مهام المدرسة المفتوحة",
            value = tk.openTasks.toString(),
            supportingText = if (tk.overdueTasks > 0) "${tk.overdueTasks} متأخرة على مستوى المدرسة" else "فعاليات المدرسة: ${tk.activeUpcomingEvents}",
            tone = if (tk.overdueTasks > 0) StatusTone.WARNING else StatusTone.NEUTRAL,
            domainCategory = ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
            targetRequest = LocalModuleRequest(SchoolModule.CALENDAR_TASKS, initialTabIndex = 1),
          ),
        )
      }
    }

    SchoolRole.ADMIN_STAFF -> {
      snapshot.people?.activeStudents?.let { count ->
        addIfAllowed(
          LiveKpiCardData(
            id = "students",
            label = "الطلاب النشطون",
            value = count.toString(),
            supportingText = "سجلات القيد الفعّالة",
            tone = StatusTone.INFO,
            domainCategory = ModuleCategory.ACADEMIC_SCHOOL,
            targetRequest = LocalModuleRequest(SchoolModule.STUDENT_MANAGEMENT),
          ),
        )
      }
      snapshot.attendance?.let { att ->
        val (value, note) = formatAttendanceKpi(att)
        addIfAllowed(
          LiveKpiCardData(
            id = "attendance",
            label = "معدل الحضور اليوم",
            value = value,
            supportingText = note,
            tone = StatusTone.NEUTRAL,
            domainCategory = ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
            targetRequest = LocalModuleRequest(SchoolModule.ATTENDANCE_ABSENCE),
          ),
        )
      }
      snapshot.office?.let { off ->
        addIfAllowed(
          LiveKpiCardData(
            id = "office",
            label = "معاملات المكتب الرقمي",
            value = off.visibleDocuments.toString(),
            supportingText = "مراجعة ${off.pendingReviewDocuments} • متأخرة ${off.overdueDocuments}",
            tone = if (off.overdueDocuments > 0) StatusTone.WARNING else StatusTone.INFO,
            domainCategory = ModuleCategory.ADMIN_FINANCE,
            targetRequest = LocalModuleRequest(SchoolModule.DIGITAL_OFFICE, initialTabIndex = 0),
          ),
        )
      }
      snapshot.tasks?.let { tk ->
        addIfAllowed(
          LiveKpiCardData(
            id = "tasks",
            label = "المهام المفتوحة بالمدرسة",
            value = tk.openTasks.toString(),
            supportingText = if (tk.overdueTasks > 0) "${tk.overdueTasks} متأخرة" else "لا توجد متأخرة",
            tone = if (tk.overdueTasks > 0) StatusTone.WARNING else StatusTone.NEUTRAL,
            domainCategory = ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
            targetRequest = LocalModuleRequest(SchoolModule.CALENDAR_TASKS, initialTabIndex = 1),
          ),
        )
      }
    }

    SchoolRole.ACCOUNTANT -> {
      snapshot.finance?.let { fin ->
        addIfAllowed(
          LiveKpiCardData(
            id = "finance_balance",
            label = "صافي الرصيد التشغيلي",
            value = IqdMoneyUtils.formatIqd(fin.netBalanceIqd),
            supportingText = "إيرادات ${IqdMoneyUtils.formatIqd(fin.totalRevenueIqd)}",
            tone = if (fin.netBalanceIqd >= 0L) StatusTone.SUCCESS else StatusTone.ERROR,
            domainCategory = ModuleCategory.ADMIN_FINANCE,
            flatStyle = true,
            targetRequest = LocalModuleRequest(SchoolModule.FINANCIAL_MANAGEMENT, initialTabIndex = 0),
          ),
        )
        if (fin.tuitionEnabled) {
          addIfAllowed(
            LiveKpiCardData(
              id = "finance_due",
              label = "الأقساط المستحقة",
              value = IqdMoneyUtils.formatIqd(fin.totalOutstandingIqd),
              supportingText = "فواتير متأخرة: ${fin.overdueInvoicesCount}",
              tone = if (fin.overdueInvoicesCount > 0) StatusTone.ERROR else StatusTone.WARNING,
              domainCategory = ModuleCategory.ADMIN_FINANCE,
              flatStyle = true,
              targetRequest = LocalModuleRequest(
                module = SchoolModule.FINANCIAL_MANAGEMENT,
                initialTabId = "fin_tab_invoices",
              ),
            ),
          )
          addIfAllowed(
            LiveKpiCardData(
              id = "finance_invoices",
              label = "فواتير غير مسددة",
              value = fin.unpaidOrPartialInvoicesCount.toString(),
              supportingText = "غير مسددة أو جزئية",
              tone = if (fin.unpaidOrPartialInvoicesCount > 0) StatusTone.WARNING else StatusTone.SUCCESS,
              domainCategory = ModuleCategory.ADMIN_FINANCE,
              flatStyle = true,
              targetRequest = LocalModuleRequest(
                module = SchoolModule.FINANCIAL_MANAGEMENT,
                initialTabId = "fin_tab_invoices",
              ),
            ),
          )
        } else {
          addIfAllowed(
            LiveKpiCardData(
              id = "finance_revenue",
              label = "الإيرادات العامة",
              value = IqdMoneyUtils.formatIqd(fin.totalRevenueIqd),
              supportingText = "إيرادات مرحلة",
              tone = StatusTone.INFO,
              domainCategory = ModuleCategory.ADMIN_FINANCE,
              flatStyle = true,
              targetRequest = LocalModuleRequest(
                module = SchoolModule.FINANCIAL_MANAGEMENT,
                initialTabId = "fin_tab_vouchers",
              ),
            ),
          )
          addIfAllowed(
            LiveKpiCardData(
              id = "finance_expenses",
              label = "المصروفات العامة",
              value = IqdMoneyUtils.formatIqd(fin.totalExpensesIqd),
              supportingText = "مصروفات مرحلة",
              tone = StatusTone.WARNING,
              domainCategory = ModuleCategory.ADMIN_FINANCE,
              flatStyle = true,
              targetRequest = LocalModuleRequest(
                module = SchoolModule.FINANCIAL_MANAGEMENT,
                initialTabId = "fin_tab_vouchers",
              ),
            ),
          )
        }
      }
      snapshot.office?.let { off ->
        addIfAllowed(
          LiveKpiCardData(
            id = "office",
            label = "المعاملات المتاحة",
            value = off.visibleDocuments.toString(),
            supportingText = "باستثناء الوثائق السرية",
            tone = StatusTone.INFO,
            domainCategory = ModuleCategory.ADMIN_FINANCE,
            flatStyle = true,
            targetRequest = LocalModuleRequest(SchoolModule.DIGITAL_OFFICE, initialTabIndex = 0),
          ),
        )
      }
    }

    SchoolRole.TECH_ADMIN -> {
      snapshot.system?.let { sys ->
        addIfAllowed(
          LiveKpiCardData(
            id = "system_schema",
            label = "سلامة بيانات النظام",
            value = "إصدار ${sys.schemaVersion}",
            supportingText = "أعوام دراسية: ${sys.academicYearsCount}",
            tone = StatusTone.SUCCESS,
            domainCategory = ModuleCategory.OVERSIGHT_ANALYTICS,
            targetRequest = LocalModuleRequest(SchoolModule.ANALYTICS_DATA_QUALITY),
          ),
        )
        addIfAllowed(
          LiveKpiCardData(
            id = "system_sections",
            label = "الشعب النشطة",
            value = sys.activeSectionsCount.toString(),
            supportingText = "سجلات تدقيق: ${sys.auditLogsCount}",
            tone = StatusTone.INFO,
            domainCategory = ModuleCategory.ACADEMIC_SCHOOL,
            targetRequest = LocalModuleRequest(SchoolModule.SCHOOL_MANAGEMENT),
          ),
        )
      }
      snapshot.people?.activeTeachers?.let { count ->
        val unassigned = snapshot.people.unassignedActiveTeachers ?: 0
        addIfAllowed(
          LiveKpiCardData(
            id = "teachers",
            label = "المعلمون دون إسناد",
            value = unassigned.toString(),
            supportingText = "من أصل $count معلم نشط",
            tone = if (unassigned > 0) StatusTone.WARNING else StatusTone.SUCCESS,
            domainCategory = ModuleCategory.ACADEMIC_SCHOOL,
            targetRequest = LocalModuleRequest(SchoolModule.TEACHER_MANAGEMENT),
          ),
        )
      }
      snapshot.tasks?.let { tk ->
        addIfAllowed(
          LiveKpiCardData(
            id = "tasks",
            label = "المهام التشغيلية المفتوحة",
            value = tk.openTasks.toString(),
            supportingText = if (tk.overdueTasks > 0) "${tk.overdueTasks} متأخرة على مستوى المدرسة" else "إجمالي مفتوح بالمدرسة",
            tone = if (tk.overdueTasks > 0) StatusTone.WARNING else StatusTone.NEUTRAL,
            domainCategory = ModuleCategory.DAILY_FOLLOWUP_CALENDAR,
            targetRequest = LocalModuleRequest(SchoolModule.CALENDAR_TASKS, initialTabIndex = 1),
          ),
        )
      }
    }
  }

  return items
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalHomeTab(
  state: LocalFoundationUiState,
  onOpenModule: (SchoolModule) -> Unit,
  onBrowseAllModules: () -> Unit,
  onDismissBanner: () -> Unit,
  onOpenModuleRequest: ((LocalModuleRequest) -> Unit)? = null,
  onRetryDashboard: () -> Unit = {},
  workspaceSubtitle: String? = null,
  onSwitchRoleClick: (() -> Unit)? = null,
) {
  val school = state.school ?: return
  val activeRole = state.activeSession.activeRole
  val currentYear = state.academicYears.firstOrNull { it.isCurrent } ?: state.academicYears.firstOrNull()
  val shortcuts = remember(activeRole, school.schoolType) {
    LocalModuleRegistry.quickShortcutsForRole(activeRole, school.schoolType)
  }
  val navigateToRequest: (LocalModuleRequest) -> Unit = { req ->
    if (onOpenModuleRequest != null) onOpenModuleRequest(req) else onOpenModule(req.module)
  }

  val readySnapshot = (state.dashboardState as? LocalDashboardState.Ready)
    ?.snapshot
    ?.takeIf { it.role == activeRole }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .widthIn(max = AppComponentSizes.contentMaxWidth)
      .testTag("local_home_list"),
    contentPadding = PaddingValues(
      horizontal = AppSpacing.screenHorizontal,
      vertical = AppSpacing.screenVertical,
    ),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.sectionGap),
  ) {
    item { FeedbackBannerCard(banner = state.banner, onDismiss = onDismissBanner) }

    item {
      LocalSchoolHeaderCard(
        school = school,
        activeRole = activeRole,
        activeProfile = state.activeProfile,
        currentYearLabel = currentYear?.label,
        workspaceSubtitle = workspaceSubtitle,
        onRoleBadgeClick = onSwitchRoleClick,
        trailing = readySnapshot?.let { snap ->
          { HeroTrailingVisual(snapshot = snap) }
        },
      )
    }

    if (shortcuts.isNotEmpty()) {
      item(key = "home_quick_actions_section") {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
          SectionHeader(
            title = "اختصارات سريعة",
            subtitle = "وصول مباشر لأكثر أقسامك استخداماً اليوم.",
          )
          CompactQuickActionsGrid(
            shortcuts = shortcuts,
            testTagForModule = ::quickOpenTestTag,
            onClick = { module -> navigateToRequest(LocalModuleRequest(module)) },
          )
        }
      }
    }

    when (val dashState = state.dashboardState) {
      is LocalDashboardState.Loading -> {
        item {
          SectionHeader(
            title = "مؤشرات المتابعة لدور «${activeRole.arabicLabel()}»",
            subtitle = "جارٍ قراءة البيانات المحلية المصرح بها لدورك الحالي.",
          )
        }
        item {
          StandardLoadingState(
            message = "جارٍ تحديث لوحة المتابعة…",
            modifier = Modifier.testTag("dashboard_loading_state"),
          )
        }
      }

      is LocalDashboardState.Error -> {
        item {
          StandardErrorState(
            title = "تعذر تحميل مؤشرات اللوحة",
            message = dashState.messageAr,
            onRetry = onRetryDashboard,
            modifier = Modifier.testTag("dashboard_error_state"),
          )
        }
      }

      is LocalDashboardState.Ready -> {
        val snapshot = dashState.snapshot
        // Defense-in-depth UI check: never render a snapshot belonging to a different role.
        if (snapshot.role != activeRole) {
          item {
            StandardLoadingState(
              message = "جارٍ تحديث الصلاحيات والمؤشرات…",
              modifier = Modifier.testTag("dashboard_loading_state"),
            )
          }
        } else {
          val priorities = buildTodayPriorities(snapshot)
          val kpis = buildRoleKpis(snapshot)
          val seals = computeProvableSeals(snapshot)
          val priorityModules = priorities.map { it.targetRequest.module }.toSet()
          val extraAlerts = snapshot.alerts.filter { it.targetModule !in priorityModules }

          // Zone 2: Priority Inbox (max 3 actionable items + strictly non-duplicate alerts if any)
          item {
            TodayPrioritiesSection(
              priorities = priorities,
              onPriorityClick = { item -> navigateToRequest(item.targetRequest) },
            )
          }

          if (extraAlerts.isNotEmpty()) {
            item {
              DashboardAlertsSection(
                alerts = extraAlerts,
                onAlertClick = { alert ->
                  navigateToRequest(
                    LocalModuleRequest(
                      module = alert.targetModule,
                      initialTabIndex = if (alert.targetTabId != null) null else alert.targetTabIndex,
                      initialTabId = alert.targetTabId,
                    ),
                  )
                },
              )
            }
          }

          // Zone 3: School KPI 2x2 Grid
          item {
            SectionHeader(
              title = "مؤشرات المدرسة",
              subtitle = "مؤشرات حية مخصّصة لدور «${activeRole.arabicLabel()}» • ${snapshot.todayIso}",
            )
          }

          item {
            FlowRow(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("dashboard_kpi_grid"),
              horizontalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
              verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
              maxItemsInEachRow = 2,
            ) {
              kpis.forEach { card ->
                GamifiedKpiCard(
                  card = card,
                  onClick = { navigateToRequest(card.targetRequest) },
                  modifier = Modifier
                    .weight(1f)
                    .testTag("dashboard_kpi_slot_${card.id}"),
                )
              }
            }
          }

          // Zone 4: Institutional & Financial Pulse (RBAC-strict, private vs government separated)
          val hasFinanceSection = (activeRole == SchoolRole.PRINCIPAL || activeRole == SchoolRole.ACCOUNTANT) &&
            snapshot.finance != null &&
            LocalPermissionPolicy.canViewModule(activeRole, SchoolModule.FINANCIAL_MANAGEMENT)
          val hasPulseContent =
            (snapshot.grades != null && LocalPermissionPolicy.canViewModule(activeRole, SchoolModule.GRADES_EXAMS)) ||
              ((activeRole == SchoolRole.PRINCIPAL || activeRole == SchoolRole.TECH_ADMIN) &&
                snapshot.people?.activeTeachers != null &&
                LocalPermissionPolicy.canViewModule(activeRole, SchoolModule.TEACHER_MANAGEMENT)) ||
              hasFinanceSection ||
              (activeRole == SchoolRole.TECH_ADMIN && snapshot.system != null) ||
              seals.isNotEmpty()

          if (hasPulseContent) {
            item {
              SectionHeader(
                title = if (hasFinanceSection) "النبض المؤسسي والمالي" else "النبض المؤسسي",
                subtitle = "صورة شاملة لمسارات العمل والالتزام المالي بحسب صلاحياتك.",
              )
            }
          }

          snapshot.grades?.let { gr ->
            if (LocalPermissionPolicy.canViewModule(activeRole, SchoolModule.GRADES_EXAMS)) {
              item {
                ExamsLifecycleProgressCard(
                  grades = gr,
                  onClick = { navigateToRequest(LocalModuleRequest(SchoolModule.GRADES_EXAMS)) },
                )
              }
            }
          }

          if (activeRole == SchoolRole.PRINCIPAL || activeRole == SchoolRole.TECH_ADMIN) {
            snapshot.people?.takeIf { it.activeTeachers != null }?.let { people ->
              if (LocalPermissionPolicy.canViewModule(activeRole, SchoolModule.TEACHER_MANAGEMENT)) {
                item {
                  TeacherCoverageProgressCard(
                    people = people,
                    onClick = { navigateToRequest(LocalModuleRequest(SchoolModule.TEACHER_MANAGEMENT)) },
                  )
                }
              }
            }
          }

          val financeSummary = snapshot.finance
          if (activeRole == SchoolRole.PRINCIPAL && financeSummary != null &&
            LocalPermissionPolicy.canViewModule(activeRole, SchoolModule.FINANCIAL_MANAGEMENT)
          ) {
            item {
              PrincipalFinanceSummaryCard(
                summary = financeSummary,
                onClick = {
                  navigateToRequest(LocalModuleRequest(SchoolModule.FINANCIAL_MANAGEMENT, initialTabIndex = 0))
                },
              )
            }
          }

          if (activeRole == SchoolRole.ACCOUNTANT && financeSummary != null &&
            LocalPermissionPolicy.canViewModule(activeRole, SchoolModule.FINANCIAL_MANAGEMENT)
          ) {
            item {
              AccountantFinanceBreakdownCard(
                summary = financeSummary,
                onClick = {
                  navigateToRequest(LocalModuleRequest(SchoolModule.FINANCIAL_MANAGEMENT, initialTabIndex = 0))
                },
              )
            }
          }

          if (activeRole == SchoolRole.TECH_ADMIN && snapshot.system != null) {
            item {
              TechAdminScopeCard(
                auditLogsCount = snapshot.system.auditLogsCount,
                lastSeedKey = snapshot.system.lastSeedKey,
                onOpenAnalytics = {
                  navigateToRequest(LocalModuleRequest(SchoolModule.ANALYTICS_DATA_QUALITY))
                },
              )
            }
          }

          if (seals.isNotEmpty()) {
            item { ProvableSealsSection(seals = seals) }
          }
        }
      }
    }

    // Zone 5: Four-Domain Gateway
    item {
      SectionHeader(
        title = "بوابة جميع الأقسام",
        subtitle = "استعرض جميع مجالات المنصة المتاحة بحسب صلاحيات دورك.",
      )
    }

    item {
      BrowseAllModulesCard(
        activeRole = activeRole,
        onBrowseAllModules = onBrowseAllModules,
      )
    }

    item { Spacer(Modifier.height(AppSpacing.md)) }
  }
}

@Composable
private fun HeroTrailingVisual(snapshot: LocalDashboardSnapshot) {
  val role = snapshot.role
  val domains = IraqiThemeTokens.domainColors

  when (role) {
    SchoolRole.ACCOUNTANT -> {
      val finance = snapshot.finance ?: return
      Surface(
        color = Color.Black.copy(alpha = 0.24f),
        shape = RoundedCornerShape(AppRadii.card),
        modifier = Modifier.testTag("hero_accountant_balance"),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
        ) {
          Text(
            text = "صافي الرصيد",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.88f),
            maxLines = 1,
          )
          Text(
            text = IqdMoneyUtils.formatIqd(finance.netBalanceIqd),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = AppColors.goldDecorativeFill,
            maxLines = 1,
          )
        }
      }
    }

    SchoolRole.TECH_ADMIN -> {
      val totalTeachers = snapshot.people?.activeTeachers ?: return
      val unassigned = snapshot.people.unassignedActiveTeachers ?: 0
      val assigned = (totalTeachers - unassigned).coerceAtLeast(0)
      HeroRingBadge(
        caption = "إسناد المعلمين",
        numerator = assigned.toDouble(),
        denominator = if (totalTeachers > 0) totalTeachers.toDouble() else null,
        activeColor = domains.academicSchool.text,
        trackColor = domains.academicSchool.softContainer,
      )
    }

    else -> {
      val attendance = snapshot.attendance ?: return
      HeroRingBadge(
        caption = "معدل الحضور",
        numerator = (attendance.todayPresent + attendance.todayLate).toDouble(),
        denominator = if (attendance.todayTotal > 0) attendance.todayTotal.toDouble() else null,
        activeColor = domains.dailyFollowup.text,
        trackColor = domains.dailyFollowup.softContainer,
        accessibilityDetail = if (attendance.todayTotal > 0) {
          "معدل الحضور الفعلي اليوم ${attendance.todayPresent + attendance.todayLate} من ${attendance.todayTotal} سجل ويشمل الإجازات في المقام"
        } else {
          "معدل الحضور الفعلي اليوم غير متاح لعدم وجود سجلات اليوم"
        },
      )
    }
  }
}

@Composable
private fun HeroRingBadge(
  caption: String,
  numerator: Double?,
  denominator: Double?,
  activeColor: Color,
  trackColor: Color,
  accessibilityDetail: String? = null,
) {
  // Frosted surface container ensures AA/AAA legibility of ProgressRing text on both Light & Dark heroes.
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
    shape = RoundedCornerShape(AppRadii.card),
    modifier = Modifier.testTag("hero_trailing_ring"),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      ProgressRing(
        numerator = numerator,
        denominator = denominator,
        size = AppComponentSizes.progressRingSm,
        strokeWidth = 6.dp,
        activeColor = activeColor,
        trackColor = trackColor,
        accessibilityLabel = accessibilityDetail ?: if (denominator != null && denominator > 0.0) {
          "$caption متاح"
        } else {
          "$caption غير متاح"
        },
      )
      Text(
        text = caption,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun GamifiedKpiCard(
  card: LiveKpiCardData,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = domainPaletteForCategory(card.domainCategory, IraqiThemeTokens.domainColors)
  val statusColors = IraqiThemeTokens.statusColors
  val icon = remember(card.targetRequest.module) {
    LocalModuleRegistry.specFor(card.targetRequest.module).icon
  }
  val valueColor = when (card.tone) {
    StatusTone.SUCCESS -> statusColors.success
    StatusTone.WARNING -> statusColors.warning
    StatusTone.ERROR -> statusColors.error
    StatusTone.INFO -> palette.text
    StatusTone.NEUTRAL, StatusTone.RESTRICTED -> MaterialTheme.colorScheme.onSurface
  }

  TactileCard(
    onClick = onClick,
    enableTactileDepth = false,
    borderColor = Color.Transparent,
    contentPadding = AppSpacing.cardPaddingCompact,
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      DomainIconBadge(
        icon = icon,
        domainPalette = palette,
        badgeSize = AppComponentSizes.iconBadgeSm,
        iconSize = AppComponentSizes.iconMd,
      )
      if (card.tone == StatusTone.WARNING || card.tone == StatusTone.ERROR) {
        Spacer(Modifier.weight(1f))
        StandardStatusBadge(
          label = if (card.tone == StatusTone.ERROR) "تنبيه" else "متابعة",
          tone = card.tone,
        )
      }
    }
    Text(
      text = card.label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = card.value,
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (!card.supportingText.isNullOrBlank()) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
      Text(
        text = card.supportingText,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
