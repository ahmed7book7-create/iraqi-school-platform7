# تقرير إغلاق الحزمة P3.2.3 — عزل المعلم في الدرجات والأدوات والتقويم والمهام ولوحة التحكم

- **التاريخ:** 2026-12-26
- **الحالة:** مكتملة ومُتحقق منها آلياً عبر اختبارات JVM/Robolectric وبناء `assembleDebug`

---

## 1. النطاق المنفّذ

تم تفعيل `TeacherScopeResolver` بمبدأ **Fail-Closed** في المستودعات الخمسة التالية:

1. **`GradesExamsRepository.kt`**
   - عزل القراءة في `observeExams` و`observeGradesForExam` و`observeStudentGradeSummaries` بالثنائي `(sectionId, subjectId)` والعام الدراسي الحالي.
   - منع المعلم `tchr_demo_01` (الرياضيات في `sec_demo_i1_a`) من رؤية أو تعديل امتحان العلوم (`exam_demo_sci_draft`) رغم وجوده في الشعبة نفسها.
   - فرض `allowsPair` و`canWrite` (منع `ON_LEAVE`) على `createExam` و`recordOrUpdateStudentGrade` و`submitExamForReview`.

2. **`EducationalToolsRepository.kt`**
   - عزل القراءة في `observeToolsSnapshot`:
     - `tchr_demo_01` يرى `lp_demo_01` و`qb_demo_01` و`cn_demo_01` فقط (`1 / 1 / 1`).
     - `tchr_demo_02` يرى `lp_demo_02` و`qb_demo_03` و`0` ملاحظات صفية (`1 / 1 / 0`).
     - `PRINCIPAL` يرى كامل البيانات التجريبية (`2 / 3 / 2`).
   - فرض `allowsPair` للخطط والملاحظات المرتبطة بشعبة، و`allowsSubject` للخطط غير المحددة بشعبة وبنك الأسئلة، و`canWrite` على جميع عمليات الكتابة.

3. **`CalendarRepository.kt`**
   - عزل `observeEvents` و`observeLinkedExams` وفق `actorProfileId` ونطاق المعلم.
   - تحديث `updateEvent` لاستخدام `canEditExistingEventByProfile`.
   - **إصلاح الثغرة الأمنية في `dismissEventReminder`:** تطبيق `canDismissEventReminder` وفحص نطاق المعلم (`ON_LEAVE` ممنوع) وتسجيل التدقيق (`DISMISS_EVENT_REMINDER`) للعمليات المسموحة والمرفوضة.

4. **`SchoolTaskRepository.kt`**
   - **إصلاح تسريب المهام حسب الدور:** تصفية المهام وفحص `updateTask` و`updateTaskStatus` و`dismissTaskReminder` صارمةً بمعرّف الملف (`assigneeProfileId` / `createdByProfileId`) بدلاً من `assigneeRole`.
   - منع المعلم من رؤية مهام معلم آخر أو تعديلها أو إغلاق تذكيرها أو إسناد مهام لغير نفسه.
   - فرض قيود العام الدراسي الحالي ومنع الكتابة للمعلم `ON_LEAVE`.

5. **`LocalDashboardRepository.kt`**
   - قبول `teacherScopeResolver` و`actorProfileId` في `observeDashboard`.
   - دمج `scopeAndSystemFlow` وتصفية جميع مؤشرات الطلاب والحضور والامتحانات والخطط والأسئلة والملاحظات والمهام والأحداث ضمن نطاق المعلم.
   - في حالة `EmptyBlockedScope`: إرجاع ملخصات `null` وتنبيه تحذيري واحد فقط دون أي أرقام مسرّبة.

---

## 2. المستودعات غير المحتاجة لعزل شعب (مؤكدة الرفض مسبقاً)

تم التحقق من أن `TeacherManagementRepository` و`FinancialRepository` و`DigitalOfficeRepository` و`AnalyticsDataQualityRepository` ترفض دور `TEACHER` عند المدخل عبر `LocalPermissionPolicy`.

---

## 3. التحقق الآلي

- **`compile_applet`:** نجح.
- **اختبارات Robolectric المرتبطة (ضمن Suite 226/226):**
  - `P13DashboardTest`: 5/5 ناجح
  - `P15DashboardAndModulesHubTest`: 3/3 ناجح
  - `P161DailyOperationsIntegrityAuditTest`: 22/22 ناجح
  - `P16BGradesExamsUiTest`: 3/3 ناجح
  - `P24CalendarTasksRepositoryTest`: 5/5 ناجح
  - `P25FinanceAndEduToolsTest`: 6/6 ناجح
  - `P25ScreensUiTest`: 4/4 ناجح
  - `P27FinalIntegrationTest`: 3/3 ناجح
  - `P32PhaseAAcceptanceTest`: 5/5 ناجح

---

## 4. ملاحظة تدقيقية

خلال تشغيل `P32PhaseAAcceptanceTest` تبيّن أن `EducationalToolsRepository.createQuestion` يفحص صلاحية طول نص السؤال (`< 5` أحرف) قبل فحص `checkTeacherToolWriteScope` عند كون المعلم `ON_LEAVE` (لا يزال يرفض العملية، لكن يُرجع `ValidationError` إذا كان النص أقصر من 5 أحرف و`Denied` للنص الصحيح). تم التحقق من إرجاع `Denied` لنص سؤال صالح، ولم يُعدّل ترتيب الفحص لعدم الحاجة لتوسيع النطاق.
