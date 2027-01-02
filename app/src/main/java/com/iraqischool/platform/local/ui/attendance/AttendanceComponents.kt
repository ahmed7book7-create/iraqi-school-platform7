package com.iraqischool.platform.local.ui.attendance

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.AttendanceStats
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.ui.components.ProgressRing
import com.iraqischool.platform.ui.components.TactileCard
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.util.Locale

@Immutable
internal data class AttendanceStatusVisual(
  val icon: ImageVector,
  val accent: Color,
  val container: Color,
  val onContainer: Color,
  val labelAr: String,
)

@Composable
internal fun attendanceStatusVisual(status: AttendanceStatus): AttendanceStatusVisual {
  val colors = IraqiThemeTokens.statusColors
  return when (status) {
    AttendanceStatus.PRESENT -> AttendanceStatusVisual(
      icon = Icons.Outlined.CheckCircle,
      accent = colors.success,
      container = colors.successContainer,
      onContainer = colors.onSuccessContainer,
      labelAr = status.labelAr,
    )
    AttendanceStatus.ABSENT -> AttendanceStatusVisual(
      icon = Icons.Outlined.Cancel,
      accent = colors.error,
      container = colors.errorContainer,
      onContainer = colors.onErrorContainer,
      labelAr = status.labelAr,
    )
    AttendanceStatus.LATE -> AttendanceStatusVisual(
      icon = Icons.Outlined.Schedule,
      accent = colors.warning,
      container = colors.warningContainer,
      onContainer = colors.onWarningContainer,
      labelAr = status.labelAr,
    )
    AttendanceStatus.EXCUSED -> AttendanceStatusVisual(
      icon = Icons.Outlined.EventBusy,
      accent = colors.info,
      container = colors.infoContainer,
      onContainer = colors.onInfoContainer,
      labelAr = status.labelAr,
    )
  }
}

