package com.iraqischool.platform.local.ui.calendar

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.CalendarDisplayItem
import com.iraqischool.platform.local.model.CalendarEventModel
import com.iraqischool.platform.local.model.CalendarEventStatus
import com.iraqischool.platform.local.model.RecurrenceRule
import com.iraqischool.platform.local.security.CalendarTasksPermissionRules
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.theme.AppBorderWidth
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens
import java.util.Locale

@Composable
fun MonthCalendarGrid(
  anchorDateIso: String,
  todayIso: String,
  items: List<CalendarDisplayItem>,
  onSelectDay: (String) -> Unit,
) {
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val statusColors = IraqiThemeTokens.statusColors
  val parsedAnchor = CalendarDateUtils.parseIsoDateOrNull(anchorDateIso)
  val monthRange = CalendarDateUtils.monthRangeOrNull(anchorDateIso)
  if (parsedAnchor == null || monthRange == null) {
    Surface(
      color = statusColors.errorContainer,
      shape = RoundedCornerShape(AppRadii.medium),
      modifier = Modifier.fillMaxWidth().testTag("calendar_month_grid_invalid_date"),
    ) {
      Text(
        text = "صيغة التاريخ المحدد غير صالحة (YYYY-MM-DD).",
        style = MaterialTheme.typography.bodySmall,
        color = statusColors.onErrorContainer,
        modifier = Modifier.padding(AppSpacing.md),
      )
    }
    return
  }
  val (monthStart, monthEnd) = monthRange
  val totalDays = CalendarDateUtils.daysInMonth(parsedAnchor.year, parsedAnchor.month)
  val leadingBlanks = CalendarDateUtils.dayOfWeekSatFirstOrNull(monthStart) ?: return
  val itemsByDate = items.groupBy { it.displayDateIso }
  val totalCells = ((leadingBlanks + totalDays + 6) / 7) * 7

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("calendar_month_grid"),
  ) {
    Column(modifier = Modifier.padding(AppSpacing.sm), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
      Row(modifier = Modifier.fillMaxWidth()) {
        CalendarDateUtils.WEEKDAY_LABELS_SAT_FIRST.forEach { dayName ->
          Text(
            text = dayName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
          )
        }
      }
      for (row in 0 until (totalCells / 7)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
          for (col in 0 until 7) {
            val cellIdx = row * 7 + col
            val dayNum = cellIdx - leadingBlanks + 1
            if (dayNum in 1..totalDays) {
              val iso = CalendarDateUtils.formatIsoDate(parsedAnchor.year, parsedAnchor.month, dayNum)
              val dayItems = itemsByDate[iso].orEmpty()
              val isSelected = iso == anchorDateIso
              val isToday = iso == todayIso
              val hasExam = dayItems.any { it is CalendarDisplayItem.LinkedExamItem }
              val hasEvent = dayItems.any { it is CalendarDisplayItem.SchoolEventItem }
              val dayDesc = buildString {
                append(iso)
                if (isToday) append(" اليوم")
                if (hasEvent) append(" يحتوي أحداث")
                if (hasExam) append(" يحتوي امتحان")
              }
              Box(
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = AppComponentSizes.minTouchTarget)
                  .clip(RoundedCornerShape(AppRadii.small))
                  .background(
                    when {
                      isSelected -> domain.softContainer
                      isToday -> statusColors.infoContainer.copy(alpha = 0.65f)
                      else -> MaterialTheme.colorScheme.surface
                    },
                  )
                  .clickable { onSelectDay(iso) }
                  .semantics { contentDescription = dayDesc }
                  .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = dayNum.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) domain.text else MaterialTheme.colorScheme.onSurface,
                  )
                  if (hasEvent || hasExam) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                      if (hasEvent) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(domain.text))
                      }
                      if (hasExam) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(statusColors.warning))
                      }
                    }
                  }
                }
              }
            } else {
              Box(modifier = Modifier.weight(1f).heightIn(min = AppComponentSizes.minTouchTarget))
            }
          }
        }
      }
      if (monthEnd.isNotEmpty()) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
          modifier = Modifier.padding(top = AppSpacing.xs, start = AppSpacing.xs),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(domain.text))
            Text("حدث مدرسي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(statusColors.warning))
            Text("امتحان مرتبط", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }
  }
}

