package com.iraqischool.platform.local.ui.workspace

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Grade
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.local.ui.students.StudentFormDialog
import com.iraqischool.platform.ui.components.DomainIconBadge
import com.iraqischool.platform.ui.components.DomainSectionHeader
import com.iraqischool.platform.ui.components.FeedbackBannerCard
import com.iraqischool.platform.ui.components.GamifiedEmptyState
import com.iraqischool.platform.ui.components.PlatformTopBar
import com.iraqischool.platform.ui.components.SecurityNoticeCard
import com.iraqischool.platform.ui.components.StandardLoadingState
import com.iraqischool.platform.ui.components.StandardStatusBadge
import com.iraqischool.platform.ui.components.StatusTone
import com.iraqischool.platform.ui.theme.AppComponentSizes
import com.iraqischool.platform.ui.theme.AppSpacing
import com.iraqischool.platform.ui.theme.IraqiThemeTokens

/**
 * Central Section Workspace (Phase 2).
 *
 * Displays:
 * - Grade name, section name, academic year, and student count.
 * - For teachers: ONLY their assigned subjects in this section (zero financial info).
 * - Role-gated quick actions to Attendance and Grades/Exams passing the exact `sectionId`.
 * - Mobile-friendly Excel-like student table with serial number, name, code, status, and
 *   action to open [StudentAcademicProfileScreen].
 * - Add Student action bound strictly to this section, grade, and academic year using the
 *   existing [StudentFormDialog].
 * - Strict fail-closed access denial for unassigned teacher sectionIds and restricted roles
 *   (`ACCOUNTANT`, `TECH_ADMIN` never receive student rows).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SectionWorkspaceScreen(
  state: GradeWorkspaceUiState,
  sectionId: String,
  onBackClick: () -> Unit,
  onOpenAttendance: (sectionId: String) -> Unit,
  onOpenGrades: (sectionId: String) -> Unit,
  onOpenStudentProfile: (studentId: String, academicYearId: String) -> Unit,
  onCreateStudent: (
    section: SectionModel,
    studentCode: String,
    fullName: String,
    gender: StudentGender,
    dateOfBirthIso: String,
    guardianName: String,
    guardianPhone: String,
    address: String,
    status: StudentEnrollmentStatus,
    notes: String,
    onSuccess: () -> Unit,
    onFailure: (String) -> Unit,
  ) -> Unit,
  onDismissBanner: () -> Unit,
) {
  BackHandler(onBack = onBackClick)

  val access = remember(state, sectionId) {
    when {
      state.isLoading -> SectionAccessState.Loading
      state.deniedMessageAr != null -> SectionAccessState.Denied(state.deniedMessageAr)
      state.isTeacherRole && state.teacherScopeBlockedMessageAr != null ->
        SectionAccessState.Denied(state.teacherScopeBlockedMessageAr)
      else -> {
        val sec = state.allSections.firstOrNull { it.id == sectionId }
        if (sec == null) {
          if (state.isTeacherRole) {
            SectionAccessState.Denied("مرفوض: هذه الشعبة غير مسندة إليك في العام الدراسي الحالي.")
          } else {
            SectionAccessState.NotFound("لم يتم العثور على الشعبة المطلوبة أو أنها مؤرشفة.")
          }
        } else if (state.isTeacherRole && (state.currentYear?.id != sec.academicYearId || (sec.id !in state.teacherAssignedSubjectsBySection.keys && sec.assignmentCount == 0))) {
          SectionAccessState.Denied("مرفوض: هذه الشعبة غير مسندة إليك في العام الدراسي الحالي.")
        } else {
          val students = if (state.canViewStudents) {
            state.studentsBySection[sec.id].orEmpty()
          } else {
            emptyList()
          }
          SectionAccessState.Allowed(
            section = sec,
            gradeNameAr = sec.gradeLevelNameAr,
            academicYearLabel = sec.academicYearLabel,
            students = students,
            assignedSubjects = state.teacherAssignedSubjectsBySection[sec.id].orEmpty(),
          )
        }
      }
    }
  }

  var showAddStudentDialog by remember { mutableStateOf(false) }
  var dialogErrorAr by remember { mutableStateOf<String?>(null) }
  var searchQuery by remember(sectionId) { mutableStateOf("") }
  val domain = IraqiThemeTokens.domainColors.academicSchool

  val allowedSection = (access as? SectionAccessState.Allowed)?.section
  if (showAddStudentDialog && allowedSection != null && state.canCreateStudent) {
    StudentFormDialog(
      existing = null,
      sections = listOf(allowedSection),
      preselectedSectionId = allowedSection.id,
      isSaving = state.isSaving,
      externalErrorAr = dialogErrorAr,
      onDismiss = {
        if (!state.isSaving) {
          showAddStudentDialog = false
          dialogErrorAr = null
        }
      },
      onSave = { _, code, fullName, gender, dob, guardianName, guardianPhone, address, status, notes ->
        dialogErrorAr = null
        onCreateStudent(
          allowedSection,
          code,
          fullName,
          gender,
          dob,
          guardianName,
          guardianPhone,
          address,
          status,
          notes,
          {
            showAddStudentDialog = false
            dialogErrorAr = null
          },
          { err -> dialogErrorAr = err },
        )
      },
    )
  }

  val topTitle = when (access) {
    is SectionAccessState.Allowed -> "شعبة ${access.section.nameAr} — ${access.gradeNameAr}"
    else -> "مساحة الشعبة"
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.navigationBars,
    topBar = {
      PlatformTopBar(
        title = topTitle,
        onBackClick = onBackClick,
      )
    },
    floatingActionButton = {
      if (state.canCreateStudent && allowedSection != null) {
        FloatingActionButton(
          onClick = {
            dialogErrorAr = null
            showAddStudentDialog = true
          },
          containerColor = domain.text,
          contentColor = domain.onFilled,
          modifier = Modifier.testTag("section_workspace_add_student_fab"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = "إضافة طالب إلى شعبة ${allowedSection.nameAr}",
          )
        }
      }
    },
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 720.dp),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = AppSpacing.screenHorizontal, vertical = AppSpacing.sm),
          verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
          FeedbackBannerCard(banner = state.banner, onDismiss = onDismissBanner)
        }

        when (access) {
          SectionAccessState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              StandardLoadingState(message = "جارٍ تحميل بيانات الشعبة…")
            }
          }

          is SectionAccessState.Denied -> {
            Column(
              modifier = Modifier
                .fillMaxSize()
                .padding(AppSpacing.xl),
              verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
              SecurityNoticeCard(
                icon = Icons.Outlined.Lock,
                text = access.reasonAr,
                modifier = Modifier.testTag("section_workspace_denied"),
              )
              OutlinedButton(
                onClick = onBackClick,
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = AppComponentSizes.minTouchTarget)
                  .testTag("section_workspace_denied_back"),
              ) {
                Text("العودة إلى الصفوف والشعب")
              }
            }
          }

          is SectionAccessState.NotFound -> {
            Column(
              modifier = Modifier
                .fillMaxSize()
                .padding(AppSpacing.xl),
              verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            ) {
              SecurityNoticeCard(
                icon = Icons.Outlined.Groups,
                text = access.messageAr,
                modifier = Modifier.testTag("section_workspace_not_found"),
              )
              OutlinedButton(
                onClick = onBackClick,
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = AppComponentSizes.minTouchTarget),
              ) {
                Text("العودة")
              }
            }
          }

          is SectionAccessState.Allowed -> {
            val sec = access.section
            val q = searchQuery.trim()
            val filteredStudents = remember(access.students, q) {
              if (q.isBlank()) access.students
              else access.students.filter {
                it.fullName.contains(q, ignoreCase = true) ||
                  it.studentCode.contains(q, ignoreCase = true)
              }
            }

            LazyColumn(
              modifier = Modifier
                .fillMaxSize()
                .testTag("section_workspace_content"),
              contentPadding = PaddingValues(
                start = AppSpacing.screenHorizontal,
                end = AppSpacing.screenHorizontal,
                top = AppSpacing.sm,
                bottom = 96.dp,
              ),
              verticalArrangement = Arrangement.spacedBy(AppSpacing.itemGap),
            ) {
              // Header summary card
              item {
                Surface(
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  shape = MaterialTheme.shapes.large,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("section_workspace_header"),
                ) {
                  Column(
                    modifier = Modifier.padding(AppSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                    ) {
                      DomainIconBadge(icon = Icons.Outlined.Groups, domainPalette = domain)
                      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                          text = "${access.gradeNameAr} — شعبة ${sec.nameAr}",
                          style = MaterialTheme.typography.titleMedium,
                          fontWeight = FontWeight.Bold,
                        )
                        val meta = buildList {
                          add(access.academicYearLabel)
                          if (sec.roomLabel.isNotBlank()) add("القاعة: ${sec.roomLabel}")
                        }
                        Text(
                          text = meta.joinToString(" • "),
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }

                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                      WorkspaceSummaryPill(
                        label = "الطلاب: ${sec.activeStudentCount}/${sec.capacity}",
                        modifier = Modifier.weight(1f),
                      )
                      if (state.isTeacherRole) {
                        WorkspaceSummaryPill(
                          label = "موادك: ${access.assignedSubjects.size}",
                          modifier = Modifier.weight(1f),
                        )
                      } else {
                        WorkspaceSummaryPill(
                          label = "العام: ${access.academicYearLabel}",
                          modifier = Modifier.weight(1f),
                        )
                      }
                    }

                    // Teacher assigned subjects strip (zero financial data)
                    if (state.isTeacherRole && access.assignedSubjects.isNotEmpty()) {
                      Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                          Icon(
                            imageVector = Icons.Outlined.MenuBook,
                            contentDescription = null,
                            tint = domain.text,
                            modifier = Modifier.size(AppComponentSizes.iconSm),
                          )
                          Text(
                            text = "المواد المسندة لك في هذه الشعبة",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = domain.text,
                          )
                        }
                        FlowRow(
                          horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                          verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                          modifier = Modifier.testTag("section_teacher_subjects"),
                        ) {
                          access.assignedSubjects.forEach { subj ->
                            StandardStatusBadge(
                              label = subj.nameAr,
                              tone = StatusTone.INFO,
                            )
                          }
                        }
                      }
                    }
                    val secStats = if (state.isTeacherRole) {
                      state.teacherScopedAnalytics?.sectionById(sec.id)
                    } else {
                      null
                    }
                    if (secStats != null) {
                      val attPct = secStats.attendance.attendanceRatePercent?.let {
                        String.format(java.util.Locale.US, "%.1f%%", it)
                      } ?: "لا توجد بيانات كافية"
                      val grdPct = secStats.grades.averagePercentage?.let {
                        String.format(java.util.Locale.US, "%.1f%%", it)
                      } ?: "لا توجد نتائج معتمدة"
                      Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().testTag("section_teacher_analytics_card"),
                      ) {
                        Column(
                          modifier = Modifier.padding(AppSpacing.sm),
                          verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                          Text(
                            text = "ملخص أداء الشعبة (ضمن موادك المسندة فقط)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                          )
                          Text(
                            text = "الحضور: $attPct • متوسط النسب المعتمدة (غير موزون): $grdPct • بدون درجة (متاح): ${secStats.grades.studentsWithoutGradesCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        }
                      }
                    }
                  }
                }
              }

              // Role-gated Quick Actions row
              if (state.canOpenAttendance || state.canOpenGrades || state.canCreateStudent) {
                item {
                  FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                  ) {
                    if (state.canOpenAttendance) {
                      FilledTonalButton(
                        onClick = { onOpenAttendance(sec.id) },
                        modifier = Modifier
                          .heightIn(min = AppComponentSizes.minTouchTarget)
                          .testTag("section_open_attendance_button"),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.FactCheck,
                          contentDescription = null,
                          modifier = Modifier.size(AppComponentSizes.iconMd),
                        )
                        Spacer(Modifier.size(AppSpacing.xs))
                        Text("الحضور والغياب")
                      }
                    }
                    if (state.canOpenGrades) {
                      FilledTonalButton(
                        onClick = { onOpenGrades(sec.id) },
                        modifier = Modifier
                          .heightIn(min = AppComponentSizes.minTouchTarget)
                          .testTag("section_open_grades_button"),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.Grade,
                          contentDescription = null,
                          modifier = Modifier.size(AppComponentSizes.iconMd),
                        )
                        Spacer(Modifier.size(AppSpacing.xs))
                        Text("الدرجات والامتحانات")
                      }
                    }
                    if (state.canCreateStudent) {
                      Button(
                        onClick = {
                          dialogErrorAr = null
                          showAddStudentDialog = true
                        },
                        modifier = Modifier
                          .heightIn(min = AppComponentSizes.minTouchTarget)
                          .testTag("section_add_student_button"),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.Add,
                          contentDescription = null,
                          modifier = Modifier.size(AppComponentSizes.iconMd),
                        )
                        Spacer(Modifier.size(AppSpacing.xs))
                        Text("إضافة طالب")
                      }
                    }
                  }
                }
              }

              // Student table section
              item {
                DomainSectionHeader(
                  title = "كشف طلاب الشعبة",
                  domainPalette = domain,
                  icon = Icons.Outlined.Groups,
                  trailingCountLabel = if (state.canViewStudents) "${access.students.size} طالب" else null,
                )
              }

              if (!state.canViewStudents) {
                item {
                  SecurityNoticeCard(
                    icon = Icons.Outlined.Lock,
                    text = "عرض كشف الطلاب وملفاتهم الأكاديمية متاح فقط للإدارة والمعلمين المخوّلين.",
                    modifier = Modifier.testTag("section_students_restricted"),
                  )
                }
              } else {
                item {
                  OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("بحث باسم الطالب أو الرمز المدرسي…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("section_students_search_input"),
                  )
                }

                if (filteredStudents.isEmpty()) {
                  item {
                    GamifiedEmptyState(
                      title = if (q.isNotBlank()) "لا توجد نتائج مطابقة" else "لا يوجد طلاب مسجلون في هذه الشعبة",
                      description = when {
                        q.isNotBlank() -> "جرّب تعديل عبارة البحث أو مسحها لعرض جميع طلاب الشعبة."
                        state.canCreateStudent -> "اضغط «إضافة طالب» لتسجيل أول طالب ضمن ${access.gradeNameAr} — شعبة ${sec.nameAr}."
                        else -> "لم يُسجّل طلاب نشطون في هذه الشعبة حتى الآن."
                      },
                      icon = Icons.Outlined.Groups,
                      domainPalette = domain,
                      actionLabel = when {
                        q.isNotBlank() -> "مسح البحث"
                        state.canCreateStudent -> "إضافة طالب"
                        else -> null
                      },
                      onActionClick = when {
                        q.isNotBlank() -> { { searchQuery = "" } }
                        state.canCreateStudent -> { { dialogErrorAr = null; showAddStudentDialog = true } }
                        else -> null
                      },
                    )
                  }
                } else {
                  // Excel-like table header row
                  item {
                    Surface(
                      color = MaterialTheme.colorScheme.surfaceContainerHigh,
                      shape = MaterialTheme.shapes.small,
                      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                      modifier = Modifier
                        .fillMaxWidth()
                        .testTag("section_students_table_header"),
                    ) {
                      Row(
                        modifier = Modifier
                          .fillMaxWidth()
                          .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Text(
                          text = "#",
                          style = MaterialTheme.typography.labelMedium,
                          fontWeight = FontWeight.Bold,
                          textAlign = TextAlign.Center,
                          modifier = Modifier.width(32.dp),
                        )
                        Text(
                          text = "اسم الطالب",
                          style = MaterialTheme.typography.labelMedium,
                          fontWeight = FontWeight.Bold,
                          modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = AppSpacing.xs),
                        )
                        Text(
                          text = "الرمز / الحالة",
                          style = MaterialTheme.typography.labelMedium,
                          fontWeight = FontWeight.Bold,
                          textAlign = TextAlign.Center,
                          modifier = Modifier.width(90.dp),
                        )
                        Text(
                          text = "الملف",
                          style = MaterialTheme.typography.labelMedium,
                          fontWeight = FontWeight.Bold,
                          textAlign = TextAlign.Center,
                          modifier = Modifier.width(48.dp),
                        )
                      }
                    }
                  }

                  itemsIndexed(
                    items = filteredStudents,
                    key = { _, student -> student.id },
                  ) { index, student ->
                    StudentTableRow(
                      serialNumber = index + 1,
                      student = student,
                      isEven = index % 2 == 0,
                      onOpenProfile = {
                        onOpenStudentProfile(student.id, student.academicYearId)
                      },
                    )
                    HorizontalDivider(
                      thickness = 0.5.dp,
                      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                  }
                }
              }

              item { Spacer(Modifier.height(AppSpacing.md)) }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StudentTableRow(
  serialNumber: Int,
  student: StudentModel,
  isEven: Boolean,
  onOpenProfile: () -> Unit,
) {
  val bgColor = if (isEven) {
    MaterialTheme.colorScheme.surfaceContainerLowest
  } else {
    MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
  }
  val statusTone = when (student.enrollmentStatus) {
    StudentEnrollmentStatus.ACTIVE -> StatusTone.SUCCESS
    StudentEnrollmentStatus.TRANSFERRED -> StatusTone.WARNING
    StudentEnrollmentStatus.WITHDRAWN -> StatusTone.ERROR
    StudentEnrollmentStatus.GRADUATED -> StatusTone.INFO
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(bgColor)
      .heightIn(min = 56.dp)
      .clickable(role = Role.Button, onClick = onOpenProfile)
      .padding(start = AppSpacing.sm, end = 2.dp, top = AppSpacing.xs, bottom = AppSpacing.xs)
      .testTag("section_student_row_${student.id}")
      .semantics {
        contentDescription = "الطالب رقم $serialNumber، ${student.fullName}، الرمز ${student.studentCode}، فتح الملف الأكاديمي"
      },
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = serialNumber.toString(),
      style = MaterialTheme.typography.bodySmall,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
      modifier = Modifier.width(32.dp),
    )
    Column(
      modifier = Modifier
        .weight(1f)
        .padding(horizontal = AppSpacing.xs),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = student.fullName,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Column(
      modifier = Modifier.width(90.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      if (student.studentCode.isNotBlank()) {
        Text(
          text = student.studentCode,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      StandardStatusBadge(
        label = student.enrollmentStatus.labelAr,
        tone = statusTone,
      )
    }
    IconButton(
      onClick = onOpenProfile,
      modifier = Modifier.testTag("section_student_profile_${student.id}"),
    ) {
      Icon(
        imageVector = Icons.Outlined.AccountCircle,
        contentDescription = "فتح الملف الأكاديمي للطالب ${student.fullName}",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(AppComponentSizes.iconLg),
      )
    }
  }
}
