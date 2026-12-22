package com.iraqischool.platform.local.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// ---------------- Section 7: Financial Management ----------------

@Entity(
  tableName = "local_finance_categories",
  foreignKeys = [
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index("schoolId"),
    Index(value = ["schoolId", "code"], unique = true),
    Index(value = ["schoolId", "categoryType"]),
  ],
)
data class LocalFinanceCategoryEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val code: String,
  val nameAr: String,
  val categoryType: String,
  val description: String,
  val isArchived: Boolean,
  val isDemoData: Boolean,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

@Entity(
  tableName = "local_student_invoices",
  foreignKeys = [
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalAcademicYearEntity::class,
      parentColumns = ["id"],
      childColumns = ["academicYearId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalStudentEntity::class,
      parentColumns = ["id"],
      childColumns = ["studentId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalFinanceCategoryEntity::class,
      parentColumns = ["id"],
      childColumns = ["categoryId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index("schoolId"),
    Index("academicYearId"),
    Index("studentId"),
    Index("categoryId"),
    Index(value = ["schoolId", "invoiceNumber"], unique = true),
    Index(value = ["schoolId", "status"]),
  ],
)
data class LocalStudentInvoiceEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val studentId: String,
  val categoryId: String,
  val invoiceNumber: String,
  val title: String,
  val dueDateIso: String,
  val grossAmountIqd: Long,
  val discountIqd: Long,
  val netAmountIqd: Long,
  val status: String,
  val cancelReasonAr: String?,
  val isArchived: Boolean,
  val isDemoData: Boolean,
  val createdByProfileId: String,
  val createdByRole: String,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

@Entity(
  tableName = "local_financial_vouchers",
  foreignKeys = [
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalAcademicYearEntity::class,
      parentColumns = ["id"],
      childColumns = ["academicYearId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalFinanceCategoryEntity::class,
      parentColumns = ["id"],
      childColumns = ["categoryId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalStudentInvoiceEntity::class,
      parentColumns = ["id"],
      childColumns = ["invoiceId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalStudentEntity::class,
      parentColumns = ["id"],
      childColumns = ["studentId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index("schoolId"),
    Index("academicYearId"),
    Index("categoryId"),
    Index("invoiceId"),
    Index("studentId"),
    Index(value = ["schoolId", "voucherNumber"], unique = true),
    Index(value = ["schoolId", "voucherType", "status"]),
    Index(value = ["schoolId", "transactionDateIso"]),
  ],
)
data class LocalFinancialVoucherEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val voucherNumber: String,
  val voucherType: String,
  val categoryId: String,
  val invoiceId: String?,
  val studentId: String?,
  val partyName: String,
  val amountIqd: Long,
  val paymentMethod: String,
  val transactionDateIso: String,
  val referenceNote: String,
  val status: String,
  val reversedByVoucherId: String?,
  val reversesVoucherId: String?,
  val reversalReasonAr: String?,
  val isArchived: Boolean,
  val isDemoData: Boolean,
  val createdByProfileId: String,
  val createdByRole: String,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

// ---------------- Section 8: Educational Tools ----------------

@Entity(
  tableName = "local_lesson_plans",
  foreignKeys = [
    ForeignKey(entity = LocalSchoolEntity::class, parentColumns = ["id"], childColumns = ["schoolId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = LocalAcademicYearEntity::class, parentColumns = ["id"], childColumns = ["academicYearId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = LocalGradeLevelEntity::class, parentColumns = ["id"], childColumns = ["gradeLevelId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = LocalSubjectEntity::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = LocalSectionEntity::class, parentColumns = ["id"], childColumns = ["sectionId"], onDelete = ForeignKey.RESTRICT),
  ],
  indices = [
    Index("schoolId"),
    Index("academicYearId"),
    Index("gradeLevelId"),
    Index("subjectId"),
    Index("sectionId"),
    Index(value = ["schoolId", "lessonDateIso"]),
  ],
)
data class LocalLessonPlanEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val gradeLevelId: String,
  val subjectId: String,
  val sectionId: String?,
  val title: String,
  val unitName: String,
  val lessonDateIso: String,
  val durationMinutes: Int,
  val objectives: String,
  val activities: String,
  val homework: String,
  val status: String,
  val isArchived: Boolean,
  val isDemoData: Boolean,
  val createdByProfileId: String,
  val createdByRole: String,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

@Entity(
  tableName = "local_question_bank",
  foreignKeys = [
    ForeignKey(entity = LocalSchoolEntity::class, parentColumns = ["id"], childColumns = ["schoolId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = LocalAcademicYearEntity::class, parentColumns = ["id"], childColumns = ["academicYearId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = LocalGradeLevelEntity::class, parentColumns = ["id"], childColumns = ["gradeLevelId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = LocalSubjectEntity::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.RESTRICT),
  ],
  indices = [
    Index("schoolId"),
    Index("academicYearId"),
    Index("gradeLevelId"),
    Index("subjectId"),
    Index(value = ["schoolId", "difficulty", "questionType"]),
  ],
)
data class LocalBankQuestionEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val gradeLevelId: String,
  val subjectId: String,
  val questionText: String,
  val questionType: String,
  val difficulty: String,
  val optionsText: String,
  val correctAnswer: String,
  val marks: Double,
  val isArchived: Boolean,
  val isDemoData: Boolean,
  val createdByProfileId: String,
  val createdByRole: String,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

@Entity(
  tableName = "local_classroom_notes",
  foreignKeys = [
    ForeignKey(entity = LocalSchoolEntity::class, parentColumns = ["id"], childColumns = ["schoolId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = LocalAcademicYearEntity::class, parentColumns = ["id"], childColumns = ["academicYearId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = LocalGradeLevelEntity::class, parentColumns = ["id"], childColumns = ["gradeLevelId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = LocalSectionEntity::class, parentColumns = ["id"], childColumns = ["sectionId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = LocalSubjectEntity::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = LocalStudentEntity::class, parentColumns = ["id"], childColumns = ["studentId"], onDelete = ForeignKey.RESTRICT),
  ],
  indices = [
    Index("schoolId"),
    Index("academicYearId"),
    Index("gradeLevelId"),
    Index("sectionId"),
    Index("subjectId"),
    Index("studentId"),
    Index(value = ["schoolId", "noteDateIso"]),
  ],
)
data class LocalClassroomNoteEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val gradeLevelId: String,
  val sectionId: String,
  val subjectId: String,
  val studentId: String,
  val noteDateIso: String,
  val category: String,
  val rating: Int,
  val observation: String,
  val recommendedAction: String,
  val isArchived: Boolean,
  val isDemoData: Boolean,
  val createdByProfileId: String,
  val createdByRole: String,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)
