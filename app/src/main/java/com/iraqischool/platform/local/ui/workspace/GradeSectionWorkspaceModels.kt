package com.iraqischool.platform.local.ui.workspace

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.HierarchicalAcademicAnalyticsSnapshot
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.SectionModel
import com.iraqischool.platform.local.model.StudentModel
import com.iraqischool.platform.ui.UserFeedbackBanner

/**
 * Lightweight subject tag shown inside a section for teachers (strictly assigned subjects only).
 */
data class SectionSubjectTag(
  val id: String,
  val nameAr: String,
  val code: String,
)

/**
 * Section card data within the Central Grade & Section Workspace.
 */
data class WorkspaceSectionSummary(
  val section: SectionModel,
  val assignedSubjects: List<SectionSubjectTag> = emptyList(),
)

/**
 * Student row rendered inside the Excel-like table in [SectionWorkspaceScreen].
 */
data class WorkspaceStudentRow(
  val serialNumber: Int,
  val student: StudentModel,
)

/**
 * State returned when resolving access to a specific section inside [SectionWorkspaceScreen].
 * Guarantees fail-closed behavior for teachers manually requesting an unassigned sectionId.
 */
sealed interface SectionAccessState {
  data object Loading : SectionAccessState

  data class Allowed(
    val section: SectionModel,
    val gradeNameAr: String,
    val academicYearLabel: String,
    val students: List<StudentModel>,
    val assignedSubjects: List<SectionSubjectTag>,
  ) : SectionAccessState

  data class Denied(
    val reasonAr: String,
  ) : SectionAccessState

  data class NotFound(
    val messageAr: String,
  ) : SectionAccessState
}

/**
 * Immutable UI state for the Central Grade & Section Workspace (Phase 2).
 */
data class GradeWorkspaceUiState(
  val schoolId: String = "",
  val schoolName: String = "",
  val activeRole: SchoolRole = SchoolRole.PRINCIPAL,
  val activeProfileId: String = "",
  val activeProfileName: String = "",
  val isLoading: Boolean = true,
  val isSaving: Boolean = false,
  val deniedMessageAr: String? = null,
  val banner: UserFeedbackBanner? = null,
  val academicYears: List<LocalAcademicYear> = emptyList(),
  val currentYear: LocalAcademicYear? = null,
  val grades: List<GradeLevelModel> = emptyList(),
  val allSections: List<SectionModel> = emptyList(),
  val sectionSummariesByGrade: Map<String, List<WorkspaceSectionSummary>> = emptyMap(),
  val teacherAssignedSubjectsBySection: Map<String, List<SectionSubjectTag>> = emptyMap(),
  val studentsBySection: Map<String, List<StudentModel>> = emptyMap(),
  val canCreateSection: Boolean = false,
  val canViewStudents: Boolean = false,
  val canCreateStudent: Boolean = false,
  val canOpenAttendance: Boolean = false,
  val canOpenGrades: Boolean = false,
  val isTeacherRole: Boolean = false,
  val teacherScopeBlockedMessageAr: String? = null,
  val teacherScopedAnalytics: HierarchicalAcademicAnalyticsSnapshot? = null,
) {
  fun sectionsForGrade(gradeId: String): List<WorkspaceSectionSummary> =
    sectionSummariesByGrade[gradeId].orEmpty()

  fun gradeById(gradeId: String?): GradeLevelModel? =
    if (gradeId == null) null else grades.firstOrNull { it.id == gradeId }
}

/**
 * Orders actual grade levels from the database clearly without assuming only 6 grades exist.
 *
 * Iraqi primary grades 1–6 appear first in canonical order whenever present in the database,
 * followed by intermediate 1–3, preparatory 4–6, and any additional/custom grades ordered by
 * [GradeLevelModel.sortOrder] and Arabic name.
 */
object GradeOrderingHelper {

  private val canonicalRankByName = listOf(
    listOf("الأول الابتدائي", "الاول الابتدائي") to 10,
    listOf("الثاني الابتدائي") to 20,
    listOf("الثالث الابتدائي") to 30,
    listOf("الرابع الابتدائي") to 40,
    listOf("الخامس الابتدائي") to 50,
    listOf("السادس الابتدائي") to 60,
    listOf("الأول المتوسط", "الاول المتوسط") to 110,
    listOf("الثاني المتوسط") to 120,
    listOf("الثالث المتوسط") to 130,
    listOf("الرابع الإعدادي", "الرابع الاعدادي", "الرابع العلمي", "الرابع الأدبي", "الرابع الادبي") to 210,
    listOf("الخامس الإعدادي", "الخامس الاعدادي", "الخامس العلمي", "الخامس الأدبي", "الخامس الادبي") to 220,
    listOf("السادس الإعدادي", "السادس الاعدادي", "السادس العلمي", "السادس الأدبي", "السادس الادبي") to 230,
  )

  fun rankOf(grade: GradeLevelModel): Int {
    val normalized = grade.nameAr.trim()
    for ((patterns, rank) in canonicalRankByName) {
      if (patterns.any { normalized.contains(it) }) {
        // Tie-break scientific/literary variants consistently
        val branchOffset = when {
          normalized.contains("العلمي") -> 0
          normalized.contains("الأدبي") || normalized.contains("الادبي") -> 1
          else -> 0
        }
        return rank + branchOffset
      }
    }
    return 1_000 + grade.sortOrder.coerceIn(0, 999)
  }

  fun sortGradeLevels(grades: List<GradeLevelModel>): List<GradeLevelModel> =
    grades.sortedWith(
      compareBy<GradeLevelModel>(
        { it.isArchived },
        { rankOf(it) },
        { it.sortOrder },
        { it.nameAr },
      ),
    )

  fun sortSections(sections: List<SectionModel>): List<SectionModel> =
    sections.sortedWith(
      compareBy<SectionModel>(
        { it.isArchived },
        { it.nameAr },
        { it.id },
      ),
    )

  fun sortStudents(students: List<StudentModel>): List<StudentModel> =
    students.sortedWith(
      compareBy<StudentModel>(
        { it.isArchived },
        { it.fullName },
        { it.studentCode },
      ),
    )
}
