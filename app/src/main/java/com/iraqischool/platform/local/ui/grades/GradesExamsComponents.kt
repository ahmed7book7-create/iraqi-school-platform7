package com.iraqischool.platform.local.ui.grades

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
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
import com.iraqischool.platform.local.model.ExamModel
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import com.iraqischool.platform.ui.components.JourneyStep
import com.iraqischool.platform.ui.components.JourneyStepStatus
import com.iraqischool.platform.ui.components.JourneyStepper
import com.iraqischool.platform.ui.components.ProgressRing
import com.iraqischool.platform.ui.components.TactileCard
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.util.Locale

@Immutable
internal data class ExamStatusVisual(
  val icon: ImageVector,
  val accent: Color,
  val container: Color,
  val onContainer: Color,
  val labelAr: String,
)

@Composable
internal fun examStatusVisual(status: GradeWorkflowStatus): ExamStatusVisual {
  val statusColors = IraqiThemeTokens.statusColors
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  return when (status) {
    GradeWorkflowStatus.DRAFT -> ExamStatusVisual(
      icon = Icons.Outlined.EditNote,
      accent = MaterialTheme.colorScheme.outline,
      container = MaterialTheme.colorScheme.surfaceContainerHigh,
      onContainer = MaterialTheme.colorScheme.onSurfaceVariant,
      labelAr = status.labelAr,
    )
    GradeWorkflowStatus.UNDER_REVIEW -> ExamStatusVisual(
      icon = Icons.Outlined.HourglassTop,
      accent = statusColors.warning,
      container = statusColors.warningContainer,
      onContainer = statusColors.onWarningContainer,
      labelAr = status.labelAr,
    )
    GradeWorkflowStatus.APPROVED_LOCKED -> ExamStatusVisual(
      icon = Icons.Outlined.Lock,
      accent = domain.text,
      container = domain.softContainer,
      onContainer = domain.text,
      labelAr = status.labelAr,
    )
  }
}

