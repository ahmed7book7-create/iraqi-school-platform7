package com.iraqischool.platform.local.ui.analytics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.DataQualityIssue
import com.iraqischool.platform.local.model.DataQualitySeverity
import com.iraqischool.platform.local.model.IqdMoneyUtils
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardErrorState
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnalyticsDataQualityScreen(
  state: AnalyticsDataQualityUiState,
  onBackClick: () -> Unit,
  viewModel: AnalyticsDataQualityViewModel,
) {
  BackHandler {
    if (state.activeTab != AnalyticsTab.HIERARCHICAL || !viewModel.navigateHierarchyUp()) {
      onBackClick()
    }
  }
  val domain = IraqiThemeTokens.domainColors.oversightAnalytics

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = { PlatformTopBar(title = "التحليلات وجودة البيانات", onBackClick = onBackClick) },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      when {
        state.isLoading -> StandardLoadingState(
          message = "جارٍ تحميل التحليلات وجودة البيانات…",
          modifier = Modifier.align(Alignment.Center),
        )
        state.deniedMessageAr != null -> {
          Column(
            modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SecurityNoticeCard(
              icon = Icons.Outlined.Lock,
              text = state.deniedMessageAr,
            )
            OutlinedButton(
              onClick = onBackClick,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("analytics_denied_back"),
            ) { Text("العودة إلى لوحة المنصة") }
          }
        }
        state.snapshot == null -> {
          Column(
            modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner)
            StandardErrorState(
              title = "تعذّر تحميل بيانات التحليلات",
              message = "لم تكتمل قراءة المؤشرات الحية وجودة البيانات. تحقّق من رسالة التنبيه أعلاه أو عُد إلى لوحة المنصة ثم أعد المحاولة.",
              retryLabel = "العودة إلى لوحة المنصة",
              onRetry = onBackClick,
              modifier = Modifier.testTag("analytics_load_error_state"),
            )
          }
        }
        else -> {
          val snap = state.snapshot
          Column(modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)) {
            PrimaryScrollableTabRow(
              selectedTabIndex = state.activeTab.ordinal,
              edgePadding = 16.dp,
            ) {
              AnalyticsTab.entries.forEach { tab ->
                Tab(
                  selected = state.activeTab == tab,
                  onClick = { viewModel.selectTab(tab) },
                  text = { Text(tab.labelAr, maxLines = 1) },
                  modifier = Modifier.height(48.dp).testTag(tab.testTag),
                )
              }
            }

            LazyColumn(
              modifier = Modifier.fillMaxSize().testTag("analytics_content_list"),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              item { FeedbackBannerCard(banner = state.banner, onDismiss = viewModel::dismissBanner) }

              item {
                QualityScoreHeaderCard(
                  score = snap.dataQualityScore,
                  issuesCount = snap.issues.size,
                  activeRoleLabel = snap.activeRole.arabicLabel(),
                  todayIso = snap.todayIso,
                  demoCount = snap.demoRecordsCount,
                  operationalCount = snap.operationalRecordsCount,
                )
              }

              if (snap.restrictedModuleTitlesAr.isNotEmpty()) {
                item {
                  SecurityNoticeCard(
                    icon = Icons.Outlined.Lock,
                    text = "وفق صلاحيات دور «${snap.activeRole.arabicLabel()}»، لا تشمل هذه الصفحة مؤشرات الأقسام التالية:\n• ${snap.restrictedModuleTitlesAr.joinToString("\n• ")}",
                  )
                }
              }

              when (state.activeTab) {
                AnalyticsTab.METRICS -> {
                  val visibleMetricsCount = listOfNotNull(
                    snap.schoolStructure,
                    snap.teachers,
                    snap.students,
                    snap.attendance,
                    snap.grades,
                    snap.tasksEvents,
                    snap.financial,
                    snap.educationalTools,
                    snap.digitalOffice,
                  ).size
                  item {
                    DomainSectionHeader(
                      title = "المؤشرات الحية حسب القسم",
                      subtitle = "تُعرض الأقسام المسموح بها فقط وفق صلاحيات دورك الحالي.",
                      domainPalette = domain,
                      icon = Icons.Outlined.Analytics,
                      trailingCountLabel = "$visibleMetricsCount قسم",
                    )
                  }
                  if (visibleMetricsCount == 0) {
                    item {
                      GamifiedEmptyState(
                        title = "لا توجد مؤشرات متاحة حالياً",
                        description = "لا تتوفر أقسام قابلة للعرض ضمن صلاحيات دورك الحالي.",
                        icon = Icons.Outlined.Analytics,
                        domainPalette = domain,
                      )
                    }
                  }
                  snap.schoolStructure?.let { m ->
                    item {
                      MetricSectionCard(
                        title = "هيكل المدرسة",
                        testTag = "analytics_card_school",
                        rows = listOf(
                          "الأعوام الدراسية" to "${m.academicYearsCount}",
                          "الصفوف النشطة" to "${m.activeGradeLevels}",
                          "الشعب النشطة" to "${m.activeSections}",
                          "المواد الدراسية النشطة" to "${m.activeSubjects}",
                          "إجمالي السعة الاستيعابية" to "${m.totalSectionCapacity}",
                          "شعب دون إسناد معلمين" to "${m.sectionsWithoutTeachers}",
                        ),
                      )
                    }
                  }
                  snap.teachers?.let { m ->
                    item {
                      MetricSectionCard(
                        title = "المعلمون والإسنادات",
                        testTag = "analytics_card_teachers",
                        rows = listOf(
                          "إجمالي المعلمين" to "${m.totalTeachers}",
                          "المعلمون النشطون" to "${m.activeTeachers}",
                          "المؤرشفون" to "${m.archivedTeachers}",
                          "الإسنادات التدريسية" to "${m.totalAssignments}",
                          "مجموع الحصص الأسبوعية" to "${m.totalWeeklyPeriods}",
                          "معلمون نشطون دون إسناد" to "${m.unassignedActiveTeachers}",
                        ),
                      )
                    }
                  }
                  snap.students?.let { m ->
                    item {
                      MetricSectionCard(
                        title = "الطلاب",
                        testTag = "analytics_card_students",
                        rows = listOf(
                          "إجمالي الطلاب" to "${m.totalStudents}",
                          "الطلاب النشطون" to "${m.activeStudents}",
                          "المؤرشفون" to "${m.archivedStudents}",
                          "الذكور / الإناث" to "${m.maleStudents} / ${m.femaleStudents}",
                          "متوسط الطلبة في الشعبة" to String.format(Locale.US, "%.1f", m.avgStudentsPerActiveSection),
                          "شعب متجاوزة للسعة" to "${m.overCapacitySectionsCount}",
                        ),
                      )
                    }
                  }
                  snap.attendance?.let { m ->
                    item {
                      MetricSectionCard(
                        title = "الغياب والحضور",
                        testTag = "analytics_card_attendance",
                        rows = listOf(
                          "إجمالي سجلات الحضور" to "${m.totalRecords}",
                          "حاضر / متأخر" to "${m.presentCount} / ${m.lateCount}",
                          "غائب / مجاز" to "${m.absentCount} / ${m.excusedCount}",
                          "نسبة الالتزام بالحضور" to String.format(Locale.US, "%.1f%%", m.attendanceRatePercent),
                        ),
                      )
                    }
                  }
                  snap.grades?.let { m ->
                    item {
                      MetricSectionCard(
                        title = "الإحصاء الدراسي",
                        testTag = "analytics_card_grades",
                        rows = listOf(
                          "الامتحانات النشطة" to "${m.totalExams}",
                          "مسودة / معتمد ومقفل" to "${m.draftExams} / ${m.approvedLockedExams}",
                          "إجمالي الدرجات المرصودة" to "${m.totalGradesRecorded}",
                          "متوسط النسبة المئوية" to String.format(Locale.US, "%.1f%%", m.averagePercentage),
                          "نسبة النجاح" to String.format(Locale.US, "%.1f%%", m.passRatePercent),
                        ),
                      )
                    }
                  }
                  snap.tasksEvents?.let { m ->
                    item {
                      MetricSectionCard(
                        title = "التقويم والمهام",
                        testTag = "analytics_card_tasks",
                        rows = listOf(
                          "الأحداث النشطة" to "${m.activeEvents}",
                          "إجمالي المهام" to "${m.totalTasks}",
                          "مهام مفتوحة / متأخرة" to "${m.openTasks} / ${m.overdueTasks}",
                          "مكتملة / ملغاة" to "${m.completedTasks} / ${m.cancelledTasks}",
                        ),
                      )
                    }
                  }
                  snap.financial?.let { f ->
                    val finRows = buildList {
                      add("إجمالي الإيرادات المرحلة" to IqdMoneyUtils.formatIqd(f.totalRevenueIqd))
                      add("إجمالي المصروفات المرحلة" to IqdMoneyUtils.formatIqd(f.totalExpensesIqd))
                      add("صافي الرصيد" to IqdMoneyUtils.formatIqd(f.netBalanceIqd))
                      if (snap.tuitionReportsEnabled && f.tuitionSummary != null) {
                        add("إجمالي الأقساط الصافية" to IqdMoneyUtils.formatIqd(f.totalInvoicedNetIqd))
                        add("المحصل من الأقساط" to IqdMoneyUtils.formatIqd(f.totalCollectedOnInvoicesIqd))
                        add("المتبقي غير المسدد" to IqdMoneyUtils.formatIqd(f.totalOutstandingIqd))
                      }
                    }
                    item {
                      MetricSectionCard(
                        title = if (snap.tuitionReportsEnabled) {
                          "الإدارة المالية الحصرية للمدير"
                        } else {
                          "الإدارة المالية العامة للمدير"
                        },
                        testTag = "analytics_card_finance",
                        rows = finRows,
                      )
                    }
                  }
                  snap.educationalTools?.let { m ->
                    item {
                      MetricSectionCard(
                        title = "الأدوات التعليمية",
                        testTag = "analytics_card_edu",
                        rows = listOf(
                          "خطط الدروس" to "${m.lessonPlansCount}",
                          "بنك الأسئلة" to "${m.questionsCount}",
                          "ملاحظات التقييم الصفي" to "${m.classroomNotesCount}",
                        ),
                      )
                    }
                  }
                  snap.digitalOffice?.let { m ->
                    val rows = buildList {
                      add("الوثائق المرئية" to "${m.visibleDocuments}")
                      add("مسودات / قيد المراجعة" to "${m.draftDocuments} / ${m.pendingReviewDocuments}")
                      add("معتمدة أو صادرة" to "${m.approvedOrDispatchedDocuments}")
                      add("مؤرشفة" to "${m.archivedDocuments}")
                      add("المرفقات الوصفية" to "${m.attachmentsCount}")
                      m.confidentialCount?.let { add("الوثائق السرية" to "$it") }
                    }
                    item {
                      MetricSectionCard(
                        title = "مكتب المدرسة الرقمي",
                        testTag = "analytics_card_office",
                        rows = rows,
                      )
                    }
                  }
                }
                AnalyticsTab.DATA_QUALITY -> {
                  item {
                    DomainSectionHeader(
                      title = "نتائج فحص نقص واتساق البيانات",
                      subtitle = "محدّثة مباشرة من السجلات الحالية للمدرسة.",
                      domainPalette = domain,
                      icon = Icons.Outlined.VerifiedUser,
                      trailingCountLabel = "${state.filteredIssues.size} ملاحظة",
                    )
                  }
                  item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                      FilterChip(
                        selected = state.selectedSeverity == null,
                        onClick = { viewModel.selectSeverity(null) },
                        label = { Text("الكل") },
                        modifier = Modifier.height(48.dp),
                      )
                      DataQualitySeverity.entries.forEach { sev ->
                        FilterChip(
                          selected = state.selectedSeverity == sev,
                          onClick = { viewModel.selectSeverity(if (state.selectedSeverity == sev) null else sev) },
                          label = { Text(sev.labelAr) },
                          modifier = Modifier.height(48.dp),
                        )
                      }
                    }
                  }
                  if (state.filteredIssues.isEmpty()) {
                    item {
                      GamifiedEmptyState(
                        title = if (state.selectedSeverity != null) {
                          "لا توجد ملاحظات بهذه الخطورة"
                        } else {
                          "جودة البيانات سليمة ضمن صلاحياتك"
                        },
                        description = if (state.selectedSeverity != null) {
                          "جرّب عرض جميع مستويات الخطورة لمراجعة كامل نتائج الفحص."
                        } else {
                          "لم يتم رصد أي مشاكل جودة بيانات مطابقة ضمن صلاحيات دورك الحالي."
                        },
                        icon = Icons.Outlined.VerifiedUser,
                        domainPalette = domain,
                        actionLabel = if (state.selectedSeverity != null) "عرض كل المستويات" else null,
                        onActionClick = if (state.selectedSeverity != null) {
                          { viewModel.selectSeverity(null) }
                        } else null,
                      )
                    }
                  } else {
                    items(state.filteredIssues, key = { it.id }) { issue ->
                      DataQualityIssueCard(issue)
                    }
                  }
                }
                AnalyticsTab.HIERARCHICAL -> {
                  hierarchicalAcademicAnalyticsItems(
                    snapshot = state.hierarchical,
                    mode = state.hierarchyMode,
                    selectedGradeId = state.selectedGradeId,
                    selectedSectionId = state.selectedSectionId,
                    selectedSubjectId = state.selectedSubjectId,
                    onSelectAcademicYear = viewModel::selectAcademicYear,
                    onOpenSchool = viewModel::openSchoolHierarchy,
                    onOpenTeachers = viewModel::openTeachersHierarchy,
                    onDrillGrade = viewModel::drillIntoGrade,
                    onDrillSection = viewModel::drillIntoSection,
                    onDrillSubject = viewModel::drillIntoSubject,
                    onNavigateUp = { viewModel.navigateHierarchyUp() },
                  )
                }
              }

              item { Spacer(Modifier.height(20.dp)) }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun QualityScoreHeaderCard(
  score: Int,
  issuesCount: Int,
  activeRoleLabel: String,
  todayIso: String,
  demoCount: Int,
  operationalCount: Int,
) {
  Surface(
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().testTag("analytics_score_card"),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("مؤشر جودة البيانات الحي", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        RoleBadgePill("$score / 100")
      }
      LinearProgressIndicator(
        progress = { score / 100f },
        modifier = Modifier.fillMaxWidth().height(8.dp),
      )
      Text(
        "الدور النشط: $activeRoleLabel • تاريخ الاحتساب: $todayIso • الملاحظات المرصودة: $issuesCount",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        "السجلات الأولية الجاهزة: $demoCount • السجلات التشغيلية المضافة يدوياً: $operationalCount",
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
      )
    }
  }
}

@Composable
private fun MetricSectionCard(
  title: String,
  testTag: String,
  rows: List<Pair<String, String>>,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
      rows.forEach { (label, value) ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }
}

@Composable
private fun DataQualityIssueCard(issue: DataQualityIssue) {
  val containerColor = when (issue.severity) {
    DataQualitySeverity.CRITICAL -> MaterialTheme.colorScheme.errorContainer
    DataQualitySeverity.WARNING -> MaterialTheme.colorScheme.tertiaryContainer
    DataQualitySeverity.INFO -> MaterialTheme.colorScheme.secondaryContainer
  }
  val contentColor = when (issue.severity) {
    DataQualitySeverity.CRITICAL -> MaterialTheme.colorScheme.onErrorContainer
    DataQualitySeverity.WARNING -> MaterialTheme.colorScheme.onTertiaryContainer
    DataQualitySeverity.INFO -> MaterialTheme.colorScheme.onSecondaryContainer
  }
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("dq_issue_${issue.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(issue.titleAr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        RoleBadgePill(issue.severity.labelAr, containerColor = containerColor, contentColor = contentColor)
      }
      Text(issue.detailAr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(
        "المصدر: ${issue.sourceModule.titleAr} • العدد: ${issue.count}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}
