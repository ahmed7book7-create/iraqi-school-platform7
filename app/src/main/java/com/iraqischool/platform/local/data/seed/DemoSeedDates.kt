package com.iraqischool.platform.local.data.seed

import com.iraqischool.platform.local.model.CalendarDateUtils

/**
 * Shared dynamic date helper for promotional demo seeders.
 *
 * Derives all synthetic academic, attendance, task, finance, and office dates
 * relative to the provided launch epoch (`nowEpochMs`) using [CalendarDateUtils]
 * (API 24+ safe, zero `java.time` desugaring dependency).
 */
object DemoSeedDates {
  data class AcademicYearWindow(
    val label: String,
    val startDateIso: String,
    val endDateIso: String,
  )

  fun todayIso(nowEpochMs: Long): String =
    CalendarDateUtils.todayIsoFromEpochMs(nowEpochMs)

  fun offset(todayIso: String, days: Long): String =
    CalendarDateUtils.addDays(todayIso, days)

  /**
   * Computes the enclosing Iraqi academic year window (Sept 21 → June 15).
   */
  fun currentIraqiAcademicYear(todayIso: String): AcademicYearWindow {
    val parts = CalendarDateUtils.parseIsoDateOrNull(todayIso)
      ?: return AcademicYearWindow("2026-2027", "2026-09-21", "2027-06-15")
    val startsThisCalendarYear = parts.month > 9 || (parts.month == 9 && parts.day >= 21)
    val startYear = if (startsThisCalendarYear) parts.year else parts.year - 1
    val endYear = startYear + 1
    return AcademicYearWindow(
      label = "$startYear-$endYear",
      startDateIso = "$startYear-09-21",
      endDateIso = "$endYear-06-15",
    )
  }

  /**
   * Clamps an ISO date (`YYYY-MM-DD`) into `[minIso, maxIso]`.
   */
  fun clampIso(iso: String, minIso: String, maxIso: String): String = when {
    iso < minIso -> minIso
    iso > maxIso -> maxIso
    else -> iso
  }
}
