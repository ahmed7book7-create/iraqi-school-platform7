package com.iraqischool.platform.local.ui.finance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.FinancialMoneyRollup
import com.iraqischool.platform.local.model.GradeFinancialOverview
import com.iraqischool.platform.local.model.HierarchicalFinancialOverviewSnapshot
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.local.model.SectionFinancialOverview
import com.iraqischool.platform.local.model.StudentFinancialDirectoryRow
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardFilterChip
import com.iraqischool.platform.ui.components.StandardSearchField
import com.iraqischool.platform.ui.components.StandardStatusBadge
import com.iraqischool.platform.ui.components.StatusTone
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppNumericTypography
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.util.Locale

internal enum class FinancialStudentFilter(val labelAr: String, val testTag: String) {
  ALL("الكل", "fin_hier_st_filter_all"),
  WITH_INVOICES("لديهم فواتير", "fin_hier_st_filter_invoices"),
  WITH_REMAINING("عليهم متبقٍ", "fin_hier_st_filter_remaining"),
  PAID_ONLY("مسددة بالكامل", "fin_hier_st_filter_paid"),
}

internal fun formatCollectionRateAr(ratePercent: Double?): String =
  if (ratePercent == null) {
    "لا توجد بيانات مالية"
  } else {
    String.format(Locale.US, "%.1f%%", ratePercent)
  }

