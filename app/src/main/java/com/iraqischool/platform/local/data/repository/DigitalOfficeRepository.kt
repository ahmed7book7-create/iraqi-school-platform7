package com.iraqischool.platform.local.data.repository

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.DigitalOfficeDao
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalOfficeAttachmentEntity
import com.iraqischool.platform.local.data.db.LocalOfficeDocumentEntity
import com.iraqischool.platform.local.data.db.LocalOfficeWorkflowLogEntity
import com.iraqischool.platform.local.data.db.LocalSchoolDao
import com.iraqischool.platform.local.model.LocalAccessDecision
import com.iraqischool.platform.local.model.LocalDateValidator
import com.iraqischool.platform.local.model.ModuleAction
import com.iraqischool.platform.local.model.OfficeAttachmentModel
import com.iraqischool.platform.local.model.OfficeDocumentModel
import com.iraqischool.platform.local.model.OfficeDocumentStatus
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.model.OfficePriority
import com.iraqischool.platform.local.model.OfficeWorkflowAction
import com.iraqischool.platform.local.model.OfficeWorkflowLogModel
import com.iraqischool.platform.local.model.OfficeWorkflowRules
import com.iraqischool.platform.local.model.SchoolModule
import com.iraqischool.platform.local.security.LocalPermissionPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import java.util.Locale
import java.util.UUID

data class DigitalOfficeSnapshot(
  val documents: List<OfficeDocumentModel>,
  val attachments: List<OfficeAttachmentModel>,
  val workflowLogs: List<OfficeWorkflowLogModel>,
)

/**
 * Local-First Repository for Section 9 (`DIGITAL_OFFICE`).
 *
 * Security & Workflow Guarantees:
 * - Enforces [LocalPermissionPolicy] for `DIGITAL_OFFICE` on EVERY read and write (`TEACHER` denied).
 * - Confidential documents (`isConfidential = true`), their attachments, and workflow logs
 *   are strictly filtered to [SchoolRole.PRINCIPAL] and [SchoolRole.VICE_PRINCIPAL].
 * - Document approval and archiving are restricted to `PRINCIPAL` and `VICE_PRINCIPAL`.
 * - Hard delete is restricted to `PRINCIPAL`, ONLY for `DRAFT` records with zero attachments.
 */