@Composable
fun WeekCalendarStrip(
  anchorDateIso: String,
  todayIso: String,
  items: List<CalendarDisplayItem>,
  onSelectDay: (String) -> Unit,
) {
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val statusColors = IraqiThemeTokens.statusColors
  val weekRange = CalendarDateUtils.weekRangeSatFirstOrNull(anchorDateIso)
  if (weekRange == null) {
    Surface(
      color = statusColors.errorContainer,
      shape = RoundedCornerShape(AppRadii.medium),
      modifier = Modifier.fillMaxWidth().testTag("calendar_week_strip_invalid_date"),
    ) {
      Text(
        text = "صيغة التاريخ المحدد غير صالحة (YYYY-MM-DD).",
        style = MaterialTheme.typography.bodySmall,
        color = statusColors.onErrorContainer,
        modifier = Modifier.padding(AppSpacing.md),
      )
    }
    return
  }
  val (weekStart, _) = weekRange
  val itemsByDate = items.groupBy { it.displayDateIso }
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("calendar_week_strip"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(AppSpacing.sm),
      horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
      for (i in 0..6) {
        val iso = CalendarDateUtils.addDaysOrNull(weekStart, i.toLong()) ?: continue
        val dayLabel = CalendarDateUtils.parseIsoDateOrNull(iso)?.let {
          String.format(Locale.US, "%02d", it.day)
        } ?: "—"
        val isSelected = iso == anchorDateIso
        val isToday = iso == todayIso
        val count = itemsByDate[iso]?.size ?: 0
        Column(
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(AppRadii.medium))
            .background(
              when {
                isSelected -> domain.softContainer
                isToday -> statusColors.infoContainer.copy(alpha = 0.65f)
                else -> MaterialTheme.colorScheme.surface
              },
            )
            .clickable { onSelectDay(iso) }
            .padding(vertical = 6.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            CalendarDateUtils.WEEKDAY_LABELS_SAT_FIRST[i],
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) domain.text else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            dayLabel,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (isSelected) domain.text else MaterialTheme.colorScheme.onSurface,
          )
          if (count > 0) {
            Text(
              "$count",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = domain.text,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarEventCard(
  item: CalendarDisplayItem.SchoolEventItem,
  actorRole: SchoolRole,
  isBusy: Boolean = false,
  onEdit: (CalendarEventModel) -> Unit,
  onToggleArchive: (CalendarEventModel, Boolean) -> Unit,
  onDeleteRequest: (CalendarEventModel) -> Unit,
) {
  val domain = IraqiThemeTokens.domainColors.dailyFollowup
  val evt = item.event
  val canEdit = CalendarTasksPermissionRules.canEditExistingEvent(actorRole, evt.eventType, evt.createdByRole)
  val canArchive = CalendarTasksPermissionRules.canArchiveEvent(actorRole)
  val canDelete = CalendarTasksPermissionRules.canDeleteEvent(actorRole)

  Surface(
    color = if (evt.status == CalendarEventStatus.ARCHIVED) {
      MaterialTheme.colorScheme.surfaceContainerLow
    } else {
      MaterialTheme.colorScheme.surfaceContainerLowest
    },
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("calendar_event_card_${evt.id}"),
  ) {
    Column(modifier = Modifier.padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Icon(
          imageVector = Icons.Outlined.Event,
          contentDescription = null,
          tint = domain.text,
          modifier = Modifier.size(AppComponentSizes.iconMd),
        )
        Text(
          text = evt.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.weight(1f),
        )
        if (item.isRecurringInstance || evt.recurrenceRule != RecurrenceRule.NONE) {
          Icon(
            imageVector = Icons.Outlined.Repeat,
            contentDescription = "حدث متكرر",
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(AppComponentSizes.iconSm),
          )
        }
        if (evt.reminderMinutesBefore != null && !evt.reminderDismissed) {
          Icon(
            imageVector = Icons.Outlined.NotificationsActive,
            contentDescription = "تذكير مفعّل",
            tint = IraqiThemeTokens.statusColors.warning,
            modifier = Modifier.size(AppComponentSizes.iconSm),
          )
        }
      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        RoleBadgePill(evt.eventType.labelAr, containerColor = domain.softContainer, contentColor = domain.text)
        RoleBadgePill(
          label = evt.status.labelAr,
          containerColor = if (evt.status == CalendarEventStatus.ARCHIVED) {
            MaterialTheme.colorScheme.surfaceContainerHigh
          } else {
            IraqiThemeTokens.statusColors.successContainer
          },
          contentColor = if (evt.status == CalendarEventStatus.ARCHIVED) {
            MaterialTheme.colorScheme.onSurfaceVariant
          } else {
            IraqiThemeTokens.statusColors.onSuccessContainer
          },
        )
        if (evt.gradeLevelName != null) {
          RoleBadgePill(
            label = if (evt.sectionName != null) "${evt.gradeLevelName} - ${evt.sectionName}" else evt.gradeLevelName,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          )
        }
      }
      val timeLabel = if (evt.isAllDay) "طوال اليوم" else "${evt.startTimeHm ?: ""} – ${evt.endTimeHm ?: ""}"
      Text(
        "${item.displayDateIso} • $timeLabel${evt.location.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (evt.description.isNotBlank()) {
        Text(evt.description, style = MaterialTheme.typography.bodySmall)
      }
      if (evt.recurrenceRule != RecurrenceRule.NONE) {
        Text(
          "التكرار: ${evt.recurrenceRule.labelAr}${evt.recurrenceEndDateIso?.let { " حتى $it" } ?: ""}",
          style = MaterialTheme.typography.labelSmall,
          color = domain.text,
        )
      }
      if (canEdit || canArchive || canDelete) {
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
          if (canEdit) {
            IconButton(onClick = { onEdit(evt) }, enabled = !isBusy, modifier = Modifier.testTag("edit_event_${evt.id}")) {
              Icon(Icons.Outlined.Edit, contentDescription = "تعديل الحدث ${evt.title}")
            }
          }
          if (canArchive) {
            val archiving = evt.status == CalendarEventStatus.ACTIVE
            IconButton(onClick = { onToggleArchive(evt, archiving) }, enabled = !isBusy, modifier = Modifier.testTag("archive_event_${evt.id}")) {
              Icon(
                if (archiving) Icons.Outlined.Archive else Icons.Outlined.Unarchive,
                contentDescription = if (archiving) "أرشفة الحدث ${evt.title}" else "استعادة الحدث ${evt.title}",
              )
            }
          }
          if (canDelete) {
            IconButton(onClick = { onDeleteRequest(evt) }, enabled = !isBusy, modifier = Modifier.testTag("delete_event_${evt.id}")) {
              Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = if (evt.recurrenceRule != RecurrenceRule.NONE) {
                  "حذف سلسلة الحدث المتكرر ${evt.title}"
                } else {
                  "حذف الحدث ${evt.title}"
                },
                tint = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkedExamCalendarCard(exam: CalendarDisplayItem.LinkedExamItem) {
  val statusColors = IraqiThemeTokens.statusColors
  Surface(
    color = statusColors.warningContainer.copy(alpha = 0.45f),
    shape = RoundedCornerShape(AppRadii.card),
    border = BorderStroke(AppBorderWidth.hairline, statusColors.warning.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth().testTag("linked_exam_card_${exam.examId}"),
  ) {
    Column(modifier = Modifier.padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Icon(
          imageVector = Icons.Outlined.School,
          contentDescription = null,
          tint = statusColors.onWarningContainer,
          modifier = Modifier.size(AppComponentSizes.iconMd),
        )
        Text(
          text = exam.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
        RoleBadgePill("امتحان مرتبط", statusColors.warningContainer, statusColors.onWarningContainer)
        RoleBadgePill(exam.examType.labelAr)
        RoleBadgePill(exam.workflowStatus.labelAr)
      }
      val maxScoreLabel = if (exam.maxScore.isFinite()) exam.maxScore.toInt().toString() else "—"
      Text(
        "${exam.displayDateIso} • ${exam.subjectName} • ${exam.gradeLevelName} (${exam.sectionName}) • من $maxScoreLabel",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        "عرض مباشر من جدول الامتحانات دون نسخ متعارضة — للتعديل افتح قسم الدرجات والامتحانات.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