@Composable
internal fun AttendanceStatusBadge(
  status: AttendanceStatus,
  modifier: Modifier = Modifier,
) {
  val visual = attendanceStatusVisual(status)
  Surface(
    color = visual.container,
    shape = RoundedCornerShape(AppRadii.pill),
    border = BorderStroke(AppBorderWidth.hairline, visual.accent.copy(alpha = 0.35f)),
    modifier = modifier.semantics { contentDescription = "الحالة: ${visual.labelAr}" },
  ) {
    Row(
      modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      Icon(
        imageVector = visual.icon,
        contentDescription = null,
        tint = visual.onContainer,
        modifier = Modifier.size(AppComponentSizes.iconSm),
      )
      Text(
        text = visual.labelAr,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = visual.onContainer,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AttendanceSessionSummaryCard(
  stats: AttendanceStats,
  sessionScopeLabel: String,
  exactSessionSelected: Boolean,
  sectionActiveCount: Int,
  sessionRecordedCount: Int,
  sessionUnrecordedCount: Int,
  modifier: Modifier = Modifier,
) {
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val hasRecords = stats.totalRecords > 0
  val attended = (stats.presentCount + stats.lateCount).toDouble()
  val rateDisplay = if (hasRecords) {
    String.format(Locale.US, "%.1f%%", stats.attendanceRatePercent)
  } else {
    "—"
  }

  TactileCard(
    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    borderColor = domain.accent.copy(alpha = 0.35f),
    lipColor = domain.lip.copy(alpha = 0.45f),
    modifier = modifier
      .fillMaxWidth()
      .testTag("attendance_stats_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      ProgressRing(
        numerator = if (hasRecords) attended else null,
        denominator = if (hasRecords) stats.totalRecords.toDouble() else null,
        size = AppComponentSizes.progressRingMd,
        strokeWidth = 7.dp,
        activeColor = domain.text,
        trackColor = domain.softContainer,
        centerLabelOverride = if (hasRecords) "${stats.attendanceRatePercent.toInt()}%" else "—",
        accessibilityLabel = if (hasRecords) {
          "معدل الحضور $rateDisplay من أصل ${stats.totalRecords} سجل"
        } else {
          "معدل الحضور غير متاح لعدم وجود سجلات"
        },
        modifier = Modifier.testTag("attendance_rate_ring"),
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
      ) {
        Text(
          text = "ملخص جلسة الحضور",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = sessionScopeLabel,
          style = MaterialTheme.typography.bodySmall,
          color = domain.text,
          fontWeight = FontWeight.Medium,
        )
        Text(
          text = if (hasRecords) {
            "معدل الحضور: $rateDisplay • الغياب: ${String.format(Locale.US, "%.1f%%", stats.absenceRatePercent)} (${stats.totalRecords} سجل)"
          } else {
            "لا توجد سجلات ضمن النطاق المحدد"
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      StatusCountChip(AttendanceStatus.PRESENT, stats.presentCount)
      StatusCountChip(AttendanceStatus.LATE, stats.lateCount)
      StatusCountChip(AttendanceStatus.ABSENT, stats.absentCount)
      StatusCountChip(AttendanceStatus.EXCUSED, stats.excusedCount)
    }

    Text(
      text = "سياسة الاحتساب: يشمل معدل الحضور حالتي «حاضر» و«متأخر»، وتُحسب «الإجازة» ضمن إجمالي السجلات المعروضة.",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (exactSessionSelected) {
      val hasActiveStudents = sectionActiveCount > 0
      Surface(
        color = domain.softContainer.copy(alpha = 0.7f),
        shape = RoundedCornerShape(AppRadii.medium),
        border = BorderStroke(AppBorderWidth.hairline, domain.accent.copy(alpha = 0.3f)),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("attendance_session_completion_summary"),
      ) {
        Row(
          modifier = Modifier.padding(AppSpacing.md),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
          ProgressRing(
            numerator = if (hasActiveStudents) sessionRecordedCount.toDouble() else null,
            denominator = if (hasActiveStudents) sectionActiveCount.toDouble() else null,
            size = AppComponentSizes.progressRingSm,
            strokeWidth = 6.dp,
            activeColor = domain.text,
            trackColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            accessibilityLabel = if (hasActiveStudents) {
              "تغطية رصد الجلسة: $sessionRecordedCount من أصل $sectionActiveCount طالب نشط"
            } else {
              "تغطية رصد الجلسة غير متاحة"
            },
            modifier = Modifier.testTag("attendance_session_coverage_ring"),
          )
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
          ) {
            Text(
              text = "اكتمال رصد الشعبة للتاريخ المحدد",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = if (hasActiveStudents) {
                "مسجل: $sessionRecordedCount • غير مسجل: $sessionUnrecordedCount (من $sectionActiveCount طالب مستمر)"
              } else {
                "لا يوجد طلاب مستمرون في هذه الشعبة"
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    } else {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(AppRadii.small),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("attendance_session_scope_hint"),
      ) {
        Text(
          text = "اختر شعبة واحدة وتاريخاً كاملاً (YYYY-MM-DD) لإظهار عدد الطلاب المسجلين وغير المسجلين وتمكين الرصد السريع.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        )
      }
    }
  }
}

@Composable
private fun StatusCountChip(
  status: AttendanceStatus,
  count: Int,
) {
  val visual = attendanceStatusVisual(status)
  Surface(
    color = visual.container,
    shape = RoundedCornerShape(AppRadii.small),
    border = BorderStroke(AppBorderWidth.hairline, visual.accent.copy(alpha = 0.25f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      Icon(
        imageVector = visual.icon,
        contentDescription = null,
        tint = visual.onContainer,
        modifier = Modifier.size(AppComponentSizes.iconSm),
      )
      Text(
        text = "${visual.labelAr}: $count",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = visual.onContainer,
        maxLines = 1,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BulkAttendanceControlCard(
  unrecordedCount: Int,
  draftStatuses: Map<String, AttendanceStatus>,
  isSaving: Boolean,
  onMarkAllPresent: () -> Unit,
  onSaveBatch: () -> Unit,
  onClearDraft: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val hasDraft = draftStatuses.isNotEmpty()
  val presentCount = draftStatuses.values.count { it == AttendanceStatus.PRESENT }
  val absentCount = draftStatuses.values.count { it == AttendanceStatus.ABSENT }
  val lateCount = draftStatuses.values.count { it == AttendanceStatus.LATE }
  val excusedCount = draftStatuses.values.count { it == AttendanceStatus.EXCUSED }

  Surface(
    color = if (hasDraft) domain.softContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(AppRadii.medium),
    border = BorderStroke(
      AppBorderWidth.hairline,
      if (hasDraft) domain.accent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag("bulk_attendance_card"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.md),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "الرصد الجماعي للجلسة",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = if (hasDraft) {
              "محدد: ${draftStatuses.size} (حاضر: $presentCount • غائب: $absentCount • متأخر: $lateCount • إجازة: $excusedCount)"
            } else {
              "حدّد جميع الطلاب غير المسجلين ($unrecordedCount) حاضرين ثم عدّل الاستثناءات قبل الحفظ."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (hasDraft) {
          TextButton(
            onClick = onClearDraft,
            enabled = !isSaving,
            modifier = Modifier
              .heightIn(min = AppComponentSizes.minTouchTarget)
              .testTag("bulk_attendance_clear_button"),
          ) {
            Text("إلغاء")
          }
        }
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      ) {
        OutlinedButton(
          onClick = onMarkAllPresent,
          enabled = !isSaving && unrecordedCount > 0,
          colors = ButtonDefaults.outlinedButtonColors(contentColor = domain.text),
          modifier = Modifier
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("bulk_attendance_mark_all_present"),
        ) {
          Icon(
            imageVector = Icons.Outlined.DoneAll,
            contentDescription = null,
            modifier = Modifier.size(AppComponentSizes.iconSm),
          )
          Text("  تحديد الكل حاضر")
        }
        if (hasDraft) {
          Button(
            onClick = onSaveBatch,
            enabled = !isSaving,
            colors = ButtonDefaults.buttonColors(
              containerColor = domain.text,
              contentColor = domain.onFilled,
            ),
            modifier = Modifier
              .heightIn(min = AppComponentSizes.minTouchTarget)
              .testTag("bulk_attendance_save_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Save,
              contentDescription = null,
              modifier = Modifier.size(AppComponentSizes.iconSm),
            )
            Text("  حفظ الجلسة (${draftStatuses.size})")
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnrecordedStudentQuickRow(
  student: StudentModel,
  isSaving: Boolean,
  onQuickRecord: (AttendanceStatus) -> Unit,
  selectedDraftStatus: AttendanceStatus? = null,
  onOpenProfile: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.medium),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
      .fillMaxWidth()
      .testTag("unrecorded_student_row_${student.studentCode}"),
  ) {
    Column(
      modifier = Modifier.padding(AppSpacing.md),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = student.fullName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "الرمز: ${student.studentCode}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Surface(
          color = if (selectedDraftStatus != null) {
            attendanceStatusVisual(selectedDraftStatus).container
          } else {
            MaterialTheme.colorScheme.surfaceVariant
          },
          shape = RoundedCornerShape(AppRadii.pill),
        ) {
          Text(
            text = if (selectedDraftStatus != null) "محدد: ${selectedDraftStatus.labelAr}" else "غير مسجل",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = if (selectedDraftStatus != null) {
              attendanceStatusVisual(selectedDraftStatus).onContainer
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
          )
        }
        if (onOpenProfile != null) {
          IconButton(
            onClick = onOpenProfile,
            enabled = !isSaving,
            modifier = Modifier.testTag("unrecorded_open_profile_${student.studentCode}"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Badge,
              contentDescription = "عرض الملف الأكاديمي للطالب ${student.fullName}",
              tint = domain.text,
              modifier = Modifier.size(AppComponentSizes.iconMd),
            )
          }
        }
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      ) {
        AttendanceStatus.entries.forEach { status ->
          val visual = attendanceStatusVisual(status)
          val isDraftSelected = selectedDraftStatus == status
          val hasRowDraft = selectedDraftStatus != null
          Surface(
            onClick = { onQuickRecord(status) },
            enabled = !isSaving,
            color = if (!hasRowDraft || isDraftSelected) visual.container else MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(AppRadii.button),
            border = BorderStroke(
              if (isDraftSelected) AppBorderWidth.selected else AppBorderWidth.hairline,
              if (isDraftSelected) visual.accent else visual.accent.copy(alpha = if (hasRowDraft) 0.25f else 0.45f),
            ),
            modifier = Modifier
              .heightIn(min = AppComponentSizes.minTouchTarget)
              .testTag("quick_record_${student.studentCode}_${status.name}"),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
              ) {
                Icon(
                  imageVector = visual.icon,
                  contentDescription = null,
                  tint = visual.onContainer,
                  modifier = Modifier.size(AppComponentSizes.iconSm),
                )
                Text(
                  text = visual.labelAr,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = if (isDraftSelected) FontWeight.Bold else FontWeight.SemiBold,
                  color = visual.onContainer,
                  maxLines = 1,
                )
              }
            }
          }
        }
      }
    }
  }
}
