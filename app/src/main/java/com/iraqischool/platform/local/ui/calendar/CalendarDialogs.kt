package com.iraqischool.platform.local.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.repository.CalendarEventInput
import com.iraqischool.platform.local.data.repository.SchoolTaskInput
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.CalendarEventModel
import com.iraqischool.platform.local.model.CalendarEventType
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.LocalRoleProfile
import com.iraqischool.platform.local.model.RecurrenceRule
import com.iraqischool.platform.local.model.SchoolTaskModel
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.TaskPriority
import com.iraqischool.platform.local.model.TaskStatus
import com.iraqischool.platform.local.security.CalendarTasksPermissionRules
import com.iraqischool.platform.ui.arabicLabel

private val REMINDER_OPTIONS: List<Int?> = listOf(null, 0, 15, 30, 60, 1440)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarEventFormDialog(
  existing: CalendarEventModel?,
  defaultDateIso: String,
  actorRole: SchoolRole,
  academicYears: List<LocalAcademicYear>,
  gradeLevels: List<GradeLevelModel>,
  sections: List<SectionModel>,
  onDismiss: () -> Unit,
  onSave: (CalendarEventInput) -> Unit,
) {
  val allowedTypes = remember(actorRole) {
    CalendarEventType.entries.filter { CalendarTasksPermissionRules.canCreateOrManageEventType(actorRole, it) }
  }
  val defaultYearId = existing?.academicYearId
    ?: academicYears.firstOrNull { it.isCurrent }?.id
    ?: academicYears.firstOrNull()?.id.orEmpty()

  var title by remember { mutableStateOf(existing?.title.orEmpty()) }
  var description by remember { mutableStateOf(existing?.description.orEmpty()) }
  var location by remember { mutableStateOf(existing?.location.orEmpty()) }
  var eventType by remember {
    mutableStateOf(
      existing?.eventType?.takeIf { it in allowedTypes }
        ?: allowedTypes.firstOrNull()
        ?: CalendarEventType.SCHOOL_EVENT,
    )
  }
  var yearId by remember { mutableStateOf(defaultYearId) }
  var gradeId by remember { mutableStateOf(existing?.gradeLevelId) }
  var sectionId by remember { mutableStateOf(existing?.sectionId) }
  var startDate by remember { mutableStateOf(existing?.startDateIso ?: defaultDateIso) }
  var endDate by remember { mutableStateOf(existing?.endDateIso ?: defaultDateIso) }
  var isAllDay by remember { mutableStateOf(existing?.isAllDay ?: true) }
  var startTime by remember { mutableStateOf(existing?.startTimeHm ?: "08:30") }
  var endTime by remember { mutableStateOf(existing?.endTimeHm ?: "10:00") }
  var recurrence by remember { mutableStateOf(existing?.recurrenceRule ?: RecurrenceRule.NONE) }
  var recurrenceEnd by remember { mutableStateOf(existing?.recurrenceEndDateIso.orEmpty()) }
  var reminderMinutes by remember { mutableStateOf(existing?.reminderMinutesBefore) }

  val filteredSections = remember(sections, yearId, gradeId) {
    sections.filter { sec ->
      !sec.isArchived &&
        sec.academicYearId == yearId &&
        (gradeId == null || sec.gradeLevelId == gradeId)
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing == null) "إضافة حدث مدرسي" else "تعديل الحدث المدرسي") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("عنوان الحدث") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("event_title_input"),
        )
        SimpleDropdownField(
          label = "نوع الحدث",
          selectedText = eventType.labelAr,
          options = allowedTypes,
          optionLabel = { it.labelAr },
          onSelect = { eventType = it },
        )
        OutlinedTextField(
          value = location,
          onValueChange = { location = it },
          label = { Text("الموقع (اختياري)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("الوصف (اختياري)") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
        SimpleDropdownField(
          label = "العام الدراسي",
          selectedText = academicYears.firstOrNull { it.id == yearId }?.label ?: "غير محدد",
          options = academicYears,
          optionLabel = { it.label },
          onSelect = {
            yearId = it.id
            if (sectionId != null && sections.firstOrNull { s -> s.id == sectionId }?.academicYearId != it.id) {
              sectionId = null
            }
          },
        )
        SimpleDropdownField(
          label = "الصف (اختياري)",
          selectedText = gradeLevels.firstOrNull { it.id == gradeId }?.nameAr ?: "عموم المدرسة",
          options = listOf<GradeLevelModel?>(null) + gradeLevels.filter { !it.isArchived },
          optionLabel = { it?.nameAr ?: "عموم المدرسة" },
          onSelect = {
            gradeId = it?.id
            if (sectionId != null && it != null && sections.firstOrNull { s -> s.id == sectionId }?.gradeLevelId != it.id) {
              sectionId = null
            }
          },
        )
        SimpleDropdownField(
          label = "الشعبة (اختياري)",
          selectedText = filteredSections.firstOrNull { it.id == sectionId }?.let { "${it.gradeLevelNameAr} - ${it.nameAr}" } ?: "كل الشعب",
          options = listOf<SectionModel?>(null) + filteredSections,
          optionLabel = { it?.let { s -> "${s.gradeLevelNameAr} - ${s.nameAr}" } ?: "كل الشعب" },
          onSelect = { sectionId = it?.id },
        )
        OutlinedTextField(
          value = startDate,
          onValueChange = { startDate = it },
          label = { Text("تاريخ البداية (YYYY-MM-DD)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("event_start_date_input"),
        )
        OutlinedTextField(
          value = endDate,
          onValueChange = { endDate = it },
          label = { Text("تاريخ النهاية (YYYY-MM-DD)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("event_end_date_input"),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = isAllDay, onCheckedChange = { isAllDay = it })
          Text("طوال اليوم")
        }
        if (!isAllDay) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = startTime,
              onValueChange = { startTime = it },
              label = { Text("البداية HH:mm") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = endTime,
              onValueChange = { endTime = it },
              label = { Text("النهاية HH:mm") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
        }
        SimpleDropdownField(
          label = "التكرار",
          selectedText = recurrence.labelAr,
          options = RecurrenceRule.entries,
          optionLabel = { it.labelAr },
          onSelect = { recurrence = it },
        )
        if (recurrence != RecurrenceRule.NONE) {
          OutlinedTextField(
            value = recurrenceEnd,
            onValueChange = { recurrenceEnd = it },
            label = { Text("تاريخ نهاية التكرار (اختياري)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        SimpleDropdownField(
          label = "تذكير محلي داخل التطبيق",
          selectedText = CalendarDateUtils.formatReminderOffsetAr(reminderMinutes),
          options = REMINDER_OPTIONS,
          optionLabel = { CalendarDateUtils.formatReminderOffsetAr(it) },
          onSelect = { reminderMinutes = it },
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            CalendarEventInput(
              academicYearId = yearId,
              gradeLevelId = gradeId,
              sectionId = sectionId,
              title = title,
              description = description,
              eventType = eventType,
              location = location,
              startDateIso = startDate,
              endDateIso = endDate,
              startTimeHm = if (isAllDay) null else startTime,
              endTimeHm = if (isAllDay) null else endTime,
              isAllDay = isAllDay,
              recurrenceRule = recurrence,
              recurrenceEndDateIso = recurrenceEnd.takeIf { it.isNotBlank() },
              reminderMinutesBefore = reminderMinutes,
            ),
          )
        },
        modifier = Modifier.testTag("event_save_button"),
      ) { Text("حفظ") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SchoolTaskFormDialog(
  existing: SchoolTaskModel?,
  defaultDateIso: String,
  actorRole: SchoolRole,
  academicYears: List<LocalAcademicYear>,
  staffProfiles: List<LocalRoleProfile>,
  onDismiss: () -> Unit,
  onSave: (SchoolTaskInput) -> Unit,
) {
  val assignableProfiles = remember(staffProfiles, actorRole) {
    staffProfiles.filter { it.isActive && CalendarTasksPermissionRules.canAssignTaskTo(actorRole, it.role) }
  }
  val defaultYearId = existing?.academicYearId
    ?: academicYears.firstOrNull { it.isCurrent }?.id

  var title by remember { mutableStateOf(existing?.title.orEmpty()) }
  var description by remember { mutableStateOf(existing?.description.orEmpty()) }
  var assigneeId by remember {
    mutableStateOf(
      existing?.assigneeProfileId?.takeIf { id -> assignableProfiles.any { it.id == id } }
        ?: assignableProfiles.firstOrNull()?.id.orEmpty(),
    )
  }
  var dueDate by remember { mutableStateOf(existing?.dueDateIso ?: defaultDateIso) }
  var dueTime by remember { mutableStateOf(existing?.dueTimeHm.orEmpty()) }
  var priority by remember { mutableStateOf(existing?.priority ?: TaskPriority.MEDIUM) }
  var status by remember { mutableStateOf(existing?.status ?: TaskStatus.NEW) }
  var reminderMinutes by remember { mutableStateOf(existing?.reminderMinutesBefore) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing == null) "إضافة مهمة جديدة" else "تعديل المهمة") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("عنوان المهمة") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("task_title_input"),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("الوصف (اختياري)") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
        SimpleDropdownField(
          label = "المسؤول عن المهمة",
          selectedText = assignableProfiles.firstOrNull { it.id == assigneeId }?.let { "${it.displayName} (${it.role.arabicLabel()})" } ?: "اختر المسؤول",
          options = assignableProfiles,
          optionLabel = { "${it.displayName} (${it.role.arabicLabel()})" },
          onSelect = { assigneeId = it.id },
        )
        OutlinedTextField(
          value = dueDate,
          onValueChange = { dueDate = it },
          label = { Text("تاريخ الاستحقاق (YYYY-MM-DD)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("task_due_date_input"),
        )
        OutlinedTextField(
          value = dueTime,
          onValueChange = { dueTime = it },
          label = { Text("وقت الاستحقاق HH:mm (اختياري)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        SimpleDropdownField(
          label = "الأولوية",
          selectedText = priority.labelAr,
          options = TaskPriority.entries,
          optionLabel = { it.labelAr },
          onSelect = { priority = it },
        )
        SimpleDropdownField(
          label = "الحالة",
          selectedText = status.labelAr,
          options = TaskStatus.entries,
          optionLabel = { it.labelAr },
          onSelect = { status = it },
        )
        SimpleDropdownField(
          label = "تذكير محلي داخل التطبيق",
          selectedText = CalendarDateUtils.formatReminderOffsetAr(reminderMinutes),
          options = REMINDER_OPTIONS,
          optionLabel = { CalendarDateUtils.formatReminderOffsetAr(it) },
          onSelect = { reminderMinutes = it },
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            SchoolTaskInput(
              academicYearId = defaultYearId,
              title = title,
              description = description,
              assigneeProfileId = assigneeId,
              dueDateIso = dueDate,
              dueTimeHm = dueTime.takeIf { it.isNotBlank() },
              priority = priority,
              status = status,
              reminderMinutesBefore = reminderMinutes,
            ),
          )
        },
        modifier = Modifier.testTag("task_save_button"),
      ) { Text("حفظ") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("إلغاء") }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SimpleDropdownField(
  label: String,
  selectedText: String,
  options: List<T>,
  optionLabel: (T) -> String,
  onSelect: (T) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
    OutlinedTextField(
      value = selectedText,
      onValueChange = {},
      readOnly = true,
      label = { Text(label) },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      modifier = Modifier
        .fillMaxWidth()
        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
    )
    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      options.forEach { opt ->
        DropdownMenuItem(
          text = { Text(optionLabel(opt)) },
          onClick = {
            onSelect(opt)
            expanded = false
          },
        )
      }
    }
  }
}
