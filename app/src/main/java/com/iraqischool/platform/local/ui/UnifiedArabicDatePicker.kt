package com.iraqischool.platform.local.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.ui.theme.AppRadii
import com.iraqischool.platform.ui.theme.AppSpacing

/**
 * Pure Gregorian civil-date helper for [UnifiedArabicDatePickerDialog].
 *
 * Delegates all calendar arithmetic to [CalendarDateUtils] (Howard Hinnant integer math)
 * so date selection, bounds checks, and ISO `YYYY-MM-DD` formatting are completely free
 * of UTC/timezone day-shift bugs on API 24+.
 */
object ArabicDatePickerMath {
  val DEFAULT_YEAR_RANGE: IntRange = 1950..2050

  val FULL_WEEKDAY_NAMES_SAT_FIRST: List<String> = listOf(
    "السبت",
    "الأحد",
    "الاثنين",
    "الثلاثاء",
    "الأربعاء",
    "الخميس",
    "الجمعة",
  )

  data class DayCell(
    val iso: String?,
    val day: Int?,
  )

  data class InitialState(
    val selectedIso: String?,
    val displayYear: Int,
    val displayMonth: Int,
    val errorMessageAr: String?,
  )

  fun effectiveBounds(
    minDateIso: String?,
    maxDateIso: String?,
  ): Pair<String?, String?> {
    val validMin = minDateIso?.trim()?.takeIf { CalendarDateUtils.parseIsoDateOrNull(it) != null }
    val validMax = maxDateIso?.trim()?.takeIf { CalendarDateUtils.parseIsoDateOrNull(it) != null }
    if (validMin != null && validMax != null) {
      val minDay = CalendarDateUtils.toEpochDayOrNull(validMin)
      val maxDay = CalendarDateUtils.toEpochDayOrNull(validMax)
      if (minDay != null && maxDay != null && minDay > maxDay) {
        return null to null
      }
    }
    return validMin to validMax
  }

  fun isDateInBounds(
    isoDate: String,
    minDateIso: String? = null,
    maxDateIso: String? = null,
  ): Boolean {
    val day = CalendarDateUtils.toEpochDayOrNull(isoDate) ?: return false
    val (validMin, validMax) = effectiveBounds(minDateIso, maxDateIso)
    if (validMin != null) {
      val minDay = CalendarDateUtils.toEpochDayOrNull(validMin) ?: return false
      if (day < minDay) return false
    }
    if (validMax != null) {
      val maxDay = CalendarDateUtils.toEpochDayOrNull(validMax) ?: return false
      if (day > maxDay) return false
    }
    return true
  }

  fun resolveYearRange(
    minDateIso: String?,
    maxDateIso: String?,
    baseRange: IntRange = DEFAULT_YEAR_RANGE,
    includeYear: Int? = null,
  ): IntRange {
    val (validMin, validMax) = effectiveBounds(minDateIso, maxDateIso)
    var first = validMin?.let { CalendarDateUtils.parseIsoDateOrNull(it)?.year } ?: baseRange.first
    var last = validMax?.let { CalendarDateUtils.parseIsoDateOrNull(it)?.year } ?: baseRange.last
    if (first > baseRange.first && validMin == null) first = baseRange.first
    if (last < baseRange.last && validMax == null) last = baseRange.last
    if (includeYear != null) {
      first = minOf(first, includeYear)
      last = maxOf(last, includeYear)
    }
    first = first.coerceIn(1, 9999)
    last = last.coerceIn(first, 9999)
    return first..last
  }

  fun shiftMonth(
    year: Int,
    month: Int,
    deltaMonths: Int,
    yearRange: IntRange = DEFAULT_YEAR_RANGE,
  ): Pair<Int, Int> {
    val total = year.toLong() * 12L + (month - 1).toLong() + deltaMonths.toLong()
    val rawYear = Math.floorDiv(total, 12L).toInt()
    val rawMonth = Math.floorMod(total, 12L).toInt() + 1
    return when {
      rawYear < yearRange.first -> yearRange.first to 1
      rawYear > yearRange.last -> yearRange.last to 12
      else -> rawYear to rawMonth
    }
  }

  fun clampDay(year: Int, month: Int, day: Int): Int {
    val maxDay = CalendarDateUtils.daysInMonth(year, month)
    return day.coerceIn(1, maxDay)
  }

