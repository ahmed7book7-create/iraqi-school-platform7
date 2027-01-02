package com.iraqischool.platform.local.data.analytics

import com.iraqischool.platform.local.data.db.LocalAcademicYearEntity
import com.iraqischool.platform.local.data.db.LocalAttendanceRecordEntity
import com.iraqischool.platform.local.data.db.LocalExamEntity
import com.iraqischool.platform.local.data.db.LocalGradeLevelEntity
import com.iraqischool.platform.local.data.db.LocalSectionEntity
import com.iraqischool.platform.local.data.db.LocalStudentEntity
import com.iraqischool.platform.local.data.db.LocalStudentGradeEntity
import com.iraqischool.platform.local.data.db.LocalSubjectEntity
import com.iraqischool.platform.local.data.db.LocalTeacherAssignmentEntity
import com.iraqischool.platform.local.data.db.LocalTeacherEntity
import com.iraqischool.platform.local.model.AttendanceRollup
import com.iraqischool.platform.local.model.AttendanceStatus
import com.iraqischool.platform.local.model.GradeAcademicAnalytics
import com.iraqischool.platform.local.model.GradeCalculator
import com.iraqischool.platform.local.model.GradeDistributionBuckets
import com.iraqischool.platform.local.model.GradeLevelModel
import com.iraqischool.platform.local.model.GradeWorkflowStatus
import com.iraqischool.platform.local.model.GradesRollup
import kotlin.math.abs
import com.iraqischool.platform.local.model.HierarchicalAcademicAnalyticsSnapshot
import com.iraqischool.platform.local.model.LocalAcademicYear
import com.iraqischool.platform.local.model.SectionAcademicAnalytics
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.SubjectAcademicAnalytics
import com.iraqischool.platform.local.model.TeacherAcademicAnalytics
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.security.TeacherAssignmentPair
import com.iraqischool.platform.local.security.TeacherScope
import com.iraqischool.platform.local.ui.workspace.GradeOrderingHelper

/**
 * Pure, deterministic, zero-duplication calculator for Phase 3A — Hierarchical Academic Analytics.
 *
 * Mathematical & security guarantees:
 * 1. Filters ALL students, attendance, exams, and teacher assignments strictly to `selectedYearId`.
 *    Never mixes historical or archived students into current enrollment counts.
 * 2. Deduplicates grade entries by `(examId, studentId)` before computing ANY rollup so a grade
 *    can NEVER be counted twice regardless of access path or assignment structure.
 * 3. Never treats ungraded students as failing: `passRatePercent` uses ONLY recorded valid grades
 *    as its denominator, and `studentsWithoutGradesCount` is reported separately.
 * 4. Returns `null` percentages (never misleading `0.0%`) when insufficient records exist.
 * 5. Enforces fail-closed [TeacherScope] isolation when building teacher-scoped snapshots.
 * 6. Respects source-module flags (`allowStudents`, `allowAttendance`, `allowGrades`, `allowTeachers`).
 */
object HierarchicalAcademicAnalyticsCalculator {

