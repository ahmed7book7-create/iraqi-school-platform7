package com.iraqischool.platform.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Central vector icon registry for the Iraqi School Platform (Phase C2).
 *
 * Rules:
 * - Single visual weight/style: Material Symbols **Outlined** (zero mixed Rounded/Sharp/Emoji icons).
 * - Directional navigation uses explicit RTL-safe semantics:
 *   - [back] and [forward] use `Icons.AutoMirrored` so they mirror cleanly for Arabic RTL.
 *   - Timeline pagination ([previousPeriod] / [nextPeriod]) uses explicit non-mirrored chevrons
 *     because in Arabic RTL, moving to the **previous** period points **right** (toward the past),
 *     and moving to the **next** period points **left** (toward the future).
 */
object AppIcons {
  // Navigation & Directional
  val back: ImageVector = Icons.AutoMirrored.Outlined.ArrowBack
  val forward: ImageVector = Icons.AutoMirrored.Outlined.ArrowForward
  val previousPeriod: ImageVector = Icons.Outlined.ChevronRight
  val nextPeriod: ImageVector = Icons.Outlined.ChevronLeft
  val home: ImageVector = Icons.Outlined.Home
  val modules: ImageVector = Icons.Outlined.FolderOpen
  val overflow: ImageVector = Icons.Outlined.MoreVert
  val close: ImageVector = Icons.Outlined.Close
  val settings: ImageVector = Icons.Outlined.Settings

  // Actions
  val add: ImageVector = Icons.Outlined.Add
  val edit: ImageVector = Icons.Outlined.Edit
  val delete: ImageVector = Icons.Outlined.DeleteOutline
  val archive: ImageVector = Icons.Outlined.Archive
  val search: ImageVector = Icons.Outlined.Search
  val filter: ImageVector = Icons.Outlined.FilterList
  val refresh: ImageVector = Icons.Outlined.Refresh
  val send: ImageVector = Icons.AutoMirrored.Outlined.Send
  val confirm: ImageVector = Icons.Outlined.Check

  // Semantic Status (always pair with text label — never color alone)
  val info: ImageVector = Icons.Outlined.Info
  val success: ImageVector = Icons.Outlined.CheckCircle
  val warning: ImageVector = Icons.Outlined.WarningAmber
  val error: ImageVector = Icons.Outlined.ErrorOutline
  val restricted: ImageVector = Icons.Outlined.Lock
  val blocked: ImageVector = Icons.Outlined.Block
  val verified: ImageVector = Icons.Outlined.Verified
  val security: ImageVector = Icons.Outlined.Shield
  val empty: ImageVector = Icons.Outlined.Inbox
  val notification: ImageVector = Icons.Outlined.Notifications

  // School Modules & Domains
  val school: ImageVector = Icons.Outlined.School
  val students: ImageVector = Icons.Outlined.Groups
  val teachers: ImageVector = Icons.Outlined.Badge
  val person: ImageVector = Icons.Outlined.Person
  val attendance: ImageVector = Icons.AutoMirrored.Outlined.FactCheck
  val grades: ImageVector = Icons.Outlined.Assessment
  val calendar: ImageVector = Icons.Outlined.CalendarMonth
  val schedule: ImageVector = Icons.Outlined.EventAvailable
  val tasks: ImageVector = Icons.Outlined.TaskAlt
  val finance: ImageVector = Icons.Outlined.AccountBalanceWallet
  val receipt: ImageVector = Icons.AutoMirrored.Outlined.ReceiptLong
  val lessonBook: ImageVector = Icons.AutoMirrored.Outlined.MenuBook
  val document: ImageVector = Icons.Outlined.Description
  val analytics: ImageVector = Icons.Outlined.Analytics
}
