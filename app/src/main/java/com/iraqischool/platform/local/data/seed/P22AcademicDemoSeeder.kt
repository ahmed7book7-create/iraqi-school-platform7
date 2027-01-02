package com.iraqischool.platform.local.data.seed

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.core.model.SchoolStageType
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalGradeLevelEntity
import com.iraqischool.platform.local.data.db.LocalSectionEntity
import com.iraqischool.platform.local.data.db.LocalSeedMetadataEntity
import com.iraqischool.platform.local.data.db.LocalStudentEnrollmentEntity
import com.iraqischool.platform.local.data.db.LocalStudentEntity
import com.iraqischool.platform.local.data.db.LocalSubjectEntity
import com.iraqischool.platform.local.data.db.LocalTeacherAssignmentEntity
import com.iraqischool.platform.local.data.db.LocalTeacherEntity
import com.iraqischool.platform.local.data.db.P22SeedDao
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.LocalDateValidator
import com.iraqischool.platform.local.model.StudentEnrollmentStatus
import com.iraqischool.platform.local.model.StudentGender
import com.iraqischool.platform.local.model.TeacherEmploymentStatus
import com.iraqischool.platform.local.model.academicprofile.EnrollmentRecordStatus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Idempotent P2.2 demo data seeder populating purely synthetic, interconnected Iraqi school data:
 * - 4 grade levels
 * - 6 sections
 * - 5 subjects
 * - 4 synthetic teachers
 * - 6 teacher-section-subject assignments
 * - 8 synthetic students distributed across sections
 *
 * Uses its own seed key inside `local_seed_metadata` so existing P2.1 v1 databases migrated to v2
 * are seeded exactly once without duplicating rows or overwriting user edits.
 */