  fun compute(
    years: List<LocalAcademicYearEntity>,
    selectedYearId: String?,
    grades: List<LocalGradeLevelEntity>,
    sections: List<LocalSectionEntity>,
    subjects: List<LocalSubjectEntity>,
    teachers: List<LocalTeacherEntity>,
    assignments: List<LocalTeacherAssignmentEntity>,
    students: List<LocalStudentEntity>,
    attendanceRecords: List<LocalAttendanceRecordEntity>,
    exams: List<LocalExamEntity>,
    gradeEntries: List<LocalStudentGradeEntity>,
    teacherScope: TeacherScope? = null,
    allowStudents: Boolean = true,
    allowAttendance: Boolean = true,
    allowGrades: Boolean = true,
    allowTeachers: Boolean = true,
  ): HierarchicalAcademicAnalyticsSnapshot {
    val domainYears = years
      .sortedWith(compareByDescending<LocalAcademicYearEntity> { it.isCurrent }.thenByDescending { it.startDateIso })
      .map {
        LocalAcademicYear(
          id = it.id,
          schoolId = it.schoolId,
          label = it.label,
          startDateIso = it.startDateIso,
          endDateIso = it.endDateIso,
          isCurrent = it.isCurrent,
          isArchived = it.isArchived,
          createdAtEpochMs = it.createdAtEpochMs,
        )
      }

    // Fail-closed for blocked teacher scope
    if (teacherScope is TeacherScope.EmptyBlockedScope) {
      return HierarchicalAcademicAnalyticsSnapshot(
        academicYearId = "",
        academicYearLabel = "غير متاح",
        availableYears = emptyList(),
        isTeacherScopedView = true,
        allowStudents = false,
        allowAttendance = false,
        allowGrades = false,
        allowTeachers = false,
      )
    }

    val isTeacherScoped = teacherScope is TeacherScope.Scoped
    val effectiveYear = if (teacherScope is TeacherScope.Scoped) {
      // Teacher scope is strictly locked to the current non-archived academic year
      if (selectedYearId != null && selectedYearId != teacherScope.academicYearId) {
        return HierarchicalAcademicAnalyticsSnapshot(
          academicYearId = selectedYearId,
          academicYearLabel = domainYears.firstOrNull { it.id == selectedYearId }?.label ?: "غير مسموح",
          availableYears = domainYears.filter { it.id == teacherScope.academicYearId },
          isTeacherScopedView = true,
          allowStudents = allowStudents,
          allowAttendance = allowAttendance,
          allowGrades = allowGrades,
          allowTeachers = allowTeachers,
        )
      }
      domainYears.firstOrNull { it.id == teacherScope.academicYearId }
    } else {
      domainYears.firstOrNull { it.id == selectedYearId }
        ?: domainYears.firstOrNull { it.isCurrent && !it.isArchived }
        ?: domainYears.firstOrNull { !it.isArchived }
        ?: domainYears.firstOrNull()
    }

    if (effectiveYear == null) {
      return HierarchicalAcademicAnalyticsSnapshot(
        academicYearId = "",
        academicYearLabel = "لا يوجد عام دراسي",
        availableYears = domainYears,
        isTeacherScopedView = isTeacherScoped,
        allowStudents = allowStudents,
        allowAttendance = allowAttendance,
        allowGrades = allowGrades,
        allowTeachers = allowTeachers,
      )
    }

    val yearId = effectiveYear.id

    // Active non-archived structure strictly for the selected academic year
    val yearSections = sections.filter { sec ->
      !sec.isArchived && sec.academicYearId == yearId &&
        (teacherScope !is TeacherScope.Scoped || teacherScope.allowsSection(sec.id, yearId))
    }
    val yearSectionIds = yearSections.map { it.id }.toSet()

    val visibleGradeIds = if (isTeacherScoped) {
      yearSections.map { it.gradeLevelId }.toSet()
    } else {
      grades.filter { !it.isArchived }.map { it.id }.toSet()
    }

    val orderedGrades = GradeOrderingHelper.sortGradeLevels(
      grades
        .filter { !it.isArchived && it.id in visibleGradeIds }
        .map {
          GradeLevelModel(
            id = it.id,
            schoolId = it.schoolId,
            nameAr = it.nameAr,
            stageType = it.stageType,
            sortOrder = it.sortOrder,
            isArchived = it.isArchived,
          )
        },
    )
    val gradeMap = orderedGrades.associateBy { it.id }

    val activeSubjects = subjects.filter { subj ->
      !subj.isArchived &&
        (teacherScope !is TeacherScope.Scoped || subj.id in teacherScope.assignedSubjectIds)
    }.sortedBy { it.nameAr }
    val subjectMap = activeSubjects.associateBy { it.id }

    // Students enrolled strictly in selected academic year (ACTIVE + non-archived; NO historical mixing)
    val activeStudents = if (allowStudents) {
      students.filter { st ->
        !st.isArchived &&
          st.academicYearId == yearId &&
          st.enrollmentStatus == StudentEnrollmentStatus.ACTIVE.name &&
          st.sectionId in yearSectionIds
      }
    } else {
      emptyList()
    }
    val activeStudentsBySection = activeStudents.groupBy { it.sectionId }
    val activeStudentSectionById = activeStudents.associate { it.id to it.sectionId }

    // Attendance records strictly for selected academic year & visible sections
    val yearAttendance = if (allowAttendance) {
      attendanceRecords.filter { rec ->
        rec.academicYearId == yearId && rec.sectionId in yearSectionIds
      }
    } else {
      emptyList()
    }
    val attendanceBySection = yearAttendance.groupBy { it.sectionId }

    // Active exams strictly for selected academic year & visible sections (and teacher pairs when scoped)
    val yearExams = if (allowGrades) {
      exams.filter { ex ->
        !ex.isArchived &&
          ex.academicYearId == yearId &&
          ex.sectionId in yearSectionIds &&
          (teacherScope !is TeacherScope.Scoped || teacherScope.allowsPair(ex.sectionId, ex.subjectId, yearId))
      }
    } else {
      emptyList()
    }
    val yearExamMap = yearExams.associateBy { it.id }

    // STRICT DEDUPLICATION: every (examId, studentId) grade entry is counted EXACTLY once!
    val dedupedGrades: List<LocalStudentGradeEntity> = if (allowGrades) {
      gradeEntries
        .asSequence()
        .filter { g -> g.examId in yearExamMap.keys }
        .groupBy { g -> g.examId to g.studentId }
        .values
        .map { dupGroup ->
          dupGroup.maxWith(compareBy<LocalStudentGradeEntity> { it.updatedAtEpochMs }.thenBy { it.id })
        }
    } else {
      emptyList()
    }
    val gradesByExamId = dedupedGrades.groupBy { it.examId }

    // Section-level rollups
    val sectionAnalyticsList = yearSections
      .sortedWith(compareBy<LocalSectionEntity>({ gradeMap[it.gradeLevelId]?.sortOrder ?: Int.MAX_VALUE }, { it.nameAr }))
      .map { sec ->
        val secStudents = activeStudentsBySection[sec.id].orEmpty()
        val secStudentIds = secStudents.map { it.id }.toSet()
        val secAtt = if (allowAttendance) computeAttendanceRollup(attendanceBySection[sec.id].orEmpty()) else AttendanceRollup()
        val secExams = if (allowGrades) yearExams.filter { it.sectionId == sec.id } else emptyList()
        val secGrades = if (allowGrades) {
          computeGradesRollup(
            exams = secExams,
            dedupedGradesByExamId = gradesByExamId,
            activeStudentPoolIds = secStudentIds,
            activeStudentSectionById = activeStudentSectionById,
            allowStudents = allowStudents,
          )
        } else {
          GradesRollup()
        }

        val secSubjects = if (allowGrades) {
          computeSubjectBreakdowns(
            exams = secExams,
            gradesByExamId = gradesByExamId,
            subjectMap = subjectMap,
            studentPoolIdsBySection = mapOf(sec.id to secStudentIds),
            activeStudentSectionById = activeStudentSectionById,
            sectionIdFilter = sec.id,
            allowStudents = allowStudents,
          )
        } else {
          emptyList()
        }

        SectionAcademicAnalytics(
          sectionId = sec.id,
          sectionNameAr = sec.nameAr,
          gradeLevelId = sec.gradeLevelId,
          gradeLevelNameAr = gradeMap[sec.gradeLevelId]?.nameAr ?: "غير محدد",
          roomLabel = sec.roomLabel,
          capacity = sec.capacity,
          activeStudentsCount = if (allowStudents) secStudents.size else 0,
          attendance = secAtt,
          grades = secGrades,
          subjects = secSubjects,
        )
      }

    val sectionsByGrade = sectionAnalyticsList.groupBy { it.gradeLevelId }

    // Grade-level rollups
    val gradeAnalyticsList = orderedGrades.map { g ->
      val gSections = sectionsByGrade[g.id].orEmpty()
      val gSectionIds = gSections.map { it.sectionId }.toSet()
      val gStudentIds = if (allowStudents) activeStudents.filter { it.gradeLevelId == g.id && it.sectionId in gSectionIds }.map { it.id }.toSet() else emptySet()
      val gAtt = if (allowAttendance) computeAttendanceRollup(yearAttendance.filter { it.sectionId in gSectionIds }) else AttendanceRollup()
      val gExams = if (allowGrades) yearExams.filter { it.sectionId in gSectionIds } else emptyList()
      val gGrades = if (allowGrades) {
        computeGradesRollup(
          exams = gExams,
          dedupedGradesByExamId = gradesByExamId,
          activeStudentPoolIds = gStudentIds,
          activeStudentSectionById = activeStudentSectionById,
          allowStudents = allowStudents,
        )
      } else {
        GradesRollup()
      }
      val gPoolBySec = gSections.associate { sec ->
        sec.sectionId to activeStudentsBySection[sec.sectionId].orEmpty().map { it.id }.toSet()
      }
      val gSubjects = if (allowGrades) {
        computeSubjectBreakdowns(
          exams = gExams,
          gradesByExamId = gradesByExamId,
          subjectMap = subjectMap,
          studentPoolIdsBySection = gPoolBySec,
          activeStudentSectionById = activeStudentSectionById,
          sectionIdFilter = null,
          allowStudents = allowStudents,
        )
      } else {
        emptyList()
      }

      GradeAcademicAnalytics(
        gradeLevelId = g.id,
        gradeLevelNameAr = g.nameAr,
        stageType = g.stageType,
        sortOrder = g.sortOrder,
        activeSectionsCount = gSections.size,
        activeStudentsCount = if (allowStudents) gStudentIds.size else 0,
        attendance = gAtt,
        grades = gGrades,
        sections = gSections,
        subjects = gSubjects,
      )
    }

    // School/Scope-level rollups
    val allActiveStudentIds = activeStudents.map { it.id }.toSet()
    val overallAtt = if (allowAttendance) computeAttendanceRollup(yearAttendance) else null
    val overallGrades = if (allowGrades) {
      computeGradesRollup(
        exams = yearExams,
        dedupedGradesByExamId = gradesByExamId,
        activeStudentPoolIds = allActiveStudentIds,
        activeStudentSectionById = activeStudentSectionById,
        allowStudents = allowStudents,
      )
    } else {
      null
    }
    val allPoolBySec = yearSections.associate { sec ->
      sec.id to activeStudentsBySection[sec.id].orEmpty().map { it.id }.toSet()
    }
    val overallSubjects = if (allowGrades) {
      computeSubjectBreakdowns(
        exams = yearExams,
        gradesByExamId = gradesByExamId,
        subjectMap = subjectMap,
        studentPoolIdsBySection = allPoolBySec,
        activeStudentSectionById = activeStudentSectionById,
        sectionIdFilter = null,
        allowStudents = allowStudents,
      )
    } else {
      emptyList()
    }

    // Teacher-level analytics strictly for the selected academic year & visible scope
    val teacherBreakdown = if (allowTeachers) {
      val yearAssignments = assignments.filter { a ->
        a.academicYearId == yearId &&
          a.sectionId in yearSectionIds &&
          (teacherScope !is TeacherScope.Scoped || a.teacherId == teacherScope.linkedTeacherId)
      }
      val assignmentsByTeacher = yearAssignments.groupBy { it.teacherId }
      val visibleTeachers = teachers.filter { t ->
        !t.isArchived &&
          (teacherScope !is TeacherScope.Scoped || t.id == teacherScope.linkedTeacherId) &&
          (t.id in assignmentsByTeacher.keys || teacherScope is TeacherScope.Scoped)
      }.sortedBy { it.fullName }

      visibleTeachers.map { t ->
        val tAssignments = assignmentsByTeacher[t.id].orEmpty()
        val tSectionIds = tAssignments.map { it.sectionId }.toSet()
        val tSubjectIds = tAssignments.map { it.subjectId }.toSet()
        val tPairs = tAssignments.map { TeacherAssignmentPair(it.sectionId, it.subjectId) }.toSet()
        val tStudentIds = if (allowStudents) {
          activeStudents.filter { it.sectionId in tSectionIds }.map { it.id }.toSet()
        } else {
          emptySet()
        }
        val tAtt = if (allowAttendance) {
          computeAttendanceRollup(yearAttendance.filter { it.sectionId in tSectionIds })
        } else {
          null
        }
        val tExams = if (allowGrades) {
          yearExams.filter { TeacherAssignmentPair(it.sectionId, it.subjectId) in tPairs }
        } else {
          emptyList()
        }
        val tGrades = if (allowGrades) {
          computeGradesRollup(
            exams = tExams,
            dedupedGradesByExamId = gradesByExamId,
            activeStudentPoolIds = tStudentIds,
            activeStudentSectionById = activeStudentSectionById,
            allowStudents = allowStudents,
          )
        } else {
          null
        }
        val tPoolBySec = tSectionIds.associateWith { secId ->
          activeStudentsBySection[secId].orEmpty().map { it.id }.toSet()
        }
        val tSubjects = if (allowGrades) {
          computeSubjectBreakdowns(
            exams = tExams,
            gradesByExamId = gradesByExamId,
            subjectMap = subjectMap,
            studentPoolIdsBySection = tPoolBySec,
            activeStudentSectionById = activeStudentSectionById,
            sectionIdFilter = null,
            allowStudents = allowStudents,
          )
        } else {
          emptyList()
        }

        TeacherAcademicAnalytics(
          teacherId = t.id,
          teacherName = t.fullName,
          employeeCode = t.employeeCode,
          employmentStatusLabelAr = TeacherEmploymentStatus.fromWire(t.employmentStatus).labelAr,
          assignedSectionsCount = tSectionIds.size,
          assignedSubjectsCount = tSubjectIds.size,
          weeklyPeriodsTotal = tAssignments.sumOf { it.weeklyPeriods },
          assignedSubjectNames = tSubjectIds.mapNotNull { subjectMap[it]?.nameAr }.sorted(),
          assignedSectionIds = tSectionIds.sorted(),
          attendance = tAtt,
          grades = tGrades,
          subjects = tSubjects,
        )
      }
    } else {
      emptyList()
    }

    return HierarchicalAcademicAnalyticsSnapshot(
      academicYearId = yearId,
      academicYearLabel = effectiveYear.label,
      availableYears = if (isTeacherScoped) domainYears.filter { it.id == yearId } else domainYears,
      isTeacherScopedView = isTeacherScoped,
      allowStudents = allowStudents,
      allowAttendance = allowAttendance,
      allowGrades = allowGrades,
      allowTeachers = allowTeachers,
      activeStudentsCount = if (allowStudents) activeStudents.size else 0,
      activeSectionsCount = yearSections.size,
      activeGradesCount = orderedGrades.size,
      attendance = overallAtt,
      grades = overallGrades,
      gradeBreakdown = gradeAnalyticsList,
      subjectBreakdown = overallSubjects,
      teacherBreakdown = teacherBreakdown,
    )
  }

