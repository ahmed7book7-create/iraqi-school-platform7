package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.db.LocalSchoolMigrations
import com.iraqischool.platform.local.data.repository.FinancialRepository
import com.iraqischool.platform.local.data.repository.LocalRepositoryResult
import com.iraqischool.platform.local.data.repository.LocalSchoolFoundationRepository
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.model.FinanceCategoryType
import com.iraqischool.platform.local.model.InvoiceStatus
import com.iraqischool.platform.local.model.PaymentMethod
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.model.VoucherType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SchoolTypeEnforcementTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private var activeDb: LocalSchoolDatabase? = null

  @After
  fun tearDown() {
    activeDb?.close()
    activeDb = null
  }

  private fun openDiskDb(name: String): LocalSchoolDatabase {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val dbFile = File(tempFolder.root, name)
    return Room.databaseBuilder(ctx, LocalSchoolDatabase::class.java, dbFile.absolutePath)
      .addMigrations(*LocalSchoolMigrations.ALL_MIGRATIONS)
      .addCallback(object : androidx.room.RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
          super.onCreate(db)
          LocalSchoolMigrations.ensureSchemaV8IntegrityObjects(db)
        }

        override fun onOpen(db: SupportSQLiteDatabase) {
          super.onOpen(db)
          db.execSQL("PRAGMA foreign_keys = ON")
        }
      })
      .allowMainThreadQueries()
      .build()
      .also { activeDb = it }
  }

  private suspend fun seedPrivateAndOptionalSwitchToGov(
    db: LocalSchoolDatabase,
    unlockForInitialConfig: Boolean = false,
  ): Triple<String, String, String> {
    val foundationSeeder = IraqiDemoSchoolSeeder(db.localSchoolDao())
    val seed = foundationSeeder.ensureSeeded()
    P22AcademicDemoSeeder(db.p22SeedDao()).ensureSeeded(seed.schoolId)
    P25DemoSeeder(db.p25SeedDao()).ensureSeeded(seed.schoolId)
    val yearId = db.localSchoolDao().getCurrentActiveAcademicYear(seed.schoolId)!!.id
    if (unlockForInitialConfig) {
      db.openHelper.writableDatabase.execSQL(
        "UPDATE local_schools SET schoolTypeLocked = 0 WHERE id = '${seed.schoolId}'",
      )
    }
    return Triple(seed.schoolId, yearId, seed.defaultPrincipalProfileId)
  }

  @Test
  fun `configureSchoolTypeInitial locks once for PRINCIPAL and rejects re-config and non-principals`() = runBlocking {
    val db = openDiskDb("m2_lock.db")
    val (schoolId, _, principalId) = seedPrivateAndOptionalSwitchToGov(db, unlockForInitialConfig = true)
    val repo = LocalSchoolFoundationRepository(db.localSchoolDao(), IraqiDemoSchoolSeeder(db.localSchoolDao()))

    // Non-principal denied
    val denied = repo.configureSchoolTypeInitial(schoolId, SchoolRole.ACCOUNTANT, "prof_acc", SchoolType.GOVERNMENT)
    assertTrue(denied is LocalRepositoryResult.Denied)
    assertFalse(db.localSchoolDao().getSchoolById(schoolId)!!.schoolTypeLocked)

    // Principal succeeds once
    val ok = repo.configureSchoolTypeInitial(schoolId, SchoolRole.PRINCIPAL, principalId, SchoolType.GOVERNMENT)
    assertTrue(ok is LocalRepositoryResult.Success)
    val afterLock = db.localSchoolDao().getSchoolById(schoolId)!!
    assertEquals("GOVERNMENT", afterLock.schoolType)
    assertTrue(afterLock.schoolTypeLocked)

    // Second attempt rejected even for PRINCIPAL
    val second = repo.configureSchoolTypeInitial(schoolId, SchoolRole.PRINCIPAL, principalId, SchoolType.PRIVATE)
    assertTrue(second is LocalRepositoryResult.ValidationError)
    assertEquals("GOVERNMENT", db.localSchoolDao().getSchoolById(schoolId)!!.schoolType)

    // Normal updateSchoolProfile leaves schoolType untouched
    val upd = repo.updateSchoolProfile(schoolId, SchoolRole.PRINCIPAL, principalId, "مدرسة حكومية محدثة", "الكرخ")
    assertTrue(upd is LocalRepositoryResult.Success)
    assertEquals("GOVERNMENT", db.localSchoolDao().getSchoolById(schoolId)!!.schoolType)
    assertTrue(db.localSchoolDao().getSchoolById(schoolId)!!.schoolTypeLocked)
  }

  @Test
  fun `GOVERNMENT blocks tuition categories, invoices, payments, and tuition receipt bypass while keeping general finance and legacy rules`() = runBlocking {
    val db = openDiskDb("m2_gov_enforce.db")
    val (schoolId, yearId, principalId) = seedPrivateAndOptionalSwitchToGov(db, unlockForInitialConfig = false)

    // Simulate future governed conversion PRIVATE -> GOVERNMENT while keeping legacy history intact
    db.openHelper.writableDatabase.execSQL(
      "UPDATE local_schools SET schoolType = 'GOVERNMENT', schoolTypeLocked = 1 WHERE id = '$schoolId'",
    )
    val finRepo = FinancialRepository(db.localSchoolDao(), db.studentDao(), db.financeDao())

    // Snapshot reflects GOVERNMENT and flags legacy tuition history; billingStudents empty
    val snapRes = finRepo.observeFinancialSnapshot(schoolId, SchoolRole.ACCOUNTANT).first()
    assertTrue(snapRes is LocalRepositoryResult.Success)
    val snap = (snapRes as LocalRepositoryResult.Success).data
    assertEquals(SchoolType.GOVERNMENT, snap.schoolType)
    assertFalse(snap.capabilities.studentInvoicesEnabled)
    assertTrue(snap.hasLegacyTuitionHistory)
    assertTrue(snap.billingStudents.isEmpty())
    assertEquals(7, snap.invoices.size) // Historical invoices preserved

    // 1. Block new TUITION_FEE category
    assertTrue(
      finRepo.createCategory(schoolId, SchoolRole.PRINCIPAL, principalId, "FEE-999", "قسط ممنوع", FinanceCategoryType.TUITION_FEE)
        is LocalRepositoryResult.Denied,
    )
    // 2. Block new invoice
    assertTrue(
      finRepo.createInvoice(schoolId, SchoolRole.PRINCIPAL, principalId, yearId, "std_demo_01", "fcat_tuition", "فاتورة ممنوعة", "2026-12-31", 500_000L, 0L)
        is LocalRepositoryResult.Denied,
    )
    // 3. Block payment on existing legacy unpaid invoice
    assertTrue(
      finRepo.recordInvoicePayment(schoolId, SchoolRole.ACCOUNTANT, "profile_demo_accountant", "inv_demo_03", 100_000L, PaymentMethod.CASH, "2026-12-29", "ولي أمر")
        is LocalRepositoryResult.Denied,
    )
    // 4. Block general RECEIPT voucher referencing legacy TUITION_FEE category
    assertTrue(
      finRepo.createGeneralVoucher(schoolId, SchoolRole.PRINCIPAL, principalId, yearId, VoucherType.RECEIPT, "fcat_tuition", "دافع", 50_000L, PaymentMethod.CASH, "2026-12-29")
        is LocalRepositoryResult.Denied,
    )

    // 5. General finance (INCOME, EXPENSE, general vouchers, reversals) STILL WORKS
    val incCat = finRepo.createCategory(schoolId, SchoolRole.ACCOUNTANT, "profile_demo_accountant", "INC-GOV-1", "منحة تشغيلية", FinanceCategoryType.INCOME)
    assertTrue(incCat is LocalRepositoryResult.Success)
    val expCat = finRepo.createCategory(schoolId, SchoolRole.ACCOUNTANT, "profile_demo_accountant", "EXP-GOV-1", "صيانة مدرسية", FinanceCategoryType.EXPENSE)
    assertTrue(expCat is LocalRepositoryResult.Success)
    val genRcv = finRepo.createGeneralVoucher(schoolId, SchoolRole.ACCOUNTANT, "profile_demo_accountant", yearId, VoucherType.RECEIPT, (incCat as LocalRepositoryResult.Success).data, "وزارة التربية", 1_000_000L, PaymentMethod.BANK_TRANSFER, "2026-12-29")
    assertTrue(genRcv is LocalRepositoryResult.Success)
    val genPay = finRepo.createGeneralVoucher(schoolId, SchoolRole.ACCOUNTANT, "profile_demo_accountant", yearId, VoucherType.PAYMENT, (expCat as LocalRepositoryResult.Success).data, "فني صيانة", 200_000L, PaymentMethod.CASH, "2026-12-29")
    assertTrue(genPay is LocalRepositoryResult.Success)

    // 6. Legacy invoice cancellation rules:
    // - ACCOUNTANT denied in GOVERNMENT
    assertTrue(
      finRepo.cancelInvoice(schoolId, SchoolRole.ACCOUNTANT, "profile_demo_accountant", "inv_demo_03", "إلغاء مرفوض للمحاسب")
        is LocalRepositoryResult.Denied,
    )
    // - PRINCIPAL blocked on PAID/PARTIALLY_PAID legacy invoice (inv_demo_02 has posted payment vch_demo_rcv_02)
    assertTrue(
      finRepo.cancelInvoice(schoolId, SchoolRole.PRINCIPAL, principalId, "inv_demo_02", "محاولة إلغاء فاتورة بها دفعات")
        is LocalRepositoryResult.ValidationError,
    )
    // - Historical voucher reversal ALLOWED (reversing vch_demo_rcv_02 frees inv_demo_02)
    val rev = finRepo.reverseVoucher(schoolId, SchoolRole.ACCOUNTANT, "profile_demo_accountant", "vch_demo_rcv_02", "تصحيح قيد تاريخي موثق")
    assertTrue(rev is LocalRepositoryResult.Success)
    // - Now PRINCIPAL can cancel unpaid legacy invoice inv_demo_02 & inv_demo_03 with reason
    val cancelUnpaid = finRepo.cancelInvoice(schoolId, SchoolRole.PRINCIPAL, principalId, "inv_demo_03", "إغلاق فاتورة تاريخية غير مدفوعة بعد التحول")
    assertTrue(cancelUnpaid is LocalRepositoryResult.Success)
    assertEquals(InvoiceStatus.CANCELLED.name, db.financeDao().getInvoiceById(schoolId, "inv_demo_03")!!.status)
    val cancelAfterRev = finRepo.cancelInvoice(schoolId, SchoolRole.PRINCIPAL, principalId, "inv_demo_02", "إغلاق بعد عكس الدفعة التاريخية")
    assertTrue(cancelAfterRev is LocalRepositoryResult.Success)
    assertEquals(InvoiceStatus.CANCELLED.name, db.financeDao().getInvoiceById(schoolId, "inv_demo_02")!!.status)
  }

  @Test
  fun `FinancialRepository fails closed on unknown persisted schoolType`() = runBlocking {
    val db = openDiskDb("m2_unknown.db")
    val (schoolId, yearId, principalId) = seedPrivateAndOptionalSwitchToGov(db)
    db.openHelper.writableDatabase.execSQL(
      "UPDATE local_schools SET schoolType = 'UNKNOWN_MODE' WHERE id = '$schoolId'",
    )
    val finRepo = FinancialRepository(db.localSchoolDao(), db.studentDao(), db.financeDao())
    assertTrue(finRepo.observeFinancialSnapshot(schoolId, SchoolRole.PRINCIPAL).first() is LocalRepositoryResult.Denied)
    assertTrue(
      finRepo.createCategory(schoolId, SchoolRole.PRINCIPAL, principalId, "EXP-U", "بند", FinanceCategoryType.EXPENSE)
        is LocalRepositoryResult.Denied,
    )
    assertTrue(
      finRepo.createGeneralVoucher(schoolId, SchoolRole.PRINCIPAL, principalId, yearId, VoucherType.PAYMENT, "fcat_utilities", "جهة", 10_000L, PaymentMethod.CASH, "2026-12-29")
        is LocalRepositoryResult.Denied,
    )
  }
}
