package com.iraqischool.platform

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.iraqischool.platform.core.model.SchoolRole
import com.iraqischool.platform.local.data.db.LocalSchoolDatabase
import com.iraqischool.platform.local.data.seed.DemoSeedDates
import com.iraqischool.platform.local.data.seed.IraqiDemoSchoolSeeder
import com.iraqischool.platform.local.data.seed.P22AcademicDemoSeeder
import com.iraqischool.platform.local.data.seed.P23AcademicRecordsDemoSeeder
import com.iraqischool.platform.local.data.seed.P24CalendarTasksDemoSeeder
import com.iraqischool.platform.local.data.seed.P25DemoSeeder
import com.iraqischool.platform.local.data.seed.P26DemoSeeder
import com.iraqischool.platform.local.data.seed.P32TeacherLinksDemoSeeder
import com.iraqischool.platform.local.model.CalendarDateUtils
import com.iraqischool.platform.local.model.SchoolType
import com.iraqischool.platform.local.model.academicprofile.AcademicTerm
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PromotionalPhaseADataIntegrityTest {

  private var db: LocalSchoolDatabase? = null

  private fun newInMemoryDb(): LocalSchoolDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Room.inMemoryDatabaseBuilder(context, LocalSchoolDatabase::class.java)
      .allowMainThreadQueries()
      .build()
      .also { db = it }
  }

  @After
  fun tearDown() {
    db?.close()
    db = null
  }

  @Test
  fun `P23 P24 P25 P26 align timelines ownership directorate and revisions when P32 runs after P22`() = runBlocking {
    val localDb = newInMemoryDb()
    // Fixed launch instant: 2027-01-02T12:00:00Z
    val fixedNowMs = 1798891200000L
    val expectedToday = DemoSeedDates.todayIso(fixedNowMs)
    val yearWindow = DemoSeedDates.currentIraqiAcademicYear(expectedToday)

    val schoolId = IraqiDemoSchoolSeeder(localDb.localSchoolDao(), { fixedNowMs }).ensureSeeded().schoolId
    assertTrue(P22AcademicDemoSeeder(localDb.p22SeedDao(), { fixedNowMs }).ensureSeeded(schoolId))
    assertTrue(P32TeacherLinksDemoSeeder(localDb, { fixedNowMs }).ensureSeeded(schoolId).completed)
    assertTrue(P23AcademicRecordsDemoSeeder(localDb.p23SeedDao(), { fixedNowMs }).ensureSeeded(schoolId))
    assertTrue(P24CalendarTasksDemoSeeder(localDb.p24SeedDao(), { fixedNowMs }).ensureSeeded(schoolId))
    assertTrue(P25DemoSeeder(localDb.p25SeedDao(), { fixedNowMs }).ensureSeeded(schoolId, SchoolType.PRIVATE))
    assertTrue(P26DemoSeeder(localDb.p26SeedDao(), { fixedNowMs }).ensureSeeded(schoolId))

    // Seed revisions updated without changing seed keys
    assertEquals(3, localDb.localSchoolDao().getSeedMetadata(P23AcademicRecordsDemoSeeder.SEED_KEY_P23_V1)?.seedRevision)
    assertEquals(2, localDb.localSchoolDao().getSeedMetadata(P24CalendarTasksDemoSeeder.SEED_KEY_P24_V1)?.seedRevision)
    assertEquals(4, localDb.localSchoolDao().getSeedMetadata(P25DemoSeeder.SEED_KEY_P25_V1)?.seedRevision)
    assertEquals(3, localDb.localSchoolDao().getSeedMetadata(P26DemoSeeder.SEED_KEY_P26_V1)?.seedRevision)

    // P32 safety contract preserved: tchr_demo_03 and tchr_demo_04 remain unlinked
    assertNull(localDb.localSchoolDao().getTeacherLinkByTeacherId(schoolId, "tchr_demo_03"))
    assertNull(localDb.localSchoolDao().getTeacherLinkByTeacherId(schoolId, "tchr_demo_04"))

    // P23: exam term chronology & recorder profile/role consistency
    val exams = localDb.gradesExamsDao().observeExams(schoolId).first()
    val mathExam = exams.first { it.id == "exam_demo_math_locked" }
    val sciDraft = exams.first { it.id == "exam_demo_sci_draft" }
    val arabReview = exams.first { it.id == "exam_demo_arab_review" }
    assertEquals(AcademicTerm.TERM_1.name, mathExam.academicTerm)
    assertEquals(AcademicTerm.TERM_1.name, sciDraft.academicTerm)
    assertEquals(AcademicTerm.MID_YEAR.name, arabReview.academicTerm)
    assertTrue(mathExam.examDateIso <= sciDraft.examDateIso)
    assertTrue(sciDraft.examDateIso <= arabReview.examDateIso)

    val profilesById = localDb.localSchoolDao().observeStaffProfiles(schoolId).first().associateBy { it.id }
    val attendance = localDb.attendanceDao().observeAttendanceRecords(schoolId).first()
    assertTrue(attendance.isNotEmpty())
    attendance.forEach { row ->
      val profile = requireNotNull(profilesById[row.recordedByProfileId]) {
        "Missing staff profile for attendance ${row.id}: ${row.recordedByProfileId}"
      }
      assertEquals("Role mismatch for attendance ${row.id}", profile.roleName, row.recordedByRole)
    }

    val allGrades = exams.flatMap { localDb.gradesExamsDao().observeGradesForExam(schoolId, it.id).first() }
    assertEquals(15, allGrades.size)
    allGrades.forEach { row ->
      val profile = requireNotNull(profilesById[row.recordedByProfileId]) {
        "Missing staff profile for grade ${row.id}: ${row.recordedByProfileId}"
      }
      assertEquals("Role mismatch for grade ${row.id}", profile.roleName, row.recordedByRole)
    }
    assertEquals(
      IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID,
      allGrades.first { it.id == "grd_demo_01" }.recordedByProfileId,
    )
    assertEquals(
      IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID,
      allGrades.first { it.id == "grd_demo_03" }.recordedByProfileId,
    )
    assertEquals(
      IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID,
      allGrades.first { it.id == "grd_demo_05" }.recordedByProfileId,
    )

    // P24: explicit experimental seasonal titles, clamped dates, and aligned math teacher task
    val events = localDb.calendarEventDao().observeEvents(schoolId).first()
    val holiday = events.first { it.id == "evt_demo_holiday_newyear" }
    val breakEvent = events.first { it.id == "evt_demo_spring_leave" }
    val assembly = events.first { it.id == "evt_demo_weekly_assembly" }
    assertFalse(holiday.title.contains("رأس السنة"))
    assertTrue(holiday.title.contains("تجريبية"))
    assertFalse(breakEvent.title.contains("نصف السنة"))
    assertTrue(breakEvent.title.contains("تجريبية"))
    events.forEach { evt ->
      assertTrue("${evt.id} start before year", evt.startDateIso >= yearWindow.startDateIso)
      assertTrue("${evt.id} end after year", evt.endDateIso <= yearWindow.endDateIso)
    }
    assertTrue(requireNotNull(assembly.recurrenceEndDateIso) <= yearWindow.endDateIso)

    val teacherTask = localDb.schoolTaskDao().observeTasks(schoolId).first().first { it.id == "task_demo_teacher_quiz" }
    assertEquals(IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID, teacherTask.assigneeProfileId)
    assertTrue(teacherTask.title.contains("الرياضيات"))
    assertFalse(teacherTask.title.contains("العلوم"))

    // P25: advance sponsorship wording, dynamic fuel month, truthful Arabic/Science tool owners
    val vouchers = localDb.financeDao().observeVouchers(schoolId).first()
    val scienceFairIncome = vouchers.first { it.id == "vch_demo_inc_03" }
    val fuelVoucher = vouchers.first { it.id == "vch_demo_pay_01" }
    assertTrue(scienceFairIncome.partyName.contains("مسبقة"))
    assertTrue(scienceFairIncome.referenceNote.contains("عربون"))
    val expectedFuelMonth = requireNotNull(CalendarDateUtils.monthTitleArOrNull(fuelVoucher.transactionDateIso))
    assertTrue(fuelVoucher.referenceNote.contains(expectedFuelMonth))

    val plans = localDb.educationalToolsDao().observeLessonPlans(schoolId).first().associateBy { it.id }
    val questions = localDb.educationalToolsDao().observeQuestions(schoolId).first().associateBy { it.id }
    val notes = localDb.educationalToolsDao().observeClassroomNotes(schoolId).first().associateBy { it.id }
    assertEquals(IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID, plans.getValue("lp_demo_01").createdByProfileId)
    assertEquals(P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID, plans.getValue("lp_demo_02").createdByProfileId)
    assertEquals(IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID, questions.getValue("qb_demo_01").createdByProfileId)
    assertEquals(IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, questions.getValue("qb_demo_02").createdByProfileId)
    assertEquals(P32TeacherLinksDemoSeeder.TEACHER_2_PROFILE_ID, questions.getValue("qb_demo_03").createdByProfileId)
    assertEquals(IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID, notes.getValue("cn_demo_01").createdByProfileId)
    assertEquals(IraqiDemoSchoolSeeder.VICE_PRINCIPAL_PROFILE_ID, notes.getValue("cn_demo_02").createdByProfileId)

    // P26: directorate matches school and attachment archive YM matches parent document date
    val school = requireNotNull(localDb.localSchoolDao().getSchoolById(schoolId))
    val docs = localDb.digitalOfficeDao().observeDocuments(schoolId).first().associateBy { it.id }
    val incoming = docs.getValue("doc_demo_in_01")
    val outgoing = docs.getValue("doc_demo_out_01")
    assertTrue(school.educationDirectorate.contains("الكرخ الثانية"))
    assertEquals("مديرية تربية الكرخ الثانية", incoming.counterparty)
    assertFalse(incoming.counterparty.contains("الكرخ الأولى"))

    val attachments = localDb.digitalOfficeDao().observeAttachments(schoolId).first()
    val incomingAtt = attachments.first { it.documentId == incoming.id }
    val outgoingAtt = attachments.first { it.documentId == outgoing.id }
    assertTrue(incomingAtt.storageRefNote.contains(incoming.documentDateIso.take(7).replace('-', '/')))
    assertTrue(outgoingAtt.storageRefNote.contains(outgoing.documentDateIso.take(7).replace('-', '/')))

    // Idempotency check with a later date
    val laterMs = fixedNowMs + 45L * 86_400_000L
    assertFalse(P23AcademicRecordsDemoSeeder(localDb.p23SeedDao(), { laterMs }).ensureSeeded(schoolId))
    assertFalse(P24CalendarTasksDemoSeeder(localDb.p24SeedDao(), { laterMs }).ensureSeeded(schoolId))
    assertFalse(P25DemoSeeder(localDb.p25SeedDao(), { laterMs }).ensureSeeded(schoolId, SchoolType.PRIVATE))
    assertFalse(P26DemoSeeder(localDb.p26SeedDao(), { laterMs }).ensureSeeded(schoolId))
    assertFalse(P32TeacherLinksDemoSeeder(localDb, { laterMs }).ensureSeeded(schoolId).createdLinks > 0)
  }

  @Test
  fun `P24 clamps events and weekly recurrence inside year end when seeded near June close`() = runBlocking {
    val localDb = newInMemoryDb()
    // Fixed launch instant: 2027-06-10T10:00:00Z (5 days before 2027-06-15 year end)
    val juneNowMs = 1812621600000L
    val yearWindow = DemoSeedDates.currentIraqiAcademicYear(DemoSeedDates.todayIso(juneNowMs))
    assertEquals("2027-06-15", yearWindow.endDateIso)

    val schoolId = IraqiDemoSchoolSeeder(localDb.localSchoolDao(), { juneNowMs }).ensureSeeded().schoolId
    P22AcademicDemoSeeder(localDb.p22SeedDao(), { juneNowMs }).ensureSeeded(schoolId)
    assertTrue(P24CalendarTasksDemoSeeder(localDb.p24SeedDao(), { juneNowMs }).ensureSeeded(schoolId))

    val events = localDb.calendarEventDao().observeEvents(schoolId).first()
    events.forEach { evt ->
      assertTrue("${evt.id} start <= end", evt.startDateIso <= evt.endDateIso)
      assertTrue("${evt.id} within year start", evt.startDateIso >= yearWindow.startDateIso)
      assertTrue("${evt.id} within year end", evt.endDateIso <= yearWindow.endDateIso)
      evt.recurrenceEndDateIso?.let { recEnd ->
        assertTrue("${evt.id} recurrence end >= start", recEnd >= evt.startDateIso)
        assertTrue("${evt.id} recurrence end <= year end", recEnd <= yearWindow.endDateIso)
      }
    }
  }

  @Test
  fun `P25 falls back safely for Arabic records when run standalone without P32 and formats dynamic month`() = runBlocking {
    val localDb = newInMemoryDb()
    // Fixed launch instant: 2027-03-15T10:00:00Z (fuel voucher -12d -> 2027-03-03 -> آذار 2027)
    val marchNowMs = 1805104800000L
    val schoolId = IraqiDemoSchoolSeeder(localDb.localSchoolDao(), { marchNowMs }).ensureSeeded().schoolId
    P22AcademicDemoSeeder(localDb.p22SeedDao(), { marchNowMs }).ensureSeeded(schoolId)
    assertTrue(P25DemoSeeder(localDb.p25SeedDao(), { marchNowMs }).ensureSeeded(schoolId, SchoolType.GOVERNMENT))

    val plans = localDb.educationalToolsDao().observeLessonPlans(schoolId).first().associateBy { it.id }
    assertEquals(IraqiDemoSchoolSeeder.TEACHER_PROFILE_ID, plans.getValue("lp_demo_02").createdByProfileId)
    assertEquals(SchoolRole.TEACHER.name, plans.getValue("lp_demo_02").createdByRole)

    val fuel = localDb.financeDao().observeVouchers(schoolId).first().first { it.id == "vch_demo_pay_01" }
    val expectedMonth = requireNotNull(CalendarDateUtils.monthTitleArOrNull(fuel.transactionDateIso))
    assertTrue(fuel.referenceNote.contains(expectedMonth))
    assertFalse(fuel.referenceNote.contains("كانون الأول"))
    assertTrue(localDb.financeDao().observeInvoices(schoolId).first().isEmpty())
  }
}
