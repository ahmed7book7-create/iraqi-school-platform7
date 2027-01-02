package com.iraqischool.platform.local.ui.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Class
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Grade
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.AttendanceRollup
import com.iraqischool.platform.local.model.GradeAcademicAnalytics
import com.iraqischool.platform.local.model.GradesRollup
import com.iraqischool.platform.local.model.HierarchicalAcademicAnalyticsSnapshot
import com.iraqischool.platform.local.model.SectionAcademicAnalytics
import com.iraqischool.platform.local.model.SubjectAcademicAnalytics
import com.iraqischool.platform.local.model.TeacherAcademicAnalytics
import com.iraqischool.platform.ui.components.DomainIconBadge
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardStatusBadge
import com.iraqischool.platform.ui.components.StatusTone
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.util.Locale

private const val NO_DATA_AR = "لا توجد بيانات كافية"
private const val NO_APPROVED_RESULTS_AR = "لا توجد نتائج معتمدة"

private fun formatPct(value: Double?, emptyLabel: String = NO_DATA_AR): String =
  if (value == null) emptyLabel else String.format(Locale.US, "%.1f%%", value)

/**
 * Reusable LazyListScope builder rendering Phase 3A Hierarchical Academic Analytics:
 * School -> Grade -> Section -> Subject (+ Teacher summary).
 *
 * Used inside both:
 * 1. `AnalyticsDataQualityScreen` (for `PRINCIPAL`, `VICE_PRINCIPAL`, and restricted `TECH_ADMIN` view)
 * 2. Scoped Teacher analytics view inside `GradeWorkspaceScreen` (strictly limited to assigned sections/subjects)
 */