class P22AcademicDemoSeeder(
  private val seedDao: P22SeedDao,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {
  private val mutex = Mutex()

  suspend fun ensureSeeded(schoolId: String): Boolean = mutex.withLock {
    val yearId = seedDao.findCurrentAcademicYearId(schoolId) ?: return@withLock false
    val now = nowEpochMsProvider()

    val grades = listOf(
      LocalGradeLevelEntity("grade_demo_p1", schoolId, "الأول الابتدائي", SchoolStageType.PRIMARY.name, 1, false, now, now),
      LocalGradeLevelEntity("grade_demo_p2", schoolId, "الثاني الابتدائي", SchoolStageType.PRIMARY.name, 2, false, now, now),
      LocalGradeLevelEntity("grade_demo_p3", schoolId, "الثالث الابتدائي", SchoolStageType.PRIMARY.name, 3, false, now, now),
      LocalGradeLevelEntity("grade_demo_p4", schoolId, "الرابع الابتدائي", SchoolStageType.PRIMARY.name, 4, false, now, now),
      LocalGradeLevelEntity("grade_demo_p5", schoolId, "الخامس الابتدائي", SchoolStageType.PRIMARY.name, 5, false, now, now),
      LocalGradeLevelEntity("grade_demo_p6", schoolId, "السادس الابتدائي", SchoolStageType.PRIMARY.name, 6, false, now, now),
      LocalGradeLevelEntity("grade_demo_i1", schoolId, "الأول المتوسط", SchoolStageType.INTERMEDIATE.name, 7, false, now, now),
      LocalGradeLevelEntity("grade_demo_s4", schoolId, "الرابع العلمي", SchoolStageType.PREPARATORY.name, 8, false, now, now),
    )

    val sections = listOf(
      LocalSectionEntity("sec_demo_p1_a", schoolId, yearId, "grade_demo_p1", "أ", 32, "قاعة 101", false, now, now),
      LocalSectionEntity("sec_demo_p1_b", schoolId, yearId, "grade_demo_p1", "ب", 32, "قاعة 102", false, now, now),
      LocalSectionEntity("sec_demo_p2_a", schoolId, yearId, "grade_demo_p2", "أ", 32, "قاعة 103", false, now, now),
      LocalSectionEntity("sec_demo_p3_a", schoolId, yearId, "grade_demo_p3", "أ", 32, "قاعة 104", false, now, now),
      LocalSectionEntity("sec_demo_p4_a", schoolId, yearId, "grade_demo_p4", "أ", 32, "قاعة 105", false, now, now),
      LocalSectionEntity("sec_demo_p5_a", schoolId, yearId, "grade_demo_p5", "أ", 30, "قاعة 106", false, now, now),
      LocalSectionEntity("sec_demo_p6_a", schoolId, yearId, "grade_demo_p6", "أ", 30, "قاعة 108", false, now, now),
      LocalSectionEntity("sec_demo_i1_a", schoolId, yearId, "grade_demo_i1", "أ", 34, "قاعة 201", false, now, now),
      LocalSectionEntity("sec_demo_i1_b", schoolId, yearId, "grade_demo_i1", "ب", 34, "قاعة 202", false, now, now),
      LocalSectionEntity("sec_demo_s4_a", schoolId, yearId, "grade_demo_s4", "أ", 28, "مختبر 301", false, now, now),
    )

    val subjects = listOf(
      LocalSubjectEntity("subj_demo_math", schoolId, "الرياضيات", "MATH", 5, false, now, now),
      LocalSubjectEntity("subj_demo_arab", schoolId, "اللغة العربية", "ARAB", 5, false, now, now),
      LocalSubjectEntity("subj_demo_eng", schoolId, "اللغة الإنكليزية", "ENG", 4, false, now, now),
      LocalSubjectEntity("subj_demo_sci", schoolId, "العلوم العامة", "SCI", 4, false, now, now),
      LocalSubjectEntity("subj_demo_isl", schoolId, "التربية الإسلامية", "ISL", 2, false, now, now),
    )

    val teachers = listOf(
      LocalTeacherEntity(
        id = "tchr_demo_01",
        schoolId = schoolId,
        employeeCode = "TCH-DEMO-01",
        fullName = "أ. علي الحسيني (تجريبي)",
        specialization = "رياضيات",
        phone = "07700000001",
        email = "math.demo@example.invalid",
        hireDateIso = "2019-10-01",
        employmentStatus = TeacherEmploymentStatus.ACTIVE.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalTeacherEntity(
        id = "tchr_demo_02",
        schoolId = schoolId,
        employeeCode = "TCH-DEMO-02",
        fullName = "أ. زينب التميمي (تجريبي)",
        specialization = "اللغة العربية",
        phone = "07700000002",
        email = "arabic.demo@example.invalid",
        hireDateIso = "2020-09-15",
        employmentStatus = TeacherEmploymentStatus.ACTIVE.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalTeacherEntity(
        id = "tchr_demo_03",
        schoolId = schoolId,
        employeeCode = "TCH-DEMO-03",
        fullName = "أ. محمد الدليمي (تجريبي)",
        specialization = "اللغة الإنكليزية",
        phone = "07700000003",
        email = "english.demo@example.invalid",
        hireDateIso = "2021-10-10",
        employmentStatus = TeacherEmploymentStatus.ON_LEAVE.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalTeacherEntity(
        id = "tchr_demo_04",
        schoolId = schoolId,
        employeeCode = "TCH-DEMO-04",
        fullName = "أ. مريم الكناني (تجريبي)",
        specialization = "علوم",
        phone = "07700000004",
        email = "science.demo@example.invalid",
        hireDateIso = "2018-09-01",
        employmentStatus = TeacherEmploymentStatus.ACTIVE.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalTeacherEntity(
        id = "tchr_demo_05",
        schoolId = schoolId,
        employeeCode = "TCH-DEMO-05",
        fullName = "أ. حيدر الموسوي (تجريبي)",
        specialization = "التربية الإسلامية",
        phone = "07700000005",
        email = "islamic.demo@example.invalid",
        hireDateIso = "2020-10-05",
        employmentStatus = TeacherEmploymentStatus.ACTIVE.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
      LocalTeacherEntity(
        id = "tchr_demo_06",
        schoolId = schoolId,
        employeeCode = "TCH-DEMO-06",
        fullName = "أ. ريم العبيدي (تجريبي)",
        specialization = "رياضيات وعلوم ابتدائية",
        phone = "07700000006",
        email = "primary.demo@example.invalid",
        hireDateIso = "2022-09-20",
        employmentStatus = TeacherEmploymentStatus.ACTIVE.name,
        isArchived = false,
        isDemoData = true,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      ),
    )

    val assignments = listOf(
      LocalTeacherAssignmentEntity("asg_demo_01", schoolId, yearId, "tchr_demo_01", "sec_demo_i1_a", "subj_demo_math", 5, now),
      LocalTeacherAssignmentEntity("asg_demo_02", schoolId, yearId, "tchr_demo_01", "sec_demo_s4_a", "subj_demo_math", 5, now),
      LocalTeacherAssignmentEntity("asg_demo_03", schoolId, yearId, "tchr_demo_02", "sec_demo_p1_a", "subj_demo_arab", 5, now),
      LocalTeacherAssignmentEntity("asg_demo_04", schoolId, yearId, "tchr_demo_02", "sec_demo_p6_a", "subj_demo_arab", 5, now),
      LocalTeacherAssignmentEntity("asg_demo_05", schoolId, yearId, "tchr_demo_03", "sec_demo_i1_b", "subj_demo_eng", 4, now),
      LocalTeacherAssignmentEntity("asg_demo_06", schoolId, yearId, "tchr_demo_04", "sec_demo_i1_a", "subj_demo_sci", 4, now),
      LocalTeacherAssignmentEntity("asg_demo_07", schoolId, yearId, "tchr_demo_05", "sec_demo_p1_b", "subj_demo_isl", 2, now),
      LocalTeacherAssignmentEntity("asg_demo_08", schoolId, yearId, "tchr_demo_05", "sec_demo_p4_a", "subj_demo_isl", 2, now),
      LocalTeacherAssignmentEntity("asg_demo_09", schoolId, yearId, "tchr_demo_05", "sec_demo_p5_a", "subj_demo_isl", 2, now),
      LocalTeacherAssignmentEntity("asg_demo_10", schoolId, yearId, "tchr_demo_06", "sec_demo_p2_a", "subj_demo_math", 5, now),
      LocalTeacherAssignmentEntity("asg_demo_11", schoolId, yearId, "tchr_demo_06", "sec_demo_p3_a", "subj_demo_math", 5, now),
      LocalTeacherAssignmentEntity("asg_demo_12", schoolId, yearId, "tchr_demo_06", "sec_demo_p4_a", "subj_demo_sci", 4, now),
      LocalTeacherAssignmentEntity("asg_demo_13", schoolId, yearId, "tchr_demo_06", "sec_demo_p5_a", "subj_demo_sci", 4, now),
    )

    val students = listOf(
      LocalStudentEntity("std_demo_01", schoolId, yearId, "grade_demo_p1", "sec_demo_p1_a", "STD-DEMO-101", "يوسف أحمد (تجريبي)", StudentGender.MALE.name, "2019-03-12", "أحمد كريم", "07800000101", "المنصور - محلة 601", StudentEnrollmentStatus.ACTIVE.name, "سجل تجريبي", false, true, now, now),
      LocalStudentEntity("std_demo_02", schoolId, yearId, "grade_demo_p1", "sec_demo_p1_a", "STD-DEMO-102", "فاطمة حسين (تجريبي)", StudentGender.FEMALE.name, "2019-05-20", "حسين جاسم", "07800000102", "اليرموك - محلة 612", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_03", schoolId, yearId, "grade_demo_p1", "sec_demo_p1_b", "STD-DEMO-103", "عباس سعد (تجريبي)", StudentGender.MALE.name, "2019-01-09", "سعد علي", "07800000103", "البياع - محلة 817", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_04", schoolId, yearId, "grade_demo_p6", "sec_demo_p6_a", "STD-DEMO-104", "رقية مصطفى (تجريبي)", StudentGender.FEMALE.name, "2014-07-18", "مصطفى رضا", "07800000104", "الدورة - محلة 824", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_05", schoolId, yearId, "grade_demo_i1", "sec_demo_i1_a", "STD-DEMO-105", "حيدر قاسم (تجريبي)", StudentGender.MALE.name, "2013-02-14", "قاسم نوري", "07800000105", "حي الجامعة - محلة 632", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_06", schoolId, yearId, "grade_demo_i1", "sec_demo_i1_a", "STD-DEMO-106", "نور الهدى طارق (تجريبي)", StudentGender.FEMALE.name, "2013-11-03", "طارق صالح", "07800000106", "حي الخضراء - محلة 636", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_07", schoolId, yearId, "grade_demo_i1", "sec_demo_i1_b", "STD-DEMO-107", "كرار وليد (تجريبي)", StudentGender.MALE.name, "2013-08-25", "وليد هاشم", "07800000107", "السيدية - محلة 823", StudentEnrollmentStatus.TRANSFERRED.name, "نقل تجريبي بين الشعب", false, true, now, now),
      LocalStudentEntity("std_demo_08", schoolId, yearId, "grade_demo_s4", "sec_demo_s4_a", "STD-DEMO-108", "سارة عمار (تجريبي)", StudentGender.FEMALE.name, "2010-04-30", "عمار فيصل", "07800000108", "الكرادة - محلة 901", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_09", schoolId, yearId, "grade_demo_p1", "sec_demo_p1_b", "STD-DEMO-109", "مصطفى سلام (تجريبي)", StudentGender.MALE.name, "2019-09-14", "سلام محمود", "07800000109", "البياع - محلة 819", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_10", schoolId, yearId, "grade_demo_p2", "sec_demo_p2_a", "STD-DEMO-201", "زينب عادل (تجريبي)", StudentGender.FEMALE.name, "2018-04-11", "عادل خليل", "07800000201", "المنصور - محلة 603", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_11", schoolId, yearId, "grade_demo_p2", "sec_demo_p2_a", "STD-DEMO-202", "أمير صباح (تجريبي)", StudentGender.MALE.name, "2018-10-22", "صباح حسن", "07800000202", "اليرموك - محلة 614", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_12", schoolId, yearId, "grade_demo_p3", "sec_demo_p3_a", "STD-DEMO-301", "ملاك رسول (تجريبي)", StudentGender.FEMALE.name, "2017-02-19", "رسول إبراهيم", "07800000301", "حي العدل - محلة 645", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_13", schoolId, yearId, "grade_demo_p3", "sec_demo_p3_a", "STD-DEMO-302", "علي رضا مهند (تجريبي)", StudentGender.MALE.name, "2017-06-08", "مهند عباس", "07800000302", "حي الجامعة - محلة 634", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_14", schoolId, yearId, "grade_demo_p4", "sec_demo_p4_a", "STD-DEMO-401", "حوراء جلال (تجريبي)", StudentGender.FEMALE.name, "2016-01-27", "جلال محمد", "07800000401", "حي الخضراء - محلة 638", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_15", schoolId, yearId, "grade_demo_p4", "sec_demo_p4_a", "STD-DEMO-402", "أحمد فاضل (تجريبي)", StudentGender.MALE.name, "2016-08-15", "فاضل ناصر", "07800000402", "العامرية - محلة 630", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_16", schoolId, yearId, "grade_demo_p5", "sec_demo_p5_a", "STD-DEMO-501", "بنين صادق (تجريبي)", StudentGender.FEMALE.name, "2015-03-05", "صادق جعفر", "07800000501", "الدورة - محلة 826", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
      LocalStudentEntity("std_demo_17", schoolId, yearId, "grade_demo_p5", "sec_demo_p5_a", "STD-DEMO-502", "سجاد حامد (تجريبي)", StudentGender.MALE.name, "2015-11-12", "حامد جواد", "07800000502", "السيدية - محلة 821", StudentEnrollmentStatus.ACTIVE.name, "", false, true, now, now),
    )

    val yearStartDateIso = seedDao.findCurrentAcademicYearStartDate(schoolId)
      ?.takeIf { LocalDateValidator.isValidIsoDate(it) }
      ?: CalendarDateUtils.todayIsoFromEpochMs(now)

    val enrollments = students.map { student ->
      val status = StudentEnrollmentStatus.fromWire(student.enrollmentStatus)
      val mappedEnrollmentStatus = when (status) {
        StudentEnrollmentStatus.ACTIVE -> EnrollmentRecordStatus.ACTIVE
        StudentEnrollmentStatus.TRANSFERRED -> EnrollmentRecordStatus.TRANSFERRED_OUT
        StudentEnrollmentStatus.WITHDRAWN -> EnrollmentRecordStatus.WITHDRAWN
        StudentEnrollmentStatus.GRADUATED -> EnrollmentRecordStatus.GRADUATED
      }
      val isCurrent = status == StudentEnrollmentStatus.ACTIVE && !student.isArchived
      val reasonAr = when {
        status == StudentEnrollmentStatus.TRANSFERRED ->
          "بيان تجريبي لطالب منقول؛ أُبقي endDateIso=NULL لعدم توفر تاريخ نقل صريح."
        status == StudentEnrollmentStatus.WITHDRAWN ->
          "بيان تجريبي لطالب منسحب؛ أُبقي endDateIso=NULL لعدم توفر تاريخ انسحاب صريح."
        status == StudentEnrollmentStatus.GRADUATED ->
          "بيان تجريبي لطالب متخرج؛ أُبقي endDateIso=NULL لعدم توفر تاريخ تخرج صريح."
        student.isArchived ->
          "بيان تجريبي لطالب مؤرشف بحالة ACTIVE؛ أُبقي isCurrent=0 وendDateIso=NULL."
        else ->
          "قيد أولي تجريبي متزامن مع بيانات العرض."
      }
      val idSuffix = student.id.removePrefix("std_demo_")
      LocalStudentEnrollmentEntity(
        id = "enr_demo_$idSuffix",
        schoolId = schoolId,
        studentId = student.id,
        academicYearId = student.academicYearId,
        gradeLevelId = student.gradeLevelId,
        sectionId = student.sectionId,
        enrollmentStatus = mappedEnrollmentStatus.name,
        startDateIso = yearStartDateIso,
        endDateIso = null,
        isCurrent = isCurrent,
        reasonAr = reasonAr,
        recordedByProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
        recordedByRole = SchoolRole.PRINCIPAL.name,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      )
    }

    val seedMeta = LocalSeedMetadataEntity(
      seedKey = SEED_KEY_P22_V1,
      schoolId = schoolId,
      seedRevision = SEED_REVISION,
      seededAtEpochMs = now,
    )
    val audit = LocalAuditLogEntity(
      id = "audit_seed_p22_v1",
      schoolId = schoolId,
      actorProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
      actorRole = SchoolRole.PRINCIPAL.name,
      module = "P22_FOUNDATION",
      action = "SEED_ACADEMIC_STRUCTURE",
      allowed = true,
      summaryAr = "تمت تهيئة بيانات تجريبية اصطناعية لمرة واحدة: 8 صفوف (الابتدائية الستة + الأول المتوسط + الرابع العلمي)، 10 شعب، 5 مواد، 6 معلمين، 13 إسناداً، 17 طالباً، و17 قيداً طلابياً.",
      createdAtEpochMs = now,
    )

    seedDao.seedP22AcademicDataIfAbsent(
      seedMeta = seedMeta,
      gradeLevels = grades,
      sections = sections,
      subjects = subjects,
      teachers = teachers,
      assignments = assignments,
      students = students,
      enrollments = enrollments,
      auditLog = audit,
      fallbackStartDateIso = yearStartDateIso,
      recordedByProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID,
      recordedByRole = SchoolRole.PRINCIPAL.name,
      nowEpochMs = now,
    )
  }

  companion object {
    const val SEED_KEY_P22_V1 = "iraqi_demo_p22_academic_seed_v1"
    const val SEED_REVISION = 2
  }
}
