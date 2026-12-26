# P3.1 — دراسة جدوى وتصميم معماري للحضور الجماعي (Bulk Attendance)

- **المشروع:** منصة المدرسة العراقية (`Iraqi School Platform` / `منصة المدرسة`)
- **نوع المهمة:** تدقيق معماري ووظيفي للقراءة فقط (`READ-ONLY`) + وثيقة تصميم (دون تعديل أي كود أو قاعدة بيانات أو صلاحيات أو إنشاء Commit/Tag)
- **تاريخ التدقيق:** 2026-12-25
- **النقاط المرجعية المثبتة (Verified Git Refs):**
  - `HEAD` (`main` — C1.4): `73909fc46c2c285a432ecfb75f9cf0d68e505f9f`
  - الوسم `A1-complete` (Commit): `3f939e487236438fa6bb016d641883936812492f` (كائن الوسم: `78921d41ed5df378fa096492974c8bdfe068e06f`)
  - الوسم `baseline-v0` (Commit): `f22f317ab7ba594c1d1a9511023a13b789a1ff74` (كائن الوسم: `d21bcfacfca275ee79f4743d7b57659c4b6d3545`)
  - **نسخة قاعدة البيانات الحالية:** `LocalSchoolDatabase.SCHEMA_VERSION = 6` (`iraqi_school_local.db`)

---

## الملخص التنفيذي

| البند | القرار / النتيجة |
| :--- | :--- |
| **الجدوى على Schema v6** | **ممكن بالكامل** دون أي Migration أو تعديل جداول أو أعمدة لعملية الحفظ الجماعي الأساسية. |
| **هل نحتاج تغييراً في قاعدة البيانات؟** | **لا** للنسخة الأساسية للحضور الجماعي (نضيف فقط دوال `@Query` و`@Transaction` داخل `AttendanceDao`). **نعم (Schema v7)** فقط إذا اشترط المالك عزل دور `TEACHER` على شعبه المسندة حصراً. |
| **هل المعاملة الذرية (`Atomic Transaction`) ممكنة؟** | **نعم** عبر `@Transaction` داخل `AttendanceDao` (مباشرة دون كسر حقن التبعيات `LocalAppContainer`)، وتدعم الإلغاء الكامل (`Rollback`) عند أي تعارض مفتاح فريد أو مفتاح أجنبي. |
| **حالات الحضور الفعلية في الكود** | **4 حالات** (وليست 3): `PRESENT` (حاضر)، `ABSENT` (غائب)، `LATE` (متأخر)، `EXCUSED` (إجازة). |
| **فجوة أمنية/معمارية مكتشفة** | **لا يوجد ربط بين `LocalStaffProfileEntity` و`LocalTeacherEntity`/`LocalTeacherAssignmentEntity`** في Schema v6؛ لذلك دور `TEACHER` يرى ويسجل ويعدل حضور **جميع الشعب** في المدرسة حالياً. |
| **الجهد المقدر للتنفيذ والاختبار** | **12–16 ساعة عمل** مقسمة على 3 حزم صغيرة (`P3.2a`، `P3.2b`، `P3.2c`)، إضافة إلى **4–6 ساعات منفصلة** إن تقرر تنفيذ ربط المعلم بالشعبة (Schema v7). |
| **التوصية الهندسية** | تنفيذ **الخيار A (Schema v6 + معاملة ذرية + سياسة تخطي السجلات الموجودة افتراضياً مع خيار تحديث صريح بعد المعاينة)**، مع أخذ قرار صريح من المالك بشأن فجوة عزل المعلم قبل الإطلاق التشغيلي الفعلي. |

---

## أولاً: مراجعة الوضع الحالي (Current State Audit)

### 1. شاشة الحضور ومكوناتها (`AttendanceScreen`, `AttendanceComponents`, `AttendanceDialogs`)

| الملف | الأسطر | الدور الحالي | ملاحظات مهمة للحضور الجماعي |
| :--- | :--- | :--- | :--- |
| `app/src/main/java/com/iraqischool/platform/local/ui/attendance/AttendanceScreen.kt` | 646 | الشاشة الرئيسية لقسم الحضور والغياب | تستخدم `PlatformTopBar`، `AttendanceSessionSummaryCard`، `UnifiedArabicDateField`، شرائح تصفية للتاريخ (`availableDates` بحد أقصى 6 تواريخ `take(6)` سطر 140–142) والشعبة والحالة، قسم «رصد سريع للطلاب غير المسجلين» (أسطر 378–403)، قائمة السجلات، زر `FAB` (`add_attendance_fab`)، و`ConfirmDeleteDialog`. **ملاحظة:** fallback التاريخ `"2026-12-21"` مثبت يدوياً في سطر 476. |
| `app/src/main/java/com/iraqischool/platform/local/ui/attendance/AttendanceComponents.kt` | 421 | المكونات البصرية الداخلية | يحتوي `AttendanceStatusVisual` و`attendanceStatusVisual(...)` (أسطر 49–90)، `AttendanceStatusBadge` (أسطر 93–125)، `AttendanceSessionSummaryCard` (أسطر 129–288 تقريباً مع `ProgressRing` و`TactileCard`)، و`UnrecordedStudentQuickRow` (أسطر 325–420) الذي يعرض 4 أزرار بحجم لمس `heightIn(min = AppComponentSizes.minTouchTarget)` (`48.dp`) ويحفظ **كل طالب على حدة فوراً**. |
| `app/src/main/java/com/iraqischool/platform/local/ui/attendance/AttendanceDialogs.kt` | 240 | حوارا الإنشاء والتعديل | `RecordAttendanceDialog` (أسطر 42–173) و`EditAttendanceDialog` (أسطر 177–238) مبنيان على `SafeAlertDialogFrame` و`SafeDialogSaveButton` و`SafeDialogCancelButton` و`SafeDialogErrorBanner` و`UnifiedArabicDateField`. **ملاحظة مهمة:** `RecordAttendanceDialog` سطر 59–61 يرشّح الطلاب بـ `students.filter { it.sectionId == selectedSectionId }` **دون** فحص `enrollmentStatus == ACTIVE`! كما يوجد fallback `"2026-12-21"` في سطر 51. |

