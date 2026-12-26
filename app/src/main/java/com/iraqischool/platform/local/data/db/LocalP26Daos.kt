package com.iraqischool.platform.local.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DigitalOfficeDao {
  @Query("SELECT * FROM local_office_documents WHERE schoolId = :schoolId ORDER BY isArchived ASC, documentDateIso DESC, updatedAtEpochMs DESC")
  fun observeDocuments(schoolId: String): Flow<List<LocalOfficeDocumentEntity>>

  @Query("SELECT * FROM local_office_documents WHERE schoolId = :schoolId AND id = :documentId LIMIT 1")
  suspend fun getDocumentById(schoolId: String, documentId: String): LocalOfficeDocumentEntity?

  @Query("SELECT * FROM local_office_documents WHERE schoolId = :schoolId AND referenceNumber = :refNumber LIMIT 1")
  suspend fun getDocumentByRef(schoolId: String, refNumber: String): LocalOfficeDocumentEntity?

  @Query("SELECT COUNT(*) FROM local_office_documents WHERE schoolId = :schoolId")
  suspend fun countDocuments(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertDocument(entity: LocalOfficeDocumentEntity)

  @Update
  suspend fun updateDocument(entity: LocalOfficeDocumentEntity): Int

  @Query("DELETE FROM local_office_workflow_logs WHERE schoolId = :schoolId AND documentId = :documentId")
  suspend fun deleteWorkflowLogsForDocument(schoolId: String, documentId: String): Int

  @Query("DELETE FROM local_office_documents WHERE schoolId = :schoolId AND id = :documentId")
  suspend fun deleteDocument(schoolId: String, documentId: String): Int

  // Attachments
  @Query("SELECT * FROM local_office_attachments WHERE schoolId = :schoolId ORDER BY createdAtEpochMs DESC")
  fun observeAttachments(schoolId: String): Flow<List<LocalOfficeAttachmentEntity>>

  @Query("SELECT COUNT(*) FROM local_office_attachments WHERE schoolId = :schoolId AND documentId = :documentId")
  suspend fun countAttachmentsForDocument(schoolId: String, documentId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAttachment(entity: LocalOfficeAttachmentEntity)

  // Workflow logs
  @Query("SELECT * FROM local_office_workflow_logs WHERE schoolId = :schoolId ORDER BY createdAtEpochMs DESC")
  fun observeWorkflowLogs(schoolId: String): Flow<List<LocalOfficeWorkflowLogEntity>>

  @Query("SELECT * FROM local_office_workflow_logs WHERE schoolId = :schoolId AND documentId = :documentId ORDER BY createdAtEpochMs DESC")
  suspend fun listWorkflowLogsForDocument(schoolId: String, documentId: String): List<LocalOfficeWorkflowLogEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertWorkflowLog(entity: LocalOfficeWorkflowLogEntity)

  @Transaction
  suspend fun createDocumentWithLog(
    doc: LocalOfficeDocumentEntity,
    initialLog: LocalOfficeWorkflowLogEntity,
  ) {
    insertDocument(doc)
    insertWorkflowLog(initialLog)
  }

  @Transaction
  suspend fun transitionDocumentWithLog(
    updated: LocalOfficeDocumentEntity,
    log: LocalOfficeWorkflowLogEntity,
  ) {
    updateDocument(updated)
    insertWorkflowLog(log)
  }

  @Transaction
  suspend fun addAttachmentWithLog(
    attachment: LocalOfficeAttachmentEntity,
    log: LocalOfficeWorkflowLogEntity,
  ) {
    insertAttachment(attachment)
    insertWorkflowLog(log)
  }

  @Transaction
  suspend fun deleteDraftDocumentAtomically(schoolId: String, documentId: String) {
    deleteWorkflowLogsForDocument(schoolId, documentId)
    deleteDocument(schoolId, documentId)
  }

  @Transaction
  suspend fun deleteDraftIfEligibleAtomically(
    schoolId: String,
    documentId: String,
    draftStatusName: String,
  ): DraftDeleteResult {
    val existing = getDocumentById(schoolId, documentId)
      ?: return DraftDeleteResult(DraftDeleteOutcome.NOT_FOUND)
    if (existing.status != draftStatusName) {
      return DraftDeleteResult(DraftDeleteOutcome.NOT_DRAFT, referenceNumber = existing.referenceNumber)
    }
    if (countAttachmentsForDocument(schoolId, documentId) > 0) {
      return DraftDeleteResult(DraftDeleteOutcome.HAS_ATTACHMENTS, referenceNumber = existing.referenceNumber)
    }
    val removedLogs = deleteWorkflowLogsForDocument(schoolId, documentId)
    val removedDocs = deleteDocument(schoolId, documentId)
    if (removedDocs == 0) {
      return DraftDeleteResult(DraftDeleteOutcome.NOT_FOUND)
    }
    return DraftDeleteResult(
      outcome = DraftDeleteOutcome.DELETED,
      referenceNumber = existing.referenceNumber,
      deletedWorkflowLogsCount = removedLogs,
    )
  }
}

enum class DraftDeleteOutcome {
  DELETED,
  NOT_FOUND,
  NOT_DRAFT,
  HAS_ATTACHMENTS,
}

data class DraftDeleteResult(
  val outcome: DraftDeleteOutcome,
  val referenceNumber: String = "",
  val deletedWorkflowLogsCount: Int = 0,
)

@Dao
interface P26SeedDao {
  @Query("SELECT * FROM local_seed_metadata WHERE seedKey = :seedKey LIMIT 1")
  suspend fun getSeedMetadata(seedKey: String): LocalSeedMetadataEntity?

  @Query("SELECT id FROM local_academic_years WHERE schoolId = :schoolId ORDER BY isCurrent DESC LIMIT 1")
  suspend fun findCurrentAcademicYearId(schoolId: String): String?

  @Query("SELECT * FROM local_staff_profiles WHERE schoolId = :schoolId AND isActive = 1")
  suspend fun listActiveProfiles(schoolId: String): List<LocalStaffProfileEntity>

  @Query("SELECT COUNT(*) FROM local_office_documents WHERE schoolId = :schoolId")
  suspend fun countDocuments(schoolId: String): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertDocuments(items: List<LocalOfficeDocumentEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAttachments(items: List<LocalOfficeAttachmentEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertWorkflowLogs(items: List<LocalOfficeWorkflowLogEntity>)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSeedMetadata(meta: LocalSeedMetadataEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAuditLog(entry: LocalAuditLogEntity)

  @Transaction
  suspend fun seedP26IfAbsent(
    seedMeta: LocalSeedMetadataEntity,
    docs: List<LocalOfficeDocumentEntity>,
    attachments: List<LocalOfficeAttachmentEntity>,
    workflowLogs: List<LocalOfficeWorkflowLogEntity>,
    auditLog: LocalAuditLogEntity,
  ): Boolean {
    if (getSeedMetadata(seedMeta.seedKey) != null) return false
    if (countDocuments(seedMeta.schoolId) > 0) return false
    insertDocuments(docs)
    insertAttachments(attachments)
    insertWorkflowLogs(workflowLogs)
    insertSeedMetadata(seedMeta)
    insertAuditLog(auditLog)
    return true
  }
}
