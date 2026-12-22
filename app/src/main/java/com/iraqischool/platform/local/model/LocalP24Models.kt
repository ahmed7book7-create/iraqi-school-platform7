package com.iraqischool.platform.local.model

import com.iraqischool.platform.core.model.SchoolRole

enum class CalendarViewMode(val labelAr: String) {
  DAY("اليوم"),
  WEEK("الأسبوع"),
  MONTH("الشهر"),
}

enum class CalendarEventType(val labelAr: String) {
  SCHOOL_EVENT("مناسبة مدرسية"),
  HOLIDAY("عطلة رسمية"),
  ACADEMIC_LEAVE("إجازة دراسية"),
  MEETING("اجتماع"),
  ACTIVITY("نشاط مدرسي"),
  EXAM_DEADLINE("موعد امتحان / تسليم"),
}

enum class CalendarEventStatus(val labelAr: String) {
  ACTIVE("نشط"),
  ARCHIVED("مؤرشف"),
}

enum class RecurrenceRule(val labelAr: String) {
  NONE("بدون تكرار"),
  DAILY("يومياً"),
  WEEKLY("أسبوعياً"),
  MONTHLY("شهرياً"),
}

enum class TaskPriority(val labelAr: String, val sortWeight: Int) {
  URGENT("عاجلة", 0),
  HIGH("عالية", 1),
  MEDIUM("متوسطة", 2),
  LOW("منخفضة", 3),
}

enum class TaskStatus(val labelAr: String) {
  NEW("جديدة"),
  IN_PROGRESS("قيد التنفيذ"),
  COMPLETED("مكتملة"),
  CANCELLED("ملغاة"),
}

enum class TaskFilterPreset(val labelAr: String) {
  ALL("الكل"),
  OVERDUE("متأخرة"),
  ACTIVE("نشطة"),
  COMPLETED("مكتملة"),
  CANCELLED("ملغاة"),
}

enum class ReminderSourceType(val labelAr: String) {
  CALENDAR_EVENT("حدث مدرسي"),
  SCHOOL_TASK("مهمة"),
}

enum class ReminderUrgency(val labelAr: String, val sortWeight: Int) {
  OVERDUE("متأخر", 0),
  TODAY("اليوم", 1),
  UPCOMING("قريب", 2),
}

data class CalendarEventModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String,
  val academicYearLabel: String,
  val gradeLevelId: String?,
  val gradeLevelName: String?,
  val sectionId: String?,
  val sectionName: String?,
  val title: String,
  val description: String,
  val eventType: CalendarEventType,
  val location: String,
  val startDateIso: String,
  val endDateIso: String,
  val startTimeHm: String?,
  val endTimeHm: String?,
  val isAllDay: Boolean,
  val recurrenceRule: RecurrenceRule,
  val recurrenceEndDateIso: String?,
  val status: CalendarEventStatus,
  val reminderMinutesBefore: Int?,
  val reminderDismissed: Boolean,
  val createdByProfileId: String,
  val createdByRole: SchoolRole,
  val isDemoData: Boolean,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

sealed interface CalendarDisplayItem {
  val key: String
  val displayDateIso: String
  val title: String
  val sortTimeHm: String

  data class SchoolEventItem(
    val event: CalendarEventModel,
    override val displayDateIso: String,
    val isRecurringInstance: Boolean,
  ) : CalendarDisplayItem {
    override val key: String = "evt_${event.id}_$displayDateIso"
    override val title: String = event.title
    override val sortTimeHm: String = if (event.isAllDay) "00:00" else (event.startTimeHm ?: "00:00")
  }

  data class LinkedExamItem(
    val examId: String,
    override val title: String,
    val examType: ExamType,
    override val displayDateIso: String,
    val academicYearId: String,
    val gradeLevelId: String,
    val gradeLevelName: String,
    val sectionId: String,
    val sectionName: String,
    val subjectName: String,
    val maxScore: Double,
    val workflowStatus: GradeWorkflowStatus,
  ) : CalendarDisplayItem {
    override val key: String = "exam_$examId"
    override val sortTimeHm: String = "08:00"
  }
}

