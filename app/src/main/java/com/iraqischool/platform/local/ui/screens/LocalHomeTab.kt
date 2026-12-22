package com.iraqischool.platform.local.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.ui.LocalFoundationUiState
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.RoleBadgePill
import com.iraqischool.platform.ui.components.SectionHeader

@Composable
fun LocalHomeTab(
  state: LocalFoundationUiState,
  onSelectRole: (SchoolRole) -> Unit,
  onEditSchoolClick: () -> Unit,
  onAddYearClick: () -> Unit,
  onOpenModule: (SchoolModule) -> Unit,
  onTestGuard: (SchoolModule, ModuleAction) -> Unit,
  onDismissBanner: () -> Unit,
) {
  val school = state.school ?: return
  val currentYear = state.academicYears.firstOrNull { it.isCurrent } ?: state.academicYears.firstOrNull()

  LazyColumn(
    modifier = Modifier.fillMaxSize().widthIn(max = 640.dp).testTag("local_home_list"),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item { PersistentDemoDisclaimerBanner(state.demoDisclaimerAr) }
    item { FeedbackBannerCard(banner = state.banner, onDismiss = onDismissBanner) }
    item {
      LocalSchoolHeaderCard(
        school = school,
        activeRole = state.activeSession.activeRole,
        activeProfile = state.activeProfile,
        currentYearLabel = currentYear?.label,
      )
    }
    item {
      SectionHeader(
        title = "الأقسام الجاهزة للتشغيل (P2.2 – P2.6)",
        subtitle = "افتح مباشرةً الأقسام العشرة المرتبطة فعلياً بقاعدة SQLite المحلية.",
      )
    }
    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = { onOpenModule(SchoolModule.SCHOOL_MANAGEMENT) },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quick_open_school_admin"),
        ) { Text("1. إدارة المدرسة (الأعوام، الصفوف، الشعب، المواد)") }
        OutlinedButton(
          onClick = { onOpenModule(SchoolModule.STUDENT_MANAGEMENT) },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quick_open_students"),
        ) { Text("2. إدارة الطلاب وأولياء الأمور والنقل") }
        OutlinedButton(
          onClick = { onOpenModule(SchoolModule.TEACHER_MANAGEMENT) },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quick_open_teachers"),
        ) { Text("3. إدارة المعلمين وإسناد الشعب") }
        OutlinedButton(
          onClick = { onOpenModule(SchoolModule.ATTENDANCE_ABSENCE) },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quick_open_attendance"),
        ) { Text("4. الحضور والغياب اليومي والإحصاءات") }
        OutlinedButton(
          onClick = { onOpenModule(SchoolModule.GRADES_EXAMS) },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quick_open_grades"),
        ) { Text("5. الدرجات والامتحانات والاعتماد النهائي") }
        OutlinedButton(
          onClick = { onOpenModule(SchoolModule.CALENDAR_TASKS) },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quick_open_calendar_tasks"),
        ) { Text("6. التقويم المدرسي والمهام والتذكيرات") }
        OutlinedButton(
          onClick = { onOpenModule(SchoolModule.FINANCIAL_MANAGEMENT) },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quick_open_finance"),
        ) { Text("7. الإدارة المالية (حصرية للمدير والمحاسب)") }
        OutlinedButton(
          onClick = { onOpenModule(SchoolModule.EDUCATIONAL_TOOLS) },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quick_open_edu_tools"),
        ) { Text("8. الأدوات التعليمية (خطط الدروس، الأسئلة، التقييم)") }
        OutlinedButton(
          onClick = { onOpenModule(SchoolModule.DIGITAL_OFFICE) },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quick_open_digital_office"),
        ) { Text("9. مكتب المدرسة الرقمي (المراسلات، التعاميم، المرفقات)") }
        OutlinedButton(
          onClick = { onOpenModule(SchoolModule.ANALYTICS_DATA_QUALITY) },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quick_open_analytics"),
        ) { Text("10. التحليلات وجودة البيانات الحية") }
      }
    }
    item {
      SectionHeader(
        title = "مبدّل الأدوار المحلية الستة",
        subtitle = "تبديل الدور يغيّر صلاحيات الجلسة التجريبية فقط ولا يمسح أي بيانات من قاعدة SQLite.",
      )
    }
    item {
      LocalRoleSwitcherGrid(
        profiles = state.roleProfiles,
        activeRole = state.activeSession.activeRole,
        enabled = !state.isSwitchingRole,
        onSelectRole = onSelectRole,
      )
    }
    item {
      SectionHeader(
        title = "اختبار الحماية داخل طبقة المستودع (Repository RBAC)",
        subtitle = "تُطبّق فحوص الصلاحيات داخل المستودعات وتُسجّل في سجل النشاط المحلي.",
      )
    }
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(
            onClick = onEditSchoolClick,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("action_edit_school_profile"),
          ) {
            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("تعديل بيانات المدرسة (للمدير فقط)")
          }
          OutlinedButton(
            onClick = onAddYearClick,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("action_add_academic_year"),
          ) { Text("إضافة عام دراسي محلي (للمدير فقط)") }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { onTestGuard(SchoolModule.FINANCIAL_MANAGEMENT, ModuleAction.VIEW) },
              modifier = Modifier.weight(1f).height(48.dp).testTag("guard_test_finance"),
            ) { Text("فحص المالية") }
            OutlinedButton(
              onClick = { onTestGuard(SchoolModule.GRADES_EXAMS, ModuleAction.APPROVE_LOCK) },
              modifier = Modifier.weight(1f).height(48.dp).testTag("guard_test_grade_lock"),
            ) { Text("فحص اعتماد الدرجات") }
          }
        }
      }
    }
    item { SectionHeader(title = "السنوات الدراسية المسجلة محلياً (${state.academicYears.size})") }
    items(state.academicYears, key = { it.id }) { year ->
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text(year.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("${year.startDateIso} ← ${year.endDateIso}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          RoleBadgePill(if (year.isCurrent) "الحالي" else if (year.isArchived) "مؤرشف" else "مسجل")
        }
      }
    }
    item { Spacer(Modifier.height(12.dp)) }
  }
}
