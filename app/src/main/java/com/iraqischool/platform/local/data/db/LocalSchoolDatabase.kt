package com.iraqischool.platform.local.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Permanent, single-school local Room database for the Local-First prototype (P2.1+).
 *
 * Isolation guarantees:
 * - Stored in its own file (`iraqi_school_local.db`), completely separate from `DraftDatabase`.
 * - NEVER implements or connects to `LocalDraftWiper` or `SessionIsolationGuard` purges.
 * - `exportSchema = true` exports schema snapshots under `app/schemas/` for migration verification.
 * - NO `fallbackToDestructiveMigration()`: schema upgrades must use explicit [LocalSchoolMigrations].
 * - Enables SQLite foreign key enforcement (`PRAGMA foreign_keys = ON`) on every connection open.
 */
@Database(
  entities = [
    LocalSchoolEntity::class,
    LocalAcademicYearEntity::class,
    LocalStaffProfileEntity::class,
    LocalStaffTeacherLinkEntity::class,
    LocalAuditLogEntity::class,
    LocalSeedMetadataEntity::class,
    LocalGradeLevelEntity::class,
    LocalSectionEntity::class,
    LocalSubjectEntity::class,
    LocalTeacherEntity::class,
    LocalTeacherAssignmentEntity::class,
    LocalStudentEntity::class,
    LocalAttendanceRecordEntity::class,
    LocalExamEntity::class,
    LocalStudentGradeEntity::class,
    LocalCalendarEventEntity::class,
    LocalSchoolTaskEntity::class,
    LocalFinanceCategoryEntity::class,
    LocalStudentInvoiceEntity::class,
    LocalFinancialVoucherEntity::class,
    LocalLessonPlanEntity::class,
    LocalBankQuestionEntity::class,
    LocalClassroomNoteEntity::class,
    LocalOfficeDocumentEntity::class,
    LocalOfficeAttachmentEntity::class,
    LocalOfficeWorkflowLogEntity::class,
    LocalStudentEnrollmentEntity::class,
    LocalAcademicChangeLogEntity::class,
  ],
  version = LocalSchoolDatabase.SCHEMA_VERSION,
  exportSchema = true,
)
abstract class LocalSchoolDatabase : RoomDatabase() {
  abstract fun localSchoolDao(): LocalSchoolDao
  abstract fun schoolStructureDao(): SchoolStructureDao
  abstract fun teacherDao(): TeacherDao
  abstract fun studentDao(): StudentDao
  abstract fun p22SeedDao(): P22SeedDao
  abstract fun attendanceDao(): AttendanceDao
  abstract fun gradesExamsDao(): GradesExamsDao
  abstract fun p23SeedDao(): P23SeedDao
  abstract fun calendarEventDao(): CalendarEventDao
  abstract fun schoolTaskDao(): SchoolTaskDao
  abstract fun p24SeedDao(): P24SeedDao
  abstract fun financeDao(): FinanceDao
  abstract fun educationalToolsDao(): EducationalToolsDao
  abstract fun p25SeedDao(): P25SeedDao
  abstract fun digitalOfficeDao(): DigitalOfficeDao
  abstract fun p26SeedDao(): P26SeedDao
  abstract fun studentEnrollmentDao(): StudentEnrollmentDao
  abstract fun academicChangeLogDao(): AcademicChangeLogDao

  companion object {
    const val DATABASE_NAME = "iraqi_school_local.db"
    const val SCHEMA_VERSION = 8

    private val foreignKeysCallback = object : Callback() {
      override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        LocalSchoolMigrations.ensureSchemaV8IntegrityObjects(db)
      }

      override fun onOpen(db: SupportSQLiteDatabase) {
        super.onOpen(db)
        db.execSQL("PRAGMA foreign_keys = ON")
      }
    }

    @Volatile
    private var instance: LocalSchoolDatabase? = null

    fun buildDatabase(context: Context, databaseName: String = DATABASE_NAME): LocalSchoolDatabase =
      Room.databaseBuilder(
        context.applicationContext,
        LocalSchoolDatabase::class.java,
        databaseName,
      )
        .addMigrations(*LocalSchoolMigrations.ALL_MIGRATIONS)
        .addCallback(foreignKeysCallback)
        .build()

    fun getInstance(context: Context): LocalSchoolDatabase =
      instance ?: synchronized(this) {
        instance ?: buildDatabase(context).also { instance = it }
      }
  }
}
