package com.iraqischool.platform.local.ui.workspace

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Class
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.ui.school.SectionFormDialog
import com.iraqischool.platform.ui.arabicLabel
import com.iraqischool.platform.ui.components.DomainIconBadge
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.components.StandardStatusBadge
import com.iraqischool.platform.ui.components.StatusTone
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

/**
 * Central Grade & Section Workspace (Phase 2).
 *
 * Hierarchy: School -> Grades -> Sections -> [SectionWorkspaceScreen].
 * - Displays actual database grades ordered canonically without assuming only 6 grades exist.
 * - Tapping a grade opens its sections list cleanly on phone screens.
 * - Principal can add a new section directly inside the selected grade using the existing
 *   [SectionFormDialog] and repository uniqueness guard.
 * - Teachers only see grades/sections assigned to them via fail-closed [TeacherScopeResolver].
 */
@Composable
fun GradeWorkspaceScreen(
  state: GradeWorkspaceUiState,
  selectedGradeId: String?,
  onSelectGrade: (String?) -> Unit,
  onOpenSection: (String) -> Unit,
  onBackToSchoolAdmin: () -> Unit,
  onCreateSection: (
    academicYearId: String,
    gradeLevelId: String,
    nameAr: String,
    capacity: Int,
    roomLabel: String,
    onSuccess: () -> Unit,
    onFailure: (String) -> Unit,
  ) -> Unit,
  onDismissBanner: () -> Unit,
  onOpenHierarchicalAnalytics: (() -> Unit)? = null,
) {
  val selectedGrade = remember(state.grades, selectedGradeId) {
    state.gradeById(selectedGradeId)
  }
  val handleBack: () -> Unit = {
    if (selectedGradeId != null) {
      onSelectGrade(null)
    } else {
      onBackToSchoolAdmin()
    }
  }
  BackHandler(onBack = handleBack)

  var showAddSectionDialog by remember { mutableStateOf(false) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }
  val domain = IraqiThemeTokens.domainColors.academicSchool

  if (showAddSectionDialog && selectedGrade != null && state.canCreateSection) {
    val activeYears = state.academicYears.filter { !it.isArchived }
    val activeGrades = state.grades.filter { !it.isArchived }
    SectionFormDialog(
      existing = null,
      years = activeYears,
      grades = activeGrades,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      preselectedGradeId = selectedGrade.id,
      preselectedYearId = state.currentYear?.id,
      onDismiss = {
        if (!state.isSaving) {
          showAddSectionDialog = false
          dialogErrorAr = null
        }
      },
      onSave = { yearId, gradeId, nameAr, capacity, roomLabel ->
        dialogErrorAr = null
        onCreateSection(
          yearId,
          gradeId,
          nameAr,
          capacity,
          roomLabel,
          {
            showAddSectionDialog = false
            dialogErrorAr = null
          },
          { err -> dialogErrorAr = err },
        )
      },
    )
  }

  val topBarTitle = selectedGrade?.nameAr ?: "الصفوف والشعب"

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = {
      PlatformTopBar(
        title = topBarTitle,
        onBackClick = handleBack,
      )
    },
    floatingActionButton = {
      if (state.canCreateSection && selectedGrade != null && state.currentYear != null && !state.isLoading) {
        FloatingActionButton(
          onClick = {
            dialogErrorAr = null
            showAddSectionDialog = true
          },
          containerColor = domain.text,
          contentColor = domain.onFilled,
          modifier = Modifier.testTag("workspace_add_section_fab"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = "إضافة شعبة جديدة في ${selectedGrade.nameAr}",
          )
        }
      }
    },
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 680.dp),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = AppSpacing.screenHorizontal, vertical = AppSpacing.sm),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
          FeedbackBannerCard(banner = state.banner, onDismiss = onDismissBanner)
        }

        when {
          state.isLoading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              StandardLoadingState(message = "جارٍ تحميل الصفوف والشعب…")
            }
          }

          state.deniedMessageAr != null -> {
            Column(
              modifier = Modifier
                .fillMaxSize()
                .padding(AppSpacing.xl),
              verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
              SecurityNoticeCard(
                icon = Icons.Outlined.Lock,
                text = state.deniedMessageAr,
                modifier = Modifier.testTag("grade_workspace_denied"),
              )
              OutlinedButton(
                onClick = onBackToSchoolAdmin,
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = AppComponentSizes.minTouchTarget)
                  .testTag("grade_workspace_denied_back"),
              ) {
                Text("العودة إلى إدارة المدرسة")
              }
            }
          }

          selectedGrade != null -> {
            val gradeSections = state.sectionsForGrade(selectedGrade.id)
            GradeSectionsContent(
              grade = selectedGrade,
              academicYearLabel = state.currentYear?.label,
              sections = gradeSections,
              canCreateSection = state.canCreateSection && state.currentYear != null,
              isTeacherRole = state.isTeacherRole,
              onAddSectionClick = {
                dialogErrorAr = null
                showAddSectionDialog = true
              },
              onOpenSection = onOpenSection,
            )
          }

          selectedGradeId != null && selectedGrade == null -> {
            Column(
              modifier = Modifier
                .fillMaxSize()
                .padding(AppSpacing.xl),
              verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
              SecurityNoticeCard(
                icon = Icons.Outlined.Lock,
                text = if (state.isTeacherRole) {
                  "مرفوض: هذا الصف غير ضمن الشعب المسندة إليك في العام الدراسي الحالي."
                } else {
                  "لم يتم العثور على الصف المطلوب أو أنه مؤرشف."
                },
                modifier = Modifier.testTag("grade_workspace_not_found"),
              )
              OutlinedButton(
                onClick = { onSelectGrade(null) },
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = AppComponentSizes.minTouchTarget),
              ) {
                Text("العودة إلى قائمة الصفوف")
              }
            }
          }

          else -> {
            GradesListContent(
              schoolName = state.schoolName,
              academicYearLabel = state.currentYear?.label,
              grades = state.grades,
              isTeacherRole = state.isTeacherRole,
              teacherScopedAnalytics = state.teacherScopedAnalytics,
              onOpenHierarchicalAnalytics = onOpenHierarchicalAnalytics,
              onSelectGrade = { onSelectGrade(it.id) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun GradesListContent(
  schoolName: String,
  academicYearLabel: String?,
  grades: List<GradeLevelModel>,
  isTeacherRole: Boolean,
  teacherScopedAnalytics: com.iraqischool.platform.local.model.HierarchicalAcademicAnalyticsSnapshot?,
  onOpenHierarchicalAnalytics: (() -> Unit)?,
  onSelectGrade: (GradeLevelModel) -> Unit,
) {
  val domain = IraqiThemeTokens.domainColors.academicSchool
  val totalSections = grades.sumOf { it.activeSectionCount }
  val totalStudents = grades.sumOf { it.activeStudentCount }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("grade_workspace_list"),
    contentPadding = PaddingValues(
      start = AppSpacing.screenHorizontal,
      end = AppSpacing.screenHorizontal,
      top = AppSpacing.sm,
      bottom = 96.dp,
    ),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
  ) {
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(AppSpacing.lg),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
          ) {
            DomainIconBadge(
              icon = Icons.Outlined.School,
              domainPalette = domain,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = if (schoolName.isNotBlank()) schoolName else "الهيكل الدراسي",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = buildString {
                  append(if (isTeacherRole) "الصفوف والشعب المسندة إليك" else "اختر صفاً لعرض شعبه وطلابه")
                  if (!academicYearLabel.isNullOrBlank()) {
                    append(" • ")
                    append(academicYearLabel)
                  }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
          ) {
            WorkspaceSummaryPill(
              label = "${grades.size} صف",
              modifier = Modifier.weight(1f),
            )
            WorkspaceSummaryPill(
              label = "$totalSections شعبة",
              modifier = Modifier.weight(1f),
            )
            WorkspaceSummaryPill(
              label = "$totalStudents طالب",
              modifier = Modifier.weight(1f),
            )
          }
          if (onOpenHierarchicalAnalytics != null) {
            OutlinedButton(
              onClick = onOpenHierarchicalAnalytics,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppComponentSizes.minTouchTarget)
                .testTag("workspace_open_hierarchical_analytics"),
            ) {
              Text("عرض التحليلات الأكاديمية الهرمية")
            }
          }
        }
      }
    }

    if (isTeacherRole && teacherScopedAnalytics != null) {
      item {
        val attLabel = teacherScopedAnalytics.attendance?.attendanceRatePercent?.let {
          String.format(java.util.Locale.US, "%.1f%%", it)
        } ?: "لا توجد بيانات كافية"
        val grdLabel = teacherScopedAnalytics.grades?.averagePercentage?.let {
          String.format(java.util.Locale.US, "%.1f%%", it)
        } ?: "لا توجد نتائج معتمدة"
        val ungraded = teacherScopedAnalytics.grades?.studentsWithoutGradesCount ?: 0
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth().testTag("teacher_scoped_analytics_summary"),
        ) {
          Column(
            modifier = Modifier.padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          ) {
            Text(
              text = "إحصاءات شعبي وموادي المسندة فقط",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "نسبة الحضور: $attLabel • متوسط النسب المعتمدة (غير موزون): $grdLabel",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "طلاب بلا درجة (ضمن امتحانات معتمدة متاحة): $ungraded (لا يُعدّ غير المُقيّم راسباً)",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    item {
      DomainSectionHeader(
        title = if (isTeacherRole) "صفوفك المسندة" else "الصفوف الدراسية",
        domainPalette = domain,
        icon = Icons.Outlined.Class,
        trailingCountLabel = "${grades.size} صف",
      )
    }

    if (grades.isEmpty()) {
      item {
        GamifiedEmptyState(
          title = if (isTeacherRole) "لا توجد شعب مسندة إليك حالياً" else "لا توجد صفوف دراسية نشطة",
          description = if (isTeacherRole) {
            "تواصل مع إدارة المدرسة لإسناد شعب ومواد لك في العام الدراسي الحالي."
          } else {
            "أضف الصفوف الدراسية من تبويب الصفوف في إدارة المدرسة."
          },
          icon = Icons.Outlined.Class,
          domainPalette = domain,
        )
      }
    } else {
      items(grades, key = { it.id }) { grade ->
        val stageLabel = SchoolStageType.fromWireValue(grade.stageType)?.arabicLabel() ?: grade.stageType
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(role = Role.Button) { onSelectGrade(grade) }
            .testTag("grade_card_${grade.id}")
            .semantics {
              contentDescription = "فتح ${grade.nameAr}، ${grade.activeSectionCount} شعبة، ${grade.activeStudentCount} طالب"
            },
        ) {
          Row(
            modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
          ) {
            DomainIconBadge(
              icon = Icons.Outlined.Class,
              domainPalette = domain,
              badgeSize = AppComponentSizes.iconBadgeSm,
              iconSize = AppComponentSizes.iconMd,
            )
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
              Text(
                text = grade.nameAr,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                StandardStatusBadge(
                  label = stageLabel,
                  tone = StatusTone.INFO,
                )
                Text(
                  text = "${grade.activeSectionCount} شعبة • ${grade.activeStudentCount} طالب",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    item { Spacer(Modifier.height(AppSpacing.md)) }
  }
}

@Composable
private fun GradeSectionsContent(
  grade: GradeLevelModel,
  academicYearLabel: String?,
  sections: List<WorkspaceSectionSummary>,
  canCreateSection: Boolean,
  isTeacherRole: Boolean,
  onAddSectionClick: () -> Unit,
  onOpenSection: (String) -> Unit,
) {
  val domain = IraqiThemeTokens.domainColors.academicSchool
  val stageLabel = SchoolStageType.fromWireValue(grade.stageType)?.arabicLabel() ?: grade.stageType
  val totalStudents = sections.sumOf { it.section.activeStudentCount }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("grade_sections_list"),
    contentPadding = PaddingValues(
      start = AppSpacing.screenHorizontal,
      end = AppSpacing.screenHorizontal,
      top = AppSpacing.sm,
      bottom = 96.dp,
    ),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
  ) {
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(AppSpacing.lg),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
          ) {
            DomainIconBadge(icon = Icons.Outlined.MeetingRoom, domainPalette = domain)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = grade.nameAr,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = buildString {
                  append("المرحلة: $stageLabel")
                  if (!academicYearLabel.isNullOrBlank()) {
                    append(" • ")
                    append(academicYearLabel)
                  }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
          ) {
            WorkspaceSummaryPill(
              label = "${sections.size} شعبة",
              modifier = Modifier.weight(1f),
            )
            WorkspaceSummaryPill(
              label = "$totalStudents طالب",
              modifier = Modifier.weight(1f),
            )
          }
          if (canCreateSection) {
            Button(
              onClick = onAddSectionClick,
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppComponentSizes.minTouchTarget)
                .testTag("workspace_add_section_button"),
            ) {
              Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(AppComponentSizes.iconMd))
              Spacer(Modifier.size(AppSpacing.sm))
              Text("إضافة شعبة في ${grade.nameAr}")
            }
          }
        }
      }
    }

    item {
      DomainSectionHeader(
        title = if (isTeacherRole) "الشعب المسندة في هذا الصف" else "شعب الصف",
        domainPalette = domain,
        icon = Icons.Outlined.MeetingRoom,
        trailingCountLabel = "${sections.size} شعبة",
      )
    }

    if (sections.isEmpty()) {
      item {
        GamifiedEmptyState(
          title = "لا توجد شعب في هذا الصف حالياً",
          description = if (canCreateSection) {
            "اضغط على زر «إضافة شعبة» لإنشاء أول شعبة لهذا الصف في العام الدراسي الحالي."
          } else {
            "لا توجد شعب متاحة للعرض ضمن هذا الصف حالياً."
          },
          icon = Icons.Outlined.MeetingRoom,
          domainPalette = domain,
          actionLabel = if (canCreateSection) "إضافة شعبة" else null,
          onActionClick = if (canCreateSection) onAddSectionClick else null,
        )
      }
    } else {
      items(sections, key = { it.section.id }) { summary ->
        val sec = summary.section
        val isFull = sec.capacity > 0 && sec.activeStudentCount >= sec.capacity
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLowest,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(role = Role.Button) { onOpenSection(sec.id) }
            .testTag("section_card_${sec.id}")
            .semantics {
              contentDescription = "فتح شعبة ${sec.nameAr}، ${sec.activeStudentCount} من ${sec.capacity} طالب"
            },
        ) {
          Row(
            modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
          ) {
            DomainIconBadge(
              icon = Icons.Outlined.Groups,
              domainPalette = domain,
              badgeSize = AppComponentSizes.iconBadgeSm,
              iconSize = AppComponentSizes.iconMd,
            )
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
              ) {
                Text(
                  text = "شعبة ${sec.nameAr}",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                )
                StandardStatusBadge(
                  label = "${sec.activeStudentCount}/${sec.capacity}",
                  tone = if (isFull) StatusTone.WARNING else StatusTone.SUCCESS,
                )
              }
              val detailParts = buildList {
                if (sec.roomLabel.isNotBlank()) add("القاعة: ${sec.roomLabel}")
                add("${sec.academicYearLabel}")
              }
              Text(
                text = detailParts.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (isTeacherRole && summary.assignedSubjects.isNotEmpty()) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.MenuBook,
                    contentDescription = null,
                    tint = domain.text,
                    modifier = Modifier.size(AppComponentSizes.iconSm),
                  )
                  Text(
                    text = "المواد المسندة: ${summary.assignedSubjects.joinToString("، ") { it.nameAr }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = domain.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    item { Spacer(Modifier.height(AppSpacing.md)) }
  }
}

@Composable
internal fun WorkspaceSummaryPill(
  label: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.small,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