### 2. إدارة الحالة (`AttendanceViewModel.kt` — 237 سطراً)
- المسار: `app/src/main/java/com/iraqischool/platform/local/ui/attendance/AttendanceViewModel.kt`.
- يراقب 3 تدفقات بالتوازي عبر `combine` + `flatMapLatest` (أسطر 85–98):
  - `attendanceRepo.observeAttendanceRecords(schoolId, session.activeRole)`
  - `schoolAdminRepo.observeSchoolAdminSnapshot(schoolId, session.activeRole)`
  - `studentRepo.observeStudents(schoolId, session.activeRole)`
- يرشّح الطلاب المؤرشفين فقط في السطر 101: `.filter { !it.isArchived }`، ويرشّح الشعب المؤرشفة في السطر 110: `.filter { !it.isArchived }`.
- `filteredRecords` و`stats` يُحسبان ديناميكياً في `AttendanceUiState` (أسطر 49–63) باستخدام `GradeCalculator.computeAttendanceStats(filteredRecords)`.
- يحمي جميع الطفرات عبر **`mutationGuard = AtomicBoolean(false)`** (سطر 76) داخل `launchSafeMutation` (أسطر 206–216)، مما يمنع تنفيذ عمليتي حفظ متزامنتين، **ولكن** في الرصد السريع المتتالي طالب بطالب، قد تُتجاهل النقرة الثانية أثناء `isSaving` (الأزرار تُعطّل مؤقتاً أثناء الحفظ).
- الدوال المتوفرة حالياً فردية فقط: `recordAttendance`, `updateRecord`, `deleteRecord`.

### 3. المستودع والعقد (`AttendanceRepository.kt` — 282 سطراً، `ModuleRepositoryContracts.kt`)
- المسار: `app/src/main/java/com/iraqischool/platform/local/data/repository/AttendanceRepository.kt`.
- ينفذ العقد الأدنى `AttendanceRepositoryContract` (`ModuleRepositoryContracts.kt:30-32`).
- التبعيات المحقونة (أسطر 27–35): `schoolDao`, `structureDao`, `studentDao`, `attendanceDao`, `authGuard`, `nowEpochMsProvider`, `idGenerator`. **ملاحظة:** لا يُحقن `LocalSchoolDatabase` فيه حالياً (`LocalAppContainer.kt:78-83`).
- فحوصات `recordAttendance` (أسطر 92–175):
  1. يفحص صلاحية `ModuleAction.CREATE` ويسجل الرفض في سجل التدقيق (`denyIfNotAllowed`, سطر 104).
  2. يتحقق من صيغة التاريخ عبر `LocalDateValidator.isValidIsoDate(cleanDate)` (سطر 106).
  3. يتحقق من وجود الشعبة في نفس المدرسة وعدم أرشفتها (أسطر 116–120).
  4. يتحقق من توافق `expectedAcademicYearId` و`expectedGradeLevelId` إن أُرسلا (أسطر 121–126).
  5. يتحقق من وجود الطالب في نفس المدرسة، عدم أرشفته، انتمائه للشعبة، وتوافق الصف والعام الدراسي (أسطر 128–138).
  6. **فجوة:** لا يتحقق من `student.enrollmentStatus` (منقول/منسحب/متخرج) — يمكن برمجياً تسجيل حضور لطالب `TRANSFERRED` أو `WITHDRAWN` أو `GRADUATED` ما دام `!isArchived`!
  7. يفحص التكرار عبر `attendanceDao.findByStudentAndDate(schoolId, student.id, cleanDate)` (أسطر 140–143)، بالإضافة لمسار `onConstraint` (أسطر 112–114) كحماية من سباق التزامن.
  8. يسجل قيداً واحداً في `local_audit_logs` عبر `safeAuditWrite` (خارج المعاملة نفسها، بشكل غير معرقل best-effort — أسطر 165–172، 250–273).
- فحوصات `updateAttendanceRecord` (أسطر 177–208):
  - **فجوات مكتشفة:** يتحقق من `ModuleAction.UPDATE` ووجود السجل في المدرسة فقط؛ **لا يعيد فحص** `student.isArchived` أو `section.isArchived` أو `enrollmentStatus`، **ولا يتحقق** من نسخة السجل (`updatedAtEpochMs`) لمنع الكتابة فوق تعديل أحدث.
- فحوصات `deleteAttendanceRecord` (أسطر 210–234):
  - يفحص `ModuleAction.DELETE` (المدير فقط)، يحذف بالمدرسة والمعرّف، ويسجل `DELETE_ATTENDANCE`.

### 4. الطبقة البيانية (`AttendanceDao`, `LocalAttendanceRecordEntity`, Schema v6)
- **ملف قاعدة البيانات:** `LocalSchoolDatabase.kt:70` (`SCHEMA_VERSION = 6`، `exportSchema = true`، `PRAGMA foreign_keys = ON` على كل فتح اتصال في السطر 75، بدون `fallbackToDestructiveMigration()`).
- **الجدول:** `local_attendance_records` (`LocalP23Entities.kt:12-72`).
  - الأعمدة (14 عموداً): `id` (PK)، `schoolId`، `academicYearId`، `gradeLevelId`، `sectionId`، `studentId`، `attendanceDateIso`، `status`، `note`، `recordedByProfileId`، `recordedByRole`، `isDemoData`، `createdAtEpochMs`، `updatedAtEpochMs`.
  - **المفاتيح الأجنبية (جميعها `ON DELETE RESTRICT`):** `schoolId`, `academicYearId`, `gradeLevelId`, `sectionId`, `studentId`.
  - **الفهرس الفريد الموجود بالفعل:** `Index(value = ["schoolId", "studentId", "attendanceDateIso"], unique = true)` (`LocalP23Entities.kt:52`).
  - **فهارس مساندة موجودة:** `(schoolId, sectionId, attendanceDateIso)` (سطر 53)، `(schoolId, attendanceDateIso)` (سطر 54)، وفهارس فردية لكل FK.
  - **لا توجد أعمدة:** `version`/`rowVersion` أو `batchId` أو `idempotencyKey`.
