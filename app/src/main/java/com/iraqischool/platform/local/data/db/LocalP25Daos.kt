package com.iraqischool.platform.local.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FinanceDao {
  // Categories
  @Query("SELECT * FROM local_finance_categories WHERE schoolId = :schoolId ORDER BY isArchived ASC, categoryType ASC, code ASC")
  fun observeCategories(schoolId: String): Flow<List<LocalFinanceCategoryEntity>>

  @Query("SELECT * FROM local_finance_categories WHERE schoolId = :schoolId AND id = :id LIMIT 1")
  suspend fun getCategoryById(schoolId: String, id: String): LocalFinanceCategoryEntity?

  @Query("SELECT * FROM local_finance_categories WHERE schoolId = :schoolId AND code = :code LIMIT 1")
  suspend fun getCategoryByCode(schoolId: String, code: String): LocalFinanceCategoryEntity?

  @Query("SELECT COUNT(*) FROM local_finance_categories WHERE schoolId = :schoolId")
  suspend fun countCategories(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCategory(entity: LocalFinanceCategoryEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCategories(items: List<LocalFinanceCategoryEntity>)

  @Update
  suspend fun updateCategory(entity: LocalFinanceCategoryEntity): Int

  // Invoices
  @Query("SELECT * FROM local_student_invoices WHERE schoolId = :schoolId ORDER BY isArchived ASC, dueDateIso ASC, invoiceNumber DESC")
  fun observeInvoices(schoolId: String): Flow<List<LocalStudentInvoiceEntity>>

  @Query("SELECT * FROM local_student_invoices WHERE schoolId = :schoolId AND id = :id LIMIT 1")
  suspend fun getInvoiceById(schoolId: String, id: String): LocalStudentInvoiceEntity?

  @Query("SELECT COUNT(*) FROM local_student_invoices WHERE schoolId = :schoolId")
  suspend fun countInvoices(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertInvoice(entity: LocalStudentInvoiceEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertInvoices(items: List<LocalStudentInvoiceEntity>)

  @Update
  suspend fun updateInvoice(entity: LocalStudentInvoiceEntity): Int

  @Query("UPDATE local_student_invoices SET status = :status, updatedAtEpochMs = :updatedAt WHERE schoolId = :schoolId AND id = :invoiceId")
  suspend fun updateInvoiceStatus(schoolId: String, invoiceId: String, status: String, updatedAt: Long): Int

  @Query("UPDATE local_student_invoices SET status = :status, cancelReasonAr = :reason, updatedAtEpochMs = :updatedAt WHERE schoolId = :schoolId AND id = :invoiceId")
  suspend fun cancelInvoice(schoolId: String, invoiceId: String, status: String, reason: String, updatedAt: Long): Int

  @Query("UPDATE local_student_invoices SET isArchived = :archived, updatedAtEpochMs = :updatedAt WHERE schoolId = :schoolId AND id = :invoiceId")
  suspend fun setInvoiceArchived(schoolId: String, invoiceId: String, archived: Boolean, updatedAt: Long): Int

  // Vouchers
  @Query("SELECT * FROM local_financial_vouchers WHERE schoolId = :schoolId ORDER BY isArchived ASC, transactionDateIso DESC, createdAtEpochMs DESC")
  fun observeVouchers(schoolId: String): Flow<List<LocalFinancialVoucherEntity>>

  @Query("SELECT * FROM local_financial_vouchers WHERE schoolId = :schoolId AND id = :id LIMIT 1")
  suspend fun getVoucherById(schoolId: String, id: String): LocalFinancialVoucherEntity?

  @Query("SELECT COUNT(*) FROM local_financial_vouchers WHERE schoolId = :schoolId")
  suspend fun countVouchers(schoolId: String): Int

  @Query("SELECT COALESCE(SUM(amountIqd), 0) FROM local_financial_vouchers WHERE schoolId = :schoolId AND invoiceId = :invoiceId AND voucherType = 'RECEIPT' AND status = 'POSTED'")
  suspend fun sumPostedPaymentsForInvoice(schoolId: String, invoiceId: String): Long

  @Query("SELECT COUNT(*) FROM local_financial_vouchers WHERE schoolId = :schoolId AND invoiceId = :invoiceId AND voucherType = 'RECEIPT' AND status = 'POSTED'")
  suspend fun countPostedPaymentsForInvoice(schoolId: String, invoiceId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertVoucher(entity: LocalFinancialVoucherEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertVouchers(items: List<LocalFinancialVoucherEntity>)

  @Query("UPDATE local_financial_vouchers SET status = 'REVERSED', reversedByVoucherId = :reversalId, reversalReasonAr = :reason, updatedAtEpochMs = :updatedAt WHERE schoolId = :schoolId AND id = :originalId")
  suspend fun markVoucherReversed(schoolId: String, originalId: String, reversalId: String, reason: String, updatedAt: Long): Int

  @Query("UPDATE local_financial_vouchers SET isArchived = :archived, updatedAtEpochMs = :updatedAt WHERE schoolId = :schoolId AND id = :voucherId")
  suspend fun setVoucherArchived(schoolId: String, voucherId: String, archived: Boolean, updatedAt: Long): Int

  @Transaction
  suspend fun postInvoicePaymentAtomically(
    receipt: LocalFinancialVoucherEntity,
    newInvoiceStatus: String,
    nowEpochMs: Long,
  ) {
    insertVoucher(receipt)
    receipt.invoiceId?.let { invId ->
      updateInvoiceStatus(receipt.schoolId, invId, newInvoiceStatus, nowEpochMs)
    }
  }

  @Transaction
  suspend fun reverseVoucherAtomically(
    originalId: String,
    reversalEntry: LocalFinancialVoucherEntity,
    reasonAr: String,
    recomputedInvoiceStatus: String?,
    nowEpochMs: Long,
  ) {
    insertVoucher(reversalEntry)
    markVoucherReversed(reversalEntry.schoolId, originalId, reversalEntry.id, reasonAr, nowEpochMs)
    val invId = reversalEntry.invoiceId
    if (invId != null && recomputedInvoiceStatus != null) {
      updateInvoiceStatus(reversalEntry.schoolId, invId, recomputedInvoiceStatus, nowEpochMs)
    }
  }
}

@Dao
interface EducationalToolsDao {
  // Lesson Plans
  @Query("SELECT * FROM local_lesson_plans WHERE schoolId = :schoolId ORDER BY isArchived ASC, lessonDateIso DESC, updatedAtEpochMs DESC")
  fun observeLessonPlans(schoolId: String): Flow<List<LocalLessonPlanEntity>>

  @Query("SELECT * FROM local_lesson_plans WHERE schoolId = :schoolId AND id = :id LIMIT 1")
  suspend fun getLessonPlanById(schoolId: String, id: String): LocalLessonPlanEntity?

  @Query("SELECT COUNT(*) FROM local_lesson_plans WHERE schoolId = :schoolId")
  suspend fun countLessonPlans(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertLessonPlan(entity: LocalLessonPlanEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertLessonPlans(items: List<LocalLessonPlanEntity>)

  @Update
  suspend fun updateLessonPlan(entity: LocalLessonPlanEntity): Int

  @Query("DELETE FROM local_lesson_plans WHERE schoolId = :schoolId AND id = :id")
  suspend fun deleteLessonPlan(schoolId: String, id: String): Int

  // Question Bank
  @Query("SELECT * FROM local_question_bank WHERE schoolId = :schoolId ORDER BY isArchived ASC, updatedAtEpochMs DESC")
  fun observeQuestions(schoolId: String): Flow<List<LocalBankQuestionEntity>>

  @Query("SELECT * FROM local_question_bank WHERE schoolId = :schoolId AND id = :id LIMIT 1")
  suspend fun getQuestionById(schoolId: String, id: String): LocalBankQuestionEntity?

  @Query("SELECT COUNT(*) FROM local_question_bank WHERE schoolId = :schoolId")
  suspend fun countQuestions(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertQuestion(entity: LocalBankQuestionEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertQuestions(items: List<LocalBankQuestionEntity>)

  @Update
  suspend fun updateQuestion(entity: LocalBankQuestionEntity): Int

  @Query("DELETE FROM local_question_bank WHERE schoolId = :schoolId AND id = :id")
  suspend fun deleteQuestion(schoolId: String, id: String): Int

  // Classroom Assessment Notes
  @Query("SELECT * FROM local_classroom_notes WHERE schoolId = :schoolId ORDER BY isArchived ASC, noteDateIso DESC, updatedAtEpochMs DESC")
  fun observeClassroomNotes(schoolId: String): Flow<List<LocalClassroomNoteEntity>>

  @Query("SELECT * FROM local_classroom_notes WHERE schoolId = :schoolId AND id = :id LIMIT 1")
  suspend fun getClassroomNoteById(schoolId: String, id: String): LocalClassroomNoteEntity?

  @Query("SELECT COUNT(*) FROM local_classroom_notes WHERE schoolId = :schoolId")
  suspend fun countClassroomNotes(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertClassroomNote(entity: LocalClassroomNoteEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertClassroomNotes(items: List<LocalClassroomNoteEntity>)

  @Update
  suspend fun updateClassroomNote(entity: LocalClassroomNoteEntity): Int

  @Query("DELETE FROM local_classroom_notes WHERE schoolId = :schoolId AND id = :id")
  suspend fun deleteClassroomNote(schoolId: String, id: String): Int
}

@Dao
interface P25SeedDao {
  @Query("SELECT * FROM local_seed_metadata WHERE seedKey = :seedKey LIMIT 1")
  suspend fun getSeedMetadata(seedKey: String): LocalSeedMetadataEntity?

  @Query("SELECT id FROM local_academic_years WHERE schoolId = :schoolId ORDER BY isCurrent DESC LIMIT 1")
  suspend fun findCurrentAcademicYearId(schoolId: String): String?

  @Query("SELECT * FROM local_staff_profiles WHERE schoolId = :schoolId AND isActive = 1")
  suspend fun listActiveProfiles(schoolId: String): List<LocalStaffProfileEntity>

  @Query("SELECT COUNT(*) FROM local_students WHERE schoolId = :schoolId")
  suspend fun countStudents(schoolId: String): Int

  @Query("SELECT COUNT(*) FROM local_finance_categories WHERE schoolId = :schoolId")
  suspend fun countFinanceCategories(schoolId: String): Int

  @Query("SELECT COUNT(*) FROM local_lesson_plans WHERE schoolId = :schoolId")
  suspend fun countLessonPlans(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCategories(items: List<LocalFinanceCategoryEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertInvoices(items: List<LocalStudentInvoiceEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertVouchers(items: List<LocalFinancialVoucherEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertLessonPlans(items: List<LocalLessonPlanEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertQuestions(items: List<LocalBankQuestionEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertNotes(items: List<LocalClassroomNoteEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSeedMetadata(meta: LocalSeedMetadataEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAuditLog(entry: LocalAuditLogEntity)

  @Transaction
  suspend fun seedP25IfAbsent(
    seedMeta: LocalSeedMetadataEntity,
    categories: List<LocalFinanceCategoryEntity>,
    invoices: List<LocalStudentInvoiceEntity>,
    vouchers: List<LocalFinancialVoucherEntity>,
    lessonPlans: List<LocalLessonPlanEntity>,
    questions: List<LocalBankQuestionEntity>,
    notes: List<LocalClassroomNoteEntity>,
    auditLog: LocalAuditLogEntity,
  ): Boolean {
    if (getSeedMetadata(seedMeta.seedKey) != null) return false
    if (countFinanceCategories(seedMeta.schoolId) > 0 || countLessonPlans(seedMeta.schoolId) > 0) return false
    if (countStudents(seedMeta.schoolId) == 0) return false
    insertCategories(categories)
    insertInvoices(invoices)
    insertVouchers(vouchers)
    insertLessonPlans(lessonPlans)
    insertQuestions(questions)
    insertNotes(notes)
    insertSeedMetadata(seedMeta)
    insertAuditLog(auditLog)
    return true
  }
}