@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.hierarchicalAcademicAnalyticsItems(
  snapshot: HierarchicalAcademicAnalyticsSnapshot?,
  mode: HierarchyViewMode,
  selectedGradeId: String?,
  selectedSectionId: String?,
  selectedSubjectId: String?,
  onSelectAcademicYear: ((String) -> Unit)?,
  onOpenSchool: () -> Unit,
  onOpenTeachers: () -> Unit,
  onDrillGrade: (String) -> Unit,
  onDrillSection: (sectionId: String, gradeId: String?) -> Unit,
  onDrillSubject: (String) -> Unit,
  onNavigateUp: () -> Unit,
) {
  if (snapshot == null) {
    item {
      GamifiedEmptyState(
        title = NO_DATA_AR,
        description = "لم تكتمل قراءة المؤشرات الأكاديمية الهرمية لهذا النطاق.",
        icon = Icons.Outlined.Analytics,
        domainPalette = IraqiThemeTokens.domainColors.oversightAnalytics,
      )
    }
    return
  }

  // Academic year selector chips (for Principal / Vice Principal)
  if (!snapshot.isTeacherScopedView && snapshot.availableYears.size > 1 && onSelectAcademicYear != null) {
    item {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        modifier = Modifier.testTag("hierarchical_year_selector"),
      ) {
        snapshot.availableYears.forEach { year ->
          FilterChip(
            selected = year.id == snapshot.academicYearId,
            onClick = { onSelectAcademicYear(year.id) },
            label = { Text(if (year.isCurrent) "${year.label} (الحالي)" else year.label) },
            modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget),
          )
        }
      }
    }
  }

  // Mode toggle row: School overview vs Teachers overview (when teacher metrics are allowed & present)
  if (snapshot.allowTeachers && snapshot.teacherBreakdown.isNotEmpty() && !snapshot.isTeacherScopedView) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        FilterChip(
          selected = mode != HierarchyViewMode.TEACHERS,
          onClick = onOpenSchool,
          label = { Text("المدرسة والصفوف والشعب") },
          modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget).testTag("hier_mode_school"),
        )
        FilterChip(
          selected = mode == HierarchyViewMode.TEACHERS,
          onClick = onOpenTeachers,
          label = { Text("المعلمون (${snapshot.teacherBreakdown.size})") },
          modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget).testTag("hier_mode_teachers"),
        )
      }
    }
  }

  // Breadcrumb back bar when drilled inside a sub-level
  if (mode != HierarchyViewMode.SCHOOL && mode != HierarchyViewMode.TEACHERS) {
    item {
      val selectedGrade = snapshot.gradeById(selectedGradeId)
      val selectedSection = snapshot.sectionById(selectedSectionId)
      val crumb = buildList {
        add(if (snapshot.isTeacherScopedView) "نطاقي" else "المدرسة")
        if (selectedGrade != null) add(selectedGrade.gradeLevelNameAr)
        if (selectedSection != null) add("شعبة ${selectedSection.sectionNameAr}")
        if (mode == HierarchyViewMode.SUBJECT && selectedSubjectId != null) {
          val subjName = (selectedSection?.subjects ?: selectedGrade?.subjects ?: snapshot.subjectBreakdown)
            .firstOrNull { it.subjectId == selectedSubjectId }?.subjectNameAr
          if (subjName != null) add(subjName)
        }
      }.joinToString(" ← ")

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          TextButton(
            onClick = onNavigateUp,
            modifier = Modifier.heightIn(min = AppComponentSizes.minTouchTarget).testTag("hier_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(AppComponentSizes.iconMd))
            Spacer(Modifier.size(AppSpacing.xs))
            Text("رجوع")
          }
          Text(
            text = crumb,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }

  // Restricted academic data notice (e.g., TECH_ADMIN)
  if (!snapshot.allowStudents && !snapshot.allowAttendance && !snapshot.allowGrades) {
    item {
      SecurityNoticeCard(
        icon = Icons.Outlined.Lock,
        text = "وفق صلاحيات دورك الحالي، تقتصر الإحصاءات الهرمية على الهيكل الدراسي وعدد الشعب والإسنادات دون أي بيانات طلاب أو حضور أو درجات.",
        modifier = Modifier.testTag("hier_academic_restricted"),
      )
    }
  }

  when (mode) {
    HierarchyViewMode.SCHOOL -> {
      item {
        SchoolOverviewCard(snapshot)
      }
      if (snapshot.allowAttendance && snapshot.attendance != null) {
        item {
          AttendanceRollupCard(
            title = if (snapshot.isTeacherScopedView) "ملخص حضور شعبي المسندة" else "الحضور والغياب — ${snapshot.academicYearLabel}",
            rollup = snapshot.attendance,
            testTag = "hier_school_attendance_card",
          )
        }
      }
      if (snapshot.allowGrades && snapshot.grades != null) {
        item {
          GradesRollupCard(
            title = if (snapshot.isTeacherScopedView) "ملخص درجات موادي المسندة" else "ملخص الأداء والدرجات — ${snapshot.academicYearLabel}",
            rollup = snapshot.grades,
            testTag = "hier_school_grades_card",
          )
        }
      }
      if (snapshot.gradeBreakdown.isNotEmpty()) {
        item {
          DomainSectionHeader(
            title = if (snapshot.hasComparableGrades) "مقارنة الصفوف الدراسية" else "الصفوف الدراسية",
            subtitle = if (snapshot.hasComparableGrades) {
              "تعتمد على الامتحانات المعتمدة المتاحة فقط؛ وليست متكافئة تماماً عند اختلاف المواد أو عدد الامتحانات."
            } else {
              "تظهر المقارنة عند توفر بيانات معتمدة في صفَّين أو أكثر."
            },
            domainPalette = IraqiThemeTokens.domainColors.oversightAnalytics,
            icon = Icons.Outlined.Class,
            trailingCountLabel = "${snapshot.gradeBreakdown.size} صف",
          )
        }
        items(snapshot.gradeBreakdown, key = { "hier_grade_${it.gradeLevelId}" }) { grade ->
          GradeAnalyticsCard(
            grade = grade,
            allowStudents = snapshot.allowStudents,
            allowAttendance = snapshot.allowAttendance,
            allowGrades = snapshot.allowGrades,
            onClick = { onDrillGrade(grade.gradeLevelId) },
          )
        }
      }
      if (snapshot.allowGrades && snapshot.subjectBreakdown.isNotEmpty()) {
        item {
          DomainSectionHeader(
            title = if (snapshot.isTeacherScopedView) "إحصاءات موادي المسندة" else "إحصاءات المواد الدراسية",
            subtitle = "تُحتسب من الامتحانات المعتمدة والمقفلة فقط؛ وجود درجة واحدة لا يعني اكتمال جميع امتحانات المادة.",
            domainPalette = IraqiThemeTokens.domainColors.oversightAnalytics,
            icon = Icons.Outlined.MenuBook,
            trailingCountLabel = "${snapshot.subjectBreakdown.size} مادة",
          )
        }
        items(snapshot.subjectBreakdown, key = { "hier_subj_${it.subjectId}" }) { subj ->
          SubjectAnalyticsCard(
            subject = subj,
            onClick = { onDrillSubject(subj.subjectId) },
          )
        }
      }
    }

    HierarchyViewMode.GRADE -> {
      val grade = snapshot.gradeById(selectedGradeId)
      if (grade == null) {
        item {
          GamifiedEmptyState(
            title = NO_DATA_AR,
            description = "الصف المحدد غير متاح ضمن العام الدراسي أو نطاق صلاحياتك.",
            icon = Icons.Outlined.Class,
            domainPalette = IraqiThemeTokens.domainColors.oversightAnalytics,
          )
        }
      } else {
        item {
          GradeSummaryHeaderCard(grade, snapshot.academicYearLabel, snapshot.allowStudents)
        }
        if (snapshot.allowAttendance) {
          item {
            AttendanceRollupCard(
              title = "حضور وغياب ${grade.gradeLevelNameAr}",
              rollup = grade.attendance,
              testTag = "hier_grade_attendance_card",
            )
          }
        }
        if (snapshot.allowGrades) {
          item {
            GradesRollupCard(
              title = "الأداء الأكاديمي — ${grade.gradeLevelNameAr}",
              rollup = grade.grades,
              testTag = "hier_grade_grades_card",
            )
          }
        }
        item {
          DomainSectionHeader(
            title = if (grade.hasComparableSections) "مقارنة شعب الصف" else "شعب الصف",
            subtitle = if (grade.hasComparableSections) {
              "تعتمد على الامتحانات المعتمدة المتاحة فقط؛ وليست متكافئة تماماً عند اختلاف عدد الامتحانات أو المواد."
            } else {
              "تظهر المقارنة عند توفر بيانات معتمدة في شعبتَين أو أكثر."
            },
            domainPalette = IraqiThemeTokens.domainColors.oversightAnalytics,
            icon = Icons.Outlined.Groups,
            trailingCountLabel = "${grade.sections.size} شعبة",
          )
        }
        if (grade.sections.isEmpty()) {
          item {
            GamifiedEmptyState(
              title = "لا توجد شعب نشطة لهذا الصف",
              description = "لا توجد شعب مسجلة في العام الدراسي المحدد.",
              icon = Icons.Outlined.Groups,
              domainPalette = IraqiThemeTokens.domainColors.oversightAnalytics,
            )
          }
        } else {
          items(grade.sections, key = { "hier_sec_${it.sectionId}" }) { sec ->
            SectionAnalyticsCard(
              section = sec,
              allowStudents = snapshot.allowStudents,
              allowAttendance = snapshot.allowAttendance,
              allowGrades = snapshot.allowGrades,
              onClick = { onDrillSection(sec.sectionId, grade.gradeLevelId) },
            )
          }
        }
      }
    }

    HierarchyViewMode.SECTION -> {
      val section = snapshot.sectionById(selectedSectionId)
      if (section == null) {
        item {
          SecurityNoticeCard(
            icon = Icons.Outlined.Lock,
            text = "الشعبة المحددة غير متاحة أو غير مسندة ضمن نطاق صلاحياتك.",
            modifier = Modifier.testTag("hier_section_unavailable"),
          )
        }
      } else {
        item {
          SectionSummaryHeaderCard(section, snapshot.academicYearLabel, snapshot.allowStudents)
        }
        if (snapshot.allowAttendance) {
          item {
            AttendanceRollupCard(
              title = "ملخص حضور شعبة ${section.sectionNameAr}",
              rollup = section.attendance,
              testTag = "hier_section_attendance_card",
            )
          }
        }
        if (snapshot.allowGrades) {
          item {
            GradesRollupCard(
              title = "نتائج الدرجات — شعبة ${section.sectionNameAr}",
              rollup = section.grades,
              testTag = "hier_section_grades_card",
            )
          }
          item {
            DomainSectionHeader(
              title = "مواد الشعبة",
              subtitle = "تُعرض المواد التي لديها اختبارات فعلية في العام الدراسي المحدد.",
              domainPalette = IraqiThemeTokens.domainColors.oversightAnalytics,
              icon = Icons.Outlined.MenuBook,
              trailingCountLabel = "${section.subjects.size} مادة",
            )
          }
          if (section.subjects.isEmpty()) {
            item {
              GamifiedEmptyState(
                title = NO_DATA_AR,
                description = "لا توجد اختبارات أو درجات مسجلة لمواد هذه الشعبة في العام المحدد.",
                icon = Icons.Outlined.MenuBook,
                domainPalette = IraqiThemeTokens.domainColors.oversightAnalytics,
              )
            }
          } else {
            items(section.subjects, key = { "hier_sec_subj_${it.subjectId}" }) { subj ->
              SubjectAnalyticsCard(
                subject = subj,
                onClick = { onDrillSubject(subj.subjectId) },
              )
            }
          }
        }
      }
    }

    HierarchyViewMode.SUBJECT -> {
      val section = snapshot.sectionById(selectedSectionId)
      val grade = snapshot.gradeById(selectedGradeId)
      val subj = (section?.subjects ?: grade?.subjects ?: snapshot.subjectBreakdown)
        .firstOrNull { it.subjectId == selectedSubjectId }
      if (subj == null) {
        item {
          GamifiedEmptyState(
            title = NO_DATA_AR,
            description = "لا تتوفر اختبارات أو درجات مسجلة لهذه المادة في النطاق الحالي.",
            icon = Icons.Outlined.MenuBook,
            domainPalette = IraqiThemeTokens.domainColors.oversightAnalytics,
          )
        }
      } else {
        item {
          SubjectDetailHeaderCard(subj, snapshot.academicYearLabel)
        }
        item {
          GradesRollupCard(
            title = "تحليل درجات مادة ${subj.subjectNameAr}",
            rollup = subj.grades,
            testTag = "hier_subject_detail_card",
          )
        }
        item {
          DistributionCard(subj.grades)
        }
      }
    }

    HierarchyViewMode.TEACHERS -> {
      item {
        DomainSectionHeader(
          title = if (snapshot.isTeacherScopedView) "ملخص أدائي ضمن إسناداتي" else "إحصاءات المعلمين",
          subtitle = "تُحتسب كل درجة مرة واحدة فقط لكل (امتحان + طالب) ضمن إسنادات العام الدراسي ${snapshot.academicYearLabel}.",
          domainPalette = IraqiThemeTokens.domainColors.oversightAnalytics,
          icon = Icons.Outlined.Person,
          trailingCountLabel = "${snapshot.teacherBreakdown.size} معلم",
        )
      }
      if (snapshot.teacherBreakdown.isEmpty()) {
        item {
          GamifiedEmptyState(
            title = NO_DATA_AR,
            description = "لا توجد إسنادات تدريسية مسجلة للمعلمين في العام الدراسي المحدد.",
            icon = Icons.Outlined.Person,
            domainPalette = IraqiThemeTokens.domainColors.oversightAnalytics,
          )
        }
      } else {
        items(snapshot.teacherBreakdown, key = { "hier_teacher_${it.teacherId}" }) { t ->
          TeacherAnalyticsCard(
            teacher = t,
            allowAttendance = snapshot.allowAttendance,
            allowGrades = snapshot.allowGrades,
          )
        }
      }
    }
  }
}

@Composable
private fun SchoolOverviewCard(snapshot: HierarchicalAcademicAnalyticsSnapshot) {
  val domain = IraqiThemeTokens.domainColors.oversightAnalytics
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("hier_school_overview_card"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.lg),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
      ) {
        DomainIconBadge(icon = Icons.Outlined.School, domainPalette = domain)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = if (snapshot.isTeacherScopedView) "ملخص نطاقي الأكاديمي" else "ملخص المدرسة الأكاديمي",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "العام الدراسي: ${snapshot.academicYearLabel}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        MiniKpiBox(label = "الصفوف", value = "${snapshot.activeGradesCount}", modifier = Modifier.weight(1f))
        MiniKpiBox(label = "الشعب", value = "${snapshot.activeSectionsCount}", modifier = Modifier.weight(1f))
        if (snapshot.allowStudents) {
          MiniKpiBox(label = "الطلاب النشطون", value = "${snapshot.activeStudentsCount}", modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun GradeSummaryHeaderCard(grade: GradeAcademicAnalytics, yearLabel: String, allowStudents: Boolean) {
  val domain = IraqiThemeTokens.domainColors.oversightAnalytics
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("hier_grade_header"),
  ) {
    Column(Modifier.padding(AppSpacing.lg), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
        DomainIconBadge(icon = Icons.Outlined.Class, domainPalette = domain)
        Column(Modifier.weight(1f)) {
          Text(grade.gradeLevelNameAr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Text("العام الدراسي: $yearLabel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        MiniKpiBox(label = "الشعب", value = "${grade.activeSectionsCount}", modifier = Modifier.weight(1f))
        if (allowStudents) {
          MiniKpiBox(label = "الطلاب النشطون", value = "${grade.activeStudentsCount}", modifier = Modifier.weight(1f))
        }
        MiniKpiBox(label = "المواد المقيّمة", value = "${grade.subjects.size}", modifier = Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun SectionSummaryHeaderCard(section: SectionAcademicAnalytics, yearLabel: String, allowStudents: Boolean) {
  val domain = IraqiThemeTokens.domainColors.oversightAnalytics
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("hier_section_header"),
  ) {
    Column(Modifier.padding(AppSpacing.lg), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
        DomainIconBadge(icon = Icons.Outlined.Groups, domainPalette = domain)
        Column(Modifier.weight(1f)) {
          Text("${section.gradeLevelNameAr} — شعبة ${section.sectionNameAr}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          val meta = buildList {
            add(yearLabel)
            if (section.roomLabel.isNotBlank()) add("القاعة: ${section.roomLabel}")
          }.joinToString(" • ")
          Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        if (allowStudents) {
          MiniKpiBox(label = "الطلاب", value = "${section.activeStudentsCount}/${section.capacity}", modifier = Modifier.weight(1f))
        }
        MiniKpiBox(label = "الاختبارات", value = "${section.grades.activeExamsCount}", modifier = Modifier.weight(1f))
        MiniKpiBox(label = "المواد", value = "${section.subjects.size}", modifier = Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun SubjectDetailHeaderCard(subject: SubjectAcademicAnalytics, yearLabel: String) {
  val domain = IraqiThemeTokens.domainColors.oversightAnalytics
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("hier_subject_header"),
  ) {
    Column(Modifier.padding(AppSpacing.lg), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
        DomainIconBadge(icon = Icons.Outlined.MenuBook, domainPalette = domain)
        Column(Modifier.weight(1f)) {
          Text("${subject.subjectNameAr} (${subject.subjectCode})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Text("العام الدراسي: $yearLabel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        MiniKpiBox(label = "درجة واحدة على الأقل", value = "${subject.grades.studentsWithGradesCount}", modifier = Modifier.weight(1f))
        MiniKpiBox(label = "بدون درجة (متاح)", value = "${subject.grades.studentsWithoutGradesCount}", modifier = Modifier.weight(1f))
        MiniKpiBox(label = "تغطية الرصد", value = formatPct(subject.completionRatePercent, NO_APPROVED_RESULTS_AR), modifier = Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun AttendanceRollupCard(title: String, rollup: AttendanceRollup, testTag: String) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(Modifier.padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Icon(Icons.Outlined.FactCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(AppComponentSizes.iconMd))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        StandardStatusBadge(
          label = formatPct(rollup.attendanceRatePercent),
          tone = when {
            rollup.attendanceRatePercent == null -> StatusTone.NEUTRAL
            rollup.attendanceRatePercent >= 85.0 -> StatusTone.SUCCESS
            rollup.attendanceRatePercent >= 70.0 -> StatusTone.WARNING
            else -> StatusTone.ERROR
          },
        )
      }
      if (rollup.hasData) {
        rollup.attendanceRatePercent?.let { rate ->
          LinearProgressIndicator(
            progress = { (rate / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp),
          )
        }
        MetricLine("حاضر / متأخر", "${rollup.presentCount} / ${rollup.lateCount}")
        MetricLine("غائب / إجازة", "${rollup.absentCount} / ${rollup.excusedCount}")
        MetricLine("نسبة الغياب", formatPct(rollup.absenceRatePercent))
      } else {
        Text(NO_DATA_AR, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      if (rollup.unknownStatusCount > 0) {
        MetricLine("سجلات حالة غير معروفة (مستبعدة)", "${rollup.unknownStatusCount}")
      }
      Text(
        text = rollup.denominatorLabelAr,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun GradesRollupCard(title: String, rollup: GradesRollup, testTag: String) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(Modifier.padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Icon(Icons.Outlined.Grade, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(AppComponentSizes.iconMd))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        StandardStatusBadge(
          label = formatPct(rollup.averagePercentage, NO_APPROVED_RESULTS_AR),
          tone = when {
            rollup.averagePercentage == null -> StatusTone.NEUTRAL
            rollup.averagePercentage >= 75.0 -> StatusTone.SUCCESS
            rollup.averagePercentage >= 50.0 -> StatusTone.WARNING
            else -> StatusTone.ERROR
          },
        )
      }
      MetricLine("الامتحانات (معتمد / مراجعة / مسودة)", "${rollup.approvedLockedExamsCount} / ${rollup.underReviewExamsCount} / ${rollup.draftExamsCount}")
      if (rollup.hasData) {
        rollup.passRatePercent?.let { pass ->
          LinearProgressIndicator(
            progress = { (pass / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp),
          )
        }
        MetricLine("متوسط نسب الدرجات المعتمدة (غير موزون)", formatPct(rollup.averagePercentage, NO_APPROVED_RESULTS_AR))
        MetricLine("نسبة النجاح (للمرصود المعتمد فقط)", formatPct(rollup.passRatePercent, NO_APPROVED_RESULTS_AR))
        MetricLine("ناجح / دون درجة النجاح", "${rollup.passedGradesCount} / ${rollup.failedGradesCount}")
        MetricLine("لديهم درجة معتمدة واحدة على الأقل", "${rollup.studentsWithGradesCount}")
        MetricLine("بدون درجة (ضمن امتحانات معتمدة متاحة)", "${rollup.studentsWithoutGradesCount}")
        if (rollup.expectedGradeEntriesCount > 0) {
          MetricLine("مكتمل رصد جميع الامتحانات المعتمدة", "${rollup.fullyGradedStudentsCount}")
          MetricLine("تغطية رصد الدرجات المتوقعة", formatPct(rollup.gradeEntryCoveragePercent, NO_APPROVED_RESULTS_AR))
        }
      } else {
        Text(NO_APPROVED_RESULTS_AR, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      if (rollup.studentsWithoutAvailableExamsCount > 0) {
        MetricLine("طلاب في شعب بلا امتحان معتمد متاح", "${rollup.studentsWithoutAvailableExamsCount}")
      }
      if (rollup.excludedOutOfPoolGradesCount > 0) {
        MetricLine("درجات مستبعدة (طلاب خارج الوعاء النشط)", "${rollup.excludedOutOfPoolGradesCount}")
      }
      if (rollup.excludedInvalidGradesCount > 0) {
        MetricLine("سجلات غير صالحة مستبعدة", "${rollup.excludedInvalidGradesCount}")
      }
      Text(
        text = rollup.denominatorLabelAr,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun DistributionCard(rollup: GradesRollup) {
  val d = rollup.distribution
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("hier_subject_distribution"),
  ) {
    Column(Modifier.padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
      Text("توزيع الدرجات المعتمدة المرصودة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
      if (d.total == 0) {
        Text(NO_APPROVED_RESULTS_AR, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      } else {
        MetricLine("امتياز (90–100%)", "${d.excellent}")
        MetricLine("جيد جداً (80–89%)", "${d.veryGood}")
        MetricLine("جيد (70–79%)", "${d.good}")
        MetricLine("متوسط (60–69%)", "${d.fair}")
        MetricLine("مقبول (50–59%)", "${d.acceptable}")
        MetricLine("راسب (أقل من 50%)", "${d.failed}")
        if (rollup.hasCustomPassingThreshold) {
          Text(
            text = "ملاحظة: شرائح التقدير قياسية مئوية مطابقة لـ GradeCalculator، بينما تُحسب نسبة النجاح وفق درجة النجاح المحددة لكل امتحان.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun GradeAnalyticsCard(
  grade: GradeAcademicAnalytics,
  allowStudents: Boolean,
  allowAttendance: Boolean,
  allowGrades: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 72.dp)
      .clickable(role = Role.Button, onClick = onClick)
      .testTag("hier_grade_card_${grade.gradeLevelId}"),
  ) {
    Column(Modifier.padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Column(Modifier.weight(1f)) {
          Text(grade.gradeLevelNameAr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          val info = buildList {
            add("${grade.activeSectionsCount} شعبة")
            if (allowStudents) add("${grade.activeStudentsCount} طالب")
          }.joinToString(" • ")
          Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      if (allowAttendance) {
        MetricLine("نسبة الحضور", formatPct(grade.attendance.attendanceRatePercent))
      }
      if (allowGrades) {
        MetricLine("متوسط النسب المعتمدة (غير موزون)", formatPct(grade.grades.averagePercentage, NO_APPROVED_RESULTS_AR))
        grade.grades.averagePercentage?.let { avg ->
          LinearProgressIndicator(
            progress = { (avg / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun SectionAnalyticsCard(
  section: SectionAcademicAnalytics,
  allowStudents: Boolean,
  allowAttendance: Boolean,
  allowGrades: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 72.dp)
      .clickable(role = Role.Button, onClick = onClick)
      .testTag("hier_section_card_${section.sectionId}"),
  ) {
    Column(Modifier.padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Column(Modifier.weight(1f)) {
          Text("شعبة ${section.sectionNameAr}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          if (allowStudents) {
            Text("${section.activeStudentsCount}/${section.capacity} طالب", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      if (allowAttendance) {
        MetricLine("نسبة الحضور", formatPct(section.attendance.attendanceRatePercent))
      }
      if (allowGrades) {
        MetricLine("متوسط النسب المعتمدة (غير موزون)", formatPct(section.grades.averagePercentage, NO_APPROVED_RESULTS_AR))
        section.grades.averagePercentage?.let { avg ->
          LinearProgressIndicator(
            progress = { (avg / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun SubjectAnalyticsCard(subject: SubjectAcademicAnalytics, onClick: () -> Unit) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 68.dp)
      .clickable(role = Role.Button, onClick = onClick)
      .testTag("hier_subject_card_${subject.subjectId}"),
  ) {
    Column(Modifier.padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Column(Modifier.weight(1f)) {
          Text(subject.subjectNameAr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          Text(
            text = "درجة واحدة على الأقل: ${subject.grades.studentsWithGradesCount} • بدون درجة (متاح): ${subject.grades.studentsWithoutGradesCount}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        StandardStatusBadge(
          label = formatPct(subject.grades.averagePercentage, NO_APPROVED_RESULTS_AR),
          tone = if (subject.grades.averagePercentage == null) StatusTone.NEUTRAL else StatusTone.INFO,
        )
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      subject.completionRatePercent?.let { comp ->
        MetricLine("تغطية رصد الدرجات المتوقعة", formatPct(comp))
      }
    }
  }
}

@Composable
private fun TeacherAnalyticsCard(
  teacher: TeacherAcademicAnalytics,
  allowAttendance: Boolean,
  allowGrades: Boolean,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("hier_teacher_card_${teacher.teacherId}"),
  ) {
    Column(Modifier.padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Text(teacher.teacherName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        StandardStatusBadge(label = teacher.employmentStatusLabelAr, tone = StatusTone.INFO)
      }
      MetricLine("الشعب / المواد / الحصص الأسبوعية", "${teacher.assignedSectionsCount} / ${teacher.assignedSubjectsCount} / ${teacher.weeklyPeriodsTotal}")
      if (teacher.assignedSubjectNames.isNotEmpty()) {
        Text(
          text = "المواد: ${teacher.assignedSubjectNames.joinToString("، ")}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (allowAttendance && teacher.attendance != null) {
        MetricLine("حضور الشعب المسندة", formatPct(teacher.attendance.attendanceRatePercent))
      }
      if (allowGrades && teacher.grades != null) {
        MetricLine("متوسط النسب المعتمدة (غير موزون)", formatPct(teacher.grades.averagePercentage, NO_APPROVED_RESULTS_AR))
        MetricLine("نسبة النجاح (للمرصود المعتمد فقط)", formatPct(teacher.grades.passRatePercent, NO_APPROVED_RESULTS_AR))
      }
    }
  }
}

@Composable
private fun MiniKpiBox(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.small,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
private fun MetricLine(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
    Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
  }
}
