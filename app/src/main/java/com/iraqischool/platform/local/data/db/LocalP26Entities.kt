package com.iraqischool.platform.local.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "local_office_documents",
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
      entity = LocalStaffProfileEntity::class,
      parentColumns = ["id"],
      childColumns = ["assignedProfileId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index("schoolId"),
    Index("academicYearId"),
    Index("assignedProfileId"),
    Index(value = ["schoolId", "referenceNumber"], unique = true),
    Index(value = ["schoolId", "documentType", "status"]),
    Index(value = ["schoolId", "documentDateIso"]),
  ],
)
data class LocalOfficeDocumentEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val academicYearId: String,
  val referenceNumber: String,
  val documentType: String,
  val subject: String,
  val body: String,
  val counterparty: String,
  val documentDateIso: String,
  val dueDateIso: String?,
  val priority: String,
  val status: String,
  val assignedProfileId: String?,
  val isConfidential: Boolean,
  val isArchived: Boolean,
  val isDemoData: Boolean,
  val createdByProfileId: String,
  val createdByRole: String,
  val approvedByProfileId: String?,
  val approvedByRole: String?,
  val approvedAtEpochMs: Long?,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
)

@Entity(
  tableName = "local_office_attachments",
  foreignKeys = [
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalOfficeDocumentEntity::class,
      parentColumns = ["id"],
      childColumns = ["documentId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index("schoolId"),
    Index("documentId"),
  ],
)
data class LocalOfficeAttachmentEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val documentId: String,
  val fileName: String,
  val mimeLabel: String,
  val storageRefNote: String,
  val sizeKb: Int,
  val addedByProfileId: String,
  val addedByRole: String,
  val isDemoData: Boolean,
  val createdAtEpochMs: Long,
)

@Entity(
  tableName = "local_office_workflow_logs",
  foreignKeys = [
    ForeignKey(
      entity = LocalSchoolEntity::class,
      parentColumns = ["id"],
      childColumns = ["schoolId"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = LocalOfficeDocumentEntity::class,
      parentColumns = ["id"],
      childColumns = ["documentId"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index("schoolId"),
    Index("documentId"),
    Index(value = ["schoolId", "createdAtEpochMs"]),
  ],
)
data class LocalOfficeWorkflowLogEntity(
  @PrimaryKey val id: String,
  val schoolId: String,
  val documentId: String,
  val actionType: String,
  val fromStatus: String?,
  val toStatus: String,
  val noteAr: String,
  val actorProfileId: String,
  val actorRole: String,
  val createdAtEpochMs: Long,
)