  internal fun computeAttendanceRollup(records: List<LocalAttendanceRecordEntity>): AttendanceRollup {
    if (records.isEmpty()) {
      return AttendanceRollup(
        totalRecords = 0,
        unknownStatusCount = 0,
        attendanceRatePercent = null,
        absenceRatePercent = null,
        denominatorLabelAr = "لا توجد سجلات حضور مسجلة لهذا النطاق",
      )
    }
    var present = 0
    var late = 0
    var absent = 0
    var excused = 0
    var unknown = 0
    for (rec in records) {
      when (AttendanceStatus.fromWireOrNull(rec.status)) {
        AttendanceStatus.PRESENT -> present++
        AttendanceStatus.LATE -> late++
        AttendanceStatus.ABSENT -> absent++
        AttendanceStatus.EXCUSED -> excused++
        null -> unknown++
      }
    }
    val knownTotal = present + late + absent + excused
    if (knownTotal == 0) {
      return AttendanceRollup(
        totalRecords = 0,
        unknownStatusCount = unknown,
        attendanceRatePercent = null,
        absenceRatePercent = null,
        denominatorLabelAr = "لا توجد سجلات حضور بحالة معروفة (استُبعد $unknown سجل غير معروف من البسط والمقام)",
      )
    }
    val attendanceRate = ((present + late) * 100.0) / knownTotal.toDouble()
    val absenceRate = (absent * 100.0) / knownTotal.toDouble()
    val unknownSuffix = if (unknown > 0) " • استُبعد $unknown سجل غير معروف" else ""
    return AttendanceRollup(
      totalRecords = knownTotal,
      presentCount = present,
      lateCount = late,
      absentCount = absent,
      excusedCount = excused,
      unknownStatusCount = unknown,
      attendanceRatePercent = attendanceRate,
      absenceRatePercent = absenceRate,
      denominatorLabelAr = "البسط: حاضر + متأخر • المقام: $knownTotal سجل بحالة معروفة (حاضر + متأخر + غائب + إجازة)$unknownSuffix",
    )
  }