/**
 * Renders the Phase 3B Hierarchical Financial Overview (`School -> Grade -> Section -> Student`)
 * directly inside the parent `LazyColumn` of [FinancialScreen].
 *
 * Strict constraints:
 * - Read-only browsing reusing existing P-01 `StudentFinancialStatementScreen` on student tap.
 * - Zero fake/default money amounts; displays `"لا توجد بيانات مالية"` when no active invoices exist.
 * - Disables itself cleanly for `GOVERNMENT` schools.
 */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.hierarchicalFinancialOverviewItems(
  snapshot: HierarchicalFinancialOverviewSnapshot?,
  mode: FinancialHierarchyMode,
  selectedGradeId: String?,
  selectedSectionId: String?,
  studentSearchQuery: String,
  studentFilter: FinancialStudentFilter,
  onSelectYear: (String?) -> Unit,
  onOpenSchool: () -> Unit,
  onOpenGrade: (String) -> Unit,
  onOpenSection: (String) -> Unit,
  onNavigateUp: () -> Unit,
  onStudentSearchChange: (String) -> Unit,
  onSelectStudentFilter: (FinancialStudentFilter) -> Unit,
  onOpenStudentStatement: ((String) -> Unit)?,
) {
  if (snapshot == null) {
    item(key = "fin_hier_empty_snap") {
      GamifiedEmptyState(
        title = "لا توجد بيانات مالية",
        description = "تعذّر تحميل الملخص المالي الهرمي حالياً.",
        icon = Icons.Outlined.AccountBalanceWallet,
      )
    }
    return
  }

  if (!snapshot.isTuitionOverviewEnabled) {
    item(key = "fin_hier_gov_disabled") {
      SecurityNoticeCard(
        icon = Icons.Outlined.Lock,
        text = "التحصيل الهرمي للأقساط غير متاح للمدرسة الحكومية. تقتصر هذه المدرسة على المالية العامة (إيرادات ومصروفات وسندات عامة).",
        modifier = Modifier.testTag("fin_hier_government_notice"),
      )
    }
    return
  }

  // Academic year filter chips (including "جميع الأعوام" for full reconciliation with the general report)
  if (snapshot.availableYears.isNotEmpty()) {
    item(key = "fin_hier_year_chips") {
      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        item(key = "year_all") {
          StandardFilterChip(
            label = "جميع الأعوام",
            selected = snapshot.selectedAcademicYearId == null,
            onClick = { onSelectYear(null) },
            modifier = Modifier.testTag("fin_hier_year_all"),
          )
        }
        items(snapshot.availableYears, key = { it.id }) { year ->
          StandardFilterChip(
            label = if (year.isCurrent) "${year.label} (الحالي)" else year.label,
            selected = snapshot.selectedAcademicYearId == year.id,
            onClick = { onSelectYear(year.id) },
            modifier = Modifier.testTag("fin_hier_year_${year.id}"),
          )
        }
      }
    }
  }

  val selectedGrade = selectedGradeId?.let { gid ->
    snapshot.grades.firstOrNull { it.gradeLevelId == gid }
  }
  val selectedSection = selectedSectionId?.let { sid ->
    selectedGrade?.sections?.firstOrNull { it.sectionId == sid }
      ?: snapshot.grades.asSequence().flatMap { it.sections }.firstOrNull { it.sectionId == sid }
  }

  when {
    mode == FinancialHierarchyMode.SECTION && selectedSection != null -> {
      item(key = "fin_hier_breadcrumb_sec") {
        HierarchyBreadcrumbBar(
          title = "${selectedSection.gradeLevelNameAr} • شعبة ${selectedSection.sectionNameAr}",
          backLabel = "العودة إلى شُعب الصف",
          onNavigateUp = onNavigateUp,
          onResetToSchool = onOpenSchool,
        )
      }
      item(key = "fin_hier_sec_summary") {
        FinancialRollupSummaryCard(
          title = "ملخص التحصيل — ${selectedSection.gradeLevelNameAr} / شعبة ${selectedSection.sectionNameAr}",
          subtitle = "العام الدراسي: ${selectedSection.academicYearLabel}",
          money = selectedSection.money,
          testTag = "fin_hier_section_summary_card",
        )
      }
      item(key = "fin_hier_st_search") {
        StandardSearchField(
          query = studentSearchQuery,
          onQueryChange = onStudentSearchChange,
          placeholder = "بحث باسم الطالب أو رمزه…",
          testTagPrefix = "fin_hier_student_search",
        )
      }
      item(key = "fin_hier_st_filters") {
        LazyRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          items(FinancialStudentFilter.entries, key = { it.name }) { filter ->
            StandardFilterChip(
              label = filter.labelAr,
              selected = studentFilter == filter,
              onClick = { onSelectStudentFilter(filter) },
              modifier = Modifier.testTag(filter.testTag),
            )
          }
        }
      }
      val q = studentSearchQuery.trim()
      val filteredStudents = selectedSection.students.filter { row ->
        val matchesQuery = q.isEmpty() ||
          row.studentName.contains(q, ignoreCase = true) ||
          row.studentCode.contains(q, ignoreCase = true)
        val matchesFilter = when (studentFilter) {
          FinancialStudentFilter.ALL -> true
          FinancialStudentFilter.WITH_INVOICES -> row.money.hasData
          FinancialStudentFilter.WITH_REMAINING -> row.money.hasData && row.money.remainingIqd > 0L
          FinancialStudentFilter.PAID_ONLY -> row.money.hasData && row.money.dominantStatus == InvoiceStatus.PAID
        }
        matchesQuery && matchesFilter
      }
      item(key = "fin_hier_st_header") {
        DomainSectionHeader(
          title = "طلاب الشعبة (دليل مالي مختصر)",
          domainPalette = IraqiThemeTokens.domainColors.adminFinance,
          icon = Icons.Outlined.Groups,
          trailingCountLabel = "${filteredStudents.size} طالب",
        )
      }
      if (filteredStudents.isEmpty()) {
        item(key = "fin_hier_st_empty") {
          GamifiedEmptyState(
            title = if (selectedSection.students.isEmpty()) "لا توجد بيانات مالية" else "لا يوجد طلاب مطابقون",
            description = if (selectedSection.students.isEmpty()) {
              "لا توجد سجلات طلاب أو فواتير مرتبطة بهذه الشعبة ضمن الفترة المحددة."
            } else {
              "جرّب مسح عبارة البحث أو اختيار مرشح آخر."
            },
            icon = Icons.Outlined.Person,
            domainPalette = IraqiThemeTokens.domainColors.adminFinance,
          )
        }
      } else {
        items(filteredStudents, key = { it.studentId }) { studentRow ->
          StudentFinancialRowCard(
            row = studentRow,
            onOpenStatement = onOpenStudentStatement?.let { open -> { open(studentRow.studentId) } },
          )
        }
      }
    }

    mode == FinancialHierarchyMode.GRADE && selectedGrade != null -> {
      item(key = "fin_hier_breadcrumb_grade") {
        HierarchyBreadcrumbBar(
          title = selectedGrade.gradeLevelNameAr,
          backLabel = "العودة إلى الصفوف",
          onNavigateUp = onNavigateUp,
          onResetToSchool = onOpenSchool,
        )
      }
      item(key = "fin_hier_grade_summary") {
        FinancialRollupSummaryCard(
          title = "ملخص التحصيل — ${selectedGrade.gradeLevelNameAr}",
          subtitle = "الفترة: ${snapshot.selectedAcademicYearLabel}",
          money = selectedGrade.money,
          testTag = "fin_hier_grade_summary_card",
        )
      }
      item(key = "fin_hier_grade_sections_header") {
        DomainSectionHeader(
          title = "الشُعب الدراسية",
          domainPalette = IraqiThemeTokens.domainColors.adminFinance,
          icon = Icons.Outlined.Layers,
          trailingCountLabel = "${selectedGrade.sections.size} شعبة",
        )
      }
      if (selectedGrade.sections.isEmpty()) {
        item(key = "fin_hier_grade_sections_empty") {
          GamifiedEmptyState(
            title = "لا توجد بيانات مالية",
            description = "لا توجد شُعب مسجلة لهذا الصف ضمن العام الدراسي المحدد.",
            icon = Icons.Outlined.Layers,
            domainPalette = IraqiThemeTokens.domainColors.adminFinance,
          )
        }
      } else {
        items(selectedGrade.sections, key = { it.sectionId }) { sec ->
          SectionFinancialCard(
            section = sec,
            onClick = { onOpenSection(sec.sectionId) },
          )
        }
      }
    }

    else -> {
      item(key = "fin_hier_school_summary") {
        FinancialRollupSummaryCard(
          title = "ملخص التحصيل على مستوى المدرسة",
          subtitle = "الفترة: ${snapshot.selectedAcademicYearLabel}",
          money = snapshot.schoolMoney,
          testTag = "fin_hier_school_summary_card",
        )
      }
      if (snapshot.standaloneReceiptsCount > 0 || snapshot.standalonePaymentsCount > 0 || snapshot.reversedVouchersCount > 0) {
        item(key = "fin_hier_standalone_notice") {
          StandaloneVouchersNoticeCard(
            standaloneReceiptsIqd = snapshot.standaloneReceiptsIqd,
            standaloneReceiptsCount = snapshot.standaloneReceiptsCount,
            standalonePaymentsIqd = snapshot.standalonePaymentsIqd,
            standalonePaymentsCount = snapshot.standalonePaymentsCount,
            reversedVouchersCount = snapshot.reversedVouchersCount,
          )
        }
      }
      item(key = "fin_hier_placement_note") {
        SecurityNoticeCard(
          icon = Icons.Outlined.Info,
          text = snapshot.placementNoteAr,
          modifier = Modifier.testTag("fin_hier_placement_note"),
        )
      }
      item(key = "fin_hier_grades_header") {
        DomainSectionHeader(
          title = "التوزيع حسب الصفوف الدراسية",
          domainPalette = IraqiThemeTokens.domainColors.adminFinance,
          icon = Icons.Outlined.School,
          trailingCountLabel = "${snapshot.grades.size} صف",
        )
      }
      if (snapshot.grades.isEmpty()) {
        item(key = "fin_hier_grades_empty") {
          GamifiedEmptyState(
            title = "لا توجد صفوف دراسية مسجلة",
            description = "لم تُسجّل صفوف أو فواتير دراسية ضمن العام المحدد.",
            icon = Icons.Outlined.School,
            domainPalette = IraqiThemeTokens.domainColors.adminFinance,
          )
        }
      } else {
        items(snapshot.grades, key = { it.gradeLevelId }) { grade ->
          GradeFinancialCard(
            grade = grade,
            onClick = { onOpenGrade(grade.gradeLevelId) },
          )
        }
      }

      if (snapshot.unassignedStudents.isNotEmpty()) {
        item(key = "fin_hier_unassigned_header") {
          DomainSectionHeader(
            title = "سجلات غير مرتبطة بشعبة حالية",
            domainPalette = IraqiThemeTokens.domainColors.adminFinance,
            icon = Icons.Outlined.Info,
            trailingCountLabel = "${snapshot.unassignedStudents.size} طالب",
          )
        }
        item(key = "fin_hier_unassigned_summary") {
          FinancialRollupSummaryCard(
            title = "فواتير خارج الشُعب المعروضة",
            subtitle = "تُحتسب ضمن إجمالي المدرسة دون تكرار أو إسقاط",
            money = snapshot.unassignedMoney,
            testTag = "fin_hier_unassigned_summary_card",
          )
        }
        items(snapshot.unassignedStudents, key = { "unassigned_${it.studentId}" }) { studentRow ->
          StudentFinancialRowCard(
            row = studentRow,
            onOpenStatement = onOpenStudentStatement?.let { open -> { open(studentRow.studentId) } },
          )
        }
      }
    }
  }
}

