package com.iraqischool.platform.local.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.LocalDashboardSnapshot
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.local.ui.LocalModuleRequest
import com.iraqischool.platform.local.ui.ModuleDisplaySpec
import com.iraqischool.platform.ui.components.AppIcons
import com.iraqischool.platform.ui.components.DomainIconBadge
import com.iraqischool.platform.ui.components.SectionHeader
import com.iraqischool.platform.ui.components.StandardStatusBadge
import com.iraqischool.platform.ui.components.StatusTone
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

@Immutable
internal data class TodayPriorityItem(
  val id: String,
  val titleAr: String,
  val countLabel: String,
  val subtitleAr: String,
  val tone: StatusTone,
  val icon: ImageVector,
  val targetRequest: LocalModuleRequest,
)

/**
 * Builds strictly real, role-scoped priority items from [snapshot].
 * Never fabricates counts or surfaces unauthorized modules.
 */
internal fun buildTodayPriorities(snapshot: LocalDashboardSnapshot): List<TodayPriorityItem> {
  val role = snapshot.role
  val items = mutableListOf<TodayPriorityItem>()

  fun addIfAllowed(item: TodayPriorityItem) {
    if (LocalPermissionPolicy.canViewModule(role, item.targetRequest.module)) {
      items += item
    }
  }

  when (role) {
    SchoolRole.PRINCIPAL -> {
      snapshot.attendance?.let { att ->
        if (att.todayTotal == 0) {
          addIfAllowed(
            TodayPriorityItem(
              id = "principal_today_attendance_missing",
              titleAr = "لم يُسجّل حضور اليوم بعد",
              countLabel = "اليوم",
              subtitleAr = att.latestRecordedDateIso?.let { "آخر تسجيل: $it" }
                ?: "اضغط للانتقال إلى الغياب والحضور",
              tone = StatusTone.WARNING,
              icon = AppIcons.attendance,
              targetRequest = LocalModuleRequest(SchoolModule.ATTENDANCE_ABSENCE),
            ),
          )
        } else if (att.todayAbsent > 0) {
          addIfAllowed(
            TodayPriorityItem(
              id = "principal_today_absent",
              titleAr = "حالات غياب مسجلة اليوم",
              countLabel = "${att.todayAbsent}",
              subtitleAr = "من أصل ${att.todayTotal} سجل حضور اليوم",
              tone = StatusTone.WARNING,
              icon = AppIcons.attendance,
              targetRequest = LocalModuleRequest(SchoolModule.ATTENDANCE_ABSENCE),
            ),
          )
        }
      }
      snapshot.grades?.takeIf { it.awaitingApprovalCount > 0 }?.let { gr ->
        addIfAllowed(
          TodayPriorityItem(
            id = "approve_exams",
            titleAr = "امتحانات بانتظار الاعتماد",
            countLabel = "${gr.awaitingApprovalCount}",
            subtitleAr = "راجعها لاعتمادها وقفلها رسمياً",
            tone = StatusTone.WARNING,
            icon = AppIcons.grades,
            targetRequest = LocalModuleRequest(SchoolModule.GRADES_EXAMS),
          ),
        )
      }
      snapshot.office?.takeIf { it.pendingReviewDocuments > 0 || it.overdueDocuments > 0 }?.let { off ->
        addIfAllowed(
          TodayPriorityItem(
            id = "pending_office",
            titleAr = "معاملات بانتظار المراجعة",
            countLabel = "${off.pendingReviewDocuments}",
            subtitleAr = if (off.overdueDocuments > 0) "منها ${off.overdueDocuments} متأخرة" else "ضمن المكتب الرقمي",
            tone = if (off.overdueDocuments > 0) StatusTone.ERROR else StatusTone.WARNING,
            icon = AppIcons.document,
            targetRequest = LocalModuleRequest(SchoolModule.DIGITAL_OFFICE, initialTabIndex = 0),
          ),
        )
      }
      snapshot.tasks?.takeIf { it.overdueTasks > 0 }?.let { tk ->
        addIfAllowed(
          TodayPriorityItem(
            id = "overdue_tasks",
            titleAr = "مهام متأخرة بالمدرسة",
            countLabel = "${tk.overdueTasks}",
            subtitleAr = "من أصل ${tk.openTasks} مهمة مفتوحة",
            tone = StatusTone.ERROR,
            icon = AppIcons.tasks,
            targetRequest = LocalModuleRequest(SchoolModule.CALENDAR_TASKS, initialTabIndex = 1),
          ),
        )
      }
      snapshot.people?.unassignedActiveTeachers?.takeIf { it > 0 }?.let { count ->
        addIfAllowed(
          TodayPriorityItem(
            id = "unassigned_teachers",
            titleAr = "معلمون دون إسناد",
            countLabel = "$count",
            subtitleAr = "توزيع الحصص والمواد",
            tone = StatusTone.WARNING,
            icon = AppIcons.teachers,
            targetRequest = LocalModuleRequest(SchoolModule.TEACHER_MANAGEMENT),
          ),
        )
      }
    }

    SchoolRole.VICE_PRINCIPAL -> {
      snapshot.grades?.takeIf { it.awaitingApprovalCount > 0 }?.let { gr ->
        addIfAllowed(
          TodayPriorityItem(
            id = "review_exams",
            titleAr = "امتحانات للمراجعة والاعتماد",
            countLabel = "${gr.awaitingApprovalCount}",
            subtitleAr = "جاهزة للمتابعة الأكاديمية",
            tone = StatusTone.WARNING,
            icon = AppIcons.grades,
            targetRequest = LocalModuleRequest(SchoolModule.GRADES_EXAMS),
          ),
        )
      }
      snapshot.attendance?.takeIf { it.todayAbsent > 0 }?.let { att ->
        addIfAllowed(
          TodayPriorityItem(
            id = "today_absent",
            titleAr = "حالات غياب مسجلة اليوم",
            countLabel = "${att.todayAbsent}",
            subtitleAr = "من أصل ${att.todayTotal} سجل حضور اليوم",
            tone = StatusTone.WARNING,
            icon = AppIcons.attendance,
            targetRequest = LocalModuleRequest(SchoolModule.ATTENDANCE_ABSENCE),
          ),
        )
      }
      snapshot.tasks?.takeIf { it.overdueTasks > 0 }?.let { tk ->
        addIfAllowed(
          TodayPriorityItem(
            id = "overdue_tasks",
            titleAr = "مهام متأخرة بالمدرسة",
            countLabel = "${tk.overdueTasks}",
            subtitleAr = "إجمالي المفتوحة: ${tk.openTasks}",
            tone = StatusTone.ERROR,
            icon = AppIcons.tasks,
            targetRequest = LocalModuleRequest(SchoolModule.CALENDAR_TASKS, initialTabIndex = 1),
          ),
        )
      }
    }

    SchoolRole.TEACHER -> {
      snapshot.grades?.takeIf { it.draftExams > 0 }?.let { gr ->
        addIfAllowed(
          TodayPriorityItem(
            id = "draft_exams",
            titleAr = "امتحانات قيد رصد الدرجات",
            countLabel = "${gr.draftExams}",
            subtitleAr = "مسودات متاحة للإدخال ضمن نطاقك",
            tone = StatusTone.INFO,
            icon = AppIcons.grades,
            targetRequest = LocalModuleRequest(SchoolModule.GRADES_EXAMS),
          ),
        )
      }
      snapshot.attendance?.takeIf { it.todayTotal == 0 }?.let {
        addIfAllowed(
          TodayPriorityItem(
            id = "log_attendance",
            titleAr = "تسجيل حضور اليوم",
            countLabel = "الآن",
            subtitleAr = "لا توجد سجلات حضور مضافة اليوم بعد",
            tone = StatusTone.WARNING,
            icon = AppIcons.attendance,
            targetRequest = LocalModuleRequest(SchoolModule.ATTENDANCE_ABSENCE),
          ),
        )
      }
      snapshot.tasks?.takeIf { it.overdueTasks > 0 }?.let { tk ->
        addIfAllowed(
          TodayPriorityItem(
            id = "school_tasks",
            titleAr = "مهام المدرسة المتأخرة",
            countLabel = "${tk.overdueTasks}",
            subtitleAr = "معروضة على مستوى المدرسة • ${tk.openTasks} مفتوحة",
            tone = StatusTone.WARNING,
            icon = AppIcons.tasks,
            targetRequest = LocalModuleRequest(SchoolModule.CALENDAR_TASKS, initialTabIndex = 1),
          ),
        )
      }
    }

    SchoolRole.ADMIN_STAFF -> {
      snapshot.office?.takeIf { it.overdueDocuments > 0 || it.pendingReviewDocuments > 0 }?.let { off ->
        addIfAllowed(
          TodayPriorityItem(
            id = "office_queue",
            titleAr = "معاملات تحتاج متابعة",
            countLabel = "${off.pendingReviewDocuments}",
            subtitleAr = if (off.overdueDocuments > 0) "${off.overdueDocuments} متأخرة عن الموعد" else "قيد المعالجة المكتبية",
            tone = if (off.overdueDocuments > 0) StatusTone.ERROR else StatusTone.WARNING,
            icon = AppIcons.document,
            targetRequest = LocalModuleRequest(SchoolModule.DIGITAL_OFFICE, initialTabIndex = 0),
          ),
        )
      }
      snapshot.tasks?.takeIf { it.overdueTasks > 0 }?.let { tk ->
        addIfAllowed(
          TodayPriorityItem(
            id = "overdue_tasks",
            titleAr = "مهام متأخرة بالمدرسة",
            countLabel = "${tk.overdueTasks}",
            subtitleAr = "إجمالي المفتوحة: ${tk.openTasks}",
            tone = StatusTone.ERROR,
            icon = AppIcons.tasks,
            targetRequest = LocalModuleRequest(SchoolModule.CALENDAR_TASKS, initialTabIndex = 1),
          ),
        )
      }
    }

    SchoolRole.ACCOUNTANT -> {
      snapshot.finance?.takeIf { it.tuitionEnabled && it.overdueInvoicesCount > 0 }?.let { fin ->
        addIfAllowed(
          TodayPriorityItem(
            id = "overdue_invoices",
            titleAr = "فواتير متأخرة السداد",
            countLabel = "${fin.overdueInvoicesCount}",
            subtitleAr = "مستحقة: ${IqdMoneyUtils.formatIqd(fin.totalOutstandingIqd)}",
            tone = StatusTone.ERROR,
            icon = AppIcons.receipt,
            targetRequest = LocalModuleRequest(
              module = SchoolModule.FINANCIAL_MANAGEMENT,
              initialTabId = "fin_tab_invoices",
            ),
          ),
        )
      }
      snapshot.finance?.takeIf { it.tuitionEnabled && it.unpaidOrPartialInvoicesCount > 0 }?.let { fin ->
        addIfAllowed(
          TodayPriorityItem(
            id = "unpaid_invoices",
            titleAr = "فواتير غير مسددة أو جزئية",
            countLabel = "${fin.unpaidOrPartialInvoicesCount}",
            subtitleAr = "متابعة السندات والتحصيل",
            tone = StatusTone.WARNING,
            icon = AppIcons.finance,
            targetRequest = LocalModuleRequest(
              module = SchoolModule.FINANCIAL_MANAGEMENT,
              initialTabId = "fin_tab_invoices",
            ),
          ),
        )
      }
    }

    SchoolRole.TECH_ADMIN -> {
      snapshot.people?.unassignedActiveTeachers?.takeIf { it > 0 }?.let { count ->
        addIfAllowed(
          TodayPriorityItem(
            id = "unassigned_teachers",
            titleAr = "معلمون بحاجة لإسناد",
            countLabel = "$count",
            subtitleAr = "مراجعة الإسنادات التقنية",
            tone = StatusTone.WARNING,
            icon = AppIcons.teachers,
            targetRequest = LocalModuleRequest(SchoolModule.TEACHER_MANAGEMENT),
          ),
        )
      }
      snapshot.tasks?.takeIf { it.overdueTasks > 0 }?.let { tk ->
        addIfAllowed(
          TodayPriorityItem(
            id = "tech_overdue_tasks",
            titleAr = "مهام تشغيلية متأخرة",
            countLabel = "${tk.overdueTasks}",
            subtitleAr = "من أصل ${tk.openTasks} مهمة مفتوحة بالمدرسة",
            tone = StatusTone.WARNING,
            icon = AppIcons.tasks,
            targetRequest = LocalModuleRequest(SchoolModule.CALENDAR_TASKS, initialTabIndex = 1),
          ),
        )
      }
    }
  }

  return items.take(3)
}