- **الواجهة `AttendanceDao` (`LocalP23Daos.kt:12-59`):**
  - يوجد: `observeAttendanceRecords(schoolId)`، `getRecordById`، `findByStudentAndDate`، `countAttendanceRecords`، `insertRecord` (`ABORT`)، **`insertRecords(items: List<LocalAttendanceRecordEntity>)` (`ABORT` — أسطر 51–52، غير مستخدمة حالياً!)**، `updateRecord`، `deleteRecord`.
  - **غير موجود حالياً:** `getRecordsForSectionAndDate(schoolId, sectionId, dateIso)`، `updateRecords(items)`، ودالة `@Transaction` مخصصة للإدراج/التحديث الجماعي الذري.

### 5. الصلاحيات (`LocalPermissionPolicy.kt:95-119`)
| الإجراء (`ModuleAction`) | الأدوار المسموح لها | الأدوار المرفوضة |
| :--- | :--- | :--- |
| `VIEW` | `PRINCIPAL`, `VICE_PRINCIPAL`, `TEACHER`, `ADMIN_STAFF` | `ACCOUNTANT`, `TECH_ADMIN` |
| `CREATE` | `PRINCIPAL`, `VICE_PRINCIPAL`, `TEACHER` | `ADMIN_STAFF`, `ACCOUNTANT`, `TECH_ADMIN` |
| `UPDATE` | `PRINCIPAL`, `VICE_PRINCIPAL`, `TEACHER` | `ADMIN_STAFF`, `ACCOUNTANT`, `TECH_ADMIN` |
| `ARCHIVE` / `APPROVE_LOCK` | `PRINCIPAL`, `VICE_PRINCIPAL` | البقية |
| `DELETE` | `PRINCIPAL` فقط | البقية |
| `EXPORT` | `PRINCIPAL`, `VICE_PRINCIPAL`, `ADMIN_STAFF` | البقية |

- **ملاحظة:** الجدول `LocalStaffProfileEntity` (`LocalSchoolEntities.kt:82-92`) يحتوي على `id`, `schoolId`, `roleName`, `displayName`, `jobTitleAr`, `isActive`, `isDemoData`, `createdAtEpochMs`, `updatedAtEpochMs` فقط — **ولا يحتوي `teacherId`**. أما `LocalTeacherAssignmentEntity` (`LocalP22Entities.kt:191-200`) فيربط `teacherId ↔ sectionId ↔ subjectId` وليس `actorProfileId ↔ sectionId`.

### 6. تحديد المدرسة والشعبة والطلاب ومنع التكرار
- المدرسة الفعالة تأتي من `sessionManager.sessionFlow` (`activeSchoolId`).
- في `AttendanceScreen.kt:104-114`، الشعبة والتاريخ يُحددان من الفلاتر؛ وقائمة الرصد السريع تستبعد الطلاب المؤرشفين وغير المستمرين (`!it.isArchived && it.enrollmentStatus == StudentEnrollmentStatus.ACTIVE`).
- حالات القيد الفعلية في `StudentEnrollmentStatus` (`LocalP22Models.kt:28-38`):
  `ACTIVE` (مستمر)، `TRANSFERRED` (منقول)، `WITHDRAWN` (منسحب)، `GRADUATED` (متخرج).
- منع التكرار محمي على مستويين:
  1. فحص برمجي مسبق (`findByStudentAndDate`).
  2. قيد فريد على مستوى SQLite (`UNIQUE(schoolId, studentId, attendanceDateIso)`).

### 7. التاريخ وحالات الحضور الفعلية
- **صيغة التاريخ:** `YYYY-MM-DD` (نص ISO مدني)، يتحقق منها `LocalDateValidator.isValidIsoDate` (`LocalP23Models.kt:226-241`): يقبل السنوات `2000..2100` والأشهر `1..12` مع حساب الكبيسة. **لا يمنع التواريخ المستقبلية.**
- **الحالات الفعلية الأربع (`AttendanceStatus` — `LocalP23Models.kt:5-15`):**
  1. `PRESENT` — «حاضر»
  2. `ABSENT` — «غائب»
  3. `LATE` — «متأخر»
  4. `EXCUSED` — «إجازة»
- **معادلة الإحصائيات (`AttendanceStats` — `LocalP23Models.kt:60-77`):**
  - `attendanceRatePercent = (presentCount + lateCount) / totalRecords * 100` (مقرب لمنزلة عشرية واحدة).
  - `absenceRatePercent = absentCount / totalRecords * 100`.
  - **`EXCUSED` تدخل ضمن المقام `totalRecords`**.

### 8. اختبارات الحضور الحالية
1. **`P16AAttendanceUiTest.kt`** (4 اختبارات Compose/Robolectric):
   - مصفوفة RBAC لجميع الأدوار الستة على `AttendanceScreen`.
   - نطاق الجلسة المحددة (شعبة + تاريخ) وظهور عداد المسجلين/غير المسجلين والرصد السريع وحفظه في Room.
   - حالة الفراغ بعد الفلترة + تأكيد الحذف + بقاء الحوار مفتوحاً عند التكرار باستخدام `UnifiedArabicDatePicker`.
   - Dark Calm Mode + `fontScale = 2.0f` + RTL.
2. **`P161DailyOperationsIntegrityAuditTest.kt`** (6 اختبارات تكامل مستودع `att_01..att_06`):
   - `att_01`: منع التكرار وعدم تغير الإحصائيات عند الفشل.
   - `att_02`: تحديث الإحصائيات فقط عند النجاح وبقاؤها ثابتة عند التاريخ غير الصالح أو الرفض.
   - `att_03`: أداء وصحة 35 طالباً (25 حاضر، 5 متأخر، 3 غائب، 2 إجازة → 85.7%).
   - `att_04`: تغيير الفلاتر والتاريخ لا يفقد السجلات.
   - `att_05`: عزل RBAC للأدوار الستة في المستودع.
   - `att_06`: التزامن (8 محاولات متزامنة لنفس الطالب → 1 نجاح + 7 أخطاء تحقق؛ 15 طالباً مختلفاً → 15 نجاحاً).