  fun buildMonthWeeks(year: Int, month: Int): List<List<DayCell>> {
    val firstIso = CalendarDateUtils.formatIsoDate(year, month, 1)
    val leadingBlanks = CalendarDateUtils.dayOfWeekSatFirstOrNull(firstIso) ?: 0
    val daysCount = CalendarDateUtils.daysInMonth(year, month)
    val cells = mutableListOf<DayCell>()
    repeat(leadingBlanks) { cells.add(DayCell(iso = null, day = null)) }
    for (day in 1..daysCount) {
      cells.add(
        DayCell(
          iso = CalendarDateUtils.formatIsoDate(year, month, day),
          day = day,
        ),
      )
    }
    val remainder = cells.size % 7
    if (remainder != 0) {
      repeat(7 - remainder) { cells.add(DayCell(iso = null, day = null)) }
    }
    return cells.chunked(7)
  }

  fun formatMonthYearAr(year: Int, month: Int): String =
    "${CalendarDateUtils.MONTH_NAMES_AR[(month - 1).coerceIn(0, 11)]} $year"

  fun formatDisplayAr(isoDate: String): String? {
    val parts = CalendarDateUtils.parseIsoDateOrNull(isoDate) ?: return null
    val dowIndex = CalendarDateUtils.dayOfWeekSatFirstOrNull(isoDate) ?: return null
    val weekday = FULL_WEEKDAY_NAMES_SAT_FIRST[dowIndex]
    val monthName = CalendarDateUtils.MONTH_NAMES_AR[parts.month - 1]
    return "$weekday، ${parts.day} $monthName ${parts.year}"
  }

  fun buildValidationErrorAr(
    value: String,
    minDateIso: String? = null,
    maxDateIso: String? = null,
  ): String? {
    val trimmed = value.trim()
    if (trimmed.isEmpty()) return null
    if (CalendarDateUtils.parseIsoDateOrNull(trimmed) == null) {
      return "صيغة التاريخ غير صالحة (YYYY-MM-DD): $trimmed"
    }
    val (validMin, validMax) = effectiveBounds(minDateIso, maxDateIso)
    if (!isDateInBounds(trimmed, validMin, validMax)) {
      return when {
        validMin != null && validMax != null -> "التاريخ خارج النطاق المسموح ($validMin إلى $validMax)."
        validMin != null -> "التاريخ يجب أن يكون في $validMin أو بعده."
        validMax != null -> "التاريخ يجب أن يكون في $validMax أو قبله."
        else -> "التاريخ خارج النطاق المسموح."
      }
    }
    return null
  }

  fun resolveInitialState(
    currentValue: String,
    minDateIso: String?,
    maxDateIso: String?,
    todayIso: String,
    yearRange: IntRange = DEFAULT_YEAR_RANGE,
  ): InitialState {
    val trimmed = currentValue.trim()
    val (validMin, validMax) = effectiveBounds(minDateIso, maxDateIso)
    val parsedCurrent = CalendarDateUtils.parseIsoDateOrNull(trimmed)
    val error = buildValidationErrorAr(trimmed, validMin, validMax)

    val fallbackIso = when {
      isDateInBounds(todayIso, validMin, validMax) -> todayIso
      validMin != null -> validMin
      validMax != null -> validMax
      else -> todayIso
    }
    val parsedFallback = CalendarDateUtils.parseIsoDateOrNull(fallbackIso)
      ?: CalendarDateUtils.IsoDateParts(2026, 1, 1)

    val anchorParts = parsedCurrent ?: parsedFallback
    val clampedYear = anchorParts.year.coerceIn(yearRange.first, yearRange.last)
    val selected = if (parsedCurrent != null && error == null) trimmed else null

    return InitialState(
      selectedIso = selected,
      displayYear = clampedYear,
      displayMonth = anchorParts.month,
      errorMessageAr = error,
    )
  }
}

/**
 * Reusable Material 3 read-only clickable date field displaying a friendly Arabic date
 * while storing and emitting strict ASCII ISO `YYYY-MM-DD` strings.
 */
