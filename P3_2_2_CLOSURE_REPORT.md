# تقرير إغلاق الحزمة P3.2.2 — عزل المعلم في المستودعات الأساسية

- **التاريخ:** 2026-12-26
- **الحالة:** مكتملة ومُتحقق منها آلياً عبر اختبارات JVM/Robolectric وبناء `assembleDebug`
- **نقطة الاستعادة قبل التعديل:** `/tmp/iraqi_school_phase_a_restore_20261226` (`project_snapshot.tar.gz` بحجم `1.3M` مع `files_sha256_manifest.txt` لـ `245` ملفاً؛ `.git` غير موجود في الحاوية)

---

## 1. النطاق المنفّذ

تم تفعيل العزل الصارم بالوضع الآمن عند الفشل (**Fail-Closed**) عبر `TeacherScopeResolver` في المستودعات الثلاثة التالية:

1. **`AttendanceRepository.kt`**
   - تمرير `teacherScopeResolver: TeacherScopeResolver? = null` و`actorProfileId: String? = null` في `observeAttendanceRecords`.
   - تصفية سجلات الحضور تفاعلياً وفق `academicYearId` و`assignedSectionIds` عند كون الدور `TEACHER`.
   - فرض فحص النطاق وحالة `ON_LEAVE` (قراءة فقط — منع الكتابة) في عمليات الإنشاء والتعديل.
   - رفض الوصول (`Denied`) عند غياب `actorProfileId` أو `teacherScopeResolver` أو عدم ربط الملف أو كونه من مدرسة أخرى أو مؤرشفاً أو `TRANSFERRED`.

2. **`StudentManagementRepository.kt`**
   - تمرير `teacherScopeResolver: TeacherScopeResolver? = null` و`actorProfileId: String? = null` في `observeStudents`.
   - تصفية الطلاب وفق شعب المعلم المسندة والعام الدراسي الحالي.
   - تفعيل فحص النطاق في `getStudentById` لإرجاع `Denied` عند طلب طالب خارج شعب المعلم.

3. **`SchoolAdminRepository.kt`**
   - ربط `teacherScopeResolver` الافتراضي و`actorProfileId: String? = null` في `observeSchoolAdminSnapshot`.
   - تصفية الأعوام الدراسية والصفوف والشعب والمواد والطلاب والإسنادات والعدادات (`CountsBundle`) بما يتوافق مع نطاق المعلم فقط.

---

## 2. الأدوات المساعدة الداعمة

- **`TeacherScopeResolver.kt`:** أضيفت دوال `allowsSection` و`allowsPair` و`allowsSubject` و`observeScope(...)` ومساعدات الإغلاق الآمن (`resolveOrFailClosed`، `observeOrFailClosed`، `toDenied`، `toReadOnlyDenied`، `toOutOfScopeDenied`).
- **`LocalAppContainer.kt`:** حقن مثيل مشترك من `teacherScopeResolver` في المستودعات الثلاثة.

---

## 3. التحقق الآلي

- **`compile_applet`:** نجح (`Build succeeded - the applet is compiled`).
- **اختبارات Robolectric المرتبطة (ضمن تشغيل Suite كاملة 226/226):**
  - `P16AAttendanceUiTest`: 4/4 ناجح
  - `P22RepositoriesAndRbacTest`: 6/6 ناجح
  - `P23RelationalAndRecordsTest`: 5/5 ناجح
  - `P23ScreensUiTest`: 2/2 ناجح
  - `P32PhaseAAcceptanceTest`: 5/5 ناجح (يثبت عزل `tchr_demo_01` و`tchr_demo_02`، وحالة `ON_LEAVE`، ورفض غياب `actorProfileId` أو `teacherScopeResolver` أو المدرسة المخالفة أو المؤرشف/المنقول).

---

## 4. قيود متبقية خارج هذه الحزمة

- لم تُغيّر بنية قاعدة البيانات (بقي `SCHEMA_VERSION = 7` و`26` جدولاً دون تعديل).
- لم يُنفذ الحضور الجماعي (`P3.3`) التزاماً بنطاق المرحلة A.
- لم يُجرَ اختبار على جهاز Android حقيقي أو Emulator لعدم توفرهما في الحاوية.