3. اختبارات أخرى تستدعي `AttendanceRepository` ضمن اختبارات شاملة: `P23ScreensUiTest.kt`, `P02RepositoryIntegrityTest.kt`, `P27FinalIntegrationTest.kt`, `A1DeletionSafetyTest.kt`.

### 9. عمليات جماعية أو أنماط مشابهة موجودة مسبقاً
- نتيجة البحث (`grep` في `app/src/main/java/com/iraqischool/platform/local/`) عن `bulk`, `batch`, `recordAll`, `saveAll`, `upsertAll`, `withTransaction`: **لا توجد أي عملية جماعية تشغيلية منفذة مسبقاً.**
- الأنماط القابلة لإعادة الاستخدام مباشرة:
  - `AttendanceDao.insertRecords(...)` (موجود وغير مستخدم).
  - `AttendanceSessionSummaryCard` + `attendanceStatusVisual(...)` + `UnrecordedStudentQuickRow` (أساس بصري متسق).
  - `UnifiedArabicDateField` (أُنجز في `C1.3`) و`SafeAlertDialogFrame` (أُنجز في `C1.2`/`C1.4`).
  - `launchSafeMutation` + `AtomicBoolean` guard في `AttendanceViewModel`.
  - `FeedbackBannerCard` لرسائل النتيجة الواضحة.

---

## ثانياً: تصور تجربة المستخدم المقترحة (Proposed UX Flow)

يُوصى بإتاحة مسار مخصص «**رصد جماعي للشعبة**» (مثلاً زر واضح داخل `AttendanceScreen` يظهر فقط عند `canCreate` وتوفر شعبة غير مؤرشفة)، يُنفذ كشاشة فرعية أو وضع تحرير مخصص داخل تدفق الحضور (مع `BackHandler` يحذر قبل إغلاق مسودة بها تعديلات غير محفوظة).

### خطوات التدفق (10 خطوات)
1. **اختيار الشعبة:** قائمة منسدلة أو شرائح للشعب غير المؤرشفة فقط (ومضبوطة مسبقاً على `sectionFilterId` إن كان محدداً).
2. **اختيار التاريخ:** عبر **`UnifiedArabicDateField`** (مضبوط مسبقاً على `exactDate` إن كان محدداً، أو اليوم الفعلي وليس تاريخاً ثابتاً `2026-12-21`؛ مع شريط تنبيه واضح — لا حظر إلا إن قرر المالك ذلك — إذا كان التاريخ مستقبلياً).
3. **تحميل طلاب الشعبة:** جلب جميع الطلاب **`!isArchived && enrollmentStatus == ACTIVE`** مع جلب سجلات الحضور الموجودة فعلياً لهذه الشعبة وهذا التاريخ. (إظهار ملاحظة عدد الطلاب المستبعدين إن وُجد طلاب منقولون/منسحبون/متخرجون/مؤرشفون).
4. **عرض الجميع في قائمة واحدة:** كل صف يعرض اسم الطالب، رمزه، شارة حالة القراءة الحالية إن كان مسجلاً مسبقاً (مثلاً «مسجل مسبقاً: غائب»)، وأزرار اختيار سريعة بمساحة لمس `≥ 48.dp`.
5. **زر «حاضر للكل»:**
   - **السلوك الافتراضي الموصى به (آمن):** يطبّق `PRESENT` على **الطلاب غير المسجلين فقط** (أو غير المحددين بعد)، دون المساس بمن لهم سجل محفوظ مسبقاً في قاعدة البيانات.
   - يمكن إظهار خيار ثانوي منفصل وصريح «تطبيق حاضر للكل بما فيهم المسجلين مسبقاً» فقط إذا كانت سياسة التعديل مفعّلة وبعد تأكيد واضح.
6. **تعديل حالة كل طالب فردياً:** باستخدام الحالات الأربع الفعلية فقط من `AttendanceStatus.entries`:
   - `PRESENT` (حاضر)
   - `ABSENT` (غائب)
   - `LATE` (متأخر)
   - `EXCUSED` (إجازة)
   - مع حقل ملاحظة اختياري قابل للفتح لكل طالب (دون إثقال الصف عند عدم الحاجة).
7. **ملخص حي للأعداد (Sticky Summary):** يتحدث فورياً مع كل نقرة:
   - إجمالي طلاب الشعبة النشطين | غير محدد | حاضر | غائب | متأخر | إجازة.
   - فصل واضح بين: **جديد (سيُضاف)**، **معدّل (سيتغير)**، **بدون تغيير**، **متخطى (مسجل مسبقاً)**.
8. **معاينة التغييرات قبل الحفظ (Preview Dialog):** داخل `SafeAlertDialogFrame` يعرض:
   - اسم الشعبة والتاريخ.
   - أعداد الإضافة الجديدة والتعديلات والتخطي.
   - قائمة صريحة بكل طالب **سيتغير سجله الموجود** (مثلاً: «أحمد علي: غائب ← حاضر»)، مع تمييز واضح لسياسة التعارض.
9. **تأكيد الحفظ:** زر `SafeDialogSaveButton` محمي من الضغط المزدوج (`isSaving` + `AtomicBoolean`).
10. **عرض نتيجة واضحة:** شريط `FeedbackBannerCard` (أو ملخص نتيجة واضح داخل الحالة) يوضح بالأرقام:
    - مثال: «تم حفظ حضور الشعبة بنجاح: أُضيف 28، عُدّل 2، تُخطي 5 (دون تغيير).»
    - وفي حالة الفشل (تعارض/صلاحية/خطأ قاعدة بيانات): تبقى المسودة كما هي دون فقدان اختيارات المستخدم، مع رسالة عربية محددة وزر إعادة المحاولة.

---