@Composable
fun UnifiedArabicDateField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isOptional: Boolean = false,
  placeholder: String = "اختر التاريخ",
  minDateIso: String? = null,
  maxDateIso: String? = null,
  yearRange: IntRange = ArabicDatePickerMath.DEFAULT_YEAR_RANGE,
  dialogTitle: String = label,
  supportingText: String? = null,
  fieldTestTag: String? = null,
  todayIso: String = remember { CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()) },
) {
  var showDialog by remember { mutableStateOf(false) }

  val trimmed = value.trim()
  val formattedAr = remember(trimmed) {
    if (trimmed.isEmpty()) null else ArabicDatePickerMath.formatDisplayAr(trimmed)
  }
  val validationErrorAr = remember(trimmed, minDateIso, maxDateIso) {
    ArabicDatePickerMath.buildValidationErrorAr(trimmed, minDateIso, maxDateIso)
  }
  val displayText = when {
    trimmed.isEmpty() -> ""
    formattedAr != null -> formattedAr
    else -> trimmed
  }
  val hasError = validationErrorAr != null
  val helperText = when {
    validationErrorAr != null -> validationErrorAr
    supportingText != null -> supportingText
    formattedAr != null -> trimmed
    else -> null
  }
  val showClear = isOptional && trimmed.isNotEmpty() && enabled

  Column(modifier = modifier.fillMaxWidth()) {
    Box(modifier = Modifier.fillMaxWidth()) {
      OutlinedTextField(
        value = displayText,
        onValueChange = {},
        readOnly = true,
        enabled = enabled,
        isError = hasError,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.CalendarMonth,
            contentDescription = null,
          )
        },
        trailingIcon = if (showClear) {
          { Spacer(Modifier.size(48.dp)) }
        } else {
          null
        },
        singleLine = true,
        shape = RoundedCornerShape(AppRadii.input),
        modifier = Modifier.fillMaxWidth(),
      )
      Box(
        modifier = Modifier
          .matchParentSize()
          .padding(end = if (showClear) 48.dp else 0.dp)
          .semantics {
            contentDescription = if (trimmed.isNotEmpty()) "$label: $displayText" else "$label: $placeholder"
          }
          .let { base -> if (fieldTestTag != null) base.testTag(fieldTestTag) else base }
          .clickable(
            enabled = enabled,
            role = Role.Button,
            onClickLabel = "اختيار التاريخ",
          ) { showDialog = true },
      )
      if (showClear) {
        IconButton(
          onClick = { onValueChange("") },
          modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(top = 4.dp)
            .let { base -> if (fieldTestTag != null) base.testTag("${fieldTestTag}_clear") else base },
        ) {
          Icon(
            imageVector = Icons.Outlined.Clear,
            contentDescription = "مسح التاريخ",
          )
        }
      }
    }
    if (helperText != null) {
      Text(
        text = helperText,
        style = MaterialTheme.typography.bodySmall,
        color = if (hasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
      )
    }
  }

  if (showDialog && enabled) {
    UnifiedArabicDatePickerDialog(
      title = dialogTitle,
      initialDateIso = value,
      isOptional = isOptional,
      minDateIso = minDateIso,
      maxDateIso = maxDateIso,
      yearRange = yearRange,
      todayIso = todayIso,
      onDismiss = { showDialog = false },
      onConfirm = { pickedIso ->
        showDialog = false
        onValueChange(pickedIso)
      },
      onClear = if (isOptional) {
        {
          showDialog = false
          onValueChange("")
        }
      } else {
        null
      },
    )
  }
}