@Composable
internal fun TodayPrioritiesSection(
  priorities: List<TodayPriorityItem>,
  onPriorityClick: (TodayPriorityItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusColors = IraqiThemeTokens.statusColors
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("dashboard_priorities_section"),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
  ) {
    SectionHeader(
      title = "صندوق الأولويات",
      subtitle = if (priorities.isEmpty()) {
        "كل الإجراءات العاجلة مكتملة ضمن صلاحياتك."
      } else {
        "أهم ${priorities.size} أولويات قابلة للتصرف الآن."
      },
    )
    if (priorities.isEmpty()) {
      Surface(
        color = statusColors.successContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(AppRadii.card),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("dashboard_priorities_empty"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm + AppSpacing.xs),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
          Icon(
            imageVector = AppIcons.success,
            contentDescription = null,
            tint = statusColors.success,
            modifier = Modifier.size(AppComponentSizes.iconMd),
          )
          Text(
            text = "لا توجد أولويات عاجلة معلّقة اليوم",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = statusColors.onSuccessContainer,
          )
        }
      }
    } else {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        shape = RoundedCornerShape(AppRadii.domainCard),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          priorities.forEachIndexed { index, item ->
            val (tint, container) = when (item.tone) {
              StatusTone.ERROR -> statusColors.error to statusColors.errorContainer
              StatusTone.WARNING -> statusColors.warning to statusColors.warningContainer
              StatusTone.SUCCESS -> statusColors.success to statusColors.successContainer
              else -> statusColors.info to statusColors.infoContainer
            }
            if (index > 0) {
              HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(horizontal = AppSpacing.md),
              )
            }
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppComponentSizes.cardMinHeight)
                .clickable { onPriorityClick(item) }
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm + AppSpacing.xxs)
                .testTag("dashboard_priority_${item.id}"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
              Box(
                modifier = Modifier
                  .size(AppComponentSizes.iconBadgeSm)
                  .clip(RoundedCornerShape(AppRadii.small))
                  .background(container),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = item.icon,
                  contentDescription = null,
                  tint = tint,
                  modifier = Modifier.size(AppComponentSizes.iconMd),
                )
              }
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
              ) {
                Text(
                  text = item.titleAr,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = item.subtitleAr,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              StandardStatusBadge(
                label = item.countLabel,
                tone = item.tone,
              )
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.NavigateNext,
                contentDescription = "فتح ${item.titleAr}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(AppComponentSizes.iconSm),
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Compact 2x2 grid of calm borderless quick actions for the active role.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompactQuickActionsGrid(
  shortcuts: List<ModuleDisplaySpec>,
  testTagForModule: (SchoolModule) -> String,
  onClick: (SchoolModule) -> Unit,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier
      .fillMaxWidth()
      .testTag("dashboard_quick_actions_grid"),
    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    maxItemsInEachRow = 2,
  ) {
    shortcuts.forEach { spec ->
      val palette = domainPaletteForCategory(spec.category, IraqiThemeTokens.domainColors)
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        shape = RoundedCornerShape(AppRadii.card),
        modifier = Modifier
          .weight(1f)
          .heightIn(min = AppComponentSizes.cardMinHeight)
          .clip(RoundedCornerShape(AppRadii.card))
          .clickable { onClick(spec.module) }
          .testTag(testTagForModule(spec.module)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = AppSpacing.sm + AppSpacing.xs, vertical = AppSpacing.sm + AppSpacing.xxs),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
          DomainIconBadge(
            icon = spec.icon,
            domainPalette = palette,
            badgeSize = AppComponentSizes.iconBadgeSm,
            iconSize = AppComponentSizes.iconMd,
          )
          Text(
            text = spec.module.titleAr,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}
