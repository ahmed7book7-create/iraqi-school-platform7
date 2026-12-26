package com.iraqischool.platform.local.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import com.iraqischool.platform.local.ui.ArabicDatePickerMath
import com.iraqischool.platform.local.ui.UnifiedArabicDateField
import androidx.compose.material3.Text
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
import com.iraqischool.platform.local.ui.SafeAlertDialogFrame
import com.iraqischool.platform.local.ui.SafeDialogCancelButton
import com.iraqischool.platform.local.ui.SafeDialogErrorBanner
import com.iraqischool.platform.local.ui.SafeDialogSaveButton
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
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  val recordKey = existing?.id ?: "new"
  val allowedTypes = remember(actorRole) {
    CalendarEventType.entries.filter { CalendarTasksPermissionRules.canCreateOrManageEventType(actorRole, it) }
  }
  val defaultYearId = existing?.academicYearId
    ?: academicYears.firstOrNull { it.isCurrent }?.id
    ?: academicYears.firstOrNull()?.id.orEmpty()

  var title by remember(recordKey) { mutableStateOf(existing?.title.orEmpty()) }
  var description by remember(recordKey) { mutableStateOf(existing?.description.orEmpty()) }
  var location by remember(recordKey) { mutableStateOf(existing?.location.orEmpty()) }
  var eventType by remember(recordKey) {
    mutableStateOf(
      existing?.eventType?.takeIf { it in allowedTypes }
        ?: allowedTypes.firstOrNull()
        ?: CalendarEventType.SCHOOL_EVENT,
    )
  }
  var yearId by remember(recordKey) { mutableStateOf(defaultYearId) }
  var gradeId by remember(recordKey) { mutableStateOf(existing?.gradeLevelId) }
  var sectionId by remember(recordKey) { mutableStateOf(existing?.sectionId) }
  var startDate by remember(recordKey) { mutableStateOf(existing?.startDateIso ?: defaultDateIso) }
  var endDate by remember(recordKey) { mutableStateOf(existing?.endDateIso ?: defaultDateIso) }
  var isAllDay by remember(recordKey) { mutableStateOf(existing?.isAllDay ?: true) }
  var startTime by remember(recordKey) { mutableStateOf(existing?.startTimeHm ?: "08:30") }
  var endTime by remember(recordKey) { mutableStateOf(existing?.endTimeHm ?: "10:00") }
  var recurrence by remember(recordKey) { mutableStateOf(existing?.recurrenceRule ?: RecurrenceRule.NONE) }
  var recurrenceEnd by remember(recordKey) { mutableStateOf(existing?.recurrenceEndDateIso.orEmpty()) }
  var reminderMinutes by remember(recordKey) { mutableStateOf(existing?.reminderMinutesBefore) }
  var localErrorAr by remember(recordKey) { mutableStateOf<String?>(null) }

  val filteredSections = remember(sections, yearId, gradeId) {
    sections.filter { sec ->
      !sec.isArchived &&
        sec.academicYearId == yearId &&
        (gradeId == null || sec.gradeLevelId == gradeId)
    }
  }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(if (existing == null) "إضافة حدث مدرسي" else "تعديل الحدث المدرسي") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SafeDialogErrorBanner(localErrorAr ?: externalErrorAr)
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          enabled = !isSaving,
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
          enabled = !isSaving,
        )
        OutlinedTextField(
          value = location,
          onValueChange = { location = it },
          enabled = !isSaving,
          label = { Text("الموقع (اختياري)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          enabled = !isSaving,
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
          enabled = !isSaving,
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
          enabled = !isSaving,
        )
        SimpleDropdownField(
          label = "الشعبة (اختياري)",
          selectedText = filteredSections.firstOrNull { it.id == sectionId }?.let { "${it.gradeLevelNameAr} - ${it.nameAr}" } ?: "كل الشعب",
          options = listOf<SectionModel?>(null) + filteredSections,
          optionLabel = { it?.let { s -> "${s.gradeLevelNameAr} - ${s.nameAr}" } ?: "كل الشعب" },
          onSelect = { sectionId = it?.id },
          enabled = !isSaving,
        )
        UnifiedArabicDateField(
          value = startDate,
          onValueChange = { startDate = it; localErrorAr = null },
          enabled = !isSaving,
          label = "تاريخ البداية",
          fieldTestTag = "event_start_date_input",
        )
        UnifiedArabicDateField(
          value = endDate,
          onValueChange = { endDate = it; localErrorAr = null },
          enabled = !isSaving,
          label = "تاريخ النهاية",
          minDateIso = startDate,
          fieldTestTag = "event_end_date_input",
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = isAllDay, enabled = !isSaving, onCheckedChange = { isAllDay = it })
          Text("طوال اليوم")
        }
        if (!isAllDay) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = startTime,
              onValueChange = { startTime = it },
              enabled = !isSaving,
              label = { Text("البداية HH:mm") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = endTime,
              onValueChange = { endTime = it },
              enabled = !isSaving,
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
          enabled = !isSaving,
        )
        if (recurrence != RecurrenceRule.NONE) {
          UnifiedArabicDateField(
            value = recurrenceEnd,
            onValueChange = { recurrenceEnd = it; localErrorAr = null },
            enabled = !isSaving,
            isOptional = true,
            label = "تاريخ نهاية التكرار (اختياري)",
            placeholder = "بدون تاريخ انتهاء",
            minDateIso = startDate,
            fieldTestTag = "event_recurrence_end_input",
          )
        }
        SimpleDropdownField(
          label = "تذكير محلي داخل التطبيق",
          selectedText = CalendarDateUtils.formatReminderOffsetAr(reminderMinutes),
          options = REMINDER_OPTIONS,
          optionLabel = { CalendarDateUtils.formatReminderOffsetAr(it) },
          onSelect = { reminderMinutes = it },
          enabled = !isSaving,
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "حفظ",
        isSaving = isSaving,
        onClick = {
          if (isSaving) return@SafeDialogSaveButton
          val startErr = ArabicDatePickerMath.buildValidationErrorAr(startDate)
          val endErr = ArabicDatePickerMath.buildValidationErrorAr(endDate, minDateIso = startDate)
          val recErr = if (recurrence != RecurrenceRule.NONE && recurrenceEnd.isNotBlank()) {
            ArabicDatePickerMath.buildValidationErrorAr(recurrenceEnd, minDateIso = startDate)
          } else {
            null
          }
          when {
            startDate.isBlank() -> localErrorAr = "يرجى اختيار تاريخ بداية الحدث."
            startErr != null -> localErrorAr = startErr
            endDate.isBlank() -> localErrorAr = "يرجى اختيار تاريخ نهاية الحدث."
            endErr != null -> localErrorAr = endErr
            recErr != null -> localErrorAr = "تاريخ نهاية التكرار غير صالح: $recErr"
            else -> {
              localErrorAr = null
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
            }
          }
        },
        modifier = Modifier.testTag("event_save_button"),
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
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
  isSaving: Boolean = false,
  externalErrorAr: String? = null,
) {
  val recordKey = existing?.id ?: "new"
  val assignableProfiles = remember(staffProfiles, actorRole) {
    staffProfiles.filter { it.isActive && CalendarTasksPermissionRules.canAssignTaskTo(actorRole, it.role) }
  }
  val defaultYearId = existing?.academicYearId
    ?: academicYears.firstOrNull { it.isCurrent }?.id

  var title by remember(recordKey) { mutableStateOf(existing?.title.orEmpty()) }
  var description by remember(recordKey) { mutableStateOf(existing?.description.orEmpty()) }
  var assigneeId by remember(recordKey) {
    mutableStateOf(
      existing?.assigneeProfileId?.takeIf { id -> assignableProfiles.any { it.id == id } }
        ?: assignableProfiles.firstOrNull()?.id.orEmpty(),
    )
  }
  var dueDate by remember(recordKey) { mutableStateOf(existing?.dueDateIso ?: defaultDateIso) }
  var dueTime by remember(recordKey) { mutableStateOf(existing?.dueTimeHm.orEmpty()) }
  var priority by remember(recordKey) { mutableStateOf(existing?.priority ?: TaskPriority.MEDIUM) }
  var status by remember(recordKey) { mutableStateOf(existing?.status ?: TaskStatus.NEW) }
  var reminderMinutes by remember(recordKey) { mutableStateOf(existing?.reminderMinutesBefore) }

  SafeAlertDialogFrame(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text(if (existing == null) "إضافة مهمة جديدة" else "تعديل المهمة") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SafeDialogErrorBanner(externalErrorAr)
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          enabled = !isSaving,
          label = { Text("عنوان المهمة") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("task_title_input"),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          enabled = !isSaving,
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
          enabled = !isSaving,
        )
        UnifiedArabicDateField(
          value = dueDate,
          onValueChange = { dueDate = it },
          enabled = !isSaving,
          label = "تاريخ الاستحقاق",
          fieldTestTag = "task_due_date_input",
        )
        OutlinedTextField(
          value = dueTime,
          onValueChange = { dueTime = it },
          enabled = !isSaving,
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
          enabled = !isSaving,
        )
        SimpleDropdownField(
          label = "الحالة",
          selectedText = status.labelAr,
          options = TaskStatus.entries,
          optionLabel = { it.labelAr },
          onSelect = { status = it },
          enabled = !isSaving,
        )
        SimpleDropdownField(
          label = "تذكير محلي داخل التطبيق",
          selectedText = CalendarDateUtils.formatReminderOffsetAr(reminderMinutes),
          options = REMINDER_OPTIONS,
          optionLabel = { CalendarDateUtils.formatReminderOffsetAr(it) },
          onSelect = { reminderMinutes = it },
          enabled = !isSaving,
        )
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "حفظ",
        isSaving = isSaving,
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
      )
    },
    dismissButton = { SafeDialogCancelButton(isSaving = isSaving, onDismiss = onDismiss) },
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
  enabled: Boolean = true,
) {
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(
    expanded = expanded && enabled,
    onExpandedChange = { if (enabled) expanded = !expanded },
  ) {
    OutlinedTextField(
      value = selectedText,
      onValueChange = {},
      readOnly = true,
      enabled = enabled,
      label = { Text(label) },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      modifier = Modifier
        .fillMaxWidth()
        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
    )
    ExposedDropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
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