data class SchoolTaskModel(
  val id: String,
  val schoolId: String,
  val academicYearId: String?,
  val academicYearLabel: String?,
  val title: String,
  val description: String,
  val assigneeProfileId: String,
  val assigneeName: String,
  val assigneeRole: SchoolRole,
  val createdDateIso: String,
  val dueDateIso: String,
  val dueTimeHm: String?,
  val priority: TaskPriority,
  val status: TaskStatus,
  val reminderMinutesBefore: Int?,
  val reminderDismissed: Boolean,
  val isArchived: Boolean,
  val completedAtEpochMs: Long?,
  val createdByProfileId: String,
  val createdByRole: SchoolRole,
  val isDemoData: Boolean,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
) {
  fun isOverdue(todayIso: String): Boolean =
    !isArchived &&
      (status == TaskStatus.NEW || status == TaskStatus.IN_PROGRESS) &&
      dueDateIso < todayIso

  fun statusLabelAr(todayIso: String): String =
    if (isOverdue(todayIso)) "متأخرة (${status.labelAr})" else status.labelAr
}

data class TaskSummaryStats(
  val totalCount: Int = 0,
  val newCount: Int = 0,
  val inProgressCount: Int = 0,
  val completedCount: Int = 0,
  val cancelledCount: Int = 0,
  val overdueCount: Int = 0,
) {
  companion object {
    fun compute(tasks: List<SchoolTaskModel>, todayIso: String): TaskSummaryStats =
      TaskSummaryStats(
        totalCount = tasks.size,
        newCount = tasks.count { it.status == TaskStatus.NEW && !it.isArchived },
        inProgressCount = tasks.count { it.status == TaskStatus.IN_PROGRESS && !it.isArchived },
        completedCount = tasks.count { it.status == TaskStatus.COMPLETED },
        cancelledCount = tasks.count { it.status == TaskStatus.CANCELLED },
        overdueCount = tasks.count { it.isOverdue(todayIso) },
      )
  }
}

data class LocalReminderItem(
  val id: String,
  val sourceType: ReminderSourceType,
  val sourceId: String,
  val title: String,
  val subtitleAr: String,
  val targetDateIso: String,
  val targetTimeHm: String?,
  val reminderMinutesBefore: Int,
  val urgency: ReminderUrgency,
)

/**
 * Pure Kotlin ISO date/time utilities safe on API 24+ (no `java.time` desugaring dependency).
 */
object CalendarDateUtils {
  private val TIME_HM_REGEX = Regex("""^([01]\d|2[0-3]):([0-5]\d)$""")
  private const val MAX_RECURRENCE_OCCURRENCES = 180

  val WEEKDAY_LABELS_SAT_FIRST = listOf("سبت", "أحد", "اثن", "ثلا", "أرب", "خمي", "جمع")

  val MONTH_NAMES_AR = listOf(
    "كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران",
    "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول",
  )

  fun isValidTimeHm(raw: String): Boolean = TIME_HM_REGEX.matches(raw.trim())

  fun isTimeAfter(startHm: String, endHm: String): Boolean {
    if (!isValidTimeHm(startHm) || !isValidTimeHm(endHm)) return false
    return toMinutes(endHm) > toMinutes(startHm)
  }

  private fun toMinutes(hm: String): Int {
    val parts = hm.trim().split(":")
    return parts[0].toInt() * 60 + parts[1].toInt()
  }

  fun isLeapYear(year: Int): Boolean =
    (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

  fun daysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (isLeapYear(year)) 29 else 28
    else -> 30
  }