  internal fun computeGradesRollup(
    exams: List<LocalExamEntity>,
    dedupedGradesByExamId: Map<String, List<LocalStudentGradeEntity>>,
    activeStudentPoolIds: Set<String>,
    activeStudentSectionById: Map<String, String> = emptyMap(),
    allowStudents: Boolean,
  ): GradesRollup {
    val activeExamsCount = exams.size
    val approvedExams = exams.filter { it.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED.name }
    val approvedLocked = approvedExams.size
    val underReview = exams.count { it.workflowStatus == GradeWorkflowStatus.UNDER_REVIEW.name }
    val draft = exams.count { it.workflowStatus == GradeWorkflowStatus.DRAFT.name }

    var sumPct = 0.0
    var validCount = 0
    var excludedOutOfPool = 0
    var excludedInvalid = 0
    var passedCount = 0
    var failedCount = 0
    var exc = 0
    var vGood = 0
    var good = 0
    var fair = 0
    var acc = 0
    var failBand = 0
    var hasCustomPassing = false

    val gradedStudentIds = mutableSetOf<String>()
    val studentsWithAvailableApprovedExams = mutableSetOf<String>()
    val expectedExamsPerStudent = mutableMapOf<String, Int>()
    val recordedExamsPerStudent = mutableMapOf<String, Int>()

    val poolBySection = if (allowStudents) {
      activeStudentPoolIds.groupBy { activeStudentSectionById[it] }
    } else {
      emptyMap()
    }

    // ONLY APPROVED_LOCKED exams enter main academic indicators and comparisons.
    for (exam in approvedExams) {
      val maxValid = exam.maxScore.isFinite() && exam.maxScore > 0.0
      val passingValid = exam.passingScore.isFinite() && exam.passingScore >= 0.0 && exam.passingScore <= exam.maxScore
      if (!maxValid || !passingValid) {
        excludedInvalid++
        continue
      }

      if (abs(exam.passingScore - (exam.maxScore * 0.5)) > 0.001) {
        hasCustomPassing = true
      }

      val secPool = if (allowStudents) poolBySection[exam.sectionId].orEmpty().toSet() else emptySet()
      if (allowStudents && secPool.isNotEmpty()) {
        for (sid in secPool) {
          studentsWithAvailableApprovedExams += sid
          expectedExamsPerStudent[sid] = (expectedExamsPerStudent[sid] ?: 0) + 1
        }
      }

      val entries = dedupedGradesByExamId[exam.id].orEmpty()
      for (entry in entries) {
        if (!entry.score.isFinite() || entry.score < 0.0) {
          excludedInvalid++
          continue
        }
        if (allowStudents && entry.studentId !in secPool) {
          excludedOutOfPool++
          continue
        }
        val rawPct = (entry.score * 100.0) / exam.maxScore
        if (!rawPct.isFinite()) {
          excludedInvalid++
          continue
        }
        val pct = rawPct.coerceIn(0.0, 100.0)
        sumPct += pct
        validCount++
        gradedStudentIds += entry.studentId
        recordedExamsPerStudent[entry.studentId] = (recordedExamsPerStudent[entry.studentId] ?: 0) + 1

        if (entry.score >= exam.passingScore) {
          passedCount++
        } else {
          failedCount++
        }

        // Single source of truth for grade distribution bands: GradeCalculator.gradeBandAr
        when (GradeCalculator.gradeBandAr(pct)) {
          "امتياز" -> exc++
          "جيد جداً" -> vGood++
          "جيد" -> good++
          "متوسط" -> fair++
          "مقبول" -> acc++
          else -> failBand++
        }
      }
    }

    val ungradedCount = if (allowStudents) {
      studentsWithAvailableApprovedExams.count { it !in gradedStudentIds }
    } else {
      0
    }
    val withoutAvailableExamsCount = if (allowStudents) {
      activeStudentPoolIds.count { it !in studentsWithAvailableApprovedExams }
    } else {
      0
    }
    val fullyGradedCount = if (allowStudents) {
      studentsWithAvailableApprovedExams.count { sid ->
        val expected = expectedExamsPerStudent[sid] ?: 0
        expected > 0 && (recordedExamsPerStudent[sid] ?: 0) >= expected
      }
    } else {
      0
    }
    val expectedEntriesTotal = if (allowStudents) expectedExamsPerStudent.values.sum() else 0
    val coveragePct = if (allowStudents && expectedEntriesTotal > 0) {
      ((validCount * 100.0) / expectedEntriesTotal.toDouble()).coerceIn(0.0, 100.0)
    } else {
      null
    }

    val denominatorLabel = when {
      approvedLocked == 0 && (draft > 0 || underReview > 0) ->
        "لا توجد نتائج معتمدة بعد (يوجد ${draft + underReview} امتحان مسودة أو قيد المراجعة مستبعد من المتوسط)"
      approvedLocked == 0 ->
        "لا توجد نتائج معتمدة بعد"
      validCount == 0 ->
        "يوجد $approvedLocked امتحان معتمد ومقفل بانتظار رصد الدرجات"
      else ->
        "متوسط نسب غير موزون من أصل $validCount درجة معتمدة ومقفلة فقط (لا يشمل المسودات أو قيد المراجعة ولا يُعدّ غير المُقيّم راسباً)"
    }

    return GradesRollup(
      activeExamsCount = activeExamsCount,
      approvedLockedExamsCount = approvedLocked,
      underReviewExamsCount = underReview,
      draftExamsCount = draft,
      recordedGradesCount = validCount,
      excludedOutOfPoolGradesCount = excludedOutOfPool,
      excludedInvalidGradesCount = excludedInvalid,
      studentsWithGradesCount = gradedStudentIds.size,
      studentsWithoutGradesCount = ungradedCount,
      studentsWithoutAvailableExamsCount = withoutAvailableExamsCount,
      fullyGradedStudentsCount = fullyGradedCount,
      expectedGradeEntriesCount = expectedEntriesTotal,
      gradeEntryCoveragePercent = coveragePct,
      passedGradesCount = passedCount,
      failedGradesCount = failedCount,
      averagePercentage = if (validCount == 0) null else sumPct / validCount.toDouble(),
      passRatePercent = if (validCount == 0) null else (passedCount * 100.0) / validCount.toDouble(),
      hasCustomPassingThreshold = hasCustomPassing,
      distribution = GradeDistributionBuckets(
        excellent = exc,
        veryGood = vGood,
        good = good,
        fair = fair,
        acceptable = acc,
        failed = failBand,
      ),
      denominatorLabelAr = denominatorLabel,
    )
  }

