package com.iraqischool.platform.local.ui.students

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeLogEntry
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileBasicIdentity
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileSensitiveContact
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileSubjectEntry
import com.iraqischool.platform.local.model.academicprofile.DerivedAnalyticalIndicators
import com.iraqischool.platform.local.model.academicprofile.OfficialApprovedMetrics
import com.iraqischool.platform.local.model.academicprofile.StudentEnrollmentRecord
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun IdentityAndPlacementCard(
  identity: AcademicProfileBasicIdentity,
  sensitiveContact: AcademicProfileSensitiveContact?,
  isHistoricalYear: Boolean,
) {
  val domain = IraqiThemeTokens.domainColors.academicSchool
  val initialLetter = identity.fullName.trim().firstOrNull()?.toString() ?: "ط"

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    tonalElevation = 2.dp,
    shape = RoundedCornerShape(AppRadii.domainCard),
    modifier = Modifier.fillMaxWidth().testTag("profile_card_identity"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.lg),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(domain.softContainer),
        ) {
          Text(
            text = initialLetter,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = domain.text,
          )
        }
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
        ) {
          Text(
            text = identity.fullName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${identity.gradeLevelNameAr} - ${identity.sectionNameAr}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        RoleBadgePill(if (identity.isArchived) "مؤرشف" else identity.enrollmentStatus.labelAr)
      }

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(AppRadii.medium),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          ProfileMetaColumn(label = "الرقم المدرسي", value = identity.studentCode, modifier = Modifier.weight(1f))
          VerticalDivider(
            modifier = Modifier.height(28.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
          )
          ProfileMetaColumn(
            label = "العام الدراسي",
            value = if (isHistoricalYear) "${identity.academicYearLabel} (سابق)" else identity.academicYearLabel,
            modifier = Modifier.weight(1.2f),
          )
          VerticalDivider(
            modifier = Modifier.height(28.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
          )
          ProfileMetaColumn(label = "الجنس", value = identity.gender.labelAr, modifier = Modifier.weight(0.7f))
        }
      }

      if (sensitiveContact != null) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        Column(
          modifier = Modifier.fillMaxWidth().testTag("profile_sensitive_contact_section"),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          Text(
            "بيانات ولي الأمر والتواصل",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = domain.text,
          )
          sensitiveContact.guardianName?.takeIf { it.isNotBlank() }?.let {
            ProfileInfoRow("ولي الأمر", it)
          }
          if (sensitiveContact.guardianPhone.isNotBlank()) {
            ProfileInfoRow("هاتف ولي الأمر", sensitiveContact.guardianPhone)
          }
          if (sensitiveContact.dateOfBirthIso.isNotBlank()) {
            ProfileInfoRow("تاريخ الميلاد", sensitiveContact.dateOfBirthIso)
          }
          if (sensitiveContact.address.isNotBlank()) {
            ProfileInfoRow("العنوان", sensitiveContact.address)
          }
          if (sensitiveContact.studentNotes.isNotBlank()) {
            ProfileInfoRow("ملاحظات إدارية", sensitiveContact.studentNotes)
          }
        }
      }
    }
  }
}

