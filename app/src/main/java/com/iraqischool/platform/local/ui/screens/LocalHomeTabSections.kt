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
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.DashboardAlertItem
import com.iraqischool.platform.local.model.DashboardFinanceSummary
import com.iraqischool.platform.local.model.DashboardGradesSummary
import com.iraqischool.platform.local.model.DashboardPeopleSummary
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.LocalDashboardSnapshot
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.ui.LocalModuleRegistry
import com.iraqischool.platform.local.ui.ModuleCategory
import com.iraqischool.platform.local.ui.ModuleDisplaySpec
import com.iraqischool.platform.ui.components.DomainIconBadge
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.InstitutionalSealBadge
import com.iraqischool.platform.ui.components.InstitutionalSealTone
import com.iraqischool.platform.ui.components.JourneyStep
import com.iraqischool.platform.ui.components.JourneyStepStatus
import com.iraqischool.platform.ui.components.JourneyStepper
import com.iraqischool.platform.ui.components.ProgressRing
import com.iraqischool.platform.ui.components.SectionHeader
import com.iraqischool.platform.ui.components.StandardStatusBadge
import com.iraqischool.platform.ui.components.StatusTone
import com.iraqischool.platform.ui.components.TactileActionButton
import com.iraqischool.platform.ui.components.TactileCard
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.DomainColorPalette
import com.iraqischool.platform.ui.theme.DomainColors
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.util.Locale

internal data class ProvableSealSpec(
  val testTag: String,
  val title: String,
  val evidenceSummary: String,
  val tone: InstitutionalSealTone,
)

/**
 * Evaluates strictly provable institutional seals from the current [LocalDashboardSnapshot].
 *
 * Suspended/disabled seals (intentionally omitted per P1.3.1 Rev.2 & P1.5 audit):
 * - «اكتمال رصد حضور اليوم»: lacks deduplicated unique covered active students per current year.
 * - «دفتر درجات معتمد فصلياً»: LocalExamEntity has no termId/semester column.
 */
internal fun computeProvableSeals(snapshot: LocalDashboardSnapshot): List<ProvableSealSpec> {
  val seals = mutableListOf<ProvableSealSpec>()

  // 1. «صفر مهام متأخرة» (Rev.2): D = NEW + IN_PROGRESS + COMPLETED (excludes ARCHIVED & CANCELLED).
  // Strictly requires D >= 1 && overdueTasks == 0 (allows all tasks COMPLETED with 0 open).
  snapshot.tasks?.let { tk ->
    if (tk.eligibleTasksCount >= 1 && tk.overdueTasks == 0) {
      val evidence = if (tk.openTasks == 0) {
        "جميع المهام المؤهلة بالمدرسة (${tk.eligibleTasksCount}) مكتملة دون تأخير."
      } else {
        "لا توجد مهام متأخرة ضمن ${tk.eligibleTasksCount} مهمة مؤهلة بالمدرسة (${tk.openTasks} مفتوحة)."
      }
      seals += ProvableSealSpec(
        testTag = "dashboard_seal_zero_overdue_tasks",
        title = "صفر مهام متأخرة",
        evidenceSummary = evidence,
        tone = InstitutionalSealTone.EMERALD,
      )
    }
  }

  // 2. «تغطية إسناد كاملة» — PRINCIPAL & TECH_ADMIN only, >= 1 active teacher, 0 unassigned.
  if (snapshot.role == SchoolRole.PRINCIPAL || snapshot.role == SchoolRole.TECH_ADMIN) {
    val active = snapshot.people?.activeTeachers
    val unassigned = snapshot.people?.unassignedActiveTeachers
    if (active != null && active >= 1 && unassigned == 0) {
      seals += ProvableSealSpec(
        testTag = "dashboard_seal_full_assignment",
        title = "تغطية إسناد كاملة",
        evidenceSummary = "جميع المعلمين النشطين ($active) لديهم إسناد تدريسي مسجّل.",
        tone = InstitutionalSealTone.INFO,
      )
    }
  }

  // 3. «فترة مالية منضبطة» (Rev.2): PRINCIPAL & ACCOUNTANT only, current academic year,
  // excluding archived & cancelled invoices. Requires activeInvoicesCount >= 1 && activeInvoicesOverdueCount == 0
  // (allows all active invoices PAID with 0 unpaid/partial).
  if (snapshot.role == SchoolRole.PRINCIPAL || snapshot.role == SchoolRole.ACCOUNTANT) {
    snapshot.finance?.let { fin ->
      if (fin.tuitionEnabled && fin.activeInvoicesCount >= 1 && fin.activeInvoicesOverdueCount == 0) {
        val evidence = if (fin.activeInvoicesUnpaidOrPartialCount == 0) {
          "جميع الفواتير المؤهلة للعام الحالي (${fin.activeInvoicesCount}) مسددة دون أي تأخير."
        } else {
          "لا توجد فواتير متأخرة ضمن ${fin.activeInvoicesCount} فاتورة مؤهلة للعام الحالي (${fin.activeInvoicesUnpaidOrPartialCount} قيد السداد)."
        }
        seals += ProvableSealSpec(
          testTag = "dashboard_seal_disciplined_finance",
          title = "فترة مالية منضبطة",
          evidenceSummary = evidence,
          tone = InstitutionalSealTone.GOLD,
        )
      }
    }
  }

  return seals
}