  private fun computeSubjectBreakdowns(
    exams: List<LocalExamEntity>,
    gradesByExamId: Map<String, List<LocalStudentGradeEntity>>,
    subjectMap: Map<String, LocalSubjectEntity>,
    studentPoolIdsBySection: Map<String, Set<String>>,
    activeStudentSectionById: Map<String, String>,
    sectionIdFilter: String?,
    allowStudents: Boolean,
  ): List<SubjectAcademicAnalytics> {
    if (exams.isEmpty()) return emptyList()
    return exams
      .groupBy { it.subjectId }
      .entries
      .mapNotNull { (subjectId, subjectExams) ->
        val subj = subjectMap[subjectId] ?: return@mapNotNull null
        val approvedSectionIds = subjectExams
          .filter { it.workflowStatus == GradeWorkflowStatus.APPROVED_LOCKED.name }
          .map { it.sectionId }
          .toSet()
        val poolIds = if (allowStudents) {
          approvedSectionIds.flatMap { studentPoolIdsBySection[it].orEmpty() }.toSet()
        } else {
          emptySet()
        }
        val rollup = computeGradesRollup(
          exams = subjectExams,
          dedupedGradesByExamId = gradesByExamId,
          activeStudentPoolIds = poolIds,
          activeStudentSectionById = activeStudentSectionById,
          allowStudents = allowStudents,
        )
        SubjectAcademicAnalytics(
          subjectId = subj.id,
          subjectNameAr = subj.nameAr,
          subjectCode = subj.code,
          sectionId = sectionIdFilter,
          activeStudentPoolCount = if (allowStudents) poolIds.size else 0,
          grades = rollup,
          completionRatePercent = rollup.gradeEntryCoveragePercent,
        )
      }
      .sortedBy { it.subjectNameAr }
  }
}
