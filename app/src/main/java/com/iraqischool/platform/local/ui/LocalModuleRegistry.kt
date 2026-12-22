package com.iraqischool.platform.local.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.School
import androidx.compose.ui.graphics.vector.ImageVector
import com.iraqischool.platform.local.model.SchoolModule

data class ModuleDisplaySpec(
  val module: SchoolModule,
  val icon: ImageVector,
)

object LocalModuleRegistry {
  val ALL_MODULES: List<ModuleDisplaySpec> = listOf(
    ModuleDisplaySpec(SchoolModule.SCHOOL_MANAGEMENT, Icons.Outlined.School),
    ModuleDisplaySpec(SchoolModule.STUDENT_MANAGEMENT, Icons.Outlined.Groups),
    ModuleDisplaySpec(SchoolModule.TEACHER_MANAGEMENT, Icons.Outlined.Badge),
    ModuleDisplaySpec(SchoolModule.ATTENDANCE_ABSENCE, Icons.Outlined.EventAvailable),
    ModuleDisplaySpec(SchoolModule.GRADES_EXAMS, Icons.AutoMirrored.Outlined.FactCheck),
    ModuleDisplaySpec(SchoolModule.CALENDAR_TASKS, Icons.Outlined.CalendarMonth),
    ModuleDisplaySpec(SchoolModule.FINANCIAL_MANAGEMENT, Icons.Outlined.AccountBalanceWallet),
    ModuleDisplaySpec(SchoolModule.EDUCATIONAL_TOOLS, Icons.AutoMirrored.Outlined.MenuBook),
    ModuleDisplaySpec(SchoolModule.DIGITAL_OFFICE, Icons.Outlined.FolderOpen),
    ModuleDisplaySpec(SchoolModule.ANALYTICS_DATA_QUALITY, Icons.Outlined.Analytics),
  )
}