class DigitalOfficeRepository(
  private val schoolDao: LocalSchoolDao,
  private val officeDao: DigitalOfficeDao,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) : DigitalOfficeRepositoryContract {

  fun observeOfficeSnapshot(
    schoolId: String,
    actorRole: SchoolRole,
  ): Flow<LocalRepositoryResult<DigitalOfficeSnapshot>> {
    val decision = LocalPermissionPolicy.evaluate(actorRole, SchoolModule.DIGITAL_OFFICE, ModuleAction.VIEW)
    if (decision is LocalAccessDecision.Denied) {
      return flowOf(LocalRepositoryResult.Denied(decision))
    }
    val canSeeConfidential = actorRole in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)
    return combine(
      officeDao.observeDocuments(schoolId),
      officeDao.observeAttachments(schoolId),
      officeDao.observeWorkflowLogs(schoolId),
      schoolDao.observeAcademicYears(schoolId),
      schoolDao.observeStaffProfiles(schoolId),
    ) { docEntities, attEntities, logEntities, years, profiles ->
      val yearMap = years.associateBy { it.id }
      val profileMap = profiles.associateBy { it.id }
      val visibleDocs = docEntities.filter { canSeeConfidential || !it.isConfidential }
      val visibleDocIds = visibleDocs.map { it.id }.toSet()
      val visibleDocMap = visibleDocs.associateBy { it.id }
      val attCounts = attEntities.filter { it.documentId in visibleDocIds }.groupingBy { it.documentId }.eachCount()

      val docs = visibleDocs.map { d ->
        OfficeDocumentModel(
          id = d.id,
          schoolId = d.schoolId,
          academicYearId = d.academicYearId,
          academicYearLabel = yearMap[d.academicYearId]?.label ?: d.academicYearId,
          referenceNumber = d.referenceNumber,
          documentType = runCatching { OfficeDocumentType.valueOf(d.documentType) }.getOrDefault(OfficeDocumentType.MEMO),
          subject = d.subject,
          body = d.body,
          counterparty = d.counterparty,
          documentDateIso = d.documentDateIso,
          dueDateIso = d.dueDateIso,
          priority = runCatching { OfficePriority.valueOf(d.priority) }.getOrDefault(OfficePriority.NORMAL),
          status = runCatching { OfficeDocumentStatus.valueOf(d.status) }.getOrDefault(OfficeDocumentStatus.DRAFT),
          assignedProfileId = d.assignedProfileId,
          assignedName = d.assignedProfileId?.let { profileMap[it]?.displayName },
          isConfidential = d.isConfidential,
          isArchived = d.isArchived,
          isDemoData = d.isDemoData,
          createdByRole = runCatching { SchoolRole.valueOf(d.createdByRole) }.getOrDefault(SchoolRole.ADMIN_STAFF),
          approvedByRole = d.approvedByRole?.let { runCatching { SchoolRole.valueOf(it) }.getOrNull() },
          attachmentsCount = attCounts[d.id] ?: 0,
        )
      }

      val attachments = attEntities
        .filter { it.documentId in visibleDocIds }
        .map { a ->
          val parent = visibleDocMap[a.documentId]
          OfficeAttachmentModel(
            id = a.id,
            schoolId = a.schoolId,
            documentId = a.documentId,
            documentRef = parent?.referenceNumber ?: a.documentId,
            documentSubject = parent?.subject ?: "",
            fileName = a.fileName,
            mimeLabel = a.mimeLabel,
            storageRefNote = a.storageRefNote,
            sizeKb = a.sizeKb,
            addedByRole = runCatching { SchoolRole.valueOf(a.addedByRole) }.getOrDefault(SchoolRole.ADMIN_STAFF),
            isDemoData = a.isDemoData,
            createdAtEpochMs = a.createdAtEpochMs,
          )
        }

      val logs = logEntities
        .filter { it.documentId in visibleDocIds }
        .map { l ->
          OfficeWorkflowLogModel(
            id = l.id,
            documentId = l.documentId,
            actionType = runCatching { OfficeWorkflowAction.valueOf(l.actionType) }.getOrDefault(OfficeWorkflowAction.CREATED),
            fromStatus = l.fromStatus?.let { runCatching { OfficeDocumentStatus.valueOf(it) }.getOrNull() },
            toStatus = runCatching { OfficeDocumentStatus.valueOf(l.toStatus) }.getOrDefault(OfficeDocumentStatus.DRAFT),
            noteAr = l.noteAr,
            actorRole = runCatching { SchoolRole.valueOf(l.actorRole) }.getOrDefault(SchoolRole.ADMIN_STAFF),
            createdAtEpochMs = l.createdAtEpochMs,
          )
        }

      LocalRepositoryResult.Success(DigitalOfficeSnapshot(docs, attachments, logs))
    }
  }

  suspend fun createDocument(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    academicYearId: String,
    documentType: OfficeDocumentType,
    subject: String,
    body: String,
    counterparty: String,
    documentDateIso: String,
    dueDateIso: String?,
    priority: OfficePriority,
    assignedProfileId: String?,
    isConfidential: Boolean,
    initialReferenceNumber: String? = null,
  ): LocalRepositoryResult<String> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.CREATE, "CREATE_OFFICE_DOC")?.let { return it }
    if (isConfidential && actorRole !in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)) {
      audit(schoolId, actorProfileId, actorRole, "CREATE_CONFIDENTIAL_DOC", false, "منع إنشاء وثيقة سرية من خارج الإدارة العليا.")
      return LocalRepositoryResult.Denied(
        LocalAccessDecision.Denied(actorRole, SchoolModule.DIGITAL_OFFICE, ModuleAction.APPROVE_LOCK, "إنشاء الوثائق السرية محصور بمدير المدرسة ومعاون المدير فقط."),
      )
    }
    if (subject.trim().length < 3) return LocalRepositoryResult.ValidationError("يرجى إدخال موضوع واضح للمعاملة أو التعميم.")
    if (counterparty.trim().length < 2) return LocalRepositoryResult.ValidationError("يرجى تحديد الجهة المرسِلة أو المستلِمة.")
    if (!LocalDateValidator.isValidIsoDate(documentDateIso.trim())) return LocalRepositoryResult.ValidationError("تاريخ الوثيقة غير صالح (YYYY-MM-DD).")
    val cleanDue = dueDateIso?.trim()?.takeIf { it.isNotEmpty() }
    if (cleanDue != null) {
      if (!LocalDateValidator.isValidIsoDate(cleanDue)) return LocalRepositoryResult.ValidationError("تاريخ الاستحقاق غير صالح (YYYY-MM-DD).")
      if (cleanDue < documentDateIso.trim()) return LocalRepositoryResult.ValidationError("تاريخ الاستحقاق لا يمكن أن يسبق تاريخ الوثيقة.")
    }
    return runSafeDbWrite(
      operation = "createDocument",
      onConstraint = {
        LocalRepositoryResult.ValidationError("الرقم المرجعي مستخدم مسبقاً في هذه المدرسة.")
      },
    ) {
      schoolDao.getAcademicYearById(schoolId, academicYearId)
        ?: return@runSafeDbWrite LocalRepositoryResult.ValidationError("العام الدراسي غير موجود في هذه المدرسة.")
      val cleanAssignee = assignedProfileId?.takeIf { it.isNotBlank() }
      if (cleanAssignee != null) {
        val profile = schoolDao.getStaffProfileById(schoolId, cleanAssignee)
        if (profile == null || !profile.isActive) {
          return@runSafeDbWrite LocalRepositoryResult.ValidationError("المسؤول المحال إليه غير موجود أو غير نشط.")
        }
      }

      val seq = officeDao.countDocuments(schoolId) + 1
      val refNum = initialReferenceNumber?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        ?: "${documentType.refPrefix}-${documentDateIso.take(4)}-${seq.toString().padStart(3, '0')}-${UUID.randomUUID().toString().take(3).uppercase(Locale.ROOT)}"
      if (officeDao.getDocumentByRef(schoolId, refNum) != null) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("الرقم المرجعي «$refNum» مستخدم مسبقاً في هذه المدرسة.")
      }

      val now = nowEpochMsProvider()
      val id = "doc_${UUID.randomUUID().toString().take(10)}"
      val docEntity = LocalOfficeDocumentEntity(
        id = id,
        schoolId = schoolId,
        academicYearId = academicYearId,
        referenceNumber = refNum,
        documentType = documentType.name,
        subject = subject.trim(),
        body = body.trim(),
        counterparty = counterparty.trim(),
        documentDateIso = documentDateIso.trim(),
        dueDateIso = cleanDue,
        priority = priority.name,
        status = OfficeDocumentStatus.DRAFT.name,
        assignedProfileId = cleanAssignee,
        isConfidential = isConfidential,
        isArchived = false,
        isDemoData = false,
        createdByProfileId = actorProfileId,
        createdByRole = actorRole.name,
        approvedByProfileId = null,
        approvedByRole = null,
        approvedAtEpochMs = null,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
      )
      val logEntity = LocalOfficeWorkflowLogEntity(
        id = "owl_${UUID.randomUUID().toString().take(10)}",
        schoolId = schoolId,
        documentId = id,
        actionType = OfficeWorkflowAction.CREATED.name,
        fromStatus = null,
        toStatus = OfficeDocumentStatus.DRAFT.name,
        noteAr = "إنشاء ${documentType.labelAr} برقم مرجعي $refNum.",
        actorProfileId = actorProfileId,
        actorRole = actorRole.name,
        createdAtEpochMs = now,
      )
      officeDao.createDocumentWithLog(docEntity, logEntity)
      audit(schoolId, actorProfileId, actorRole, "CREATE_OFFICE_DOC", true, "إنشاء ${documentType.labelAr} $refNum — ${subject.trim()}.")
      LocalRepositoryResult.Success(id)
    }
  }

  suspend fun transitionDocumentStatus(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    documentId: String,
    targetStatus: OfficeDocumentStatus,
    noteAr: String = "",
  ): LocalRepositoryResult<Unit> {
    val requiredAction = when (targetStatus) {
      OfficeDocumentStatus.APPROVED -> ModuleAction.APPROVE_LOCK
      OfficeDocumentStatus.ARCHIVED -> ModuleAction.ARCHIVE
      else -> ModuleAction.UPDATE
    }
    checkAccess(schoolId, actorRole, actorProfileId, requiredAction, "TRANSITION_OFFICE_DOC_${targetStatus.name}")?.let { return it }

    return runSafeDbWrite(operation = "transitionDocumentStatus") {
      val existing = officeDao.getDocumentById(schoolId, documentId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("المعاملة المطلوبة غير موجودة.")
      if (existing.isConfidential && actorRole !in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)) {
        audit(schoolId, actorProfileId, actorRole, "CONFIDENTIAL_DOC_ACCESS", false, "منع الوصول أو التعديل على وثيقة سرية (${existing.referenceNumber}).")
        return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.DIGITAL_OFFICE, requiredAction, "لا تملك صلاحية التعامل مع الوثائق السرية."),
        )
      }

      val currentStatus = runCatching { OfficeDocumentStatus.valueOf(existing.status) }.getOrDefault(OfficeDocumentStatus.DRAFT)
      val allowedNext = OfficeWorkflowRules.allowedNextStatuses(currentStatus, actorRole)
      if (targetStatus !in allowedNext) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("الانتقال من «${currentStatus.labelAr}» إلى «${targetStatus.labelAr}» غير مسموح لدورك الحالي أو يتجاوز تسلسل المعاملة.")
      }

      val now = nowEpochMsProvider()
      val updated = existing.copy(
        status = targetStatus.name,
        isArchived = targetStatus == OfficeDocumentStatus.ARCHIVED,
        approvedByProfileId = if (targetStatus == OfficeDocumentStatus.APPROVED) actorProfileId else existing.approvedByProfileId,
        approvedByRole = if (targetStatus == OfficeDocumentStatus.APPROVED) actorRole.name else existing.approvedByRole,
        approvedAtEpochMs = if (targetStatus == OfficeDocumentStatus.APPROVED) now else existing.approvedAtEpochMs,
        updatedAtEpochMs = now,
      )
      val wfAction = when (targetStatus) {
        OfficeDocumentStatus.REGISTERED -> OfficeWorkflowAction.REGISTERED
        OfficeDocumentStatus.IN_REVIEW -> OfficeWorkflowAction.SUBMITTED
        OfficeDocumentStatus.APPROVED -> OfficeWorkflowAction.APPROVED
        OfficeDocumentStatus.DISPATCHED -> OfficeWorkflowAction.DISPATCHED
        OfficeDocumentStatus.CLOSED -> if (currentStatus == OfficeDocumentStatus.ARCHIVED) OfficeWorkflowAction.RESTORED else OfficeWorkflowAction.CLOSED
        OfficeDocumentStatus.ARCHIVED -> OfficeWorkflowAction.ARCHIVED
        OfficeDocumentStatus.DRAFT -> OfficeWorkflowAction.CREATED
      }
      val log = LocalOfficeWorkflowLogEntity(
        id = "owl_${UUID.randomUUID().toString().take(10)}",
        schoolId = schoolId,
        documentId = documentId,
        actionType = wfAction.name,
        fromStatus = currentStatus.name,
        toStatus = targetStatus.name,
        noteAr = noteAr.trim().ifBlank { "تحويل الحالة من «${currentStatus.labelAr}» إلى «${targetStatus.labelAr}»." },
        actorProfileId = actorProfileId,
        actorRole = actorRole.name,
        createdAtEpochMs = now,
      )
      officeDao.transitionDocumentWithLog(updated, log)
      audit(schoolId, actorProfileId, actorRole, "TRANSITION_OFFICE_DOC", true, "تحديث المعاملة ${existing.referenceNumber}: ${currentStatus.labelAr} ← ${targetStatus.labelAr}.")
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun assignDocument(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    documentId: String,
    assigneeProfileId: String,
    noteAr: String = "",
  ): LocalRepositoryResult<Unit> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE, "ASSIGN_OFFICE_DOC")?.let { return it }
    return runSafeDbWrite(operation = "assignDocument") {
      val existing = officeDao.getDocumentById(schoolId, documentId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("المعاملة المطلوبة غير موجودة.")
      if (existing.isConfidential && actorRole !in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)) {
        audit(schoolId, actorProfileId, actorRole, "ASSIGN_CONFIDENTIAL_DOC", false, "منع إحالة وثيقة سرية.")
        return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.DIGITAL_OFFICE, ModuleAction.UPDATE, "إحالة الوثائق السرية محصورة بالإدارة العليا."),
        )
      }
      val profile = schoolDao.getStaffProfileById(schoolId, assigneeProfileId)
      if (profile == null || !profile.isActive) {
        return@runSafeDbWrite LocalRepositoryResult.ValidationError("المسؤول المختار غير موجود أو غير نشط.")
      }
      val now = nowEpochMsProvider()
      val updated = existing.copy(assignedProfileId = assigneeProfileId, updatedAtEpochMs = now)
      val log = LocalOfficeWorkflowLogEntity(
        id = "owl_${UUID.randomUUID().toString().take(10)}",
        schoolId = schoolId,
        documentId = documentId,
        actionType = OfficeWorkflowAction.REFERRED.name,
        fromStatus = existing.status,
        toStatus = existing.status,
        noteAr = noteAr.trim().ifBlank { "إحالة المعاملة إلى ${profile.displayName}." },
        actorProfileId = actorProfileId,
        actorRole = actorRole.name,
        createdAtEpochMs = now,
      )
      officeDao.transitionDocumentWithLog(updated, log)
      audit(schoolId, actorProfileId, actorRole, "ASSIGN_OFFICE_DOC", true, "إحالة المعاملة ${existing.referenceNumber} إلى ${profile.displayName}.")
      LocalRepositoryResult.Success(Unit)
    }
  }

  suspend fun addAttachmentMetadata(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    documentId: String,
    fileName: String,
    mimeLabel: String,
    storageRefNote: String,
    sizeKb: Int,
  ): LocalRepositoryResult<String> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.UPDATE, "ADD_OFFICE_ATTACHMENT")?.let { return it }
    if (fileName.trim().length < 2) return LocalRepositoryResult.ValidationError("يرجى إدخال اسم ملف واضح.")
    if (sizeKb !in 1..512_000) return LocalRepositoryResult.ValidationError("حجم المرفق يجب أن يكون بين 1 و512000 كيلوبايت.")
    return runSafeDbWrite(operation = "addAttachmentMetadata") {
      val existing = officeDao.getDocumentById(schoolId, documentId)
        ?: return@runSafeDbWrite LocalRepositoryResult.NotFound("المعاملة المطلوبة غير موجودة.")
      if (existing.isConfidential && actorRole !in setOf(SchoolRole.PRINCIPAL, SchoolRole.VICE_PRINCIPAL)) {
        audit(schoolId, actorProfileId, actorRole, "ADD_CONFIDENTIAL_ATT", false, "منع إضافة مرفق لوثيقة سرية.")
        return@runSafeDbWrite LocalRepositoryResult.Denied(
          LocalAccessDecision.Denied(actorRole, SchoolModule.DIGITAL_OFFICE, ModuleAction.UPDATE, "لا تملك صلاحية تعديل الوثائق السرية."),
        )
      }

      val now = nowEpochMsProvider()
      val id = "att_${UUID.randomUUID().toString().take(10)}"
      val att = LocalOfficeAttachmentEntity(
        id = id,
        schoolId = schoolId,
        documentId = documentId,
        fileName = fileName.trim(),
        mimeLabel = mimeLabel.trim().ifBlank { "PDF" }.uppercase(Locale.ROOT),
        storageRefNote = storageRefNote.trim().ifBlank { "مرجع أرشيف محلي وصفي" },
        sizeKb = sizeKb,
        addedByProfileId = actorProfileId,
        addedByRole = actorRole.name,
        isDemoData = false,
        createdAtEpochMs = now,
      )
      val log = LocalOfficeWorkflowLogEntity(
        id = "owl_${UUID.randomUUID().toString().take(10)}",
        schoolId = schoolId,
        documentId = documentId,
        actionType = OfficeWorkflowAction.ATTACHMENT_ADDED.name,
        fromStatus = existing.status,
        toStatus = existing.status,
        noteAr = "إضافة مرفق وصفي: ${att.fileName} (${att.sizeKb} KB).",
        actorProfileId = actorProfileId,
        actorRole = actorRole.name,
        createdAtEpochMs = now,
      )
      officeDao.addAttachmentWithLog(att, log)
      audit(schoolId, actorProfileId, actorRole, "ADD_OFFICE_ATTACHMENT", true, "إضافة مرفق ${att.fileName} إلى المعاملة ${existing.referenceNumber}.")
      LocalRepositoryResult.Success(id)
    }
  }

  suspend fun deleteDraftDocument(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    documentId: String,
  ): LocalRepositoryResult<Unit> {
    checkAccess(schoolId, actorRole, actorProfileId, ModuleAction.DELETE, "DELETE_OFFICE_DOC")?.let { return it }
    return runSafeDbWrite(
      operation = "deleteDraftDocument",
      constraintMessageAr = "تعذّر حذف المسودة لارتباطها بسجلات تابعة. استخدم الأرشفة للحفاظ على سلامة السجل.",
    ) {
      val result = officeDao.deleteDraftIfEligibleAtomically(
        schoolId = schoolId,
        documentId = documentId,
        draftStatusName = OfficeDocumentStatus.DRAFT.name,
      )
      when (result.outcome) {
        com.iraqischool.platform.local.data.db.DraftDeleteOutcome.NOT_FOUND ->
          LocalRepositoryResult.NotFound("المعاملة المطلوبة غير موجودة.")
        com.iraqischool.platform.local.data.db.DraftDeleteOutcome.NOT_DRAFT ->
          LocalRepositoryResult.ValidationError("يُسمح فقط بحذف المسودات؛ المعاملات المسجلة أو المعتمدة يجب أرشفتها.")
        com.iraqischool.platform.local.data.db.DraftDeleteOutcome.HAS_ATTACHMENTS ->
          LocalRepositoryResult.ValidationError("لا يمكن حذف مسودة مرتبطة بمرفقات مسجلة؛ استخدم الأرشفة للحفاظ على سلامة السجل.")
        com.iraqischool.platform.local.data.db.DraftDeleteOutcome.DELETED -> {
          audit(
            schoolId,
            actorProfileId,
            actorRole,
            "DELETE_OFFICE_DOC",
            true,
            "حذف مسودة ${result.referenceNumber} نهائياً مع ${result.deletedWorkflowLogsCount} سجل مسار عمل مرتبط.",
          )
          LocalRepositoryResult.Success(Unit)
        }
      }
    }
  }

  private suspend fun checkAccess(
    schoolId: String,
    actorRole: SchoolRole,
    actorProfileId: String,
    action: ModuleAction,
    auditAction: String,
  ): LocalRepositoryResult.Denied? {
    val decision = LocalPermissionPolicy.evaluate(actorRole, SchoolModule.DIGITAL_OFFICE, action)
    if (decision is LocalAccessDecision.Denied) {
      audit(schoolId, actorProfileId, actorRole, auditAction, false, decision.reasonAr)
      return LocalRepositoryResult.Denied(decision)
    }
    return null
  }

  private suspend fun audit(
    schoolId: String,
    actorProfileId: String,
    actorRole: SchoolRole,
    action: String,
    allowed: Boolean,
    summaryAr: String,
  ) {
    safeAuditWrite(operation = "officeAudit:$action") {
      schoolDao.insertAuditLog(
        LocalAuditLogEntity(
          id = "audit_${UUID.randomUUID().toString().take(12)}",
          schoolId = schoolId,
          actorProfileId = actorProfileId,
          actorRole = actorRole.name,
          module = SchoolModule.DIGITAL_OFFICE.name,
          action = action,
          allowed = allowed,
          summaryAr = summaryAr,
          createdAtEpochMs = nowEpochMsProvider(),
        ),
      )
    }
  }
}