## ثالثاً: سلامة البيانات والعمليات الذرية (Data Integrity Analysis)

### 1. التعامل مع السجلات الموجودة مسبقاً لنفس الطالب والتاريخ
لا يجوز أبداً حذف أو استبدال سجل محفوظ مسبقاً بصمت. السياسات الثلاث المتاحة:

| السياسة | السلوك | الأمان | التوصية |
| :--- | :--- | :--- | :--- |
| **`SKIP_EXISTING` (الافتراضي المقترح)** | يُدرج فقط الطلاب غير المسجلين؛ السجلات الموجودة مسبقاً لا تُمس وتُعاد في عدّاد `skippedCount`. | عالٍ جداً | **موصى به كافتراضي** لأنه يمنع طمس تعديلات/إجازات مسجلة مسبقاً بالخطأ. |
| **`EXPLICIT_UPDATE` (اختياري بعد معاينة)** | يُدرج الجدد، ويُحدّث فقط الصفوف التي **غيّرها المستخدم صراحة** في المعاينة (مع فحص `expectedUpdatedAtEpochMs` ووجود `ModuleAction.UPDATE`). | عالٍ (بشرط المعاينة والتأكيد) | **موصى بدعمه كخيار صريح** لأن المعلم قد يحتاج تصحيح حالة طالب مسجل في نفس الشاشة. |
| **`FAIL_IF_ANY_EXISTS`** | ترفض العملية كلها إذا وُجد أي سجل مسبق لأي طالب في الدفعة. | محافظ جداً | غير عملي ميدانياً (يعطل استكمال الرصد الجزئي لشعبة سُجل منها 5 طلاب مسبقاً). |

### 2. منع التكرار والضغط المزدوج
- **مستوى الواجهة:** `SafeDialogSaveButton` + تعطيل أزرار التعديل والحفظ أثناء `isSaving`.
- **مستوى `ViewModel`:** `mutationGuard: AtomicBoolean` (نمط موجود بالفعل في `AttendanceViewModel.kt:76`).
- **مستوى قاعدة البيانات:** الفهرس الفريد الموجود أصلاً `UNIQUE(schoolId, studentId, attendanceDateIso)` (`LocalP23Entities.kt:52`) يمنع أي تكرار حتى عند التزامن أو إعادة المحاولة.
- **مستوى المعرفات/إعادة المحاولة (Idempotency):**
  - بما أن `(schoolId, studentId, attendanceDateIso)` مفتاح طبيعي فريد، فإن **إعادة إرسال نفس الطلب بسياسة `SKIP_EXISTING` هي Idempotent بطبيعتها** (المرة الثانية تضيف `0` وتتخطى الكل دون تكرار!).
  - للتحديثات الصريحة: نمرر `expectedUpdatedAtEpochMs` لكل صف يُراد تعديله؛ فإن اختلف عن `existing.updatedAtEpochMs` في SQLite داخل المعاملة، يُرجع المستودع خطأ تعارض تزامن (`ValidationError`) ويلغي المعاملة بالكامل (`Rollback`) لحماية تعديل مستخدم/نافذة أخرى.

### 3. المعاملة الذرية (`Atomic Transaction`) مقابل الفشل الجزئي
- **الخيار الموصى به:** **All-or-Nothing (`@Transaction` ذرية بالكامل)**.
  - إذا فشل التحقق أو الإدراج أو التحديث لأي طالب واحد (مثلاً طالب نُقل أو أُرشف للتو، أو تعارض فريد، أو خطأ `expectedUpdatedAtEpochMs`)، يتم **التراجع عن كامل الدفعة** ولا تُترك الشعبة في حالة نصف محفوظة.
- **هل المعاملة الذرية ممكنة على Schema v6 ودون تغيير `LocalAppContainer`؟**
  - **نعم.** بإضافة دالة `@Transaction suspend fun applyBulkAttendance(...)` مباشرة داخل `AttendanceDao` (موجودة في نفس DAO دون أي تعديل Schema أو Migration).
  - **لضمان ذرية سجل التدقيق (`local_audit_logs`) أيضاً مع الحفظ الجماعي:**
    - *البديل 1 (الأبسط، صفر تغيير DI):* إضافة `@Insert suspend fun insertAuditLog(entry: LocalAuditLogEntity)` في `AttendanceDao` واستدعاؤها داخل نفس دالة `@Transaction`.
    - *البديل 2:* تمرير `LocalSchoolDatabase` إلى `AttendanceRepository` واستخدام `db.withTransaction { ... }` (يتطلب تحديث توقيع المنشئ في `LocalAppContainer` والاختبارات الـ 6 التي تنشئ `AttendanceRepository`).
    - **التوصية:** **البديل 1** لأقل أثر جانبي وأعلى سلامة معمارية دون كسر التواقيع الحالية في الاختبارات.
  - **ملاحظة:** يجب توحيد الفشل الجزئي كقرار صريح: إذا أُلغي `onConstraint` أو وقع استثناء `RuntimeException` داخل `@Transaction`، يتراجع Room تلقائياً عن كل عمليات `INSERT`/`UPDATE` في الدفعة.

### 4. حجم البيانات المتوقع والأداء
- الحجم المعتاد للشعبة العراقية: **20 إلى 45 طالباً** (وحتى 60–80 في الحالات الاستثنائية).
- تنفيذ 45 عملية `INSERT`/`UPDATE` + 1 سجل تدقيق داخل معاملة SQLite واحدة محلية يستغرق عادة **أقل من 30–50ms** (أسرع بكثير من 45 معاملة منفصلة و45 إعادة رسم Flow!).
- تفعيل `PRAGMA foreign_keys = ON` موجود بالفعل في `LocalSchoolDatabase.kt:75`، وبالتالي تُفحص جميع المفاتيح الأجنبية تلقائياً.