@Composable
internal fun ExamStatusBadge(
  status: GradeWorkflowStatus,
  modifier: Modifier = Modifier,
) {
  val visual = examStatusVisual(status)
  Surface(
    color = visual.container,
    shape = RoundedCornerShape(AppRadii.pill),
    border = BorderStroke(AppBorderWidth.hairline, visual.accent.copy(alpha = 0.35f)),
    modifier = modifier.semantics { contentDescription = "حالة الاعتماد: ${visual.labelAr}" },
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

@Composable
internal fun GradePassFailBadge(
  passed: Boolean,
  label: String,
  modifier: Modifier = Modifier,
) {
  val colors = IraqiThemeTokens.statusColors
  val container = if (passed) colors.successContainer else colors.errorContainer
  val content = if (passed) colors.onSuccessContainer else colors.onErrorContainer
  val icon = if (passed) Icons.Outlined.CheckCircle else Icons.Outlined.Cancel
  Surface(
    color = container,
    shape = RoundedCornerShape(AppRadii.pill),
    border = BorderStroke(
      AppBorderWidth.hairline,
      (if (passed) colors.success else colors.error).copy(alpha = 0.3f),
    ),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = content,
        modifier = Modifier.size(AppComponentSizes.iconSm),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = content,
        maxLines = 1,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamsOverviewSummaryCard(
  exams: List<ExamModel>,
  modifier: Modifier = Modifier,
) {
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val draftCount = exams.count { it.workflowStatus == GradeWorkflowStatus.DRAFT }
  val reviewCount = exams.count { it.workflowStatus == GradeWorkflowStatus.UNDER_REVIEW }
  val lockedCount = exams.count { it.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED }
  val total = exams.size

  TactileCard(
    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    borderColor = domain.accent.copy(alpha = 0.35f),
    lipColor = domain.lip.copy(alpha = 0.45f),
    modifier = modifier
      .fillMaxWidth()
      .testTag("exams_overview_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      ProgressRing(
        numerator = if (total > 0) lockedCount.toDouble() else null,
        denominator = if (total > 0) total.toDouble() else null,
        size = AppComponentSizes.progressRingSm,
        strokeWidth = 6.dp,
        activeColor = domain.text,
        trackColor = domain.softContainer,
        accessibilityLabel = if (total > 0) {
          "الامتحانات المعتمدة والمقفلة: $lockedCount من أصل $total"
        } else {
          "لا توجد امتحانات بعد"
        },
        modifier = Modifier.testTag("exams_locked_ratio_ring"),
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
      ) {
        Text(
          text = "ملخص دورة اعتماد الامتحانات",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = if (total > 0) {
            "إجمالي الامتحانات المسجلة: $total (يشمل كافة الفئات)"
          } else {
            "لم تُسجّل امتحانات في هذه المدرسة بعد"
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
      WorkflowCountPill(GradeWorkflowStatus.DRAFT, draftCount)
      WorkflowCountPill(GradeWorkflowStatus.UNDER_REVIEW, reviewCount)
      WorkflowCountPill(GradeWorkflowStatus.APPROVED_LOCKED, lockedCount)
    }
  }
}

@Composable
private fun WorkflowCountPill(
  status: GradeWorkflowStatus,
  count: Int,
) {
  val visual = examStatusVisual(status)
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
internal fun ExamListRowCard(
  exam: ExamModel,
  eligibleActiveStudentsCount: Int,
  canDelete: Boolean,
  deleteBlockedByGrades: Boolean = false,
  isBusy: Boolean = false,
  onOpen: () -> Unit,
  onDeleteRequest: () -> Unit,
) {
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val avgLabel = if (exam.gradedCount > 0) {
    String.format(Locale.US, "%.1f%%", exam.averagePercent)
  } else {
    "—"
  }
  val coverageText = if (eligibleActiveStudentsCount > 0) {
    "مرصود: ${exam.gradedCount}/$eligibleActiveStudentsCount"
  } else {
    "مرصود: ${exam.gradedCount}"
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onOpen)
      .testTag("exam_card_${exam.id}"),
  ) {
    Row(
      modifier = Modifier.padding(start = AppSpacing.md, end = AppSpacing.xs, top = AppSpacing.md, bottom = AppSpacing.md),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = exam.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f, fill = false),
          )
          ExamStatusBadge(exam.workflowStatus)
        }
        val termSuffix = if (exam.academicTerm != AcademicTerm.UNSPECIFIED) " • ${exam.academicTerm.labelAr}" else ""
        Text(
          text = "${exam.subjectNameAr} • ${exam.sectionDisplayLabel} • ${exam.examType.labelAr}$termSuffix",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs),
        ) {
          Text(
            text = "التاريخ: ${exam.examDateIso}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "القصوى: ${exam.maxScore}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = coverageText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = domain.text,
          )
          Text(
            text = "المعدل: $avgLabel",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (exam.gradedCount > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (deleteBlockedByGrades) {
          Text(
            text = "لا يمكن حذف الامتحان لوجود ${exam.gradedCount} درجة مرتبطة به.",
            style = MaterialTheme.typography.labelSmall,
            color = IraqiThemeTokens.statusColors.onWarningContainer,
            modifier = Modifier.testTag("exam_delete_blocked_${exam.id}"),
          )
        }
      }
      if (exam.isLocked) {
        Icon(
          imageVector = Icons.Outlined.Lock,
          contentDescription = "امتحان معتمد ومقفل",
          tint = domain.text,
          modifier = Modifier.padding(end = AppSpacing.sm).size(AppComponentSizes.iconMd),
        )
      }
      if (canDelete) {
        IconButton(
          onClick = onDeleteRequest,
          enabled = !isBusy,
          modifier = Modifier.testTag("exam_delete_${exam.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.DeleteOutline,
            contentDescription = "حذف الامتحان ${exam.title}",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(AppComponentSizes.iconMd),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamDetailHeaderCard(
  exam: ExamModel,
  eligibleActiveStudentsCount: Int,
  canUpdate: Boolean,
  canApproveLock: Boolean,
  onSubmitReview: () -> Unit,
  onApproveLock: () -> Unit,
  onReturnDraft: () -> Unit,
  onReopenLocked: () -> Unit,
) {
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val statusColors = IraqiThemeTokens.statusColors

  val isRingValid = eligibleActiveStudentsCount > 0 && exam.gradedCount <= eligibleActiveStudentsCount
  val avgLabel = if (exam.gradedCount > 0) {
    String.format(Locale.US, "%.1f%%", exam.averagePercent)
  } else {
    "—"
  }

  val steps = listOf(
    JourneyStep(
      id = "draft",
      label = GradeWorkflowStatus.DRAFT.labelAr,
      status = when (exam.workflowStatus) {
        GradeWorkflowStatus.DRAFT -> JourneyStepStatus.CURRENT
        GradeWorkflowStatus.UNDER_REVIEW,
        GradeWorkflowStatus.APPROVED_LOCKED -> JourneyStepStatus.COMPLETED
      },
    ),
    JourneyStep(
      id = "under_review",
      label = GradeWorkflowStatus.UNDER_REVIEW.labelAr,
      status = when (exam.workflowStatus) {
        GradeWorkflowStatus.DRAFT -> JourneyStepStatus.PENDING
        GradeWorkflowStatus.UNDER_REVIEW -> JourneyStepStatus.CURRENT
        GradeWorkflowStatus.APPROVED_LOCKED -> JourneyStepStatus.COMPLETED
      },
    ),
    JourneyStep(
      id = "approved_locked",
      label = GradeWorkflowStatus.APPROVED_LOCKED.labelAr,
      status = when (exam.workflowStatus) {
        GradeWorkflowStatus.APPROVED_LOCKED -> JourneyStepStatus.COMPLETED
        else -> JourneyStepStatus.PENDING
      },
    ),
  )

  TactileCard(
    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    borderColor = domain.accent.copy(alpha = 0.35f),
    lipColor = domain.lip.copy(alpha = 0.45f),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("exam_detail_header"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
      Icon(
        imageVector = Icons.Outlined.AssignmentTurnedIn,
        contentDescription = null,
        tint = domain.text,
        modifier = Modifier.size(AppComponentSizes.iconLg),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "${exam.subjectNameAr} — ${exam.examType.labelAr}",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        val termSuffix = if (exam.academicTerm != AcademicTerm.UNSPECIFIED) " • ${exam.academicTerm.labelAr}" else ""
        Text(
          text = "${exam.sectionDisplayLabel} • ${exam.examDateIso}$termSuffix",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      ExamStatusBadge(exam.workflowStatus)
    }

    JourneyStepper(
      steps = steps,
      activeColor = domain.text,
      modifier = Modifier.testTag("exam_workflow_stepper"),
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
      ProgressRing(
        numerator = if (isRingValid) exam.gradedCount.toDouble() else null,
        denominator = if (isRingValid) eligibleActiveStudentsCount.toDouble() else null,
        size = AppComponentSizes.progressRingSm,
        strokeWidth = 6.dp,
        activeColor = domain.text,
        trackColor = domain.softContainer,
        accessibilityLabel = if (isRingValid) {
          "نسبة رصد الدرجات: ${exam.gradedCount} من أصل $eligibleActiveStudentsCount طالب مستمر"
        } else {
          "نسبة الرصد غير متاحة"
        },
        modifier = Modifier.testTag("exam_grading_progress_ring"),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
        Text(
          text = if (eligibleActiveStudentsCount > 0) {
            "الدرجات المرصودة: ${exam.gradedCount} من $eligibleActiveStudentsCount طالب مستمر"
          } else {
            "الدرجات المرصودة: ${exam.gradedCount}"
          },
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "القصوى: ${exam.maxScore} • النجاح: ${exam.passingScore} • المعدل: $avgLabel",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "ناجح: ${exam.passCount} • راسب: ${exam.failCount}",
          style = MaterialTheme.typography.labelMedium,
          color = domain.text,
        )
      }
    }

    // Clear lock / RBAC notice
    Surface(
      color = if (exam.isLocked) domain.softContainer.copy(alpha = 0.7f) else statusColors.infoContainer.copy(alpha = 0.7f),
      shape = RoundedCornerShape(AppRadii.small),
      border = BorderStroke(
        AppBorderWidth.hairline,
        (if (exam.isLocked) domain.accent else statusColors.info).copy(alpha = 0.35f),
      ),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("exam_rbac_lock_notice"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      ) {
        Icon(
          imageVector = if (exam.isLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
          contentDescription = null,
          tint = if (exam.isLocked) domain.text else statusColors.onInfoContainer,
          modifier = Modifier.size(AppComponentSizes.iconSm),
        )
        Text(
          text = if (exam.isLocked) {
            "الامتحان معتمد ومقفل ضد التعديل. إعادة الفتح الموثقة محصورة بمدير المدرسة ومعاون المدير فقط."
          } else {
            "الاعتماد والقفل النهائي للدرجات محصوران بمدير المدرسة ومعاون المدير فقط."
          },
          style = MaterialTheme.typography.labelSmall,
          color = if (exam.isLocked) MaterialTheme.colorScheme.onSurface else statusColors.onInfoContainer,
          modifier = Modifier.weight(1f),
        )
      }
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
      verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      if (canUpdate && exam.workflowStatus == GradeWorkflowStatus.DRAFT) {
        OutlinedButton(
          onClick = onSubmitReview,
          modifier = Modifier
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("submit_exam_review_button"),
        ) {
          Icon(Icons.Outlined.HourglassTop, contentDescription = null, modifier = Modifier.size(AppComponentSizes.iconSm))
          Text("  إرسال للمراجعة")
        }
      }
      if (canApproveLock && exam.workflowStatus == GradeWorkflowStatus.UNDER_REVIEW) {
        OutlinedButton(
          onClick = onApproveLock,
          colors = ButtonDefaults.outlinedButtonColors(contentColor = domain.text),
          modifier = Modifier
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("approve_lock_exam_button"),
        ) {
          Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(AppComponentSizes.iconSm))
          Text("  اعتماد وقفل")
        }
        TextButton(
          onClick = onReturnDraft,
          modifier = Modifier
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("return_draft_exam_button"),
        ) {
          Text("إرجاع لمسودة")
        }
      }
      if (canApproveLock && exam.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED) {
        OutlinedButton(
          onClick = onReopenLocked,
          modifier = Modifier
            .heightIn(min = AppComponentSizes.minTouchTarget)
            .testTag("reopen_exam_button"),
        ) {
          Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(AppComponentSizes.iconSm))
          Text("  إعادة فتح موثقة")
        }
      }
    }
  }
}
