package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.repository.DigitalOfficeRepository
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.LocalAuditEntry
import com.iraqischool.platform.local.model.OfficeDocumentStatus
import com.iraqischool.platform.local.model.OfficeDocumentType
import com.iraqischool.platform.local.model.OfficeWorkflowAction
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.model.VoucherStatus
import com.iraqischool.platform.local.model.VoucherType
import com.iraqischool.platform.local.ui.audit.AuditAccessPolicy
import com.iraqischool.platform.local.ui.audit.AuditDisplayMapper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PromotionalPhaseCCompletenessTest {

  private var db: LocalSchoolDatabase? = null

  private fun newInMemoryDb(): LocalSchoolDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
  }

  private suspend fun seedSchool(schoolType: SchoolType): Pair<LocalSchoolDatabase, String> {
    val localDb = newInMemoryDb()
    val schoolId = IraqiDemoSchoolSeeder(localDb.localSchoolDao(), { FIXED_NOW_MS })
      .ensureSeeded(schoolType = schoolType, lockSchoolType = true).schoolId
    assertTrue(P22AcademicDemoSeeder(localDb.p22SeedDao(), { FIXED_NOW_MS }).ensureSeeded(schoolId))
    assertTrue(P32TeacherLinksDemoSeeder(localDb, { FIXED_NOW_MS }).ensureSeeded(schoolId).completed)
    assertTrue(P25DemoSeeder(localDb.p25SeedDao(), { FIXED_NOW_MS }).ensureSeeded(schoolId, schoolType))
    assertTrue(P26DemoSeeder(localDb.p26SeedDao(), { FIXED_NOW_MS }).ensureSeeded(schoolId))
    return localDb to schoolId
  }

  @After
  fun tearDown() {
    db?.close()
    db = null
  }

  @Test
  fun `PRIVATE finance covers WAIVED CANCELLED REVERSED REVERSAL diversity and exact balances`() = runBlocking {
    val (localDb, schoolId) = seedSchool(SchoolType.PRIVATE)
    val finRepo = FinancialRepository(
      localDb.localSchoolDao(),
      localDb.studentDao(),
      localDb.financeDao(),
      localDb.schoolStructureDao(),
    )

    val snap = (finRepo.observeFinancialSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertEquals(7, snap.invoices.size)
    assertEquals(8, snap.vouchers.size)

    // WAIVED invoice invariants (Phase 3B.1 preserved + no misleading cancelReasonAr)
    val waived = snap.invoices.first { it.id == "inv_demo_04" }
    assertEquals(InvoiceStatus.WAIVED, waived.status)
    assertEquals(600_000L, waived.grossAmountIqd)
    assertEquals(600_000L, waived.discountIqd)
    assertEquals(0L, waived.netAmountIqd)
    assertEquals(0L, waived.paidIqd)
    assertEquals(0L, waived.remainingIqd)
    assertNull("WAIVED invoice must not reuse cancelReasonAr (UI displays it as cancellation reason)", waived.cancelReasonAr)
    assertTrue(waived.title.contains("إعفاء"))

    // CANCELLED invoice invariants (excluded from totals, keeps history + reason)
    val cancelled = snap.invoices.first { it.id == "inv_demo_05" }
    assertEquals(InvoiceStatus.CANCELLED, cancelled.status)
    assertEquals(350_000L, cancelled.grossAmountIqd)
    assertEquals(0L, cancelled.remainingIqd)
    assertFalse(cancelled.cancelReasonAr.isNullOrBlank())

    // REVERSED + REVERSAL voucher pair matches FinancialRepository.reverseVoucher bi-directionally
    val original = snap.vouchers.first { it.id == "vch_demo_pay_03" }
    val reversal = snap.vouchers.first { it.id == "vch_demo_rev_01" }
    assertEquals(VoucherType.PAYMENT, original.voucherType)
    assertEquals(VoucherStatus.REVERSED, original.status)
    assertEquals(reversal.id, original.reversedByVoucherId)
    assertNull(original.reversesVoucherId)
    assertEquals(VoucherType.REVERSAL, reversal.voucherType)
    assertEquals(VoucherStatus.POSTED, reversal.status)
    assertEquals(original.id, reversal.reversesVoucherId)
    assertNull(reversal.reversedByVoucherId)
    assertEquals(original.amountIqd, reversal.amountIqd)
    assertEquals(original.categoryId, reversal.categoryId)
    assertEquals(original.reversalReasonAr, reversal.reversalReasonAr)
    assertTrue(reversal.referenceNote.contains(original.voucherNumber))

    // Exact report totals (CANCELLED & REVERSED/REVERSAL properly excluded)
    assertEquals(2_350_000L, snap.report.totalRevenueIqd)
    assertEquals(450_000L, snap.report.totalExpensesIqd)
    assertEquals(1_900_000L, snap.report.netBalanceIqd)
    assertEquals(3_550_000L, snap.report.totalInvoicedNetIqd)
    assertEquals(2_100_000L, snap.report.totalCollectedOnInvoicesIqd)
    assertEquals(1_450_000L, snap.report.totalOutstandingIqd)
    assertEquals(6, snap.report.activeVouchersCount)
    assertEquals(1, snap.report.reversedVouchersCount)

    // Hierarchical overview matches FinancialRepository report 1:1
    val hier = (finRepo.observeHierarchicalFinancialOverview(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertEquals(snap.report.totalInvoicedNetIqd, hier.schoolMoney.netDueIqd)
    assertEquals(snap.report.totalCollectedOnInvoicesIqd, hier.schoolMoney.paidIqd)
    assertEquals(snap.report.totalOutstandingIqd, hier.schoolMoney.remainingIqd)
    assertEquals(4_300_000L, hier.schoolMoney.grossIqd)
    assertEquals(750_000L, hier.schoolMoney.discountIqd)
    assertEquals(2, hier.schoolMoney.statusBreakdown.paidCount)
    assertEquals(1, hier.schoolMoney.statusBreakdown.partialCount)
    assertEquals(2, hier.schoolMoney.statusBreakdown.unpaidCount)
    assertEquals(1, hier.schoolMoney.statusBreakdown.waivedCount)
    assertEquals(1, hier.schoolMoney.statusBreakdown.cancelledCount)

    // Multi-grade, multi-section, multi-stage diversity across invoices
    val studentsById = localDb.studentDao().observeStudents(schoolId).first().associateBy { it.id }
    val invoicedStudents = snap.invoices.map { studentsById.getValue(it.studentId) }
    assertEquals(7, invoicedStudents.map { it.id }.toSet().size)
    assertEquals(6, invoicedStudents.map { it.gradeLevelId }.toSet().size)
    assertEquals(6, invoicedStudents.map { it.sectionId }.toSet().size)
    assertTrue(invoicedStudents.any { it.gradeLevelId == "grade_demo_s4" })
    assertTrue(invoicedStudents.any { it.gradeLevelId == "grade_demo_i1" })
    assertTrue(invoicedStudents.any { it.gradeLevelId == "grade_demo_p1" })
  }

  @Test
  fun `GOVERNMENT school keeps zero tuition invoices and preserves general cashflow with reversal pair`() = runBlocking {
    val (localDb, schoolId) = seedSchool(SchoolType.GOVERNMENT)
    val finRepo = FinancialRepository(localDb.localSchoolDao(), localDb.studentDao(), localDb.financeDao())
    val snap = (finRepo.observeFinancialSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data

    assertEquals(3, snap.categories.size)
    assertTrue(snap.categories.none { it.categoryType == FinanceCategoryType.TUITION_FEE })
    assertTrue(snap.invoices.isEmpty())
    assertEquals(5, snap.vouchers.size)
    assertTrue(snap.vouchers.all { it.invoiceId == null && it.studentId == null })
    assertEquals(250_000L, snap.report.totalRevenueIqd)
    assertEquals(450_000L, snap.report.totalExpensesIqd)
    assertEquals(-200_000L, snap.report.netBalanceIqd)
    assertEquals(3, snap.report.activeVouchersCount)
    assertEquals(1, snap.report.reversedVouchersCount)
    assertNull(snap.report.tuitionSummary)
  }

  @Test
  fun `DigitalOffice covers all types DRAFT ARCHIVED confidential workflow logs and RBAC filtering`() = runBlocking {
    val (localDb, schoolId) = seedSchool(SchoolType.PRIVATE)
    val officeRepo = DigitalOfficeRepository(localDb.localSchoolDao(), localDb.digitalOfficeDao())

    // PRINCIPAL & VICE_PRINCIPAL see all 6 documents, 3 attachments, 13 workflow logs
    val pSnap = (officeRepo.observeOfficeSnapshot(schoolId, SchoolRole.PRINCIPAL).first() as LocalRepositoryResult.Success).data
    val vpSnap = (officeRepo.observeOfficeSnapshot(schoolId, SchoolRole.VICE_PRINCIPAL).first() as LocalRepositoryResult.Success).data
    assertEquals(6, pSnap.documents.size)
    assertEquals(6, vpSnap.documents.size)
    assertEquals(3, pSnap.attachments.size)
    assertEquals(13, pSnap.workflowLogs.size)

    // All 5 document types represented
    assertEquals(OfficeDocumentType.entries.toSet(), pSnap.documents.map { it.documentType }.toSet())

    // DRAFT MEMO & ARCHIVED OUTGOING match repository invariants
    val memoDraft = pSnap.documents.first { it.id == "doc_demo_mem_01" }
    assertEquals(OfficeDocumentType.MEMO, memoDraft.documentType)
    assertEquals(OfficeDocumentStatus.DRAFT, memoDraft.status)
    assertFalse(memoDraft.isArchived)
    assertTrue(pSnap.workflowLogs.any { it.documentId == memoDraft.id && it.actionType == OfficeWorkflowAction.CREATED })

    val archivedDoc = pSnap.documents.first { it.id == "doc_demo_out_02" }
    assertEquals(OfficeDocumentType.OUTGOING, archivedDoc.documentType)
    assertEquals(OfficeDocumentStatus.ARCHIVED, archivedDoc.status)
    assertTrue(archivedDoc.isArchived)
    assertEquals(1, archivedDoc.attachmentsCount)
    val archivedTrail = pSnap.workflowLogs
      .filter { it.documentId == archivedDoc.id }
      .sortedBy { it.createdAtEpochMs }
      .map { it.actionType }
    assertEquals(
      listOf(
        OfficeWorkflowAction.CREATED,
        OfficeWorkflowAction.APPROVED,
        OfficeWorkflowAction.DISPATCHED,
        OfficeWorkflowAction.CLOSED,
        OfficeWorkflowAction.ARCHIVED,
      ),
      archivedTrail,
    )

    // Confidential DECISION has workflow logs matching approval status & timestamps
    val confDoc = pSnap.documents.first { it.id == "doc_demo_dec_01" }
    assertTrue(confDoc.isConfidential)
    val confLogs = pSnap.workflowLogs.filter { it.documentId == confDoc.id }
    assertEquals(2, confLogs.size)
    assertTrue(confLogs.any { it.actionType == OfficeWorkflowAction.CREATED })
    assertTrue(confLogs.any { it.actionType == OfficeWorkflowAction.APPROVED && it.toStatus == OfficeDocumentStatus.APPROVED })

    // Descriptive attachment storageRefNote matches parent document YYYY/MM
    val docsById = pSnap.documents.associateBy { it.id }
    pSnap.attachments.forEach { att ->
      val parentYm = docsById.getValue(att.documentId).documentDateIso.take(7).replace('-', '/')
      assertTrue("${att.id} storageRefNote should reference $parentYm", att.storageRefNote.contains(parentYm))
    }

    // RBAC: ADMIN_STAFF sees 5 docs (no confidential), 11 workflow logs (no confidential logs)
    val staffSnap = (officeRepo.observeOfficeSnapshot(schoolId, SchoolRole.ADMIN_STAFF).first() as LocalRepositoryResult.Success).data
    assertEquals(5, staffSnap.documents.size)
    assertTrue(staffSnap.documents.none { it.isConfidential })
    assertEquals(11, staffSnap.workflowLogs.size)
    assertTrue(staffSnap.workflowLogs.none { it.documentId == "doc_demo_dec_01" })

    // TEACHER denied
    assertTrue(officeRepo.observeOfficeSnapshot(schoolId, SchoolRole.TEACHER).first() is LocalRepositoryResult.Denied)
  }

  @Test
  fun `synthetic audit examples are clearly labeled separated and idempotent`() = runBlocking {
    val (localDb, schoolId) = seedSchool(SchoolType.PRIVATE)
    val schoolDao = localDb.localSchoolDao()

    // Re-running seeders is strictly idempotent (zero duplicate audit/doc/invoice/voucher rows)
    assertFalse(P25DemoSeeder(localDb.p25SeedDao(), { FIXED_NOW_MS + 10_000 }).ensureSeeded(schoolId, SchoolType.PRIVATE))
    assertFalse(P26DemoSeeder(localDb.p26SeedDao(), { FIXED_NOW_MS + 10_000 }).ensureSeeded(schoolId))

    val rawLogs = schoolDao.observeRecentAuditLogs(schoolId, 100).first()
    val synthLogs = rawLogs.filter { it.id.startsWith("audit_demo_synth_") }
    assertEquals(2, synthLogs.size)

    val finSynth = synthLogs.first { it.id == P25DemoSeeder.SYNTHETIC_REVERSAL_AUDIT_ID }
    assertTrue(finSynth.allowed)
    assertTrue(finSynth.summaryAr.startsWith("[مثال تجريبي مصطنع]"))

    val confDeniedSynth = synthLogs.first { it.id == P26DemoSeeder.SYNTHETIC_CONF_DENIED_AUDIT_ID }
    assertFalse(confDeniedSynth.allowed)
    assertTrue(confDeniedSynth.summaryAr.startsWith("[مثال تجريبي مصطنع]"))
    assertTrue(confDeniedSynth.summaryAr.contains("ليست محاولة حقيقية"))

    // AuditDisplayMapper translates synthetic logs cleanly without exposing raw action codes
    val display = AuditDisplayMapper.toDisplayModels(
      entries = synthLogs.map {
        LocalAuditEntry(
          id = it.id,
          schoolId = it.schoolId,
          actorProfileId = it.actorProfileId,
          actorRole = SchoolRole.valueOf(it.actorRole),
          module = it.module,
          action = it.action,
          allowed = it.allowed,
          summaryAr = it.summaryAr,
          createdAtEpochMs = it.createdAtEpochMs,
        )
      },
      profiles = emptyList(),
      nowEpochMs = FIXED_NOW_MS,
    )
    assertTrue(display.any { it.actionLabelAr == "عكس سند مالي" && it.summaryDisplayAr.startsWith("[مثال تجريبي مصطنع]") })
    assertTrue(display.any { it.actionLabelAr == "منع وصول لوثيقة سرية" && it.outcomeLabelAr == "مرفوض" })

    // Audit RBAC unchanged
    assertTrue(AuditAccessPolicy.canViewSchoolAuditLog(SchoolRole.PRINCIPAL))
    assertTrue(AuditAccessPolicy.canViewSchoolAuditLog(SchoolRole.VICE_PRINCIPAL))
    assertTrue(AuditAccessPolicy.canViewSchoolAuditLog(SchoolRole.TECH_ADMIN))
    assertFalse(AuditAccessPolicy.canViewSchoolAuditLog(SchoolRole.ACCOUNTANT))
    assertFalse(AuditAccessPolicy.canViewSchoolAuditLog(SchoolRole.ADMIN_STAFF))
    assertFalse(AuditAccessPolicy.canViewSchoolAuditLog(SchoolRole.TEACHER))

    // Seed revisions bumped cleanly without changing seed keys
    assertEquals(4, schoolDao.getSeedMetadata(P25DemoSeeder.SEED_KEY_P25_V1)?.seedRevision)
    assertEquals(3, schoolDao.getSeedMetadata(P26DemoSeeder.SEED_KEY_P26_V1)?.seedRevision)
  }

  companion object {
    // 2027-01-02T12:00:00Z
    private const val FIXED_NOW_MS = 1798891200000L
  }
}