### 5. أثر الانقطاع وإعادة المحاولة وسجل التدقيق
- إذا أُغلق التطبيق قبل تأكيد الحفظ: تبقى قاعدة البيانات نظيفة (لا توجد كتابات جزئية لأن المسودة في الذاكرة فقط). *(حفظ المسودة تلقائياً بين عمليات القتل القسري ليس مطلوباً في النسخة الأولى ويمكن تأجيله إن لزم).*
- إذا أُغلق التطبيق أثناء كتابة المعاملة الذرية: SQLite يضمن أن المعاملة إما اكتملت بالكامل أو تراجعت بالكامل (ACID).
- **سجل التدقيق (`local_audit_logs`):**
  - يُوصى بكتابة **قيد ملخص واحد لكل عملية حفظ جماعي** (`action = "BULK_RECORD_ATTENDANCE"`) يتضمن: اسم/معرّف الشعبة، التاريخ، السياسة المستخدمة، وعدد `(inserted, updated, skipped, unchanged)` — لتجنب إغراق جدول التدقيق بـ 45 قيداً متطابقاً في كل حصة، مع الحفاظ على تتبع كامل لمن نفّذ العملية ومتى وبأي نتيجة.

### 6. هل نحتاج إلى تغيير قاعدة البيانات أو Migration؟
- **للنطاق الأساسي للحضور الجماعي: لا.** Schema v6 يحتوي كل الفهارس والقيود والأعمدة المطلوبة.
- **ملاحظة فحص الثغرات في `updateAttendanceRecord` الحالي:** يُوصى (كتحسين مستقل محدود داخل P3.2a أو عند لمس التحديث) بإعادة فحص `student.isArchived` و`section.isArchived` في مسار التحديث الجماعي على الأقل (ودراسة `enrollmentStatus`).

---

## رابعاً: الصلاحيات والأمان (Permissions & Security)

- **لم يتم تعديل `LocalPermissionPolicy.kt`** في هذه المهمة.
- **الأدوار المسموح لها بالعملية الجماعية (دون تغيير السياسة الحالية):**
  - **الإدراج الجماعي للجدد (`inserted`):** يتطلب `ModuleAction.CREATE` → `{PRINCIPAL, VICE_PRINCIPAL, TEACHER}`.
  - **تعديل سجلات موجودة ضمن الدفعة (`updated`):** يتطلب `ModuleAction.UPDATE` → `{PRINCIPAL, VICE_PRINCIPAL, TEACHER}`.
  - **المرفوضون تماماً (مع تسجيل محاولة الرفض في `local_audit_logs`):** `ADMIN_STAFF` (قراءة فقط)، `ACCOUNTANT`، `TECH_ADMIN`.
  - **الحذف الجماعي:** **خارج نطاق P3** (الحذف أصلاً محصور بـ `PRINCIPAL` فقط وفق `LocalPermissionPolicy.kt:113`).
- **التنفيذ على مستوى المستودع (ليس الواجهة فقط):**
  - يجب أن تفحص دالة المستودع `authGuard.check(...)` لكل إجراء فعلي ضمن الطلب:
    - إذا كانت الدفعة تحتوي أي إدراج جديد → افحص `CREATE`.
    - إذا كانت الدفعة تحتوي أي تعديل لسجل موجود → افحص `UPDATE`.
    - إذا رُفض أي منهما → ارفض كامل الدفعة قبل فتح المعاملة وسجل الرفض في `local_audit_logs`.
- **فجوة أمنية/معمارية حرجة يجب أن يبت فيها المالك (Teacher-to-Section Isolation):**
  - حالياً، جدول `LocalStaffProfileEntity` (`LocalSchoolEntities.kt:82-92`) **لا يملك عمود `teacherId`** لربط الحساب الشخصي/الملف بجدول `LocalTeacherAssignmentEntity` (`LocalP22Entities.kt:191-200`).
  - النتيجة الفعلية في الكود الحالي: **أي مستخدم بدور `TEACHER` يستطيع قراءة وتسجيل وتعديل حضور جميع شعب المدرسة وليس شعبه المسندة فقط** (حتى لو حاولنا فرض القيد في المستودع، لا توجد بيانات تربط `actorProfileId` بالـ `teacherId`!).
  - **حدود `PRINCIPAL` و`VICE_PRINCIPAL`:** كلاهما مخول بإدارة حضور كامل المدرسة (`CREATE`/`UPDATE`/`VIEW`)، مع بقاء `DELETE` لـ `PRINCIPAL` فقط.
  - **قرار مطلوب من المالك:** هل نقبل نطاق `TEACHER` الحالي (على مستوى المدرسة مؤقتاً في بيئة Demo/Local-First)، أم نُدرج حزمة مسبقة **Schema v7** لإضافة `teacherId` اختياري في `LocalStaffProfileEntity` لفرض عزل حقيقي لكل معلم على شعبه المسندة؟

---

## خامساً: القرار الهندسي وخطة التنفيذ المقترحة

### 1. التصميم الموصى به (Recommended Design — Option A)
1. **عقد البيانات (`BulkAttendanceModels`):**
   - `BulkAttendanceConflictPolicy`: `SKIP_EXISTING` (الافتراضي) | `UPDATE_EXISTING_EXPLICIT`.
   - `BulkAttendanceItemInput`: `(studentId, status, note, expectedUpdatedAtEpochMs?)`.
   - `BulkAttendanceResult`: `(insertedCount, updatedCount, skippedCount, unchangedCount, sectionId, dateIso, batchAuditId)`.
2. **طبقة DAO (`AttendanceDao` في `LocalP23Daos.kt`):**
   - `getRecordsForSectionAndDate(schoolId, sectionId, dateIso): List<LocalAttendanceRecordEntity>`
   - `updateRecords(items: List<LocalAttendanceRecordEntity>): Int`
   - `@Transaction suspend fun applyBulkAttendance(toInsert, toUpdate, expectedTimestamps, auditLog?): BulkDaoOutcome` (تستخدم `insertRecords` الموجودة أصلاً مع `ABORT` + فحص تطابق الطوابع الزمنية + إدراج سجل التدقيق الذري داخل نفس المعاملة).