  /**
   * Howard Hinnant's civil-from-days / days-from-civil algorithm (exact Gregorian math).
   */
  fun toEpochDay(isoDate: String): Long {
    val parts = isoDate.trim().split("-")
    val y = parts[0].toInt()
    val m = parts[1].toInt()
    val d = parts[2].toInt()
    val yAdj = if (m <= 2) y - 1 else y
    val era = if (yAdj >= 0) yAdj / 400 else (yAdj - 399) / 400
    val yoe = yAdj - era * 400
    val mp = m + if (m > 2) -3 else 9
    val doy = (153 * mp + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return (era * 146097 + doe - 719468).toLong()
  }

  fun fromEpochDay(epochDay: Long): String {
    val z = epochDay + 719468
    val era = (if (z >= 0) z / 146097 else (z - 146096) / 146097)
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = mp + if (mp < 10) 3 else -9
    val finalY = y + if (m <= 2) 1 else 0
    return "%04d-%02d-%02d".format(finalY, m, d)
  }

  fun addDays(isoDate: String, days: Long): String = fromEpochDay(toEpochDay(isoDate) + days)

  fun addMonths(isoDate: String, months: Int): String {
    val parts = isoDate.trim().split("-")
    val y = parts[0].toInt()
    val m = parts[1].toInt()
    val d = parts[2].toInt()
    val totalMonths = y * 12 + (m - 1) + months
    val targetY = Math.floorDiv(totalMonths, 12)
    val targetM = Math.floorMod(totalMonths, 12) + 1
    val targetD = d.coerceAtMost(daysInMonth(targetY, targetM))
    return "%04d-%02d-%02d".format(targetY, targetM, targetD)
  }

  /**
   * Returns 0 = Saturday, 1 = Sunday, ..., 6 = Friday (Iraqi school week convention).
   */
  fun dayOfWeekSatFirst(isoDate: String): Int {
    // 1970-01-01 (epochDay 0) was Thursday -> Sat-first index 5.
    val ed = toEpochDay(isoDate)
    return Math.floorMod(ed + 5L, 7L).toInt()
  }

  fun weekRangeSatFirst(anchorIso: String): Pair<String, String> {
    val offset = dayOfWeekSatFirst(anchorIso).toLong()
    val start = addDays(anchorIso, -offset)
    val end = addDays(start, 6)
    return start to end
  }

  fun monthRange(anchorIso: String): Pair<String, String> {
    val parts = anchorIso.trim().split("-")
    val y = parts[0].toInt()
    val m = parts[1].toInt()
    val start = "%04d-%02d-01".format(y, m)
    val end = "%04d-%02d-%02d".format(y, m, daysInMonth(y, m))
    return start to end
  }

  fun monthTitleAr(anchorIso: String): String {
    val parts = anchorIso.trim().split("-")
    val y = parts[0].toInt()
    val m = parts[1].toInt().coerceIn(1, 12)
    return "${MONTH_NAMES_AR[m - 1]} $y"
  }

  fun dayTitleAr(isoDate: String): String {
    val dow = WEEKDAY_LABELS_SAT_FIRST[dayOfWeekSatFirst(isoDate)]
    return "$dow • $isoDate"
  }

  fun todayIsoFromEpochMs(epochMs: Long): String {
    val localOffsetMs = java.util.TimeZone.getDefault().getOffset(epochMs)
    val epochDay = Math.floorDiv(epochMs + localOffsetMs, 86_400_000L)
    return fromEpochDay(epochDay)
  }

  fun isDateWithinRange(dateIso: String, startIso: String, endIso: String): Boolean =
    dateIso in startIso..endIso

  fun overlapsRange(
    eventStartIso: String,
    eventEndIso: String,
    rangeStartIso: String,
    rangeEndIso: String,
  ): Boolean = eventStartIso <= rangeEndIso && eventEndIso >= rangeStartIso

  /**
   * Expands a calendar event into concrete display instances within [rangeStartIso]..[rangeEndIso].
   * Multi-day non-recurring events appear on each day inside the requested window when expanded.
   */
  fun expandEventOccurrences(
    event: CalendarEventModel,
    rangeStartIso: String,
    rangeEndIso: String,
  ): List<CalendarDisplayItem.SchoolEventItem> {
    if (!LocalDateValidator.isValidIsoDate(event.startDateIso) ||
      !LocalDateValidator.isValidIsoDate(event.endDateIso)
    ) {
      return emptyList()
    }
    if (event.recurrenceRule == RecurrenceRule.NONE) {
      if (!overlapsRange(event.startDateIso, event.endDateIso, rangeStartIso, rangeEndIso)) {
        return emptyList()
      }
      val start = maxOf(event.startDateIso, rangeStartIso)
      val end = minOf(event.endDateIso, rangeEndIso)
      val results = mutableListOf<CalendarDisplayItem.SchoolEventItem>()
      var cursor = start
      var count = 0
      while (cursor <= end && count < MAX_RECURRENCE_OCCURRENCES) {
        results.add(
          CalendarDisplayItem.SchoolEventItem(
            event = event,
            displayDateIso = cursor,
            isRecurringInstance = false,
          ),
        )
        cursor = addDays(cursor, 1)
        count++
      }
      return results
    }

    val durationDays = (toEpochDay(event.endDateIso) - toEpochDay(event.startDateIso)).coerceAtLeast(0L)
    val effectiveSeriesEnd = minOf(
      event.recurrenceEndDateIso?.takeIf { LocalDateValidator.isValidIsoDate(it) } ?: rangeEndIso,
      rangeEndIso,
    )
    if (effectiveSeriesEnd < event.startDateIso) return emptyList()

    val results = mutableListOf<CalendarDisplayItem.SchoolEventItem>()
    var step = 0
    while (step < MAX_RECURRENCE_OCCURRENCES) {
      val occStart = when (event.recurrenceRule) {
        RecurrenceRule.DAILY -> addDays(event.startDateIso, step.toLong())
        RecurrenceRule.WEEKLY -> addDays(event.startDateIso, step * 7L)
        RecurrenceRule.MONTHLY -> addMonths(event.startDateIso, step)
        RecurrenceRule.NONE -> event.startDateIso
      }
      if (occStart > effectiveSeriesEnd) break
      val occEnd = addDays(occStart, durationDays)
      if (overlapsRange(occStart, occEnd, rangeStartIso, rangeEndIso)) {
        results.add(
          CalendarDisplayItem.SchoolEventItem(
            event = event,
            displayDateIso = occStart,
            isRecurringInstance = step > 0,
          ),
        )
      }
      step++
    }
    return results
  }

  fun computeLocalReminders(
    events: List<CalendarEventModel>,
    tasks: List<SchoolTaskModel>,
    todayIso: String,
    windowDaysAhead: Long = 7L,
  ): List<LocalReminderItem> {
    val horizonIso = addDays(todayIso, windowDaysAhead)
    val reminders = mutableListOf<LocalReminderItem>()

    events
      .filter {
        it.status == CalendarEventStatus.ACTIVE &&
          it.reminderMinutesBefore != null &&
          !it.reminderDismissed
      }
      .forEach { evt ->
        val nextOccurrence = expandEventOccurrences(evt, todayIso, horizonIso).firstOrNull()
        val targetDate = nextOccurrence?.displayDateIso ?: return@forEach
        val urgency = if (targetDate == todayIso) ReminderUrgency.TODAY else ReminderUrgency.UPCOMING
        reminders.add(
          LocalReminderItem(
            id = "rem_evt_${evt.id}",
            sourceType = ReminderSourceType.CALENDAR_EVENT,
            sourceId = evt.id,
            title = evt.title,
            subtitleAr = "${evt.eventType.labelAr}${evt.location.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""}",
            targetDateIso = targetDate,
            targetTimeHm = if (evt.isAllDay) null else evt.startTimeHm,
            reminderMinutesBefore = evt.reminderMinutesBefore ?: 60,
            urgency = urgency,
          ),
        )
      }

    tasks
      .filter {
        !it.isArchived &&
          (it.status == TaskStatus.NEW || it.status == TaskStatus.IN_PROGRESS) &&
          it.reminderMinutesBefore != null &&
          !it.reminderDismissed &&
          it.dueDateIso <= horizonIso
      }
      .forEach { task ->
        val urgency = when {
          task.dueDateIso < todayIso -> ReminderUrgency.OVERDUE
          task.dueDateIso == todayIso -> ReminderUrgency.TODAY
          else -> ReminderUrgency.UPCOMING
        }
        reminders.add(
          LocalReminderItem(
            id = "rem_task_${task.id}",
            sourceType = ReminderSourceType.SCHOOL_TASK,
            sourceId = task.id,
            title = task.title,
            subtitleAr = "المسؤول: ${task.assigneeName} • أولوية ${task.priority.labelAr}",
            targetDateIso = task.dueDateIso,
            targetTimeHm = task.dueTimeHm,
            reminderMinutesBefore = task.reminderMinutesBefore ?: 60,
            urgency = urgency,
          ),
        )
      }

    return reminders.sortedWith(
      compareBy<LocalReminderItem> { it.urgency.sortWeight }
        .thenBy { it.targetDateIso }
        .thenBy { it.targetTimeHm ?: "23:59" },
    )
  }

  fun formatReminderOffsetAr(minutes: Int?): String = when (minutes) {
    null -> "بدون تذكير"
    0 -> "عند الموعد"
    15 -> "قبل 15 دقيقة"
    30 -> "قبل 30 دقيقة"
    60 -> "قبل ساعة"
    1440 -> "قبل يوم"
    else -> "قبل $minutes دقيقة"
  }
}