/**
 * Unified Arabic Material 3 date picker dialog wrapped in [SafeAlertDialogFrame].
 *
 * Uses pure Gregorian civil-date math via [ArabicDatePickerMath] / [CalendarDateUtils],
 * Iraqi Arabic month names, and Saturday-first school week order.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedArabicDatePickerDialog(
  title: String,
  initialDateIso: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
  isOptional: Boolean = false,
  onClear: (() -> Unit)? = null,
  minDateIso: String? = null,
  maxDateIso: String? = null,
  yearRange: IntRange = ArabicDatePickerMath.DEFAULT_YEAR_RANGE,
  todayIso: String = remember { CalendarDateUtils.todayIsoFromEpochMs(System.currentTimeMillis()) },
) {
  val parsedInitial = remember(initialDateIso) { CalendarDateUtils.parseIsoDateOrNull(initialDateIso) }
  val resolvedYearRange = remember(minDateIso, maxDateIso, yearRange, parsedInitial?.year) {
    ArabicDatePickerMath.resolveYearRange(minDateIso, maxDateIso, yearRange, parsedInitial?.year)
  }
  val initial = remember(initialDateIso, minDateIso, maxDateIso, todayIso, resolvedYearRange) {
    ArabicDatePickerMath.resolveInitialState(
      currentValue = initialDateIso,
      minDateIso = minDateIso,
      maxDateIso = maxDateIso,
      todayIso = todayIso,
      yearRange = resolvedYearRange,
    )
  }

  var displayYear by remember(initial) { mutableIntStateOf(initial.displayYear) }
  var displayMonth by remember(initial) { mutableIntStateOf(initial.displayMonth) }
  var selectedIso by remember(initial) { mutableStateOf(initial.selectedIso) }
  var errorAr by remember(initial) { mutableStateOf(initial.errorMessageAr) }
  var showYearMonthPicker by remember { mutableStateOf(false) }

  val (validMin, validMax) = remember(minDateIso, maxDateIso) {
    ArabicDatePickerMath.effectiveBounds(minDateIso, maxDateIso)
  }
  val weeks = remember(displayYear, displayMonth) {
    ArabicDatePickerMath.buildMonthWeeks(displayYear, displayMonth)
  }
  val canGoPrev = remember(displayYear, displayMonth, resolvedYearRange) {
    displayYear > resolvedYearRange.first || displayMonth > 1
  }
  val canGoNext = remember(displayYear, displayMonth, resolvedYearRange) {
    displayYear < resolvedYearRange.last || displayMonth < 12
  }
  val todayInBounds = remember(todayIso, validMin, validMax) {
    ArabicDatePickerMath.isDateInBounds(todayIso, validMin, validMax)
  }
  val selectedDisplayAr = selectedIso?.let(ArabicDatePickerMath::formatDisplayAr)
  val isSelectedValid = selectedIso?.let {
    ArabicDatePickerMath.isDateInBounds(it, validMin, validMax)
  } == true

  SafeAlertDialogFrame(
    onDismissRequest = onDismiss,
    title = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("date_picker_dialog"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(AppRadii.card),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = selectedDisplayAr ?: "لم يتم اختيار تاريخ بعد",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.testTag("date_picker_selected_label"),
            )
            if (selectedIso != null) {
              Text(
                text = selectedIso.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                modifier = Modifier.testTag("date_picker_selected_iso"),
              )
            }
          }
        }
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 520.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
      ) {
        SafeDialogErrorBanner(message = errorAr, testTag = "date_picker_error_banner")

        if (validMin != null || validMax != null) {
          val rangeHint = when {
            validMin != null && validMax != null -> "النطاق المسموح: $validMin إلى $validMax"
            validMin != null -> "أدنى تاريخ مسموح: $validMin"
            else -> "أقصى تاريخ مسموح: $validMax"
          }
          Text(
            text = rangeHint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          IconButton(
            onClick = {
              val (ny, nm) = ArabicDatePickerMath.shiftMonth(displayYear, displayMonth, -1, resolvedYearRange)
              displayYear = ny
              displayMonth = nm
            },
            enabled = canGoPrev,
            modifier = Modifier.testTag("date_picker_prev_month"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.NavigateBefore,
              contentDescription = "الشهر السابق",
            )
          }

          Surface(
            onClick = { showYearMonthPicker = !showYearMonthPicker },
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(AppRadii.small),
            modifier = Modifier
              .weight(1f)
              .padding(horizontal = 4.dp)
              .heightIn(min = 48.dp)
              .testTag("date_picker_year_toggle"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
            ) {
              Text(
                text = ArabicDatePickerMath.formatMonthYearAr(displayYear, displayMonth),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(Modifier.width(4.dp))
              Icon(
                imageVector = if (showYearMonthPicker) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (showYearMonthPicker) "إخفاء اختيار الشهر والسنة" else "اختيار الشهر والسنة",
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
              )
            }
          }

          IconButton(
            onClick = {
              val (ny, nm) = ArabicDatePickerMath.shiftMonth(displayYear, displayMonth, 1, resolvedYearRange)
              displayYear = ny
              displayMonth = nm
            },
            enabled = canGoNext,
            modifier = Modifier.testTag("date_picker_next_month"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.NavigateNext,
              contentDescription = "الشهر التالي",
            )
          }
        }

        if (showYearMonthPicker) {
          YearMonthQuickSelector(
            displayYear = displayYear,
            displayMonth = displayMonth,
            yearRange = resolvedYearRange,
            onSelectYear = { newYear ->
              displayYear = newYear.coerceIn(resolvedYearRange.first, resolvedYearRange.last)
            },
            onSelectMonth = { newMonth ->
              displayMonth = newMonth
              showYearMonthPicker = false
            },
          )
        } else {
          // Saturday-first Iraqi school week header
          Row(modifier = Modifier.fillMaxWidth()) {
            CalendarDateUtils.WEEKDAY_LABELS_SAT_FIRST.forEach { dayLabel ->
              Text(
                text = dayLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                  .weight(1f)
                  .padding(vertical = 4.dp),
              )
            }
          }

          weeks.forEach { week ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              week.forEach { cell ->
                val iso = cell.iso
                val day = cell.day
                if (iso == null || day == null) {
                  Spacer(Modifier.weight(1f).height(48.dp))
                } else {
                  val inBounds = ArabicDatePickerMath.isDateInBounds(iso, validMin, validMax)
                  val isSelected = selectedIso == iso
                  val isToday = todayIso == iso
                  val dayDescription = ArabicDatePickerMath.formatDisplayAr(iso) ?: iso
                  Surface(
                    onClick = {
                      selectedIso = iso
                      errorAr = null
                    },
                    enabled = inBounds,
                    color = when {
                      isSelected -> MaterialTheme.colorScheme.primary
                      isToday -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                      else -> MaterialTheme.colorScheme.surface
                    },
                    shape = CircleShape,
                    border = if (isToday && !isSelected) {
                      BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    } else {
                      null
                    },
                    modifier = Modifier
                      .weight(1f)
                      .padding(2.dp)
                      .heightIn(min = 48.dp)
                      .alpha(if (inBounds) 1f else 0.35f)
                      .testTag("date_picker_day_$iso")
                      .semantics {
                        contentDescription = dayDescription
                        selected = isSelected
                      },
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(
                        text = day.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                        color = when {
                          isSelected -> MaterialTheme.colorScheme.onPrimary
                          isToday -> MaterialTheme.colorScheme.onSecondaryContainer
                          else -> MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                      )
                    }
                  }
                }
              }
            }
          }

          if (todayInBounds) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Start,
            ) {
              TextButton(
                onClick = {
                  val parts = CalendarDateUtils.parseIsoDateOrNull(todayIso)
                  if (parts != null) {
                    displayYear = parts.year.coerceIn(resolvedYearRange.first, resolvedYearRange.last)
                    displayMonth = parts.month
                    selectedIso = todayIso
                    errorAr = null
                  }
                },
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("date_picker_today_button"),
              ) {
                Text("اليوم ($todayIso)")
              }
            }
          }
        }
      }
    },
    confirmButton = {
      SafeDialogSaveButton(
        label = "تأكيد",
        isSaving = false,
        enabled = isSelectedValid,
        onClick = {
          val chosen = selectedIso
          if (chosen != null && ArabicDatePickerMath.isDateInBounds(chosen, validMin, validMax)) {
            onConfirm(chosen)
          } else {
            errorAr = "يرجى اختيار تاريخ صحيح ضمن النطاق المسموح."
          }
        },
        modifier = Modifier.testTag("date_picker_confirm"),
      )
    },
    dismissButton = {
      Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (isOptional && onClear != null) {
          TextButton(
            onClick = onClear,
            colors = ButtonDefaults.textButtonColors(
              contentColor = MaterialTheme.colorScheme.error,
            ),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("date_picker_clear"),
          ) {
            Text("مسح")
          }
        }
        SafeDialogCancelButton(
          isSaving = false,
          onDismiss = onDismiss,
          modifier = Modifier.testTag("date_picker_cancel"),
        )
      }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YearMonthQuickSelector(
  displayYear: Int,
  displayMonth: Int,
  yearRange: IntRange,
  onSelectYear: (Int) -> Unit,
  onSelectMonth: (Int) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
  ) {
    Text(
      text = "السنة",
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.primary,
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      listOf(-10 to "-10", -1 to "-1").forEach { (delta, label) ->
        val target = (displayYear + delta).coerceIn(yearRange.first, yearRange.last)
        FilterChip(
          selected = false,
          enabled = displayYear > yearRange.first,
          onClick = { onSelectYear(target) },
          label = { Text(label) },
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("date_picker_year_step_$label"),
        )
      }
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(AppRadii.small),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
          Text(
            text = displayYear.toString(),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.testTag("date_picker_current_year"),
          )
        }
      }
      listOf(1 to "+1", 10 to "+10").forEach { (delta, label) ->
        val target = (displayYear + delta).coerceIn(yearRange.first, yearRange.last)
        FilterChip(
          selected = false,
          enabled = displayYear < yearRange.last,
          onClick = { onSelectYear(target) },
          label = { Text(label) },
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("date_picker_year_step_$label"),
        )
      }
    }

    Text(
      text = "الشهر",
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.padding(top = 4.dp),
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      CalendarDateUtils.MONTH_NAMES_AR.forEachIndexed { index, monthName ->
        val monthNumber = index + 1
        FilterChip(
          selected = displayMonth == monthNumber,
          onClick = { onSelectMonth(monthNumber) },
          label = { Text(monthName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("date_picker_month_$monthNumber"),
        )
      }
    }
  }
}