@Composable
internal fun OfficialApprovedMetricsCard(metrics: OfficialApprovedMetrics) {
  val domain = IraqiThemeTokens.domainColors.academicSchool
  val att = metrics.attendance
  ProfileCardShell(testTag = "profile_card_official_metrics") {
    DomainSectionHeader(
      title = "المؤشرات الرسمية المعتمدة والحضور",
      domainPalette = domain,
      icon = Icons.Outlined.CheckCircle,
      trailingCountLabel = "${metrics.approvedExamsCount} امتحان معتمد",
    )

    // Real counts only — no fabricated GPA or ratios
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      shape = RoundedCornerShape(AppRadii.medium),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.md, horizontal = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ProfileStatTile(
          value = "${metrics.approvedSubjectsCount}",
          label = "مواد معتمدة",
          accentColor = domain.text,
          modifier = Modifier.weight(1f),
        )
        VerticalDivider(
          modifier = Modifier.height(34.dp),
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        )
        ProfileStatTile(
          value = "${metrics.approvedExamsCount}",
          label = "امتحانات معتمدة",
          accentColor = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        if (att.totalRecords > 0) {
          VerticalDivider(
            modifier = Modifier.height(34.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
          )
          ProfileStatTile(
            value = "${att.attendanceRatePercent}%",
            label = "نسبة الحضور",
            accentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    if (metrics.approvedExamsCount > 0) {
      ProfileInfoRow(
        "نتائج الامتحانات المعتمدة",
        "${metrics.passedApprovedExamsCount} ناجح • ${metrics.failedApprovedExamsCount} راسب",
      )
    }

    Text(
      text = metrics.officialGpaUnavailableReasonAr,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(AppRadii.small))
        .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f))
        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
      Text(
        "ملخص الغياب والحضور",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      if (att.totalRecords == 0) {
        Text(
          "لا توجد سجلات حضور مسجلة لهذا العام.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        ProfileInfoRow("إجمالي السجلات", "${att.totalRecords} سجل (${att.attendanceRatePercent}%)")
        ProfileInfoRow(
          "التفصيل اليومي",
          "حاضر: ${att.presentCount} • متأخر: ${att.lateCount} • غائب: ${att.absentCount} • مجاز: ${att.excusedCount}",
        )
      }
    }
  }
}

@Composable
internal fun SubjectsAndNotesCard(entries: List<AcademicProfileSubjectEntry>) {
  val domain = IraqiThemeTokens.domainColors.academicSchool
  ProfileCardShell(testTag = "profile_card_subjects") {
    DomainSectionHeader(
      title = "المواد الدراسية والملاحظات الصفية",
      domainPalette = domain,
      icon = Icons.AutoMirrored.Outlined.MenuBook,
      trailingCountLabel = "${entries.size} مادة",
    )
    if (entries.isEmpty()) {
      Text(
        "لا توجد مواد معتمدة أو مسندة متاحة للعرض حالياً.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      entries.forEachIndexed { index, entry ->
        if (index > 0) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
        when (entry) {
          is AcademicProfileSubjectEntry.OwnedOrLeadershipEntry -> OwnedSubjectBlock(entry)
          is AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry -> ReadOnlySummarySubjectBlock(entry)
        }
      }
    }
  }
}

@Composable
private fun OwnedSubjectBlock(entry: AcademicProfileSubjectEntry.OwnedOrLeadershipEntry) {
  val gradesByExam = entry.grades.associateBy { it.examId }
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = AppSpacing.xs)
      .testTag("profile_subject_owned_${entry.subjectId}"),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Text(
        text = entry.subjectNameAr,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      RoleBadgePill(if (entry.isCurrentViewerOwner) "مادتك المسندة" else "عرض إداري")
    }
    entry.approvedSummary?.let { summary ->
      ProfileInfoRow(
        "المعتمد (غير موزون)",
        "${summary.unweightedApprovedPercent}% • ${summary.resultBandAr} (${summary.approvedExamsCount} امتحان)",
      )
    }
    if (entry.draftOrReviewCount > 0) {
      Text(
        "مسودات / قيد المراجعة: ${entry.draftOrReviewCount}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (entry.exams.isNotEmpty()) {
      val groupedByTerm = entry.exams
        .groupBy { it.academicTerm }
        .entries
        .sortedBy { (term, _) -> term.chronologicalOrder ?: Int.MAX_VALUE }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("profile_subject_terms_${entry.subjectId}"),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        groupedByTerm.forEach { (term, termExams) ->
          val termLabel = if (term == AcademicTerm.UNSPECIFIED) {
            "فصل دراسي غير محدد"
          } else {
            term.labelAr
          }
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.78f),
            shape = RoundedCornerShape(AppRadii.small),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("profile_subject_${entry.subjectId}_term_${term.name}"),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
              verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = termLabel,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "${termExams.size} امتحان",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
              termExams.sortedBy { it.examDateIso }.forEachIndexed { examIdx, exam ->
                if (examIdx > 0) {
                  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                }
                val grade = gradesByExam[exam.id]
                val scoreText = if (grade != null) "${grade.score} / ${exam.maxScore}" else "غير مرصودة"
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .testTag("profile_exam_${exam.id}"),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  ProfileInfoRow(exam.title, scoreText)
                  Text(
                    text = "${exam.examType.labelAr} • ${exam.workflowStatus.labelAr} • ${exam.examDateIso}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }
    }
    if (entry.classroomNotes.isNotEmpty()) {
      Column(
        modifier = Modifier.padding(top = AppSpacing.xxs),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
      ) {
        Text(
          "ملاحظات صفية:",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        entry.classroomNotes.forEach { note ->
          Text(
            "• [${note.noteDateIso}] ${note.observation}" +
              (if (note.recommendedAction.isNotBlank()) " — الإجراء: ${note.recommendedAction}" else ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun ReadOnlySummarySubjectBlock(entry: AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry) {
  val summary = entry.summary
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = AppSpacing.xs)
      .testTag("profile_subject_summary_${entry.subjectId}"),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Text(
        text = entry.subjectNameAr,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      RoleBadgePill("ملخص معتمد للقراءة فقط")
    }
    ProfileInfoRow("النسبة المجمعة (غير موزونة)", "${summary.unweightedApprovedPercent}% • ${summary.resultBandAr}")
    ProfileInfoRow(
      "الامتحانات المعتمدة",
      "${summary.approvedExamsCount} (ناجح: ${summary.passedApprovedExamsCount} • راسب: ${summary.failedApprovedExamsCount})",
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DerivedIndicatorsCard(indicators: DerivedAnalyticalIndicators) {
  val domain = IraqiThemeTokens.domainColors.academicSchool
  ProfileCardShell(testTag = "profile_card_derived_indicators") {
    DomainSectionHeader(
      title = "المؤشرات التحليلية المشتقة",
      domainPalette = domain,
      icon = Icons.Outlined.Analytics,
      trailingCountLabel = "غير رسمي",
    )
    Text(
      text = indicators.disclaimerAr,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSecondaryContainer,
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(AppRadii.small))
        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f))
        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
    )

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(AppRadii.medium))
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .padding(AppSpacing.md),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
        Text(
          "المتوسط غير الموزون للمواد المصرح بها",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          "الاتجاه: ${indicators.termProgression.labelAr}",
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
        text = indicators.unweightedMeanPercentAcrossAuthorizedSubjects?.let { "$it%" } ?: "—",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = domain.text,
      )
    }

    if (indicators.strengthSubjectNames.isNotEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Text(
          "نقاط القوة",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = IraqiThemeTokens.statusColors.onSuccessContainer,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          indicators.strengthSubjectNames.forEach { name ->
            SubjectHighlightPill(
              label = name,
              containerColor = IraqiThemeTokens.statusColors.successContainer,
              contentColor = IraqiThemeTokens.statusColors.onSuccessContainer,
            )
          }
        }
      }
    }
    if (indicators.improvementFocusSubjectNames.isNotEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Text(
          "مواد تحتاج متابعة",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = IraqiThemeTokens.statusColors.onWarningContainer,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
          indicators.improvementFocusSubjectNames.forEach { name ->
            SubjectHighlightPill(
              label = name,
              containerColor = IraqiThemeTokens.statusColors.warningContainer,
              contentColor = IraqiThemeTokens.statusColors.onWarningContainer,
            )
          }
        }
      }
    }
    if (indicators.termAverages.isNotEmpty()) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
      Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        indicators.termAverages.forEach { point ->
          ProfileInfoRow(
            "${point.term.labelAr} (${point.approvedExamsCount} امتحان)",
            "${point.unweightedPercent}%",
          )
        }
      }
    }
  }
}

@Composable
internal fun EnrollmentAndChangeLogCard(
  viewerRole: SchoolRole,
  enrollmentHistory: List<StudentEnrollmentRecord>,
  changeLogs: List<AcademicChangeLogEntry>,
) {
  val domain = IraqiThemeTokens.domainColors.academicSchool
  val isTeacher = viewerRole == SchoolRole.TEACHER
  ProfileCardShell(testTag = "profile_card_history") {
    DomainSectionHeader(
      title = if (isTeacher) "الموضع الحالي وسجل التغييرات المصرح بها" else "سجل القيد والتغييرات الأكاديمية",
      domainPalette = domain,
      icon = Icons.Outlined.History,
      trailingCountLabel = "${enrollmentHistory.size} قيد",
    )
    if (isTeacher) {
      Text(
        "يُعرض الموضع الحالي فقط ضمن العام الدراسي الحالي.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (enrollmentHistory.isEmpty()) {
      Text(
        "لا توجد سجلات قيد متاحة للعرض.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        enrollmentHistory.forEachIndexed { index, record ->
          if (index > 0) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = AppSpacing.xxs)
              .testTag("profile_enrollment_${record.id}"),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.Top,
          ) {
            Box(
              modifier = Modifier
                .padding(top = 6.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(if (record.isCurrent) domain.text else MaterialTheme.colorScheme.outlineVariant),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  "${record.academicYearLabel} • ${record.gradeLevelNameAr} - ${record.sectionNameAr}",
                  style = MaterialTheme.typography.bodySmall,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.weight(1f),
                )
                RoleBadgePill(if (record.isCurrent) "حالي" else record.status.labelAr)
              }
              Text(
                "من ${record.startDateIso}" + (record.endDateIso?.let { " إلى $it" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (record.reasonAr.isNotBlank()) {
                Text(
                  record.reasonAr,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }

    if (changeLogs.isNotEmpty()) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
      Text(
        "سجل التغييرات (${changeLogs.size})",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        changeLogs.forEachIndexed { index, log ->
          if (index > 0) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = AppSpacing.xxs)
              .testTag("profile_changelog_${log.id}"),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            verticalAlignment = Alignment.Top,
          ) {
            Box(
              modifier = Modifier
                .padding(top = 6.dp)
                .width(3.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(AppRadii.pill))
                .background(domain.accent.copy(alpha = 0.55f)),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
              Text(
                "${log.eventType.labelAr} • ${formatEpochDate(log.createdAtEpochMs)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
              )
              val prevNew = listOfNotNull(
                log.previousValue?.takeIf { it.isNotBlank() }?.let { "السابق: $it" },
                log.newValue?.takeIf { it.isNotBlank() }?.let { "الجديد: $it" },
              ).joinToString(" ← ")
              if (prevNew.isNotBlank()) {
                Text(
                  prevNew,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              log.reasonAr?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ProfileCardShell(
  testTag: String,
  content: @Composable () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    tonalElevation = 1.dp,
    shape = RoundedCornerShape(AppRadii.card),
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.lg),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      content()
    }
  }
}

@Composable
private fun ProfileMetaColumn(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.padding(horizontal = AppSpacing.xs),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun ProfileStatTile(
  value: String,
  label: String,
  accentColor: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.padding(horizontal = AppSpacing.xs),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
  ) {
    Text(
      text = value,
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.Bold,
      color = accentColor,
      maxLines = 1,
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun SubjectHighlightPill(
  label: String,
  containerColor: androidx.compose.ui.graphics.Color,
  contentColor: androidx.compose.ui.graphics.Color,
) {
  Surface(
    color = containerColor,
    shape = RoundedCornerShape(AppRadii.pill),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.Medium,
      color = contentColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
    )
  }
}

@Composable
private fun ProfileInfoRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(0.45f),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      fontWeight = FontWeight.Medium,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(0.55f),
    )
  }
}

private fun formatEpochDate(epochMs: Long): String {
  val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
  return fmt.format(Date(epochMs))
}