3. **طبقة المستودع (`AttendanceRepository.kt`):**
   - إضافة `recordBulkAttendance(...)` (أو `saveSectionAttendanceBatch(...)`) تفحص:
     1. RBAC (`CREATE` و/أو `UPDATE`).
     2. صحة التاريخ `LocalDateValidator.isValidIsoDate`.
     3. صحة الشعبة (`schoolId`, `!isArchived`, توافق العام/الصف إن أُرسلا).
     4. خلو القائمة من تكرار `studentId` داخل نفس الدفعة.
     5. كل طالب في الدفعة: نفس المدرسة، `!isArchived`، `enrollmentStatus == ACTIVE` (للسجلات الجديدة على الأقل)، انتمائه لنفس الشعبة والصف والعام.
     6. مطابقة السجلات الموجودة حالياً وتطبيق سياسة `SKIP_EXISTING` أو `UPDATE_EXISTING_EXPLICIT` (مع رفض تحديث أي سجل تغير طابعه الزمني `updatedAtEpochMs`).
     7. استدعاء `attendanceDao.applyBulkAttendance(...)` ذرياً وتسجيل قيد ملخص واحد في `local_audit_logs`.
   - معالجة `onConstraint` / التراجع الكامل بإرجاع `ValidationError` واضح بالعربية دون أي حفظ جزئي.
4. **طبقة `AttendanceViewModel`:**
   - حالة مستقلة لمسودة الحضور الجماعي (`BulkAttendanceDraftState`) منفصلة عن فلاتر القائمة الرئيسية حتى لا تفسد تجربة التصفح.
   - دوال: `openBulkDraft(sectionId, dateIso)`, `markAllPresent(includeExisting = false)`, `setDraftStatus(studentId, status)`, `setDraftNote(studentId, note)`, `buildPreview()`, `commitBulkAttendance()`, `dismissBulkDraft()`.
   - إعادة استخدام `mutationGuard` لمنع الضغط المزدوج.
5. **طبقة الواجهة:**
   - ملف جديد منظم `BulkAttendanceScreen.kt` (أو وضع مخصص ضمن `ui/attendance/`) للحفاظ على حجم `AttendanceScreen.kt` منضبطاً وتحت سقف ~500–650 سطراً.
   - إعادة استخدام: `PlatformTopBar`, `UnifiedArabicDateField`, `SafeAlertDialogFrame`, `SafeDialogSaveButton`, `SafeDialogCancelButton`, `attendanceStatusVisual`, `FeedbackBannerCard`, `GamifiedEmptyState`.
   - دعم كامل لـ RTL، Dark/Light، Calm Mode، `fontScale = 2.0f`، و`48.dp` كحد أدنى لجميع أهداف اللمس.

### 2. الملفات المتوقع إنشاؤها أو تعديلها مستقبلاً (عند الموافقة)
| الملف | نوع التغيير | الغرض |
| :--- | :--- | :--- |
| `local/model/LocalP23Models.kt` (أو ملف جديد `BulkAttendanceModels.kt`) | إضافة | نماذج سياسة التعارض، عنصر الدفعة، المعاينة، والنتيجة. |
| `local/data/db/LocalP23Daos.kt` | تعديل محدود | إضافة `getRecordsForSectionAndDate`، `updateRecords`، `@Insert` لـ `LocalAuditLogEntity`، ودالة `@Transaction` الذرية. |
| `local/data/repository/AttendanceRepository.kt` | إضافة دالة | `recordBulkAttendance(...)` بالتحقق الكامل والصلاحيات والمعاملة الذرية. |
| `local/ui/attendance/AttendanceViewModel.kt` | تعديل متوسط | حالة مسودة الجماعي + «حاضر للكل» + المعاينة + الإرسال الآمن. |
| `local/ui/attendance/BulkAttendanceScreen.kt` | ملف جديد | واجهة الرصد الجماعي + الشريط الحي + حوار المعاينة والتأكيد. |
| `local/ui/attendance/AttendanceScreen.kt` | تعديل محدود | زر فتح «رصد جماعي للشعبة» عند `canCreate` والتنقل للحالة الفرعية (مع `BackHandler`). |
| اختبارات جديدة (`BulkAttendanceRepositoryTest.kt`, `BulkAttendanceUiTest.kt`) | ملفات جديدة | اختبارات الوحدة، الذرية/التراجع، الصلاحيات، والواجهة. |

*(لا حاجة لتعديل: `LocalSchoolDatabase.kt`، `LocalSchoolMigrations.kt`، `LocalP23Entities.kt`، `LocalPermissionPolicy.kt`، أو `LocalAppContainer.kt`.)*

### 3. المخاطر والحالات الحدية (Risks & Edge Cases)
1. **طلاب غير نشطين/مؤرشفين:** منقولون/منسحبون/متخرجون — يجب استبعادهم افتراضياً من القائمة والرفض في المستودع مع إظهار ملاحظة عددية («تم استبعاد X طلاب غير مستمرين/مؤرشفين»).
2. **شعبة فارغة:** عرض `GamifiedEmptyState` مع تعطيل «حاضر للكل» وزر الحفظ.
3. **التاريخ المستقبلي:** `LocalDateValidator` يسمح به حالياً؛ يُقترح إظهار تحذير بصري عند اختيار تاريخ أكبر من اليوم الحالي (دون منعه أو بمنعه حسب قرار المالك).
4. **التعديل المتزامن / تغيير البيانات قبل التأكيد:** فحص `expectedUpdatedAtEpochMs` داخل المعاملة يمنع الكتابة فوق تعديل أحدث.
5. **فقدان المسودة بالخطأ:** تفعيل `BackHandler` يعرض حوار تأكيد «هل تريد تجاهل التعديلات غير المحفوظة؟» إن وُجدت تغييرات.
6. **تضخم الخط `2.0x` والأسماء الطويلة:** استخدام `FlowRow` لأزرار الحالات الأربع + تمرير رأسي داخل حوار المعاينة.
7. **إدخال التاريخ الافتراضي `"2026-12-21"`:** يُنصح بالتخلص من التاريخ الثابت عند فتح الرصد الجماعي واستخدام `exactDate` أو تاريخ اليوم الفعلي/آخر تاريخ جلسة بوضوح.
8. **فجوة عزل المعلم بالشعبة:** موثقة أعلاه في القسم الرابع (تحتاج قرار المالك: تأجيل أم Schema v7).
9. **توحيد سلوك `UnrecordedStudentQuickRow` مع الجماعي:** يبقى الرصد السريع الفردي متاحاً دون حذف لمن يفضل تسجيل طالب واحد بنقرة، بينما يغطي الجماعي تسجيل الشعبة كاملة دفعة واحدة.