@Composable
private fun HierarchyBreadcrumbBar(
  title: String,
  backLabel: String,
  onNavigateUp: () -> Unit,
  onResetToSchool: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(AppRadii.medium),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("fin_hier_breadcrumb"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xs),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      TextButton(
        onClick = onNavigateUp,
        modifier = Modifier
          .heightIn(min = AppComponentSizes.minTouchTarget)
          .testTag("fin_hier_back_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = backLabel,
          modifier = Modifier.size(AppComponentSizes.iconSm),
        )
        Spacer(Modifier.width(AppSpacing.xxs))
        Text(backLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      TextButton(
        onClick = onResetToSchool,
        modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
      ) {
        Text("المدرسة", maxLines = 1)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinancialRollupSummaryCard(
  title: String,
  subtitle: String,
  money: FinancialMoneyRollup,
  testTag: String,
) {
  val statusColors = IraqiThemeTokens.statusColors
  val domain = IraqiThemeTokens.domainColors.adminFinance

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag(testTag),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (money.hasData) {
          StandardStatusBadge(
            label = "${money.studentsWithRecordsCount} طالب",
            tone = StatusTone.INFO,
          )
        }
      }

      if (!money.hasData) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(AppRadii.medium),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(AppSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
          ) {
            Text(
              text = "لا توجد بيانات مالية",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (money.statusBreakdown.cancelledCount > 0) {
              Text(
                text = "توجد ${money.statusBreakdown.cancelledCount} فاتورة ملغاة (مستبعدة من المجاميع).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          maxItemsInEachRow = 3,
        ) {
          FinanceAmountMetric(
            label = "إجمالي الفواتير",
            value = IqdMoneyUtils.formatIqd(money.grossIqd),
            modifier = Modifier.weight(1f),
          )
          FinanceAmountMetric(
            label = "الخصومات",
            value = IqdMoneyUtils.formatIqd(money.discountIqd),
            valueColor = if (money.discountIqd > 0L) statusColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
          )
          FinanceAmountMetric(
            label = "صافي المستحق",
            value = IqdMoneyUtils.formatIqd(money.netDueIqd),
            modifier = Modifier.weight(1f),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          FinanceAmountMetric(
            label = "المدفوع الفعلي",
            value = IqdMoneyUtils.formatIqd(money.paidIqd),
            valueColor = statusColors.success,
            modifier = Modifier.weight(1f),
          )
          FinanceAmountMetric(
            label = "المتبقي",
            value = IqdMoneyUtils.formatIqd(money.remainingIqd),
            valueColor = if (money.remainingIqd > 0L) statusColors.warning else statusColors.success,
            emphasize = money.remainingIqd > 0L,
            modifier = Modifier.weight(1f),
          )
        }

        // Collection rate bar with explicit formula label
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "نسبة التحصيل (المدفوع الفعلي ÷ صافي المستحق × 100)",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(AppSpacing.xs))
            Text(
              text = if (money.collectionRatePercent == null && money.netDueIqd == 0L && money.statusBreakdown.waivedCount > 0) {
                "لا يوجد صافي مستحق (خصم كامل)"
              } else {
                formatCollectionRateAr(money.collectionRatePercent)
              },
              style = AppNumericTypography.tableCell,
              fontWeight = FontWeight.Bold,
              color = domain.text,
            )
          }
          money.collectionRatePercent?.let { rate ->
            LinearProgressIndicator(
              progress = { (rate.toFloat() / 100f).coerceIn(0f, 1f) },
              color = domain.text,
              trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              strokeCap = StrokeCap.Round,
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AppRadii.small)),
            )
          }
          if (money.paidIqd > money.netDueIqd) {
            val excessIqd = money.paidIqd - money.netDueIqd
            Text(
              text = "تنبيه: المدفوع الفعلي يتجاوز صافي المستحق بمقدار ${IqdMoneyUtils.formatIqd(excessIqd)} (لا يتوفر نظام رصيد دائن أو استرداد في النسخة الحالية).",
              style = MaterialTheme.typography.bodySmall,
              color = statusColors.warning,
              modifier = Modifier.testTag("${testTag}_overpaid_notice"),
            )
          }
        }

        // Invoice status breakdown badges
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          StandardStatusBadge(
            label = "مسددة بالكامل: ${money.statusBreakdown.paidCount}",
            tone = StatusTone.SUCCESS,
          )
          StandardStatusBadge(
            label = "مسددة جزئياً: ${money.statusBreakdown.partialCount}",
            tone = StatusTone.WARNING,
          )
          StandardStatusBadge(
            label = "غير مسددة: ${money.statusBreakdown.unpaidCount}",
            tone = StatusTone.INFO,
          )
          if (money.statusBreakdown.waivedCount > 0) {
            StandardStatusBadge(
              label = "معفاة بخصم كامل: ${money.statusBreakdown.waivedCount}",
              tone = StatusTone.NEUTRAL,
            )
          }
          if (money.statusBreakdown.cancelledCount > 0) {
            StandardStatusBadge(
              label = "ملغاة (مستبعدة): ${money.statusBreakdown.cancelledCount}",
              tone = StatusTone.ERROR,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StandaloneVouchersNoticeCard(
  standaloneReceiptsIqd: Long,
  standaloneReceiptsCount: Int,
  standalonePaymentsIqd: Long,
  standalonePaymentsCount: Int,
  reversedVouchersCount: Int,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(AppRadii.medium),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("fin_hier_standalone_card"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
    ) {
      Text(
        text = "حركات عامة منفصلة عن أقساط الطلاب",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "سندات قبض عامة ($standaloneReceiptsCount): ${IqdMoneyUtils.formatIqd(standaloneReceiptsIqd)} • " +
          "سندات صرف عامة ($standalonePaymentsCount): ${IqdMoneyUtils.formatIqd(standalonePaymentsIqd)} • " +
          "السندات المعكوسة: $reversedVouchersCount. لا تُدمج هذه السندات مع تحصيل الفواتير.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GradeFinancialCard(
  grade: GradeFinancialOverview,
  onClick: () -> Unit,
) {
  val statusColors = IraqiThemeTokens.statusColors
  val money = grade.money

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(AppRadii.card))
      .clickable(onClick = onClick)
      .heightIn(min = AppComponentSizes.minTouchTarget)
      .testTag("fin_hier_grade_${grade.gradeLevelId}"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
          Text(
            text = if (grade.isArchived) "${grade.gradeLevelNameAr} • مؤرشف" else grade.gradeLevelNameAr,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${grade.sections.size} شعبة • ${money.studentsWithRecordsCount} طالب بسجلات مالية",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
          contentDescription = "عرض شُعب ${grade.gradeLevelNameAr}",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(AppComponentSizes.iconMd),
        )
      }

      if (!money.hasData) {
        Text(
          text = "لا توجد بيانات مالية",
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          maxItemsInEachRow = 3,
        ) {
          FinanceAmountMetric(
            label = "صافي المستحق",
            value = IqdMoneyUtils.formatIqd(money.netDueIqd),
            modifier = Modifier.weight(1f),
          )
          FinanceAmountMetric(
            label = "المدفوع",
            value = IqdMoneyUtils.formatIqd(money.paidIqd),
            valueColor = statusColors.success,
            modifier = Modifier.weight(1f),
          )
          FinanceAmountMetric(
            label = "المتبقي",
            value = IqdMoneyUtils.formatIqd(money.remainingIqd),
            valueColor = if (money.remainingIqd > 0L) statusColors.warning else statusColors.success,
            emphasize = money.remainingIqd > 0L,
            modifier = Modifier.weight(1f),
          )
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          StandardStatusBadge("مسددة: ${money.statusBreakdown.paidCount}", StatusTone.SUCCESS)
          StandardStatusBadge("جزئية: ${money.statusBreakdown.partialCount}", StatusTone.WARNING)
          StandardStatusBadge("غير مسددة: ${money.statusBreakdown.unpaidCount}", StatusTone.INFO)
          if (money.statusBreakdown.waivedCount > 0) {
            StandardStatusBadge("معفاة: ${money.statusBreakdown.waivedCount}", StatusTone.NEUTRAL)
          }
          StandardStatusBadge(
            label = if (money.collectionRatePercent == null && money.netDueIqd == 0L && money.statusBreakdown.waivedCount > 0) {
              "خصم كامل"
            } else {
              "التحصيل: ${formatCollectionRateAr(money.collectionRatePercent)}"
            },
            tone = StatusTone.NEUTRAL,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectionFinancialCard(
  section: SectionFinancialOverview,
  onClick: () -> Unit,
) {
  val statusColors = IraqiThemeTokens.statusColors
  val money = section.money

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(AppRadii.card))
      .clickable(onClick = onClick)
      .heightIn(min = AppComponentSizes.minTouchTarget)
      .testTag("fin_hier_section_${section.sectionId}"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
          Text(
            text = if (section.isArchived) "شعبة ${section.sectionNameAr} • مؤرشفة" else "شعبة ${section.sectionNameAr}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${section.academicYearLabel} • ${money.studentsWithRecordsCount} طالب بسجلات مالية (${section.students.size} بالدليل)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
          contentDescription = "عرض طلاب شعبة ${section.sectionNameAr}",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(AppComponentSizes.iconMd),
        )
      }

      if (!money.hasData) {
        Text(
          text = "لا توجد بيانات مالية",
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          maxItemsInEachRow = 3,
        ) {
          FinanceAmountMetric(
            label = "صافي المستحق",
            value = IqdMoneyUtils.formatIqd(money.netDueIqd),
            modifier = Modifier.weight(1f),
          )
          FinanceAmountMetric(
            label = "المدفوع",
            value = IqdMoneyUtils.formatIqd(money.paidIqd),
            valueColor = statusColors.success,
            modifier = Modifier.weight(1f),
          )
          FinanceAmountMetric(
            label = "المتبقي",
            value = IqdMoneyUtils.formatIqd(money.remainingIqd),
            valueColor = if (money.remainingIqd > 0L) statusColors.warning else statusColors.success,
            emphasize = money.remainingIqd > 0L,
            modifier = Modifier.weight(1f),
          )
        }
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          StandardStatusBadge("مسددة: ${money.statusBreakdown.paidCount}", StatusTone.SUCCESS)
          StandardStatusBadge("جزئية: ${money.statusBreakdown.partialCount}", StatusTone.WARNING)
          StandardStatusBadge("غير مسددة: ${money.statusBreakdown.unpaidCount}", StatusTone.INFO)
          if (money.statusBreakdown.waivedCount > 0) {
            StandardStatusBadge("معفاة: ${money.statusBreakdown.waivedCount}", StatusTone.NEUTRAL)
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudentFinancialRowCard(
  row: StudentFinancialDirectoryRow,
  onOpenStatement: (() -> Unit)?,
) {
  val statusColors = IraqiThemeTokens.statusColors
  val money = row.money
  val (badgeLabel, badgeTone) = when (money.dominantStatus) {
    InvoiceStatus.PAID -> "مسددة بالكامل" to StatusTone.SUCCESS
    InvoiceStatus.PARTIALLY_PAID -> "مسددة جزئياً" to StatusTone.WARNING
    InvoiceStatus.UNPAID -> "غير مسددة" to StatusTone.INFO
    InvoiceStatus.WAIVED -> "معفاة بخصم كامل" to StatusTone.NEUTRAL
    InvoiceStatus.CANCELLED -> "ملغاة" to StatusTone.ERROR
    null -> "لا توجد بيانات مالية" to StatusTone.NEUTRAL
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(AppRadii.card))
      .then(if (onOpenStatement != null) Modifier.clickable(onClick = onOpenStatement) else Modifier)
      .heightIn(min = AppComponentSizes.minTouchTarget)
      .testTag("fin_hier_student_${row.studentId}"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.cardPaddingCompact),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
          Text(
            text = if (row.isArchived) "${row.studentName} • مؤرشف" else row.studentName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val codePart = row.studentCode.takeIf { it.isNotBlank() }?.let { "$it • " }.orEmpty()
          Text(
            text = "$codePart${row.gradeLevelNameAr} — ${row.sectionNameAr}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        StandardStatusBadge(label = badgeLabel, tone = badgeTone)
      }

      if (money.hasData) {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          maxItemsInEachRow = 3,
        ) {
          FinanceAmountMetric(
            label = "صافي المستحق",
            value = IqdMoneyUtils.formatIqd(money.netDueIqd),
            modifier = Modifier.weight(1f),
          )
          FinanceAmountMetric(
            label = "المدفوع",
            value = IqdMoneyUtils.formatIqd(money.paidIqd),
            valueColor = statusColors.success,
            modifier = Modifier.weight(1f),
          )
          FinanceAmountMetric(
            label = "المتبقي",
            value = IqdMoneyUtils.formatIqd(money.remainingIqd),
            valueColor = if (money.remainingIqd > 0L) statusColors.warning else statusColors.success,
            emphasize = money.remainingIqd > 0L,
            modifier = Modifier.weight(1f),
          )
        }
      }

      if (onOpenStatement != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "فتح كشف الحساب المالي (P-01)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = IraqiThemeTokens.domainColors.adminFinance.text,
          )
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = "فتح كشف ${row.studentName}",
            tint = IraqiThemeTokens.domainColors.adminFinance.text,
            modifier = Modifier.size(AppComponentSizes.iconSm),
          )
        }
      }
    }
  }
}