internal fun domainPaletteForCategory(category: ModuleCategory, domains: DomainColors): DomainColorPalette =
  when (category) {
    ModuleCategory.ACADEMIC_SCHOOL -> domains.academicSchool
    ModuleCategory.DAILY_FOLLOWUP_CALENDAR -> domains.dailyFollowup
    ModuleCategory.ADMIN_FINANCE -> domains.adminFinance
    ModuleCategory.OVERSIGHT_ANALYTICS -> domains.oversightAnalytics
  }

@Composable
internal fun ProvableSealsSection(seals: List<ProvableSealSpec>) {
  if (seals.isEmpty()) return
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("dashboard_seals_section"),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
  ) {
    SectionHeader(
      title = "أختام الانضباط المثبتة",
      subtitle = "تُعرض الأختام المعتمدة تلقائياً عند استيفاء معاييرها الكاملة.",
    )
    seals.forEach { seal ->
      val icon = when (seal.tone) {
        InstitutionalSealTone.GOLD -> Icons.Outlined.AccountBalanceWallet
        InstitutionalSealTone.INFO -> Icons.Outlined.AssignmentTurnedIn
        InstitutionalSealTone.EMERALD -> Icons.Outlined.TaskAlt
      }
      Box(modifier = Modifier.fillMaxWidth().testTag(seal.testTag)) {
        InstitutionalSealBadge(
          title = seal.title,
          evidenceSummary = seal.evidenceSummary,
          isEligible = true,
          tone = seal.tone,
          icon = icon,
        )
      }
    }
  }
}

