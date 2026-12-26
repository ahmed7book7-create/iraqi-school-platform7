package com.iraqischool.platform.local.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Central registry for explicit, non-destructive migrations of [LocalSchoolDatabase].
 *
 * RULE (P2.0 / P2.1 / P2.2):
 * - NEVER call `fallbackToDestructiveMigration()` on [LocalSchoolDatabase].
 * - Every schema version bump registers an explicit `Migration(from, to)` here
 *   and is verified against exported JSON schemas in `app/schemas/`.
 */
object LocalSchoolMigrations {

  /**
   * P2.2 migration: adds 6 relational tables for School Administration, Teacher Management,
   * Teacher Assignments, and Student Management while preserving ALL P2.1 v1 rows intact.
   */
  val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_grade_levels` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `nameAr` TEXT NOT NULL,
          `stageType` TEXT NOT NULL,
          `sortOrder` INTEGER NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_grade_levels_schoolId` ON `local_grade_levels` (`schoolId`)",
      )
      db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_local_grade_levels_schoolId_nameAr` ON `local_grade_levels` (`schoolId`, `nameAr`)",
      )

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_sections` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT NOT NULL,
          `gradeLevelId` TEXT NOT NULL,
          `nameAr` TEXT NOT NULL,
          `capacity` INTEGER NOT NULL,
          `roomLabel` TEXT NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`gradeLevelId`) REFERENCES `local_grade_levels`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_sections_schoolId` ON `local_sections` (`schoolId`)",
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_sections_academicYearId` ON `local_sections` (`academicYearId`)",
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_sections_gradeLevelId` ON `local_sections` (`gradeLevelId`)",
      )
      db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_local_sections_academicYearId_gradeLevelId_nameAr` ON `local_sections` (`academicYearId`, `gradeLevelId`, `nameAr`)",
      )

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_subjects` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `nameAr` TEXT NOT NULL,
          `code` TEXT NOT NULL,
          `weeklyHours` INTEGER NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_subjects_schoolId` ON `local_subjects` (`schoolId`)",
      )
      db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_local_subjects_schoolId_code` ON `local_subjects` (`schoolId`, `code`)",
      )

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_teachers` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `employeeCode` TEXT NOT NULL,
          `fullName` TEXT NOT NULL,
          `specialization` TEXT NOT NULL,
          `phone` TEXT NOT NULL,
          `email` TEXT NOT NULL,
          `hireDateIso` TEXT NOT NULL,
          `employmentStatus` TEXT NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_teachers_schoolId` ON `local_teachers` (`schoolId`)",
      )
      db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_local_teachers_schoolId_employeeCode` ON `local_teachers` (`schoolId`, `employeeCode`)",
      )

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_teacher_assignments` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT NOT NULL,
          `teacherId` TEXT NOT NULL,
          `sectionId` TEXT NOT NULL,
          `subjectId` TEXT NOT NULL,
          `weeklyPeriods` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`teacherId`) REFERENCES `local_teachers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`sectionId`) REFERENCES `local_sections`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`subjectId`) REFERENCES `local_subjects`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_teacher_assignments_schoolId` ON `local_teacher_assignments` (`schoolId`)",
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_teacher_assignments_academicYearId` ON `local_teacher_assignments` (`academicYearId`)",
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_teacher_assignments_teacherId` ON `local_teacher_assignments` (`teacherId`)",
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_teacher_assignments_sectionId` ON `local_teacher_assignments` (`sectionId`)",
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_teacher_assignments_subjectId` ON `local_teacher_assignments` (`subjectId`)",
      )
      db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_local_teacher_assignments_academicYearId_teacherId_sectionId_subjectId` ON `local_teacher_assignments` (`academicYearId`, `teacherId`, `sectionId`, `subjectId`)",
      )

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_students` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT NOT NULL,
          `gradeLevelId` TEXT NOT NULL,
          `sectionId` TEXT NOT NULL,
          `studentCode` TEXT NOT NULL,
          `fullName` TEXT NOT NULL,
          `gender` TEXT NOT NULL,
          `dateOfBirthIso` TEXT NOT NULL,
          `guardianName` TEXT NOT NULL,
          `guardianPhone` TEXT NOT NULL,
          `address` TEXT NOT NULL,
          `enrollmentStatus` TEXT NOT NULL,
          `notes` TEXT NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`gradeLevelId`) REFERENCES `local_grade_levels`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`sectionId`) REFERENCES `local_sections`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_students_schoolId` ON `local_students` (`schoolId`)",
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_students_academicYearId` ON `local_students` (`academicYearId`)",
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_students_gradeLevelId` ON `local_students` (`gradeLevelId`)",
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_students_sectionId` ON `local_students` (`sectionId`)",
      )
      db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_local_students_schoolId_studentCode` ON `local_students` (`schoolId`, `studentCode`)",
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_students_schoolId_enrollmentStatus` ON `local_students` (`schoolId`, `enrollmentStatus`)",
      )
    }
  }

  /**
   * P2.3 migration: adds 3 relational tables for Attendance & Absence and Grades & Exams
   * while preserving ALL P2.1 and P2.2 rows intact.
   */
  val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_attendance_records` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT NOT NULL,
          `gradeLevelId` TEXT NOT NULL,
          `sectionId` TEXT NOT NULL,
          `studentId` TEXT NOT NULL,
          `attendanceDateIso` TEXT NOT NULL,
          `status` TEXT NOT NULL,
          `note` TEXT NOT NULL,
          `recordedByProfileId` TEXT NOT NULL,
          `recordedByRole` TEXT NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`gradeLevelId`) REFERENCES `local_grade_levels`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`sectionId`) REFERENCES `local_sections`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`studentId`) REFERENCES `local_students`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_attendance_records_schoolId` ON `local_attendance_records` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_attendance_records_academicYearId` ON `local_attendance_records` (`academicYearId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_attendance_records_gradeLevelId` ON `local_attendance_records` (`gradeLevelId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_attendance_records_sectionId` ON `local_attendance_records` (`sectionId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_attendance_records_studentId` ON `local_attendance_records` (`studentId`)")
      db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_local_attendance_records_schoolId_studentId_attendanceDateIso` ON `local_attendance_records` (`schoolId`, `studentId`, `attendanceDateIso`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_attendance_records_schoolId_sectionId_attendanceDateIso` ON `local_attendance_records` (`schoolId`, `sectionId`, `attendanceDateIso`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_attendance_records_schoolId_attendanceDateIso` ON `local_attendance_records` (`schoolId`, `attendanceDateIso`)")

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_exams` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT NOT NULL,
          `gradeLevelId` TEXT NOT NULL,
          `sectionId` TEXT NOT NULL,
          `subjectId` TEXT NOT NULL,
          `title` TEXT NOT NULL,
          `examType` TEXT NOT NULL,
          `examDateIso` TEXT NOT NULL,
          `maxScore` REAL NOT NULL,
          `passingScore` REAL NOT NULL,
          `workflowStatus` TEXT NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `approvedByProfileId` TEXT,
          `approvedByRole` TEXT,
          `approvedAtEpochMs` INTEGER,
          `isDemoData` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`gradeLevelId`) REFERENCES `local_grade_levels`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`sectionId`) REFERENCES `local_sections`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`subjectId`) REFERENCES `local_subjects`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_exams_schoolId` ON `local_exams` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_exams_academicYearId` ON `local_exams` (`academicYearId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_exams_gradeLevelId` ON `local_exams` (`gradeLevelId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_exams_sectionId` ON `local_exams` (`sectionId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_exams_subjectId` ON `local_exams` (`subjectId`)")
      db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_local_exams_schoolId_sectionId_subjectId_title_examDateIso` ON `local_exams` (`schoolId`, `sectionId`, `subjectId`, `title`, `examDateIso`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_exams_schoolId_workflowStatus` ON `local_exams` (`schoolId`, `workflowStatus`)")

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_student_grades` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `examId` TEXT NOT NULL,
          `studentId` TEXT NOT NULL,
          `score` REAL NOT NULL,
          `note` TEXT NOT NULL,
          `isLocked` INTEGER NOT NULL,
          `recordedByProfileId` TEXT NOT NULL,
          `recordedByRole` TEXT NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`examId`) REFERENCES `local_exams`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`studentId`) REFERENCES `local_students`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_student_grades_schoolId` ON `local_student_grades` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_student_grades_examId` ON `local_student_grades` (`examId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_student_grades_studentId` ON `local_student_grades` (`studentId`)")
      db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_local_student_grades_examId_studentId` ON `local_student_grades` (`examId`, `studentId`)")
    }
  }

  /**
   * P2.4 migration: adds 2 relational tables for Academic Calendar & School Tasks
   * while preserving ALL P2.1, P2.2, and P2.3 rows intact.
   */
  val MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_calendar_events` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT NOT NULL,
          `gradeLevelId` TEXT,
          `sectionId` TEXT,
          `title` TEXT NOT NULL,
          `description` TEXT NOT NULL,
          `eventType` TEXT NOT NULL,
          `location` TEXT NOT NULL,
          `startDateIso` TEXT NOT NULL,
          `endDateIso` TEXT NOT NULL,
          `startTimeHm` TEXT,
          `endTimeHm` TEXT,
          `isAllDay` INTEGER NOT NULL,
          `recurrenceRule` TEXT NOT NULL,
          `recurrenceEndDateIso` TEXT,
          `status` TEXT NOT NULL,
          `reminderMinutesBefore` INTEGER,
          `reminderDismissed` INTEGER NOT NULL,
          `createdByProfileId` TEXT NOT NULL,
          `createdByRole` TEXT NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`gradeLevelId`) REFERENCES `local_grade_levels`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`sectionId`) REFERENCES `local_sections`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_calendar_events_schoolId` ON `local_calendar_events` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_calendar_events_academicYearId` ON `local_calendar_events` (`academicYearId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_calendar_events_gradeLevelId` ON `local_calendar_events` (`gradeLevelId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_calendar_events_sectionId` ON `local_calendar_events` (`sectionId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_calendar_events_schoolId_startDateIso_endDateIso` ON `local_calendar_events` (`schoolId`, `startDateIso`, `endDateIso`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_calendar_events_schoolId_status_eventType` ON `local_calendar_events` (`schoolId`, `status`, `eventType`)")

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_school_tasks` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT,
          `title` TEXT NOT NULL,
          `description` TEXT NOT NULL,
          `assigneeProfileId` TEXT NOT NULL,
          `assigneeRole` TEXT NOT NULL,
          `createdDateIso` TEXT NOT NULL,
          `dueDateIso` TEXT NOT NULL,
          `dueTimeHm` TEXT,
          `priority` TEXT NOT NULL,
          `status` TEXT NOT NULL,
          `reminderMinutesBefore` INTEGER,
          `reminderDismissed` INTEGER NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `completedAtEpochMs` INTEGER,
          `createdByProfileId` TEXT NOT NULL,
          `createdByRole` TEXT NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`assigneeProfileId`) REFERENCES `local_staff_profiles`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_school_tasks_schoolId` ON `local_school_tasks` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_school_tasks_academicYearId` ON `local_school_tasks` (`academicYearId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_school_tasks_assigneeProfileId` ON `local_school_tasks` (`assigneeProfileId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_school_tasks_schoolId_status_dueDateIso` ON `local_school_tasks` (`schoolId`, `status`, `dueDateIso`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_school_tasks_schoolId_priority` ON `local_school_tasks` (`schoolId`, `priority`)")
    }
  }

  /**
   * P2.5 migration: adds 6 relational tables for Financial Management (exact IQD)
   * and Educational Tools while preserving ALL P2.1–P2.4 rows intact.
   */
  val MIGRATION_4_5: Migration = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_finance_categories` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `code` TEXT NOT NULL,
          `nameAr` TEXT NOT NULL,
          `categoryType` TEXT NOT NULL,
          `description` TEXT NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_finance_categories_schoolId` ON `local_finance_categories` (`schoolId`)")
      db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_local_finance_categories_schoolId_code` ON `local_finance_categories` (`schoolId`, `code`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_finance_categories_schoolId_categoryType` ON `local_finance_categories` (`schoolId`, `categoryType`)")

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_student_invoices` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT NOT NULL,
          `studentId` TEXT NOT NULL,
          `categoryId` TEXT NOT NULL,
          `invoiceNumber` TEXT NOT NULL,
          `title` TEXT NOT NULL,
          `dueDateIso` TEXT NOT NULL,
          `grossAmountIqd` INTEGER NOT NULL,
          `discountIqd` INTEGER NOT NULL,
          `netAmountIqd` INTEGER NOT NULL,
          `status` TEXT NOT NULL,
          `cancelReasonAr` TEXT,
          `isArchived` INTEGER NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdByProfileId` TEXT NOT NULL,
          `createdByRole` TEXT NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`studentId`) REFERENCES `local_students`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`categoryId`) REFERENCES `local_finance_categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_student_invoices_schoolId` ON `local_student_invoices` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_student_invoices_academicYearId` ON `local_student_invoices` (`academicYearId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_student_invoices_studentId` ON `local_student_invoices` (`studentId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_student_invoices_categoryId` ON `local_student_invoices` (`categoryId`)")
      db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_local_student_invoices_schoolId_invoiceNumber` ON `local_student_invoices` (`schoolId`, `invoiceNumber`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_student_invoices_schoolId_status` ON `local_student_invoices` (`schoolId`, `status`)")

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_financial_vouchers` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT NOT NULL,
          `voucherNumber` TEXT NOT NULL,
          `voucherType` TEXT NOT NULL,
          `categoryId` TEXT NOT NULL,
          `invoiceId` TEXT,
          `studentId` TEXT,
          `partyName` TEXT NOT NULL,
          `amountIqd` INTEGER NOT NULL,
          `paymentMethod` TEXT NOT NULL,
          `transactionDateIso` TEXT NOT NULL,
          `referenceNote` TEXT NOT NULL,
          `status` TEXT NOT NULL,
          `reversedByVoucherId` TEXT,
          `reversesVoucherId` TEXT,
          `reversalReasonAr` TEXT,
          `isArchived` INTEGER NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdByProfileId` TEXT NOT NULL,
          `createdByRole` TEXT NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`categoryId`) REFERENCES `local_finance_categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`invoiceId`) REFERENCES `local_student_invoices`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`studentId`) REFERENCES `local_students`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_financial_vouchers_schoolId` ON `local_financial_vouchers` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_financial_vouchers_academicYearId` ON `local_financial_vouchers` (`academicYearId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_financial_vouchers_categoryId` ON `local_financial_vouchers` (`categoryId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_financial_vouchers_invoiceId` ON `local_financial_vouchers` (`invoiceId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_financial_vouchers_studentId` ON `local_financial_vouchers` (`studentId`)")
      db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_local_financial_vouchers_schoolId_voucherNumber` ON `local_financial_vouchers` (`schoolId`, `voucherNumber`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_financial_vouchers_schoolId_voucherType_status` ON `local_financial_vouchers` (`schoolId`, `voucherType`, `status`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_financial_vouchers_schoolId_transactionDateIso` ON `local_financial_vouchers` (`schoolId`, `transactionDateIso`)")

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_lesson_plans` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT NOT NULL,
          `gradeLevelId` TEXT NOT NULL,
          `subjectId` TEXT NOT NULL,
          `sectionId` TEXT,
          `title` TEXT NOT NULL,
          `unitName` TEXT NOT NULL,
          `lessonDateIso` TEXT NOT NULL,
          `durationMinutes` INTEGER NOT NULL,
          `objectives` TEXT NOT NULL,
          `activities` TEXT NOT NULL,
          `homework` TEXT NOT NULL,
          `status` TEXT NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdByProfileId` TEXT NOT NULL,
          `createdByRole` TEXT NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`gradeLevelId`) REFERENCES `local_grade_levels`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`subjectId`) REFERENCES `local_subjects`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`sectionId`) REFERENCES `local_sections`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_lesson_plans_schoolId` ON `local_lesson_plans` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_lesson_plans_academicYearId` ON `local_lesson_plans` (`academicYearId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_lesson_plans_gradeLevelId` ON `local_lesson_plans` (`gradeLevelId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_lesson_plans_subjectId` ON `local_lesson_plans` (`subjectId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_lesson_plans_sectionId` ON `local_lesson_plans` (`sectionId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_lesson_plans_schoolId_lessonDateIso` ON `local_lesson_plans` (`schoolId`, `lessonDateIso`)")

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_question_bank` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT NOT NULL,
          `gradeLevelId` TEXT NOT NULL,
          `subjectId` TEXT NOT NULL,
          `questionText` TEXT NOT NULL,
          `questionType` TEXT NOT NULL,
          `difficulty` TEXT NOT NULL,
          `optionsText` TEXT NOT NULL,
          `correctAnswer` TEXT NOT NULL,
          `marks` REAL NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdByProfileId` TEXT NOT NULL,
          `createdByRole` TEXT NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`gradeLevelId`) REFERENCES `local_grade_levels`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`subjectId`) REFERENCES `local_subjects`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_question_bank_schoolId` ON `local_question_bank` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_question_bank_academicYearId` ON `local_question_bank` (`academicYearId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_question_bank_gradeLevelId` ON `local_question_bank` (`gradeLevelId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_question_bank_subjectId` ON `local_question_bank` (`subjectId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_question_bank_schoolId_difficulty_questionType` ON `local_question_bank` (`schoolId`, `difficulty`, `questionType`)")

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_classroom_notes` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT NOT NULL,
          `gradeLevelId` TEXT NOT NULL,
          `sectionId` TEXT NOT NULL,
          `subjectId` TEXT NOT NULL,
          `studentId` TEXT NOT NULL,
          `noteDateIso` TEXT NOT NULL,
          `category` TEXT NOT NULL,
          `rating` INTEGER NOT NULL,
          `observation` TEXT NOT NULL,
          `recommendedAction` TEXT NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdByProfileId` TEXT NOT NULL,
          `createdByRole` TEXT NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`gradeLevelId`) REFERENCES `local_grade_levels`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`sectionId`) REFERENCES `local_sections`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`subjectId`) REFERENCES `local_subjects`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`studentId`) REFERENCES `local_students`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_classroom_notes_schoolId` ON `local_classroom_notes` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_classroom_notes_academicYearId` ON `local_classroom_notes` (`academicYearId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_classroom_notes_gradeLevelId` ON `local_classroom_notes` (`gradeLevelId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_classroom_notes_sectionId` ON `local_classroom_notes` (`sectionId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_classroom_notes_subjectId` ON `local_classroom_notes` (`subjectId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_classroom_notes_studentId` ON `local_classroom_notes` (`studentId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_classroom_notes_schoolId_noteDateIso` ON `local_classroom_notes` (`schoolId`, `noteDateIso`)")
    }
  }

  /**
   * P2.6 migration: adds 3 relational tables for Section 9 (`DIGITAL_OFFICE`):
   * documents, attachments, and workflow logs — preserving ALL P2.1–P2.5 rows intact.
   * Section 10 (`ANALYTICS_DATA_QUALITY`) computes live metrics from existing tables with zero duplicate storage.
   */
  val MIGRATION_5_6: Migration = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_office_documents` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `academicYearId` TEXT NOT NULL,
          `referenceNumber` TEXT NOT NULL,
          `documentType` TEXT NOT NULL,
          `subject` TEXT NOT NULL,
          `body` TEXT NOT NULL,
          `counterparty` TEXT NOT NULL,
          `documentDateIso` TEXT NOT NULL,
          `dueDateIso` TEXT,
          `priority` TEXT NOT NULL,
          `status` TEXT NOT NULL,
          `assignedProfileId` TEXT,
          `isConfidential` INTEGER NOT NULL,
          `isArchived` INTEGER NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdByProfileId` TEXT NOT NULL,
          `createdByRole` TEXT NOT NULL,
          `approvedByProfileId` TEXT,
          `approvedByRole` TEXT,
          `approvedAtEpochMs` INTEGER,
          `createdAtEpochMs` INTEGER NOT NULL,
          `updatedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`academicYearId`) REFERENCES `local_academic_years`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`assignedProfileId`) REFERENCES `local_staff_profiles`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_office_documents_schoolId` ON `local_office_documents` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_office_documents_academicYearId` ON `local_office_documents` (`academicYearId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_office_documents_assignedProfileId` ON `local_office_documents` (`assignedProfileId`)")
      db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_local_office_documents_schoolId_referenceNumber` ON `local_office_documents` (`schoolId`, `referenceNumber`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_office_documents_schoolId_documentType_status` ON `local_office_documents` (`schoolId`, `documentType`, `status`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_office_documents_schoolId_documentDateIso` ON `local_office_documents` (`schoolId`, `documentDateIso`)")

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_office_attachments` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `documentId` TEXT NOT NULL,
          `fileName` TEXT NOT NULL,
          `mimeLabel` TEXT NOT NULL,
          `storageRefNote` TEXT NOT NULL,
          `sizeKb` INTEGER NOT NULL,
          `addedByProfileId` TEXT NOT NULL,
          `addedByRole` TEXT NOT NULL,
          `isDemoData` INTEGER NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`documentId`) REFERENCES `local_office_documents`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_office_attachments_schoolId` ON `local_office_attachments` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_office_attachments_documentId` ON `local_office_attachments` (`documentId`)")

      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_office_workflow_logs` (
          `id` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `documentId` TEXT NOT NULL,
          `actionType` TEXT NOT NULL,
          `fromStatus` TEXT,
          `toStatus` TEXT NOT NULL,
          `noteAr` TEXT NOT NULL,
          `actorProfileId` TEXT NOT NULL,
          `actorRole` TEXT NOT NULL,
          `createdAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`id`),
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`documentId`) REFERENCES `local_office_documents`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_office_workflow_logs_schoolId` ON `local_office_workflow_logs` (`schoolId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_office_workflow_logs_documentId` ON `local_office_workflow_logs` (`documentId`)")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_office_workflow_logs_schoolId_createdAtEpochMs` ON `local_office_workflow_logs` (`schoolId`, `createdAtEpochMs`)")
    }
  }

  /**
   * P3.2.1 migration: adds `local_staff_teacher_links` (0..1 <-> 0..1 explicit teacher identity link)
   * and converts `index_local_staff_profiles_schoolId_roleName` from UNIQUE to non-unique so a school
   * can host multiple `TEACHER` staff profiles.
   *
   * Safety guarantees:
   * - ZERO `DROP TABLE` and ZERO rebuild of `local_staff_profiles`, preserving existing RESTRICT FKs
   *   from `local_school_tasks` and `local_office_documents`.
   * - ZERO data rewrite or speculative name-based matching: legacy `TEACHER` profiles stay unlinked
   *   and fail closed until explicitly linked.
   */
  val MIGRATION_6_7: Migration = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL(
        """
        CREATE TABLE IF NOT EXISTS `local_staff_teacher_links` (
          `profileId` TEXT NOT NULL,
          `schoolId` TEXT NOT NULL,
          `teacherId` TEXT NOT NULL,
          `linkedByProfileId` TEXT,
          `linkedAtEpochMs` INTEGER NOT NULL,
          PRIMARY KEY(`profileId`),
          FOREIGN KEY(`profileId`) REFERENCES `local_staff_profiles`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`teacherId`) REFERENCES `local_teachers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
          FOREIGN KEY(`linkedByProfileId`) REFERENCES `local_staff_profiles`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
        )
        """.trimIndent(),
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_staff_teacher_links_schoolId` ON `local_staff_teacher_links` (`schoolId`)",
      )
      db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_local_staff_teacher_links_teacherId` ON `local_staff_teacher_links` (`teacherId`)",
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_staff_teacher_links_schoolId_teacherId` ON `local_staff_teacher_links` (`schoolId`, `teacherId`)",
      )
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_staff_teacher_links_linkedByProfileId` ON `local_staff_teacher_links` (`linkedByProfileId`)",
      )

      db.execSQL("DROP INDEX IF EXISTS `index_local_staff_profiles_schoolId_roleName`")
      db.execSQL(
        "CREATE INDEX IF NOT EXISTS `index_local_staff_profiles_schoolId_roleName` ON `local_staff_profiles` (`schoolId`, `roleName`)",
      )
    }
  }

  val ALL_MIGRATIONS: Array<Migration> = arrayOf(
    MIGRATION_1_2,
    MIGRATION_2_3,
    MIGRATION_3_4,
    MIGRATION_4_5,
    MIGRATION_5_6,
    MIGRATION_6_7,
  )
}
