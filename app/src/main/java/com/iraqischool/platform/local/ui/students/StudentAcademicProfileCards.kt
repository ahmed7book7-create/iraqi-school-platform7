package com.iraqischool.platform.local.ui.students

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.academicprofile.AcademicChangeLogEntry
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileBasicIdentity
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileSensitiveContact
import com.iraqischool.platform.local.model.academicprofile.AcademicProfileSubjectEntry
import com.iraqischool.platform.local.model.academicprofile.DerivedAnalyticalIndicators
import com.iraqischool.platform.local.model.academicprofile.OfficialApprovedMetrics
import com.iraqischool.platform.local.model.academicprofile.StudentEnrollmentRecord
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.RoleBadgePill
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
  ProfileCardShell(testTag = "profile_card_identity") {
    DomainSectionHeader(
      title = "الهوية الأساسية والموضع الدراسي",
      domainPalette = domain,
      icon = Icons.Outlined.Badge,
      trailingCountLabel = if (isHistoricalYear) "عام سابق" else "عام حالي",
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(identity.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
          "الرقم المدرسي: ${identity.studentCode} • الجنس: ${identity.gender.labelAr}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      RoleBadgePill(if (identity.isArchived) "مؤرشف" else identity.enrollmentStatus.labelAr)
    }
    ProfileInfoRow("العام الدراسي", identity.academicYearLabel)
    ProfileInfoRow("الصف والشعبة", "${identity.gradeLevelNameAr} - ${identity.sectionNameAr}")

    if (sensitiveContact != null) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Column(
        modifier = Modifier.fillMaxWidth().testTag("profile_sensitive_contact_section"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          "بيانات ولي الأمر والتواصل",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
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

@Composable
internal fun OfficialApprovedMetricsCard(metrics: OfficialApprovedMetrics) {
  val domain = IraqiThemeTokens.domainColors.academicSchool
  ProfileCardShell(testTag = "profile_card_official_metrics") {
    DomainSectionHeader(
      title = "المؤشرات الرسمية المعتمدة والحضور",
      domainPalette = domain,
      icon = Icons.Outlined.CheckCircle,
      trailingCountLabel = "${metrics.approvedExamsCount} امتحان معتمد",
    )
    ProfileInfoRow("المواد المعتمدة", "${metrics.approvedSubjectsCount}")
    ProfileInfoRow("الامتحانات المعتمدة والمقفلة", "${metrics.approvedExamsCount}")
    ProfileInfoRow("الناجح / الراسب", "${metrics.passedApprovedExamsCount} ناجح • ${metrics.failedApprovedExamsCount} راسب")
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      shape = MaterialTheme.shapes.medium,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = metrics.officialGpaUnavailableReasonAr,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(10.dp),
      )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Text(
      "ملخص الحضور والغياب",
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
    )
    val att = metrics.attendance
    if (att.totalRecords == 0) {
      Text(
        "لا توجد سجلات حضور مسجلة لهذا العام.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      ProfileInfoRow("نسبة الحضور", "${att.attendanceRatePercent}% (${att.totalRecords} سجل)")
      ProfileInfoRow(
        "التفاصيل",
        "حاضر: ${att.presentCount} • متأخر: ${att.lateCount} • غائب: ${att.absentCount} • مجاز: ${att.excusedCount}",
      )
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
      entries.forEach { entry ->
        when (entry) {
          is AcademicProfileSubjectEntry.OwnedOrLeadershipEntry -> {
            OwnedSubjectBlock(entry)
          }
          is AcademicProfileSubjectEntry.ReadOnlyApprovedSummaryEntry -> {
            ReadOnlySummarySubjectBlock(entry)
          }
        }
      }
    }
  }
}

@Composable
private fun OwnedSubjectBlock(entry: AcademicProfileSubjectEntry.OwnedOrLeadershipEntry) {
  val gradesByExam = entry.grades.associateBy { it.examId }
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("profile_subject_owned_${entry.subjectId}"),
  ) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = entry.subjectNameAr,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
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
      entry.exams.forEach { exam ->
        val grade = gradesByExam[exam.id]
        val scoreText = if (grade != null) "${grade.score} / ${exam.maxScore}" else "غير مرصودة"
        ProfileInfoRow(
          "${exam.title} (${exam.workflowStatus.labelAr})",
          scoreText,
        )
      }
      if (entry.classroomNotes.isNotEmpty()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("ملاحظات صفية:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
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
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("profile_subject_summary_${entry.subjectId}"),
  ) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = entry.subjectNameAr,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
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
}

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
    Surface(
      color = MaterialTheme.colorScheme.secondaryContainer,
      shape = MaterialTheme.shapes.medium,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = indicators.disclaimerAr,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.padding(10.dp),
      )
    }
    ProfileInfoRow(
      "المتوسط غير الموزون للمواد المصرح بها",
      indicators.unweightedMeanPercentAcrossAuthorizedSubjects?.let { "$it%" } ?: "لا توجد درجات معتمدة بعد",
    )
    ProfileInfoRow("اتجاه الأداء عبر الفترات", indicators.termProgression.labelAr)
    if (indicators.strengthSubjectNames.isNotEmpty()) {
      ProfileInfoRow("نقاط القوة", indicators.strengthSubjectNames.joinToString("، "))
    }
    if (indicators.improvementFocusSubjectNames.isNotEmpty()) {
      ProfileInfoRow("مواد تحتاج متابعة", indicators.improvementFocusSubjectNames.joinToString("، "))
    }
    if (indicators.termAverages.isNotEmpty()) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      indicators.termAverages.forEach { point ->
        ProfileInfoRow(
          "${point.term.labelAr} (${point.approvedExamsCount} امتحان)",
          "${point.unweightedPercent}%",
        )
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
      enrollmentHistory.forEach { record ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth().testTag("profile_enrollment_${record.id}"),
        ) {
          Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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

    if (changeLogs.isNotEmpty()) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Text(
        "سجل التغييرات (${changeLogs.size})",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
      )
      changeLogs.forEach { log ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth().testTag("profile_changelog_${log.id}"),
        ) {
          Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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

@Composable
private fun ProfileCardShell(
  testTag: String,
  content: @Composable () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      content()
    }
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
      modifier = Modifier.weight(0.55f),
    )
  }
}

private fun formatEpochDate(epochMs: Long): String {
  val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
  return fmt.format(Date(epochMs))
}