### 4. الاختبارات المطلوبة عند التنفيذ
- **اختبارات DAO / قاعدة البيانات:**
  - `applyBulkAttendance` ينجح لـ 35–45 طالباً دفعة واحدة مع `UNIQUE(schoolId, studentId, attendanceDateIso)`.
  - التراجع الكامل (`Rollback`): إذا تضمّنت الدفعة طالباً مكرراً أو غير موجود/مفتاح أجنبي خاطئ أو طابعاً زمنياً متعارضاً → **0 سجلات مُضافة و0 سجلات مُعدلة و0 سجل تدقيق جديد**.
- **اختبارات المستودع (Repository):**
  - `SKIP_EXISTING`: يضيف الجدد فقط ويُبقي السجلات القديمة كما هي تماماً.
  - `UPDATE_EXISTING_EXPLICIT`: يضيف الجدد ويُعدّل فقط الصفوف المختارة ويدقق `expectedUpdatedAtEpochMs`.
  - إرسال نفس الدفعة مرتين (`Idempotency`) بسياسة `SKIP_EXISTING` لا يُنشئ تكراراً ويُعيد `inserted = 0`.
  - رفض `studentId` مكرر داخل نفس الطلب، ورفض طالب من شعبة/مدرسة أخرى، ورفض طالب مؤرشف أو غير نشط (`TRANSFERRED`/`WITHDRAWN`/`GRADUATED`).
  - مصفوفة RBAC للأدوار الستة (مسموح: `PRINCIPAL`, `VICE_PRINCIPAL`, `TEACHER`؛ مرفوض: `ADMIN_STAFF`, `ACCOUNTANT`, `TECH_ADMIN` مع قيد تدقيق للرفض).
  - تسجيل قيد تدقيق ملخص واحد لكل دفعة ناجحة بالأعداد الدقيقة.
  - دقة `AttendanceStats` (بما فيها `PRESENT + LATE` و`EXCUSED` في المقام) بعد الحفظ الجماعي.
- **اختبارات Compose UI (Robolectric):**
  - فتح الجماعي → اختيار الشعبة والتاريخ عبر `UnifiedArabicDateField` → «حاضر للكل» لا يطمس السجل الموجود → تعديل طالب إلى `ABSENT` وآخر إلى `LATE` وثالث إلى `EXCUSED` → التحقق من الملخص الحي → المعاينة داخل `SafeAlertDialogFrame` → التأكيد → رسالة النتيجة وتحديث Room.
  - منع الضغط المزدوج أثناء الحفظ.
  - `BackHandler` عند وجود مسودة غير محفوظة.
  - فحص `fontScale = 2.0f`، Dark Calm Mode، RTL، ومساحات اللمس `≥ 48.dp`.

### 5. تقدير الجهد وتقسيم العمل إلى حزم صغيرة
| الحزمة | النطاق | الجهد المقدر | الاعتمادية |
| :--- | :--- | :--- | :--- |
| **P3.2a — طبقة البيانات والمستودع والاختبارات** | نماذج الدفعة + دوال `AttendanceDao` الذرية (`@Transaction`) + `recordBulkAttendance` في `AttendanceRepository` + اختبارات DAO/Repo | **4–5 ساعات** | موافقة المالك على القرارات أدناه |
| **P3.2b — ViewModel وواجهة الحضور الجماعي** | مسودة `AttendanceViewModel` + `BulkAttendanceScreen` + المعاينة + ربط زر الفتح في `AttendanceScreen` + اختبارات UI | **6–8 ساعات** | بعد P3.2a |
| **P3.2c — تحقق وتدقيق وتراجع** | تشغيل الحزمة الكاملة للاختبارات + تدقيق 2.0x/Dark Calm/RTL/RBAC + تقرير إغلاق | **2–3 ساعات** | بعد P3.2b |
| **الإجمالي الأساسي (Schema v6)** | **تنفيذ كامل + اختبارات + تحقق** | **12–16 ساعة** | — |
| *(اختياري ومستقل)* **Schema v7 — ربط المعلم بالشعبة** | إضافة `teacherId` في `LocalStaffProfileEntity` + Migration `6→7` + عزل `TEACHER` على شعبه المسندة في المستودع والواجهة | **4–6 ساعات** | قرار المالك |

---

## قائمة قرارات المالك المطلوبة قبل بدء P3.2a

يرجى تأكيد الخيارات التالية للبدء:
1. **سياسة التعارض الافتراضية:** اعتماد `SKIP_EXISTING` كافتراضي + إتاحة خيار تحديث صريح بعد المعاينة (`UPDATE_EXISTING_EXPLICIT`)؟
2. **سلوك «حاضر للكل»:** يملأ غير المسجلين فقط افتراضياً دون المساس بالمسجلين مسبقاً؟
3. **التاريخ المستقبلي:** تحذير بصري مع السماح بالحفظ، أم منع كامل لأي تاريخ بعد اليوم؟
4. **عزل دور `TEACHER`:** المضي على Schema v6 الآن (نطاق مدرسة مؤقت) أم اشتراط Schema v7 لربط المعلم بشعبه المسندة أولاً؟
5. **سجل التدقيق:** قيد ملخص واحد لكل دفعة (`BULK_RECORD_ATTENDANCE`)؟
6. **الطلاب غير المستمرين (`TRANSFERRED`/`WITHDRAWN`/`GRADUATED`):** استبعادهم من الرصد الجماعي والرفض في المستودع مع إشعار عددي؟
