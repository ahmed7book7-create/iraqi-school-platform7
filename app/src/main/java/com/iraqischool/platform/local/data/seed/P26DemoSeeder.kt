package com.iraqischool.platform.local.data.seed

import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalAuditLogEntity
import com.iraqischool.platform.local.data.db.LocalOfficeAttachmentEntity
import com.iraqischool.platform.local.data.db.LocalOfficeDocumentEntity
import com.iraqischool.platform.local.data.db.LocalOfficeWorkflowLogEntity
import com.iraqischool.platform.local.data.db.LocalSeedMetadataEntity
import com.iraqischool.platform.local.data.db.P26SeedDao
import com.iraqischool.platform.local.model.OfficeDocumentStatus
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.model.OfficePriority
import com.iraqischool.platform.local.model.OfficeWorkflowAction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Idempotent P2.6 demo seeder for Section 9 (`DIGITAL_OFFICE`).
 * Section 10 (`ANALYTICS_DATA_QUALITY`) requires ZERO seeded rows because it computes
 * 100% live metrics directly from authoritative Room tables across Sections 1–9.
 */
class P26DemoSeeder(
  private val seedDao: P26SeedDao,
  private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
) {
  private val mutex = Mutex()

  suspend fun ensureSeeded(schoolId: String): Boolean = mutex.withLock {
    val yearId = seedDao.findCurrentAcademicYearId(schoolId) ?: return@withLock false
    val profiles = seedDao.listActiveProfiles(schoolId)
    if (profiles.isEmpty()) return@withLock false

    fun profileFor(role: SchoolRole) =
      profiles.firstOrNull { it.roleName == role.name } ?: profiles.first()

    val principal = profileFor(SchoolRole.PRINCIPAL)
    val vicePrincipal = profileFor(SchoolRole.VICE_PRINCIPAL)
    val adminStaff = profileFor(SchoolRole.ADMIN_STAFF)
    val now = nowEpochMsProvider()

    val docs = listOf(
      LocalOfficeDocumentEntity(
        id = "doc_demo_in_01", schoolId = schoolId, academicYearId = yearId,
        referenceNumber = "IN-2026-001", documentType = OfficeDocumentType.INCOMING.name,
        subject = "توجيه المديرية حول تحديث قوائم الدوام والامتحانات",
        body = "وارد رسمي من قسم الإشراف التربوي يطلب تدقيق قوائم الحضور وجداول امتحانات نصف السنة وإرسال نسخة مصادق عليها.",
        counterparty = "مديرية تربية الكرخ الأولى",
        documentDateIso = "2026-12-10", dueDateIso = "2026-12-18",
        priority = OfficePriority.HIGH.name, status = OfficeDocumentStatus.IN_REVIEW.name,
        assignedProfileId = vicePrincipal.id, isConfidential = false, isArchived = false,
        isDemoData = true, createdByProfileId = adminStaff.id, createdByRole = adminStaff.roleName,
        approvedByProfileId = null, approvedByRole = null, approvedAtEpochMs = null,
        createdAtEpochMs = now - 300_000, updatedAtEpochMs = now - 100_000,
      ),
      LocalOfficeDocumentEntity(
        id = "doc_demo_cir_01", schoolId = schoolId, academicYearId = yearId,
        referenceNumber = "CIR-2026-001", documentType = OfficeDocumentType.CIRCULAR.name,
        subject = "تعميم داخلي: ضوابط تسليم أسئلة الامتحانات النهائية",
        body = "يُرجى من جميع السادة المعلمين تسليم نماذج الأسئلة مع الإجابة النموذجية إلى معاون المدير قبل موعد الامتحان بأسبوع.",
        counterparty = "كافة الكادر التدريسي",
        documentDateIso = "2026-12-14", dueDateIso = "2026-12-27",
        priority = OfficePriority.NORMAL.name, status = OfficeDocumentStatus.APPROVED.name,
        assignedProfileId = vicePrincipal.id, isConfidential = false, isArchived = false,
        isDemoData = true, createdByProfileId = principal.id, createdByRole = principal.roleName,
        approvedByProfileId = principal.id, approvedByRole = principal.roleName, approvedAtEpochMs = now - 200_000,
        createdAtEpochMs = now - 250_000, updatedAtEpochMs = now - 180_000,
      ),
      LocalOfficeDocumentEntity(
        id = "doc_demo_out_01", schoolId = schoolId, academicYearId = yearId,
        referenceNumber = "OUT-2026-001", documentType = OfficeDocumentType.OUTGOING.name,
        subject = "تأييد استمرارية دوام وتحديث بيانات الكادر",
        body = "كتاب صادر إلى المديرية يتضمن قائمة الملاكات التربوية الفاعلة للعام الدراسي الحالي.",
        counterparty = "قسم الموارد البشرية — المديرية العامة",
        documentDateIso = "2026-12-16", dueDateIso = null,
        priority = OfficePriority.NORMAL.name, status = OfficeDocumentStatus.DISPATCHED.name,
        assignedProfileId = adminStaff.id, isConfidential = false, isArchived = false,
        isDemoData = true, createdByProfileId = adminStaff.id, createdByRole = adminStaff.roleName,
        approvedByProfileId = principal.id, approvedByRole = principal.roleName, approvedAtEpochMs = now - 150_000,
        createdAtEpochMs = now - 200_000, updatedAtEpochMs = now - 120_000,
      ),
      LocalOfficeDocumentEntity(
        id = "doc_demo_dec_01", schoolId = schoolId, academicYearId = yearId,
        referenceNumber = "DEC-2026-001", documentType = OfficeDocumentType.DECISION.name,
        subject = "قرار إداري سري: تشكيل لجنة التدقيق الداخلي",
        body = "قرار إداري مقتصر على الإدارة العليا لتسمية أعضاء لجنة مراجعة السجلات السنوية والوثائق الحساسة.",
        counterparty = "الإدارة العليا للمدرسة",
        documentDateIso = "2026-12-19", dueDateIso = null,
        priority = OfficePriority.URGENT.name, status = OfficeDocumentStatus.APPROVED.name,
        assignedProfileId = principal.id, isConfidential = true, isArchived = false,
        isDemoData = true, createdByProfileId = principal.id, createdByRole = principal.roleName,
        approvedByProfileId = principal.id, approvedByRole = principal.roleName, approvedAtEpochMs = now - 80_000,
        createdAtEpochMs = now - 90_000, updatedAtEpochMs = now - 80_000,
      ),
    )

    val attachments = listOf(
      LocalOfficeAttachmentEntity(
        id = "att_demo_01", schoolId = schoolId, documentId = "doc_demo_in_01",
        fileName = "directive_exams_2026.pdf", mimeLabel = "PDF",
        storageRefNote = "أرشيف محلي وصفي — المجلد الوارد 2026/12",
        sizeKb = 420, addedByProfileId = adminStaff.id, addedByRole = adminStaff.roleName,
        isDemoData = true, createdAtEpochMs = now - 280_000,
      ),
      LocalOfficeAttachmentEntity(
        id = "att_demo_02", schoolId = schoolId, documentId = "doc_demo_out_01",
        fileName = "staff_list_signed_2026.pdf", mimeLabel = "PDF",
        storageRefNote = "أرشيف محلي وصفي — الصادر الرسمي 2026/12",
        sizeKb = 310, addedByProfileId = adminStaff.id, addedByRole = adminStaff.roleName,
        isDemoData = true, createdAtEpochMs = now - 140_000,
      ),
    )

    val logs = listOf(
      LocalOfficeWorkflowLogEntity(
        id = "owl_demo_01", schoolId = schoolId, documentId = "doc_demo_in_01",
        actionType = OfficeWorkflowAction.CREATED.name, fromStatus = null, toStatus = OfficeDocumentStatus.IN_REVIEW.name,
        noteAr = "استلام الكتاب الوارد وإحالته إلى معاون المدير للمراجعة.",
        actorProfileId = adminStaff.id, actorRole = adminStaff.roleName, createdAtEpochMs = now - 300_000,
      ),
      LocalOfficeWorkflowLogEntity(
        id = "owl_demo_02", schoolId = schoolId, documentId = "doc_demo_cir_01",
        actionType = OfficeWorkflowAction.APPROVED.name, fromStatus = OfficeDocumentStatus.IN_REVIEW.name, toStatus = OfficeDocumentStatus.APPROVED.name,
        noteAr = "تم اعتماد التعميم الداخلي للتوزيع على المعلمين.",
        actorProfileId = principal.id, actorRole = principal.roleName, createdAtEpochMs = now - 200_000,
      ),
      LocalOfficeWorkflowLogEntity(
        id = "owl_demo_03", schoolId = schoolId, documentId = "doc_demo_out_01",
        actionType = OfficeWorkflowAction.DISPATCHED.name, fromStatus = OfficeDocumentStatus.APPROVED.name, toStatus = OfficeDocumentStatus.DISPATCHED.name,
        noteAr = "تم توقيع وإصدار الكتاب الرسمي وإرفاق قائمة الكادر.",
        actorProfileId = adminStaff.id, actorRole = adminStaff.roleName, createdAtEpochMs = now - 120_000,
      ),
    )

    val seedMeta = LocalSeedMetadataEntity(
      seedKey = SEED_KEY_P26_V1,
      schoolId = schoolId,
      seedRevision = 1,
      seededAtEpochMs = now,
    )
    val audit = LocalAuditLogEntity(
      id = "audit_seed_p26_v1",
      schoolId = schoolId,
      actorProfileId = principal.id,
      actorRole = principal.roleName,
      module = "P26_FOUNDATION",
      action = "SEED_DIGITAL_OFFICE",
      allowed = true,
      summaryAr = "تمت تهيئة البيانات التجريبية لمكتب المدرسة الرقمي: 4 معاملات رسمية، مرفقان وصفيان، و3 قيود دورة عمل.",
      createdAtEpochMs = now,
    )

    seedDao.seedP26IfAbsent(seedMeta, docs, attachments, logs, audit)
  }

  companion object {
    const val SEED_KEY_P26_V1 = "iraqi_demo_p26_digital_office_seed_v1"
  }
}