@Composable
internal fun ExamsLifecycleProgressCard(
  grades: DashboardGradesSummary,
  onClick: () -> Unit,
) {
  val dailyPalette = IraqiThemeTokens.domainColors.dailyFollowup
  val steps = buildExamJourneySteps(grades)

  TactileCard(
    onClick = onClick,
    enableTactileDepth = false,
    borderColor = Color.Transparent,
    contentPadding = AppSpacing.cardPaddingCompact,
    modifier = Modifier.testTag("dashboard_exams_progress_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
          DomainIconBadge(
            icon = Icons.AutoMirrored.Outlined.FactCheck,
            domainPalette = dailyPalette,
            badgeSize = AppComponentSizes.iconBadgeSm,
            iconSize = AppComponentSizes.iconMd,
          )
          Text(
            text = "مسار اعتماد الامتحانات",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = if (grades.activeExams > 0) {
            "معتمد ومقفل: ${grades.approvedLockedExams} من أصل ${grades.activeExams} امتحان نشط"
          } else {
            "لا توجد امتحانات نشطة حالياً"
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      ProgressRing(
        numerator = grades.approvedLockedExams.toDouble(),
        denominator = if (grades.activeExams > 0) grades.activeExams.toDouble() else null,
        size = AppComponentSizes.progressRingSm,
        strokeWidth = 6.dp,
        activeColor = dailyPalette.text,
        trackColor = dailyPalette.softContainer,
        accessibilityLabel = if (grades.activeExams > 0) {
          "نسبة الامتحانات المعتمدة ${grades.approvedLockedExams} من ${grades.activeExams}"
        } else {
          "لا توجد امتحانات نشطة"
        },
      )
    }
    JourneyStepper(
      steps = steps,
      activeColor = dailyPalette.text,
    )
  }
}

private fun buildExamJourneySteps(grades: DashboardGradesSummary): List<JourneyStep> {
  val accountedCount = grades.draftExams + grades.underReviewExams + grades.approvedLockedExams
  val isConsistent = grades.activeExams > 0 && accountedCount == grades.activeExams
  if (grades.activeExams == 0 || !isConsistent) {
    return listOf(
      JourneyStep("draft", "مسودة (${grades.draftExams})", JourneyStepStatus.PENDING),
      JourneyStep("review", "قيد المراجعة (${grades.underReviewExams})", JourneyStepStatus.PENDING),
      JourneyStep("locked", "معتمد ومقفل (${grades.approvedLockedExams})", JourneyStepStatus.PENDING),
    )
  }
  val draftStatus = when {
    grades.draftExams > 0 -> JourneyStepStatus.CURRENT
    else -> JourneyStepStatus.COMPLETED
  }
  val reviewStatus = when {
    grades.underReviewExams > 0 -> JourneyStepStatus.CURRENT
    grades.draftExams == 0 -> JourneyStepStatus.COMPLETED
    else -> JourneyStepStatus.PENDING
  }
  val lockedStatus = when {
    grades.approvedLockedExams == grades.activeExams -> JourneyStepStatus.COMPLETED
    grades.approvedLockedExams > 0 -> JourneyStepStatus.CURRENT
    else -> JourneyStepStatus.PENDING
  }
  return listOf(
    JourneyStep("draft", "مسودة (${grades.draftExams})", draftStatus),
    JourneyStep("review", "قيد المراجعة (${grades.underReviewExams})", reviewStatus),
    JourneyStep("locked", "معتمد ومقفل (${grades.approvedLockedExams})", lockedStatus),
  )
}

@Composable
internal fun TeacherCoverageProgressCard(
  people: DashboardPeopleSummary,
  onClick: () -> Unit,
) {
  val total = people.activeTeachers ?: return
  val unassigned = people.unassignedActiveTeachers ?: 0
  val assigned = (total - unassigned).coerceAtLeast(0)
  val academicPalette = IraqiThemeTokens.domainColors.academicSchool

  TactileCard(
    onClick = onClick,
    enableTactileDepth = false,
    borderColor = Color.Transparent,
    contentPadding = AppSpacing.cardPaddingCompact,
    modifier = Modifier.testTag("dashboard_teacher_coverage_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      DomainIconBadge(
        icon = Icons.Outlined.Badge,
        domainPalette = academicPalette,
        badgeSize = AppComponentSizes.iconBadgeMd,
        iconSize = AppComponentSizes.iconLg,
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
      ) {
        Text(
          text = "تغطية إسناد المعلمين",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = if (total > 0) {
            "مسنَد: $assigned من أصل $total معلم نشط"
          } else {
            "لا يوجد معلمون نشطون مسجلون حالياً"
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      ProgressRing(
        numerator = assigned.toDouble(),
        denominator = if (total > 0) total.toDouble() else null,
        size = AppComponentSizes.progressRingSm,
        strokeWidth = 6.dp,
        activeColor = academicPalette.text,
        trackColor = academicPalette.softContainer,
        accessibilityLabel = if (total > 0) {
          "تغطية إسناد المعلمين $assigned من $total"
        } else {
          "لا يوجد معلمون نشطون"
        },
      )
    }
  }
}

/**
 * Calm, flat financial summary strictly for PRINCIPAL (no playful lips, no fake collection % bar).
 */
@Composable
internal fun PrincipalFinanceSummaryCard(
  summary: DashboardFinanceSummary,
  onClick: () -> Unit,
) {
  val statusColors = IraqiThemeTokens.statusColors
  val finPalette = IraqiThemeTokens.domainColors.adminFinance
  TactileCard(
    onClick = onClick,
    enableTactileDepth = false,
    borderColor = Color.Transparent,
    contentPadding = AppSpacing.cardPaddingCompact,
    modifier = Modifier.testTag("dashboard_finance_summary_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      DomainIconBadge(
        icon = Icons.Outlined.AccountBalanceWallet,
        domainPalette = finPalette,
        badgeSize = AppComponentSizes.iconBadgeSm,
        iconSize = AppComponentSizes.iconMd,
      )
      Text(
        text = if (summary.tuitionEnabled) "النبض المالي للمدرسة" else "المالية العامة للمدرسة",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.weight(1f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      StandardStatusBadge(
        label = when {
          !summary.tuitionEnabled -> "مالية عامة"
          summary.overdueInvoicesCount > 0 -> "${summary.overdueInvoicesCount} متأخرة"
          else -> "منضبط"
        },
        tone = if (summary.tuitionEnabled && summary.overdueInvoicesCount > 0) StatusTone.ERROR else StatusTone.SUCCESS,
      )
    }

    // Sub-block 1: General school ledger (always strictly separated from tuition/invoices).
    Text(
      text = "المالية العامة (إيرادات ومصروفات)",
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      shape = RoundedCornerShape(AppRadii.medium),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = AppSpacing.sm + AppSpacing.xs, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FlatFinanceCell(
          label = "صافي الرصيد",
          value = IqdMoneyUtils.formatIqd(summary.netBalanceIqd),
          valueColor = if (summary.netBalanceIqd >= 0L) statusColors.success else statusColors.error,
          modifier = Modifier.weight(1f),
        )
        VerticalDivider(
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
          modifier = Modifier
            .padding(horizontal = AppSpacing.xs)
            .heightIn(min = 32.dp),
        )
        FlatFinanceCell(
          label = "الإيرادات",
          value = IqdMoneyUtils.formatIqd(summary.totalRevenueIqd),
          valueColor = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        VerticalDivider(
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
          modifier = Modifier
            .padding(horizontal = AppSpacing.xs)
            .heightIn(min = 32.dp),
        )
        FlatFinanceCell(
          label = "المصروفات",
          value = IqdMoneyUtils.formatIqd(summary.totalExpensesIqd),
          valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
      }
    }

    // Sub-block 2: Private-school tuition & invoices ONLY (strictly hidden for GOVERNMENT).
    if (summary.tuitionEnabled) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
      Text(
        text = "الأقساط والفواتير الدراسية",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
      ) {
        FlatFinanceCell(
          label = "أقساط مستحقة",
          value = IqdMoneyUtils.formatIqd(summary.totalOutstandingIqd),
          valueColor = if (summary.totalOutstandingIqd > 0L) statusColors.warning else MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        FlatFinanceCell(
          label = "غير مسددة / جزئية",
          value = "${summary.unpaidOrPartialInvoicesCount} فاتورة",
          valueColor = if (summary.overdueInvoicesCount > 0) statusColors.error else MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

/**
 * Calm, flat accounting breakdown strictly for ACCOUNTANT. Explicitly omits any invented
 * collection percentage because totalIssuedNetAmountIqd is not exposed on DashboardFinanceSummary.
 */
@Composable
internal fun AccountantFinanceBreakdownCard(
  summary: DashboardFinanceSummary,
  onClick: () -> Unit,
) {
  val finPalette = IraqiThemeTokens.domainColors.adminFinance
  val statusColors = IraqiThemeTokens.statusColors
  TactileCard(
    onClick = onClick,
    enableTactileDepth = false,
    borderColor = Color.Transparent,
    contentPadding = AppSpacing.cardPaddingCompact,
    modifier = Modifier.testTag("dashboard_accountant_breakdown_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      DomainIconBadge(
        icon = Icons.Outlined.AccountBalanceWallet,
        domainPalette = finPalette,
        badgeSize = AppComponentSizes.iconBadgeSm,
        iconSize = AppComponentSizes.iconMd,
      )
      Text(
        text = "تفاصيل المركز المالي",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.weight(1f),
      )
      StandardStatusBadge(
        label = when {
          !summary.tuitionEnabled -> "مالية عامة"
          summary.overdueInvoicesCount > 0 -> "${summary.overdueInvoicesCount} متأخرة"
          else -> "بدون تأخير"
        },
        tone = if (summary.tuitionEnabled && summary.overdueInvoicesCount > 0) StatusTone.ERROR else StatusTone.SUCCESS,
      )
    }
    FlatLedgerRow("الإيرادات المرحّلة", IqdMoneyUtils.formatIqd(summary.totalRevenueIqd), statusColors.success)
    FlatLedgerRow("المصروفات المرحّلة", IqdMoneyUtils.formatIqd(summary.totalExpensesIqd), MaterialTheme.colorScheme.onSurface)
    FlatLedgerRow(
      "صافي الرصيد التشغيلي",
      IqdMoneyUtils.formatIqd(summary.netBalanceIqd),
      if (summary.netBalanceIqd >= 0L) statusColors.success else statusColors.error,
    )
    if (summary.tuitionEnabled) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
      Text(
        text = "الأقساط والفواتير الدراسية",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      FlatLedgerRow("الأقساط المستحقة", IqdMoneyUtils.formatIqd(summary.totalOutstandingIqd), statusColors.warning)
      FlatLedgerRow(
        "فواتير غير مسددة أو جزئية",
        "${summary.unpaidOrPartialInvoicesCount} فاتورة",
        MaterialTheme.colorScheme.onSurface,
      )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      Icon(
        imageVector = Icons.Outlined.Info,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(AppComponentSizes.iconSm),
      )
      Text(
        text = if (summary.tuitionEnabled) {
          "تُعرض المبالغ الصافية للعام الحالي؛ لمتابعة تفاصيل الفواتير والمبالغ المحصّلة والمتبقية افتح الإدارة المالية."
        } else {
          "تُعرض مبالغ الإيرادات والمصروفات العامة فقط لأن المدرسة مهيأة كمدرسة حكومية."
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun FlatFinanceCell(
  label: String,
  value: String,
  valueColor: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun FlatLedgerRow(
  label: String,
  value: String,
  valueColor: androidx.compose.ui.graphics.Color,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
      color = valueColor,
      maxLines = 1,
    )
  }
}

@Composable
internal fun TechAdminScopeCard(
  auditLogsCount: Int,
  lastSeedKey: String?,
  onOpenAnalytics: () -> Unit,
) {
  val analyticsPalette = IraqiThemeTokens.domainColors.oversightAnalytics
  TactileCard(
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    enableTactileDepth = false,
    onClick = onOpenAnalytics,
    contentPadding = AppSpacing.cardPaddingCompact,
    modifier = Modifier.testTag("dashboard_tech_admin_scope_card"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      DomainIconBadge(
        icon = Icons.Outlined.Dns,
        domainPalette = analyticsPalette,
        badgeSize = AppComponentSizes.iconBadgeSm,
        iconSize = AppComponentSizes.iconMd,
      )
      Text(
        text = "نطاق مسؤول النظام التقني",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.weight(1f),
      )
      StandardStatusBadge(label = "محمي", tone = StatusTone.INFO)
    }
    Text(
      text = "تُعرض مؤشرات التشغيل وجودة البيانات فقط ($auditLogsCount سجل تدقيق محلي${if (!lastSeedKey.isNullOrBlank()) " • تم تهيئة البيانات الأولية" else ""}). تُحجب بيانات الطلاب والحضور والدرجات والمالية والوثائق السرية بالكامل.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      Icon(
        imageVector = Icons.Outlined.Shield,
        contentDescription = null,
        tint = analyticsPalette.text,
        modifier = Modifier.size(AppComponentSizes.iconSm),
      )
      Text(
        text = "اضغط لفتح قسم الرقابة وفحص جودة البيانات",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = analyticsPalette.text,
      )
    }
  }
}

@Composable
internal fun DashboardAlertsSection(
  alerts: List<DashboardAlertItem>,
  onAlertClick: (DashboardAlertItem) -> Unit,
) {
  val statusColors = IraqiThemeTokens.statusColors
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("dashboard_alerts_section"),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
  ) {
    SectionHeader(
      title = "تنبيهات تتطلب متابعة",
      subtitle = if (alerts.isEmpty()) "لا توجد تنبيهات تشغيلية مفتوحة حالياً." else "اضغط على أي تنبيه للانتقال مباشرة إلى القسم المختص.",
    )
    if (alerts.isEmpty()) {
      GamifiedEmptyState(
        title = "لا توجد تنبيهات عاجلة",
        description = "لا توجد إجراءات معلّقة تتطلب تدخلاً فورياً ضمن صلاحياتك الحالية.",
        icon = Icons.Outlined.CheckCircle,
        domainPalette = IraqiThemeTokens.domainColors.dailyFollowup,
      )
    } else {
      alerts.forEach { alert ->
        val (icon, tint, container) = when (alert.tone) {
          StatusTone.ERROR -> Triple(Icons.Outlined.ErrorOutline, statusColors.error, statusColors.errorContainer)
          StatusTone.WARNING -> Triple(Icons.Outlined.WarningAmber, statusColors.warning, statusColors.warningContainer)
          else -> Triple(Icons.Outlined.Info, statusColors.info, statusColors.infoContainer)
        }
        // Keep dense operational alerts flat per Rev.2.
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
          tonalElevation = 1.dp,
          shape = RoundedCornerShape(AppRadii.card),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppComponentSizes.cardMinHeight)
            .clip(RoundedCornerShape(AppRadii.card))
            .clickable { onAlertClick(alert) }
            .testTag("dashboard_alert_${alert.id}"),
        ) {
          Row(
            modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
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
                imageVector = icon,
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
                text = alert.titleAr,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = alert.detailAr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            StandardStatusBadge(
              label = when (alert.tone) {
                StatusTone.ERROR -> "عاجل"
                StatusTone.WARNING -> "متابعة"
                else -> "تنبيه"
              },
              tone = alert.tone,
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun DashboardShortcutCard(
  spec: ModuleDisplaySpec,
  testTag: String,
  onClick: () -> Unit,
) {
  val palette = domainPaletteForCategory(spec.category, IraqiThemeTokens.domainColors)
  val isFinancial = spec.module == SchoolModule.FINANCIAL_MANAGEMENT

  TactileCard(
    onClick = onClick,
    enableTactileDepth = !isFinancial,
    borderColor = palette.accent.copy(alpha = 0.25f),
    lipColor = palette.softContainer,
    contentPadding = AppSpacing.cardPaddingCompact,
    modifier = Modifier.testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      DomainIconBadge(
        icon = spec.icon,
        domainPalette = palette,
        badgeSize = AppComponentSizes.iconBadgeMd,
        iconSize = AppComponentSizes.iconLg,
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
      ) {
        Text(
          text = spec.module.titleAr,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = spec.module.subtitleAr,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Outlined.NavigateNext,
        contentDescription = "فتح ${spec.module.titleAr}",
        tint = palette.text,
        modifier = Modifier.testTag("shortcut_arrow_${spec.module.name.lowercase(Locale.ROOT)}"),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BrowseAllModulesCard(
  activeRole: SchoolRole,
  onBrowseAllModules: () -> Unit,
) {
  val domains = IraqiThemeTokens.domainColors
  val accessibleDomains = LocalModuleRegistry.MODULES_BY_CATEGORY.mapNotNull { (category, modules) ->
    val allowedCount = modules.count { LocalPermissionPolicy.canViewModule(activeRole, it.module) }
    if (allowedCount > 0) category to allowedCount else null
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("dashboard_domains_gateway"),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
  ) {
    if (accessibleDomains.isNotEmpty()) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        maxItemsInEachRow = 2,
      ) {
        accessibleDomains.forEach { (category, allowedCount) ->
          val palette = domainPaletteForCategory(category, domains)
          val icon = when (category) {
            ModuleCategory.ACADEMIC_SCHOOL -> Icons.Outlined.School
            ModuleCategory.DAILY_FOLLOWUP_CALENDAR -> Icons.Outlined.CalendarMonth
            ModuleCategory.ADMIN_FINANCE -> Icons.Outlined.FolderOpen
            ModuleCategory.OVERSIGHT_ANALYTICS -> Icons.Outlined.Analytics
          }
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(AppRadii.card),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 68.dp)
              .clip(RoundedCornerShape(AppRadii.card))
              .clickable(onClick = onBrowseAllModules)
              .testTag("dashboard_domain_${category.name.lowercase(Locale.ROOT)}"),
          ) {
            Column(
              modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
              verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
              ) {
                DomainIconBadge(
                  icon = icon,
                  domainPalette = palette,
                  badgeSize = AppComponentSizes.iconBadgeSm,
                  iconSize = AppComponentSizes.iconMd,
                )
                val countLabel = when (allowedCount) {
                  1 -> "قسم واحد"
                  2 -> "قسمان"
                  else -> "$allowedCount أقسام"
                }
                Text(
                  text = countLabel,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = palette.text,
                  maxLines = 1,
                )
              }
              Text(
                text = category.titleAr,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }

    TactileActionButton(
      label = "استعراض جميع الأقسام",
      leadingIcon = Icons.Outlined.ViewModule,
      onClick = onBrowseAllModules,
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = AppComponentSizes.minTouchTarget)
        .testTag("home_browse_modules_button"),
    )
  }
}
