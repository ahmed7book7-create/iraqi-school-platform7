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

@Composable
fun MonthCalendarGrid(
  anchorDateIso: String,
  todayIso: String,
  items: List<CalendarDisplayItem>,
  onSelectDay: (String) -> Unit,
) {
  val (monthStart, monthEnd) = CalendarDateUtils.monthRange(anchorDateIso)
  val totalDays = CalendarDateUtils.daysInMonth(
    monthStart.substring(0, 4).toInt(),
    monthStart.substring(5, 7).toInt(),
  )
  val leadingBlanks = CalendarDateUtils.dayOfWeekSatFirst(monthStart)
  val itemsByDate = items.groupBy { it.displayDateIso }
  val totalCells = ((leadingBlanks + totalDays + 6) / 7) * 7

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("calendar_month_grid"),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
              val iso = "${monthStart.substring(0, 8)}%02d".format(dayNum)
              val dayItems = itemsByDate[iso].orEmpty()
              val isSelected = iso == anchorDateIso
              val isToday = iso == todayIso
              val hasExam = dayItems.any { it is CalendarDisplayItem.LinkedExamItem }
              val hasEvent = dayItems.any { it is CalendarDisplayItem.SchoolEventItem }
              Box(
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .clip(MaterialTheme.shapes.small)
                  .background(
                    when {
                      isSelected -> MaterialTheme.colorScheme.primaryContainer
                      isToday -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                      else -> MaterialTheme.colorScheme.surface
                    },
                  )
                  .clickable { onSelectDay(iso) }
                  .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = dayNum.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                  )
                  if (hasEvent || hasExam) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                      if (hasEvent) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                      }
                      if (hasExam) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
                      }
                    }
                  }
                }
              }
            } else {
              Box(modifier = Modifier.weight(1f).heightIn(min = 48.dp))
            }
          }
        }
      }
      if (monthEnd.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            Text("حدث مدرسي", style = MaterialTheme.typography.labelSmall)
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
            Text("امتحان مرتبط (القسم 5)", style = MaterialTheme.typography.labelSmall)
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
  val (weekStart, _) = CalendarDateUtils.weekRangeSatFirst(anchorDateIso)
  val itemsByDate = items.groupBy { it.displayDateIso }
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("calendar_week_strip"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(8.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      for (i in 0..6) {
        val iso = CalendarDateUtils.addDays(weekStart, i.toLong())
        val isSelected = iso == anchorDateIso
        val isToday = iso == todayIso
        val count = itemsByDate[iso]?.size ?: 0
        Column(
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 56.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(
              when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer
                isToday -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.surface
              },
            )
            .clickable { onSelectDay(iso) }
            .padding(vertical = 6.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(CalendarDateUtils.WEEKDAY_LABELS_SAT_FIRST[i], style = MaterialTheme.typography.labelSmall)
          Text(iso.substring(8, 10), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          if (count > 0) {
            Text("$count", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
  onEdit: (CalendarEventModel) -> Unit,
  onToggleArchive: (CalendarEventModel, Boolean) -> Unit,
  onDelete: (CalendarEventModel) -> Unit,
) {
  val evt = item.event
  val canEdit = CalendarTasksPermissionRules.canEditExistingEvent(actorRole, evt.eventType, evt.createdByRole)
  val canArchive = CalendarTasksPermissionRules.canArchiveEvent(actorRole)
  val canDelete = CalendarTasksPermissionRules.canDeleteEvent(actorRole)

  Surface(
    color = if (evt.status == CalendarEventStatus.ARCHIVED) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().testTag("calendar_event_card_${evt.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.Event, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(evt.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (item.isRecurringInstance || evt.recurrenceRule != RecurrenceRule.NONE) {
          Icon(Icons.Outlined.Repeat, contentDescription = "حدث متكرر", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
        }
        if (evt.reminderMinutesBefore != null && !evt.reminderDismissed) {
          Icon(Icons.Outlined.NotificationsActive, contentDescription = "تذكير مفعّل", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
        }
      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RoleBadgePill(evt.eventType.labelAr)
        RoleBadgePill(
          label = evt.status.labelAr,
          containerColor = if (evt.status == CalendarEventStatus.ARCHIVED) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primaryContainer,
          contentColor = if (evt.status == CalendarEventStatus.ARCHIVED) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer,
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
      Text("${item.displayDateIso} • $timeLabel${evt.location.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      if (evt.description.isNotBlank()) {
        Text(evt.description, style = MaterialTheme.typography.bodySmall)
      }
      if (evt.recurrenceRule != RecurrenceRule.NONE) {
        Text("التكرار: ${evt.recurrenceRule.labelAr}${evt.recurrenceEndDateIso?.let { " حتى $it" } ?: ""}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
      }
      if (canEdit || canArchive || canDelete) {
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
          if (canEdit) {
            IconButton(onClick = { onEdit(evt) }, modifier = Modifier.testTag("edit_event_${evt.id}")) {
              Icon(Icons.Outlined.Edit, contentDescription = "تعديل الحدث")
            }
          }
          if (canArchive) {
            val archiving = evt.status == CalendarEventStatus.ACTIVE
            IconButton(onClick = { onToggleArchive(evt, archiving) }, modifier = Modifier.testTag("archive_event_${evt.id}")) {
              Icon(
                if (archiving) Icons.Outlined.Archive else Icons.Outlined.Unarchive,
                contentDescription = if (archiving) "أرشفة الحدث" else "استعادة الحدث",
              )
            }
          }
          if (canDelete) {
            IconButton(onClick = { onDelete(evt) }, modifier = Modifier.testTag("delete_event_${evt.id}")) {
              Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف الحدث", tint = MaterialTheme.colorScheme.error)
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
  Surface(
    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.38f),
    shape = MaterialTheme.shapes.large,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth().testTag("linked_exam_card_${exam.examId}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.School, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(20.dp))
        Text(exam.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RoleBadgePill("امتحان مرتبط • القسم 5", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        RoleBadgePill(exam.examType.labelAr)
        RoleBadgePill(exam.workflowStatus.labelAr)
      }
      Text(
        "${exam.displayDateIso} • ${exam.subjectName} • ${exam.gradeLevelName} (${exam.sectionName}) • من ${exam.maxScore.toInt()}",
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
