# P3.2 — التصميم المعماري لربط هوية المعلم وعزل الشعب (Teacher Identity & Section Isolation)

- **المشروع:** منصة المدرسة العراقية (`Iraqi School Platform` / `منصة المدرسة`)
- **نوع المهمة:** تدقيق وتصميم معماري للقراءة فقط (`READ-ONLY DESIGN AUDIT`) — دون تعديل أي كود أو قاعدة بيانات أو Seeder أو تنفيذ Migration أو إنشاء Commit/Tag
- **تاريخ التدقيق:** 2026-12-25
- **النقاط المرجعية المثبتة:**
  - `HEAD` (`main` — C1.4): `73909fc46c2c285a432ecfb75f9cf0d68e505f9f`
  - الوسم `A1-complete` (Commit): `3f939e487236438fa6bb016d641883936812492f`
  - الوسم `baseline-v0` (Commit): `f22f317ab7ba594c1d1a9511023a13b789a1ff74`
  - **نسخة قاعدة البيانات الحالية:** `LocalSchoolDatabase.SCHEMA_VERSION = 6` (`iraqi_school_local.db`، 25 جدولاً)
  - **ملفات غير متتبعة سابقة:** `P3_1_BULK_ATTENDANCE_ARCHITECTURE_AUDIT.md` (دون تغيير)

---

## الملخص التنفيذي

| البند | النتيجة / القرار الهندسي |
| :--- | :--- |
| **الحالة الراهنة (Schema v6)** | **فجوة عزل مؤكدة:** لا يوجد أي رابط بين `local_staff_profiles` و`local_teachers` / `local_teacher_assignments`؛ وبسبب وجود قيد فريد `UNIQUE(schoolId, roleName)` لا يمكن أصلاً إنشاء أكثر من ملف `TEACHER` واحد للمدرسة. |
| **أفضل تصميم لـ Schema v7** | **الخيار A (الموصى به):** جدول ربط مخصص `local_staff_teacher_links` (علاقة `0..1 ↔ 0..1` صريحة وموثّقة) + تحويل الفهرس `index_local_staff_profiles_schoolId_roleName` إلى غير فريد (`DROP INDEX` + `CREATE INDEX`) لدعم عدة معلمين في المدرسة. |
| **لماذا الخيار A أفضل من عمود `teacherId` في `local_staff_profiles`؟** | يتجنب تماماً إعادة بناء (`DROP TABLE`) جدول `local_staff_profiles` المرتبط بقيود `RESTRICT` من جدولَي `local_school_tasks` و`local_office_documents`، ويحفظ جميع الصفوف القديمة دون نسخ، ويسجل تاريخ ومنفّذ الربط (`linkedAtEpochMs`, `linkedByProfileId`). |
| **سياسة الملفات غير المرتبطة بمعلم** | **Fail-Closed (رفض آمن):** أي ملف بدور `TEACHER` بلا رابط صريح في `local_staff_teacher_links` لا يرى أي شعبة أو طالب أو حضور أو درجة ويُرفض في المستودعات برسالة عربية واضحة (ولا يعود أبداً للوصول على مستوى المدرسة). |
| **أثر `TECH_ADMIN` وبقية الأدوار** | **صفر صلاحيات إضافية** لـ `TECH_ADMIN` أو `ACCOUNTANT` أو `ADMIN_STAFF`، مع **حفظ كامل** لصلاحيات `PRINCIPAL` و`VICE_PRINCIPAL`. |
| **التوافق مع قرارات P1.8 / B2 / S1** | لم يتم تغيير أي قرار خاص بـ P1.8 (سير عمل الدرجات)، ولا B2، ولا S1، ولم يبدأ تنفيذ الحضور الجماعي. |
| **الجهد الواقعي للتنفيذ والاختبار** | **16–22 ساعة عمل** مقسمة على 4 حزم صغيرة (`P3.2.1` إلى `P3.2.4`) — شاملة تحديث Seeder واختبارات الترحيل وعزل معلمين اثنين وتعديل الاختبارات المتأثرة. |
| **التوصية النهائية** | **التصميم آمن وجاهز للتنفيذ المشروط** بمراجعة وموافقة مالك المشروع على قرارات النطاق (خصوصاً عزل `Grades & Exams` و`Educational Tools` وتوحيد سياسة `activeProfileId`). |

---

## أولاً: الوضع الحالي المثبت من الكود (Current State Audit)

### 1. `LocalStaffProfileEntity` وعلاقته بـ `SessionManager` والملف النشط
- **الجدول (`LocalSchoolEntities.kt:67-92`):**
  - الأعمدة (9): `id` (PK)، `schoolId` (FK → `local_schools.id` `RESTRICT`)، `roleName`، `displayName`، `jobTitleAr`، `isActive`، `isDemoData`، `createdAtEpochMs`، `updatedAtEpochMs`.
  - **لا يحتوي `teacherId`.**
  - **قيد حرج مكتشف (`LocalSchoolEntities.kt:79` و`6.json:272-279`):**
    `CREATE UNIQUE INDEX IF NOT EXISTS index_local_staff_profiles_schoolId_roleName ON local_staff_profiles (schoolId, roleName)`
    ← هذا القيد يمنع إنشاء أكثر من ملف موظف واحد لكل دور داخل المدرسة، أي **لا يمكن إنشاء ملف معلم ثانٍ لاختبار العزل أو تشغيل معلمين متعددين** ما لم يُفك هذا الفهرس الفريد!
- **نموذج المجال (`LocalSchoolModels.kt:130-138`):**
  - `LocalRoleProfile` لا يحمل `teacherId`.
- **`LocalSessionManager` (`LocalSessionManager.kt:19-102`):**
  - يخزن في DataStore (`iraqi_school_local_session_prefs`): `activeRole`, `activeProfileId`, `activeSchoolId`, `lastSwitchedAtEpochMs`.
  - `switchRole(role, profileId, schoolId)` (أسطر 73–92) يقبل `profileId` أصلاً — أي أن **البنية التحتية في `LocalSessionManager` جاهزة لحمل معرّف ملف معلم محدد**.
- **نقاط ضعف مكتشفة عند وجود أكثر من ملف `TEACHER`:**
  1. `LocalSchoolDao.getStaffProfileByRole(schoolId, roleName)` (`LocalSchoolDao.kt:75-76`) ينفذ `LIMIT 1` دون ترتيب محدد — خطر اختيار ملف خاطئ عند تعدد المعلمين.
  2. `LocalFoundationUiState.activeProfile` (`LocalFoundationViewModel.kt:55-56`):
     `roleProfiles.firstOrNull { it.role == activeSession.activeRole }` ← يبحث بالدور فقط ولا يطابق `activeSession.activeProfileId`!
  3. `LocalFoundationViewModel.switchRole(role)` (`LocalFoundationViewModel.kt:197-239`) يستدعي `getProfileForRole(school.id, role)` ولا يتيح التبديل بين ملفَي معلمين مختلفين.

### 2. `LocalTeacherEntity` و`LocalTeacherAssignmentEntity`
- **`local_teachers` (`LocalP22Entities.kt:114-143`):**
  - `id` (PK)، `schoolId` (FK `RESTRICT`)، `employeeCode` (UNIQUE ضمن `schoolId`)، `fullName`، `specialization`، `phone`، `email`، `hireDateIso`، `employmentStatus`، `isArchived`، `isDemoData`، `createdAtEpochMs`، `updatedAtEpochMs`.
- **`local_teacher_assignments` (`LocalP22Entities.kt:148-200`):**
  - `id` (PK)، `schoolId`، `academicYearId`، `teacherId`، `sectionId`، `subjectId`، `weeklyPeriods`، `createdAtEpochMs`.
  - جميع المفاتيح الأجنبية الخمسة `ON DELETE RESTRICT`.
  - الفهرس الفريد: `(academicYearId, teacherId, sectionId, subjectId)`.
- **الملاحظة الحاسمة:** الجدول `local_teacher_assignments` يربط `teacherId` فقط ولا يعرف `local_staff_profiles.id` إطلاقاً؛ و`LocalTeacherEntity` لا يعرف `local_staff_profiles.id` إطلاقاً.

### 3. إنشاء وتبديل المستخدمين والأدوار في Demo Mode
- يتم عبر `MainActivity.kt:198` ← `LocalFoundationViewModel.switchRole(role)` ← `LocalSessionManager.switchRole(...)` ← `LocalSchoolFoundationRepository.recordRoleSwitch(...)` (يسجل `SWITCH_ROLE` في `local_audit_logs`).
- لا يوجد في التطبيق أي شاشة لإنشاء/تعديل `local_staff_profiles` حالياً؛ تُنشأ فقط لمرة واحدة عبر `IraqiDemoSchoolSeeder`.

### 4. بيانات البذور (`IraqiDemoSchoolSeeder`, `P22AcademicDemoSeeder`, `P23AcademicRecordsDemoSeeder`)
- **`IraqiDemoSchoolSeeder.kt:93-160`** ينشئ 6 ملفات فقط (ملف واحد لكل دور):
  1. `profile_demo_principal` — د. خالد الوائلي (`PRINCIPAL`)
  2. `profile_demo_vice_principal` — أ. سارة العامري (`VICE_PRINCIPAL`)
  3. **`profile_demo_teacher` — أ. علي الحسيني (تجريبي) / «مدرس رياضيات» (`TEACHER`)**
  4. `profile_demo_admin_staff` — نور محمود (`ADMIN_STAFF`)
  5. `profile_demo_accountant` — حسن الجبوري (`ACCOUNTANT`)
  6. `profile_demo_tech_admin` — مصطفى الكرخي (`TECH_ADMIN`)
- **`P22AcademicDemoSeeder.kt:66-136`** ينشئ 4 معلمين و6 إسنادات:

| المعلم (`id`) | الاسم / الاختصاص | الحالة | الشعب والمواد المسندة | ملف موظف مطابق حالياً؟ |
| :--- | :--- | :--- | :--- | :--- |
| `tchr_demo_01` | أ. علي الحسيني (تجريبي) — رياضيات | `ACTIVE` | `sec_demo_i1_a` (MATH)، `sec_demo_s4_a` (MATH) | **نعم — مطابقة صريحة مع `profile_demo_teacher`** |
| `tchr_demo_02` | أ. زينب التميمي (تجريبي) — اللغة العربية | `ACTIVE` | `sec_demo_p1_a` (ARAB)، `sec_demo_p6_a` (ARAB) | **لا يوجد ملف موظف بعد** |
| `tchr_demo_03` | أ. محمد الدليمي (تجريبي) — اللغة الإنكليزية | `ON_LEAVE` | `sec_demo_i1_b` (ENG) | لا يوجد ملف موظف |
| `tchr_demo_04` | أ. مريم الكناني (تجريبي) — علوم | `ACTIVE` | `sec_demo_i1_a` (SCI) | لا يوجد ملف موظف |

- **ملاحظة حرجة في `P23AcademicRecordsDemoSeeder.kt:31-39, 103-107`:**
  - جميع سجلات الحضور والدرجات التجريبية تستخدم `recordedByProfileId = IraqiDemoSchoolSeeder.PRINCIPAL_PROFILE_ID` حتى عندما يكون `recordedByRole = "TEACHER"`.
  - توزيع سجلات الحضور الـ 9 مقارنةً بـ `tchr_demo_01`:
    - **داخل شعب `tchr_demo_01`** (`sec_demo_i1_a`, `sec_demo_s4_a`): `att_demo_05`, `att_demo_06`, `att_demo_07`, `att_demo_08`, `att_demo_09` (5 سجلات).
    - **خارج شعب `tchr_demo_01`** (`sec_demo_p1_a`, `sec_demo_p1_b`, `sec_demo_p6_a`): `att_demo_01`, `att_demo_02`, `att_demo_03`, `att_demo_04` (4 سجلات).
  - توزيع الامتحانات الـ 3:
    - `exam_demo_math_locked`: `sec_demo_i1_a` + `subj_demo_math` (يطابق `tchr_demo_01` شعبةً ومادةً).
    - `exam_demo_arab_review`: `sec_demo_p1_a` + `subj_demo_arab` (يطابق `tchr_demo_02`).
    - **`exam_demo_sci_draft`: `sec_demo_i1_a` + `subj_demo_sci`** (يطابق **`tchr_demo_04`**! نفس شعبة `tchr_demo_01` ولكن **مادة مختلفة**!).

### 5. جميع المستودعات (Repositories) ذات الصلة
- `SchoolAdminRepository` (613 سطراً): `observeSchoolAdminSnapshot(schoolId, actorRole)` يمرر **كل** الصفوف والشعب والمواد وجميع الإسنادات لكل الأدوار لأن `SCHOOL_MANAGEMENT.VIEW = true`. **لا يقبل `actorProfileId` حالياً.**
- `StudentManagementRepository` (366 سطراً): `observeStudents(schoolId, actorRole)` و`getStudentById(...)` يعيدان **كل طلاب المدرسة** لدور `TEACHER`. **لا يفرض نطاق شعبة.**
- `TeacherManagementRepository` (386 سطراً): `observeTeachers(schoolId, actorRole)` يرفض `TEACHER` تماماً لأن `TEACHER_MANAGEMENT.VIEW` لا يشمل `TEACHER` (`LocalPermissionPolicy.kt:81-86`). لذلك لا يملك المعلم حالياً أي طريقة آمنة لقراءة إسناداته الخاصة!
- `AttendanceRepository` (282 سطراً): `observeAttendanceRecords(schoolId, actorRole)` لا يقبل `actorProfileId` ويعيد **كل سجلات المدرسة**. كما أن `recordAttendance`, `updateAttendanceRecord`, `deleteAttendanceRecord` تقبل `actorProfileId` لكنها لا تستخدمه إلا لكتابته في السجل و`local_audit_logs` دون أي فحص نطاق شعبة!
- `GradesExamsRepository` (542 سطراً): `observeExams`, `observeGradesForExam`, `observeStudentGradeSummaries` لا تقبل `actorProfileId` وتُعيد كل امتحانات ودرجات المدرسة؛ و`createExam`, `recordGrade`, `submitExamForReview` تفحص الدور فقط لا الإسناد.
- `EducationalToolsRepository` (403 أسطر): `observeToolsSnapshot(schoolId, actorRole)` يعيد كل الخطط والأسئلة والملاحظات الصفية لكل معلم؛ و`createClassroomNote` (أسطر 297–334) يقبل `sectionId`, `subjectId`, `studentId` دون التحقق من إسناد المعلم.
- `CalendarRepository` (431 سطراً) و`SchoolTaskRepository` (419 سطراً): يستخدمان `CalendarTasksPermissionRules`؛ المهام تُفلتر بـ `assigneeRole == actorRole.name || createdByRole == actorRole.name` (`SchoolTaskRepository.kt:61`) وليس بـ `actorProfileId` (ملاحظة جانبية مهمة عند تعدد المعلمين!).
- `FinancialRepository` و`DigitalOfficeRepository`: **يرفضان `TEACHER` بالكامل** (`VIEW` غير مسموح لـ `TEACHER` — موثق في `LocalPermissionPolicy.kt:167-175, 203-225`).
- `LocalDashboardRepository` (574 سطراً): يراقب `observeDashboard(schoolId, actorRole)` ويعيد أعداداً وملخصات على مستوى المدرسة كاملة لدور `TEACHER`.
- `AnalyticsDataQualityRepository` (570 سطراً): **يرفض `TEACHER` بالكامل** (`ANALYTICS_DATA_QUALITY.VIEW` محصور بـ `PRINCIPAL`, `VICE_PRINCIPAL`, `TECH_ADMIN`).

### 6. `LocalPermissionPolicy` وآلية `authGuard`
- `LocalAuthorizationGuard.check(actorRole, module, action)` (`LocalRepositoryBase.kt:119-127`) يفحص **الدور فقط** (`SchoolRole`) دون معرفة `actorProfileId` أو `teacherId` أو `sectionId`.
- `CalendarTasksPermissionRules` (`CalendarTasksPermissionRules.kt:14-116`) مثال قائم في المشروع لتوسيع قواعد الصلاحيات الدقيقة فوق `LocalPermissionPolicy` داخل طبقة المستودع — وهو نفس النمط المعماري الأنسب لبناء `TeacherScopeGuard` / `TeacherScopeResolver`.

### 7. مخطط Schema v6 وملفات Migration والاختبارات
- `LocalSchoolDatabase.kt`: `SCHEMA_VERSION = 6`، `exportSchema = true`، `PRAGMA foreign_keys = ON` في `onOpen` (سطر 75)، بدون `fallbackToDestructiveMigration()`.
- `LocalSchoolMigrations.kt` (739 سطراً): يضم `MIGRATION_1_2` حتى `MIGRATION_5_6`.
- لقطات المخطط موجودة في `app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/` (`1.json` .. `6.json`).
- **الجداول التي تحمل FK يشير إلى `local_staff_profiles(id)` بقاعدة `ON DELETE RESTRICT`:**
  1. `local_school_tasks.assigneeProfileId` (`LocalSchoolMigrations.kt:401`)
  2. `local_office_documents.assignedProfileId` (`LocalSchoolMigrations.kt:672`)
- **اختبارات الترحيل القائمة:** `LocalSchoolDatabaseAndMigrationTest.kt` (753 سطراً، يتحقق من المخططات المصدّرة JSON و`PRAGMA foreign_keys = ON` وبيانات الجداول المحفوظة) و`P27FinalIntegrationTest.kt`.

---

## ثانياً: تصميم Schema v7 ومقارنة الخيارات

### 1. مقارنة خياري ربط `LocalStaffProfileEntity` بالمعلم

| المعيار | **الخيار A (الموصى به): جدول ربط `local_staff_teacher_links`** | الخيار B: عمود `teacherId: String?` داخل `local_staff_profiles` |
| :--- | :--- | :--- |
| **أمان الترحيل `v6 → v7`** | **ممتاز:** `CREATE TABLE` فقط دون أي `DROP TABLE` أو نسخ صفوف `local_staff_profiles`. | **متوسط/حساس:** يتطلب إعادة بناء جدول `local_staff_profiles` مع وجود قيود `RESTRICT` من `local_school_tasks` و`local_office_documents`. (ملاحظة SQLite: `PRAGMA foreign_keys = OFF` لا يعمل داخل Transaction في Room!) |
| **دعم الملفات غير المرتبطة (مدير/محاسب/إداري/تقني/معلم قديم)** | طبيعي (`0` صف في الجدول)؛ لا أعمدة `NULL` فارغة في صفوف الموظفين. | عمود `teacherId = NULL` لمعظم الموظفين. |
| **قيود `UNIQUE` و`FK` (`0..1 ↔ 0..1`)** | `PK(profileId)` + `UNIQUE(teacherId)` + `FK` لكل من `schoolId`, `profileId`, `teacherId`. | يحتاج فهرساً فريداً `UNIQUE(teacherId)` + `FK(teacherId)`. |
| **توثيق من قام بالربط ومتى** | مدمج (`linkedAtEpochMs`, `linkedByProfileId`). | يتطلب عمودين إضافيين أو الاعتماد على Audit Log فقط. |
| **دعم عدة معلمين لنفس المدرسة** | مع `DROP INDEX` + `CREATE INDEX` غير فريد على `(schoolId, roleName)`. | نفس الإجراء. |

**القرار المعماري المقترح:** **الخيار A — جدول `local_staff_teacher_links` + فكّ التفرد عن `(schoolId, roleName)`.**

### 2. هل `teacherId` / الربط اختياري أم إلزامي؟
- **اختياري على مستوى قاعدة البيانات (0..1 لكل ملف):** لأن الملفات غير التعليمية (`PRINCIPAL`, `VICE_PRINCIPAL`, `ADMIN_STAFF`, `ACCOUNTANT`, `TECH_ADMIN`) ليست معلمين ولا يجوز ربطها بسجل معلم، ولأن قواعد البيانات المرقّاة من v6 قد تحتوي ملفات `TEACHER` قديمة بلا ربط مؤكد.
- **إلزامي منطقياً للوصول داخل المستودع بالنسبة لدور `TEACHER` (Fail-Closed):** أي ملف بدور `TEACHER` بدون صف فعّال في `local_staff_teacher_links` لا يُمنح أي وصول واسع، بل تُرجع القراءات قائمة فارغة مرفقة بحالة «حساب المعلم غير مرتبط بسجل معلم» وتُرفض الكتابات بنتيجة `Denied` أو `ValidationError` مع قيد تدقيق.

### 3. تفاصيل الكيان الجديد والقيود (Schema v7)

**أ) جدول جديد `local_staff_teacher_links`:**
- `profileId: String` — **`PRIMARY KEY`** + `FOREIGN KEY(profileId) REFERENCES local_staff_profiles(id) ON UPDATE NO ACTION ON DELETE RESTRICT` (يضمن أن كل ملف يرتبط بمعلم واحد كحد أقصى).
- `schoolId: String` — `NOT NULL` + `FOREIGN KEY(schoolId) REFERENCES local_schools(id) ON UPDATE NO ACTION ON DELETE RESTRICT`.
- `teacherId: String` — `NOT NULL` + `UNIQUE` + `FOREIGN KEY(teacherId) REFERENCES local_teachers(id) ON UPDATE NO ACTION ON DELETE RESTRICT` (يضمن أن كل معلم يرتبط بملف موظف واحد كحد أقصى).
- `linkedByProfileId: String?` — `NULL` مسموح للترحيل/البذور النظامية فقط، أو معرّف المدير الذي أنشأ الربط (FK اختياري إلى `local_staff_profiles(id)` `ON DELETE RESTRICT` عند التوفر).
- `linkedAtEpochMs: Long` — `NOT NULL`.
- **الفهارس:**
  - `UNIQUE INDEX index_local_staff_teacher_links_teacherId (teacherId)`
  - `INDEX index_local_staff_teacher_links_schoolId (schoolId)`
  - `INDEX index_local_staff_teacher_links_schoolId_teacherId (schoolId, teacherId)`

**ب) تعديل فهرس `local_staff_profiles` فقط (دون حذف أو تعديل أعمدة):**
- استبدال `Index(value = ["schoolId", "roleName"], unique = true)` (`LocalSchoolEntities.kt:79`) بـ `Index(value = ["schoolId", "roleName"], unique = false)`.
- *ضبط الأعمال:* منع إنشاء أكثر من `PRINCIPAL` في نفس المدرسة يُحفظ كقاعدة منطقية في طبقة الإدارة (أو فحص DAO)، بينما يُسمح بتعدد `TEACHER` (وبقية الأدوار إن احتاجت المدرسة).

**ج) قيد توافق المدرسة والدور (تفرضه طبقة Repository لأن SQLite FK لا يغطي الأعمدة المشتركة تلقائياً):**
عند إنشاء/تعديل رابط في `local_staff_teacher_links`:
1. `profile.schoolId == schoolId` و`teacher.schoolId == schoolId` و`profile.isActive == true`.
2. `profile.roleName == SchoolRole.TEACHER.name` (يُمنع ربط مدير أو محاسب أو مسؤول تقني بسجل معلم في هذه المرحلة).
3. `!teacher.isArchived` (يُمنع ربط ملف بمعلم مؤرشف).
4. الصلاحية: ربط وفك ربط ملف المعلم محصور بـ **`PRINCIPAL` فقط** (وتُسجل العملية في `local_audit_logs`).

### 4. مخطط العلاقات قبل وبعد Schema v7

**قبل (Schema v6 — هوية المعلم مقطوعة):**
```
local_schools ──┬── local_staff_profiles (UNIQUE: schoolId, roleName)  <── [FK] local_school_tasks.assigneeProfileId
                │                                                      <── [FK] local_office_documents.assignedProfileId
                │        (❌ لا يوجد أي رابط!)
                │
                ├── local_teachers
                │        └── local_teacher_assignments ──┬── local_sections
                │                                        ├── local_subjects
                │                                        └── local_academic_years
                └── local_students / local_attendance_records / local_exams / ...
```

**بعد (Schema v7 — سلسلة هوية صريحة وموثّقة):**
```
local_schools ──┬── local_staff_profiles (NON-UNIQUE: schoolId, roleName)
                │        │  ▲
                │        │  └── [FK RESTRICT] local_school_tasks / local_office_documents (دون مساس!)
                │        │
                │        └── 0..1 [PK+FK RESTRICT] local_staff_teacher_links (schoolId, linkedByProfileId, linkedAtEpochMs)
                │                                          │
                │                                          └── 0..1 [UNIQUE+FK RESTRICT]
                │                                                    │
                ├── local_teachers ◄─────────────────────────────────┘
                │        └── local_teacher_assignments ──┬── local_sections
                │                                        ├── local_subjects
                │                                        └── local_academic_years
                └── local_students / local_attendance_records / local_exams / ...
```

### 5. تفاصيل `MIGRATION_6_7` الآمنة (دون حذف أو فقدان أي بيانات)
1. **عدم تعديل أو إسقاط** `local_staff_profiles` أو `local_teachers` أو `local_teacher_assignments` أو `local_school_tasks` أو `local_office_documents`.
2. **أوامر SQL الدقيقة للترحيل `6 → 7`:**
```sql
CREATE TABLE IF NOT EXISTS `local_staff_teacher_links` (
  `profileId` TEXT NOT NULL,
  `schoolId` TEXT NOT NULL,
  `teacherId` TEXT NOT NULL,
  `linkedByProfileId` TEXT,
  `linkedAtEpochMs` INTEGER NOT NULL,
  PRIMARY KEY(`profileId`),
  FOREIGN KEY(`profileId`) REFERENCES `local_staff_profiles`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
  FOREIGN KEY(`schoolId`) REFERENCES `local_schools`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
  FOREIGN KEY(`teacherId`) REFERENCES `local_teachers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
  FOREIGN KEY(`linkedByProfileId`) REFERENCES `local_staff_profiles`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS `index_local_staff_teacher_links_schoolId`
  ON `local_staff_teacher_links` (`schoolId`);
CREATE UNIQUE INDEX IF NOT EXISTS `index_local_staff_teacher_links_teacherId`
  ON `local_staff_teacher_links` (`teacherId`);
CREATE INDEX IF NOT EXISTS `index_local_staff_teacher_links_schoolId_teacherId`
  ON `local_staff_teacher_links` (`schoolId`, `teacherId`);
CREATE INDEX IF NOT EXISTS `index_local_staff_teacher_links_linkedByProfileId`
  ON `local_staff_teacher_links` (`linkedByProfileId`);

DROP INDEX IF EXISTS `index_local_staff_profiles_schoolId_roleName`;
CREATE INDEX IF NOT EXISTS `index_local_staff_profiles_schoolId_roleName`
  ON `local_staff_profiles` (`schoolId`, `roleName`);
```
3. **ممنوع الربط التخميني داخل `MIGRATION_6_7`:** لا يُنفَّذ أي `INSERT` يطابق `displayName` مع `fullName` داخل الترحيل الآلي! جميع ملفات `TEACHER` الموجودة قبل الترقية تبقى **غير مرتبطة (`Fail-Closed`)** حتى يتم ربطها صراحة من المدير أو عبر بذور التحديث الصريح لبيانات Demo.
4. **معالجة البيانات القديمة المرقّاة:**
   - المستخدمون غير المعلمين: يعملون فوراً بلا أي تغيير.
   - ملفات `TEACHER` القديمة بلا رابط: تُعرَض لها رسالة واضحة بأن الحساب غير مرتبط بسجل معلم ويلزم ربطه من إدارة المدرسة.
   - في بيئة Demo فقط: يمكن إضافة Seeder مستقل (`seedKey = "iraqi_demo_p32_teacher_links_v1"`) يتحقق صراحة من وجود **كلا** `profile_demo_teacher` (`id = "profile_demo_teacher"`, `schoolId = DEMO_SCHOOL_ID`, `roleName = "TEACHER"`) **و** `tchr_demo_01` (`id = "tchr_demo_01"`, `schoolId = DEMO_SCHOOL_ID`) — وإن تحققا معاً، ينشئ رابطهما الصريح مرة واحدة فقط.

### 6. تحديث `IraqiDemoSchoolSeeder` (والمعلم الثاني للاختبار)
- في `IraqiDemoSchoolSeeder` / بذور `P3.2` الجديدة (مع الحفاظ على `SEED_KEY_V1` للترقيات):
  - **ربط صريح 1:** `profile_demo_teacher` («أ. علي الحسيني (تجريبي)») ↔ `tchr_demo_01` (`TCH-DEMO-01`، الرياضيات: `sec_demo_i1_a` و`sec_demo_s4_a`).
  - **ملف معلم ثانٍ مقترح للـ Demo/Testing (اختياري بعد موافقة المالك):** إضافة `profile_demo_teacher_2` («أ. زينب التميمي (تجريبي)»، `roleName = TEACHER`) مربوطاً صراحةً بـ `tchr_demo_02` (`TCH-DEMO-02`، اللغة العربية: `sec_demo_p1_a` و`sec_demo_p6_a`) — لكي يتمكن المالك والمختبرون من التبديل بين معلمين اثنين والتحقق بصرياً من العزل الفعلي بين شعب مختلف!
  - **عدم ربط `tchr_demo_03` (`ON_LEAVE`) و`tchr_demo_04` تلقائياً** إلا بقرار صريح.
- **ملاحظة:** لن تُعدَّل قيم `recordedByProfileId` في سجلات `P23AcademicRecordsDemoSeeder` القديمة تلقائياً في Migration؛ لكن في البذور الجديدة/الاختبارات يجب استخدام `profile_demo_teacher` و`profile_demo_teacher_2` الصحيحَين.

---

## ثالثاً: تحديد نطاق عزل `TEACHER` (Strict Repository-Level Isolation)

### تعريف النطاق الفعّال (`TeacherScope`)
بواسطة مكون مركزي مشترك (مثلاً `TeacherScopeResolver` يُستخدم في المستودعات):
```
when (actorRole) {
  PRINCIPAL, VICE_PRINCIPAL -> FullSchoolScope (ضمن صلاحية كل وحدة)
  TEACHER -> {
    1. استعلام local_staff_teacher_links حيث profileId = actorProfileId AND schoolId = schoolId
    2. إن لم يوجد الرابط أو كان الملف غير نشط أو المعلم مؤرشفاً -> EmptyBlockedScope(reasonAr)
    3. استعلام local_teacher_assignments حيث schoolId = schoolId AND teacherId = linkedTeacherId
       (ويمكن تقييده بالعام الدراسي الحالي أو تمرير academicYearId — قرار مطلوب من المالك!)
    4. assignedSectionIds = Set<String>
       assignedSubjectIds = Set<String>
       assignedPairs = Set<Pair<sectionId, subjectId>>
  }
  ADMIN_STAFF, ACCOUNTANT, TECH_ADMIN -> بلا أي توسيع أو منح صلاحية جديدة (تبقى LocalPermissionPolicy كما هي)
}
```

### قواعد العزل المطلوبة لدور `TEACHER`
1. **قراءة الشعب:** الشعب الموجودة في `assignedSectionIds` فقط (ويُستبعد ما عداها داخل المستودع قبل وصولها للواجهة).
2. **قراءة الطلاب:** الطلاب الذين `student.sectionId in assignedSectionIds` فقط (تطبيق داخل `StudentManagementRepository.observeStudents` و`getStudentById`؛ محاولة قراءة طالب خارج النطاق تعيد `Denied` أو `NotFound` وتسجل رفضاً في `local_audit_logs`).
3. **قراءة المواد والإسنادات:** عبر دالة جديدة مخصصة `observeMyTeachingAssignments(schoolId, actorRole, actorProfileId)` تُعيد إسنادات `linkedTeacherId` ومواده المرتبطة فقط — **دون منح `TEACHER` صلاحية `TEACHER_MANAGEMENT.VIEW` العامة** (تبقى بيانات بقية المعلمين وهواتفهم ورواتبهم/رموزهم محجوبة!).
4. **قراءة الحضور:** السجلات التي `record.sectionId in assignedSectionIds` فقط داخل `AttendanceRepository.observeAttendanceRecords`.
5. **إنشاء وتعديل الحضور (والحضور الجماعي لاحقاً في P3.3):**
   - `recordAttendance`: يفحص `sectionId in assignedSectionIds` و`student.sectionId in assignedSectionIds` (غير ذلك → `LocalRepositoryResult.Denied` + قيد تدقيق `allowed = false`).
   - `updateAttendanceRecord`: يفحص `existing.sectionId in assignedSectionIds` (غير ذلك → `Denied` + قيد تدقيق `allowed = false`).
   - `deleteAttendanceRecord`: يبقى محظوراً لغير `PRINCIPAL`.
6. **المنع في Repository وليس UI فقط:** جميع دوال القراءة والكتابة المستهدفة يجب أن تستقبل `actorProfileId: String` (يُلزم التحقق من عدم تمرير `""` أو معرف وهمي لدور `TEACHER` → يُرفض فوراً `Fail-Closed`).
7. **عدم منح `TECH_ADMIN` أو أي دور آخر صلاحيات إضافية:** `LocalPermissionPolicy.kt` لا يُمنح فيه أي إذن جديد لأي دور.
8. **حفظ صلاحيات `PRINCIPAL` و`VICE_PRINCIPAL`:** يحتفظان بالرؤية الكاملة والإدارة ضمن حدود `LocalPermissionPolicy` الحالية.
9. **معالجة `ON_LEAVE`:** المعلم بحالة `TeacherEmploymentStatus.ON_LEAVE` (`tchr_demo_03`): نوصي بقرار صريح من المالك هل يُسمح له بالقراءة فقط أم يُحجب مؤقتاً عن الكتابة (نوصي بمنع الكتابة مع إبقاء القراءة أو حسب السياسة الإدارية).

---

## رابعاً: تحليل أثر التغيير على بقية أقسام النظام

| القسم | هل يحتاج عزل معلم؟ | التغيير المطلوب بدقة | ملاحظات / قرارات دقيقة |
| :--- | :--- | :--- | :--- |
| **1. `School Management`** | **جزئي (قائمة الشعب والمواد في السياق التعليمي فقط)** | `observeSchoolAdminSnapshot` يقبل `actorProfileId`؛ لدور `TEACHER` تُرشّح `sections` و`subjects` و`gradeLevels` للعرض ضمن إسناداته فقط (تبقى إعدادات المدرسة والسنوات الدراسية للعرض). | لا تتغير صلاحيات التعديل (`PRINCIPAL` فقط). |
| **2. `Student Management`** | **نعم — إلزامي** | `observeStudents` و`getStudentById` يقبلان `actorProfileId` ويرشّحان الطلاب بـ `sectionId in assignedSectionIds` لدور `TEACHER`. | `CREATE`/`UPDATE`/`ARCHIVE`/`DELETE` مرفوضة أصلاً لـ `TEACHER` في `LocalPermissionPolicy`. |
| **3. `Teacher Management`** | **نعم — دالة مخصصة فقط** | إبقاء `observeTeachers` مغلقاً لـ `TEACHER` كما هو! وإضافة `observeMyTeachingAssignments` (للمعلم لقراءة إسناداته الخاصة فقط) + دوال `linkTeacherProfile` / `unlinkTeacherProfile` محصورة بـ `PRINCIPAL` فقط. | `TECH_ADMIN` يبقى على عرض القائمة فقط دون ربط/تعديل. |
| **4. `Attendance & Absence`** | **نعم — إلزامي (قراءة + كتابة)** | `observeAttendanceRecords` + `recordAttendance` + `updateAttendanceRecord` (وكذلك `recordBulkAttendance` في المرحلة التالية) تفرض `sectionId in assignedSectionIds` وتسجل محاولات الوصول خارج النطاق كـ `Denied`. | **تنبيه:** `P23AcademicRecordsDemoSeeder` فيه `att_demo_01..04` خارج شعب `tchr_demo_01`. |
| **5. `Grades & Exams`** | **نعم — إلزامي (بالمادة + الشعبة!)** | في `GradesExamsRepository`، **تقييد `TEACHER` بزوج `(sectionId, subjectId) in assignedPairs`** وليس `sectionId` فقط! لأن `exam_demo_sci_draft` في نفس شعبة `tchr_demo_01` (`sec_demo_i1_a`) لكن لمادة أخرى (`subj_demo_sci` التابعة لـ `tchr_demo_04`)! | **دون تغيير** قرارات P1.8 الخاصة بسير العمل (`DRAFT → UNDER_REVIEW → APPROVED_LOCKED`). |
| **6. `Calendar & Tasks`** | **جزئي (تحسين هوية المهمة)** | التقويم المدرسي العام يبقى مرئياً للمعلم (فعاليات المدرسة والعطل)، أما `EXAM_DEADLINE` والأحداث المربوطة بـ `sectionId != null` فتُقيّد بنطاق `assignedSectionIds`. في `SchoolTaskRepository.kt:61`: يُحسَّن الشرط من `assigneeRole == actorRole.name` إلى **`assigneeProfileId == actorProfileId || createdByProfileId == actorProfileId`** لمنع رؤية مهام معلم آخر! | يوقف تسرب المهام بين معلمين اثنين. |
| **7. `Educational Tools`** | **نعم — إلزامي** | `observeToolsSnapshot`: الملاحظات الصفية (`classroomNotes`) تُقيّد بـ `(sectionId, subjectId) in assignedPairs`؛ خطط الدروس (`lessonPlans`) تُقيّد بـ `createdByProfileId == actorProfileId` أو `(sectionId, subjectId)` مسندة؛ بنك الأسئلة (`questions`) يُقيّد بـ `subjectId in assignedSubjectIds` أو `createdByProfileId == actorProfileId`. ومنع `createClassroomNote` خارج النطاق. | يحمي خصوصية ملاحظات طلاب الشعب الأخرى. |
| **8. `Digital Office`** | **لا** | `TEACHER` **مرفوض تماماً** في `LocalPermissionPolicy.kt:203-225`. | لا تغيير. |
| **9. `Financial Management`** | **لا** | `TEACHER` **مرفوض تماماً** في `LocalPermissionPolicy.kt:167-175`. | لا تغيير. |
| **10. `Analytics & Data Quality`** | **لا** | `TEACHER` **مرفوض تماماً** في `LocalPermissionPolicy.kt:227-242`. | لا تغيير. |
| **11. `LocalDashboardRepository`** | **نعم — إلزامي** | تمرير `actorProfileId` إلى `observeDashboard`؛ لدور `TEACHER` تُحسب أعداد الطلاب والحضور والامتحانات والأدوات التعليمية من نطاق المعلم فقط (وليس إجمالي المدرسة!). | يمنع تسريب أعداد أو تنبيهات شعب أخرى في الشاشة الرئيسية. |

---

## خامساً: الاختبارات المتأثرة وخطة الاختبارات المطلوبة

### اختبارات حالية ستتأثر ويجب تحديثها أثناء التنفيذ (اكتشاف مهم)
1. **`P16AAttendanceUiTest.kt`:**
   - السطر 162 (`"prof_t"`) والسطر 189–207 (`"prof_t"` ويضغط `sec_demo_p1_a`) — سيفشلان حتماً بعد تفعيل `Fail-Closed` ما لم يُربط `profileId` بمعلم مسند إلى `sec_demo_p1_a` (`tchr_demo_02`)!
2. **`P161DailyOperationsIntegrityAuditTest.kt`:**
   - السطر 253 (`att_03_fastEntryScaleWith35Students...`) يستخدم `TEACHER` على أول شعبة غير مؤرشفة؛ سيتطلب رابطاً صريحاً بين `teacherId` والشعبة.
3. **الاختبارات التي تستدعي `observeAttendanceRecords(schoolId, role)` أو `observeStudents(schoolId, role)` أو `observeExams(schoolId, role)`:**
   - يُنصح بإبقاء المعامل الجديد `actorProfileId: String? = null` أثناء التصميم النهائي أو تحديث جميع نقاط الاستدعاء صراحة؛ **مع فرض قاعدة أمان حاسمة: إذا كان `actorRole == TEACHER` و`actorProfileId.isNullOrBlank()` → Fail-Closed (`Denied` / قائمة فارغة) أبداً لا وصول واسع!**

### خطة الاختبارات الجديدة ومعايير القبول (P3.2 Acceptance Tests)
1. **اختبار الترحيل `MIGRATION_6_7` على `6.json` المصدّرة:**
   - إنشاء قاعدة بيانات v6 حقيقية تحوي صفوفاً في `local_schools`, `local_staff_profiles` (بما فيها ملف `TEACHER` قديم), `local_teachers`, `local_teacher_assignments`, `local_school_tasks` (بمفتاح أجنبي إلى `local_staff_profiles`), و`local_office_documents` (بمفتاح أجنبي إلى `local_staff_profiles`).
   - تنفيذ `MIGRATION_6_7` والتحقق من:
     - حفظ جميع الصفوف دون فقدان أو تغيير حرفي.
     - عمل `PRAGMA foreign_keys = ON` و`PRAGMA foreign_key_check` بصفر مخالفات.
     - رفض إدراج رابط يتيم أو مكرر (`UNIQUE(teacherId)` و`PK(profileId)`).
     - إمكانية إدراج ملف `TEACHER` ثانٍ في نفس المدرسة دون خطأ `UNIQUE`.
     - بقاء ملف `TEACHER` القديم غير مرتبط (عدم حدوث ربط تخميني!).
2. **اختبار ربط المعلمين بملفاتهم الصحيحة:**
   - ربط `profile_demo_teacher` بـ `tchr_demo_01` و`profile_demo_teacher_2` بـ `tchr_demo_02` عبر Seeder / Repository.
   - رفض ربط `PRINCIPAL` أو `TECH_ADMIN` أو `ACCOUNTANT` بسجل معلم.
   - رفض ربط ملف من مدرسة `A` بمعلم من مدرسة `B`.
   - رفض ربط معلم مؤرشف، ومنع غير `PRINCIPAL` من الربط أو فكه.
3. **اختبار عزل معلمين اثنين (Teacher A vs Teacher B):**
   - `Teacher A` (`tchr_demo_01`: `sec_demo_i1_a` + `sec_demo_s4_a`, `MATH`):
     - يقرأ شعب `i1_a`, `s4_a` فقط (لا يرى `p1_a`, `p1_b`, `p6_a`, `i1_b`).
     - يقرأ طلاب `i1_a`, `s4_a` فقط (`std_demo_05`, `std_demo_06`, `std_demo_08`).
     - يقرأ ويسجل ويعدل حضور `i1_a` و`s4_a` بنجاح.
     - يُرفض (`Denied` + قيد تدقيق `allowed = false`) عند محاولة قراءة طالب أو تسجيل/تعديل حضور أو امتحان أو ملاحظة صفية في `sec_demo_p1_a` (شعبة المعلم B)!
     - يرى `exam_demo_math_locked` ولا يرى `exam_demo_sci_draft` (نفس الشعبة `i1_a` ولكن مادة أخرى!).
   - `Teacher B` (`tchr_demo_02`: `sec_demo_p1_a` + `sec_demo_p6_a`, `ARAB`):
     - يرى طلابه وحضوره وامتحانه العربي فقط، ويُرفض على شعب المعلم A.
4. **اختبار الملفات غير المرتبطة (`Unlinked TEACHER`):**
   - ملف `TEACHER` بلا رابط: قوائم فارغة في الشعب والطلاب والحضور والامتحانات ولوحة التحكم، و`Denied` عند أي محاولة إنشاء/تعديل مع قيد تدقيق واضح.
5. **مصفوفة RBAC للأدوار الستة + عدم تأثر الأدوار الأخرى:**
   - التحقق أن `PRINCIPAL` و`VICE_PRINCIPAL` و`ADMIN_STAFF` و`ACCOUNTANT` و`TECH_ADMIN` يحتفظون بنفس سلوكهم وصلاحياتهم حرفياً دون أي زيادة لـ `TECH_ADMIN` أو نقص لـ `PRINCIPAL`/`VICE_PRINCIPAL`.
6. **اختبار استمرارية البيانات وإعادة فتح قاعدة البيانات:**
   - إغلاق `LocalSchoolDatabase` وإعادة فتحها من القرص والتحقق من بقاء الروابط والبيانات ونطاق العزل كما هو.
7. **اختبار تبديل الملفات في `LocalFoundationViewModel`:**
   - التبديل من `Teacher A` إلى `Teacher B` يبدّل `activeProfileId` ويمسح لوحة التحكم السابقة ويعيد تحميل نطاق `Teacher B` فقط دون تسرب مؤقت لبيانات `Teacher A`.

---

## سادساً: الملفات المتوقع تعديلها مستقبلاً (عند الموافقة)

| الملف | نوع التغيير | الغرض |
| :--- | :--- | :--- |
| `local/data/db/LocalSchoolEntities.kt` | تعديل محدود | إزالة `unique = true` من `(schoolId, roleName)` + إضافة `LocalStaffTeacherLinkEntity`. |
| `local/data/db/LocalSchoolDatabase.kt` | تعديل محدود | رفع `SCHEMA_VERSION` إلى `7` وتسجيل الكيان الجديد و`MIGRATION_6_7`. |
| `local/data/db/LocalSchoolMigrations.kt` | إضافة | إضافة `MIGRATION_6_7` + إدراجها في `ALL_MIGRATIONS` (تصدير `7.json`). |
| `local/data/db/LocalSchoolDao.kt` | إضافة استعلامات | استعلامات `local_staff_teacher_links` + `getStaffProfileById`، وتوسيع استبدال `getStaffProfileByRole`. |
| `local/data/db/LocalP22Daos.kt` | إضافة استعلامات | `observeAssignmentsForTeacher` / `getAssignmentsForTeacher`. |
| `local/security/TeacherScopeResolver.kt` | ملف جديد | مكوّن مشترك يحسب `TeacherScope` (`FullSchool` / `Scoped` / `Blocked`). |
| `local/data/seed/IraqiDemoSchoolSeeder.kt` (+ Seeder مستقل للربط) | تعديل محدود / إضافة | ربط صريح `profile_demo_teacher ↔ tchr_demo_01` + ملف معلم ثانٍ `profile_demo_teacher_2 ↔ tchr_demo_02` (بعد موافقة المالك). |
| `local/data/repository/AttendanceRepository.kt` | تعديل متوسط | فرض `TeacherScope` على القراءة والإنشاء والتعديل. |
| `local/data/repository/StudentManagementRepository.kt` | تعديل محدود | فرض `TeacherScope` على `observeStudents` و`getStudentById`. |
| `local/data/repository/SchoolAdminRepository.kt` | تعديل محدود | ترشيح `sections`/`subjects`/`gradeLevels` في `observeSchoolAdminSnapshot` لـ `TEACHER`. |
| `local/data/repository/TeacherManagementRepository.kt` | تعديل متوسط | `observeMyTeachingAssignments` + دوال ربط/فك ربط `PRINCIPAL`. |
| `local/data/repository/GradesExamsRepository.kt` | تعديل متوسط | فرض `assignedPairs` على `TEACHER` دون تغيير سير عمل P1.8. |
| `local/data/repository/EducationalToolsRepository.kt` | تعديل متوسط | فرض النطاق على الملاحظات الصفية والخطط وبنك الأسئلة. |
| `local/data/repository/SchoolTaskRepository.kt` | تعديل محدود | مطابقة `assigneeProfileId`/`createdByProfileId` عند تعدد المعلمين. |
| `local/data/repository/CalendarRepository.kt` | تعديل محدود | تقييد الأحداث المرتبطة بـ `sectionId` و`EXAM_DEADLINE` لـ `TEACHER`. |
| `local/data/repository/LocalDashboardRepository.kt` | تعديل متوسط | تمرير `actorProfileId` وحساب ملخص المعلم من نطاقه فقط. |
| `local/ui/LocalFoundationViewModel.kt` + `LocalRoleProfile` | تعديل محدود | مطابقة `activeProfile` بـ `activeProfileId` + `switchProfile(profileId)`. |
| `AttendanceViewModel` / `GradesExamsViewModel` / `StudentManagementViewModel` / `EducationalToolsViewModel` / `SchoolAdminViewModel` / `CalendarTasksViewModel` | تعديل محدود | تمرير `session.activeProfileId` للمستودعات ومفاتيح `distinctUntilChanged` تشمل `activeProfileId`. |
| واجهة إدارة ربط المعلم (ضمن `TeacherManagementScreen` أو `SchoolAdminScreen`) | تعديل محدود | زر ربط/فك ربط ملف المعلم للمدير فقط + بطاقة حالة للمعلم غير المرتبط. |
| ملفات الاختبار (`LocalSchoolDatabaseAndMigrationTest`, `P16AAttendanceUiTest`, `P161DailyOperationsIntegrityAuditTest`, `P32TeacherIsolationTest` جديد) | تعديل / إضافة | تغطية جميع معايير القبول. |

*(لا حاجة لتعديل: `FinancialRepository.kt`, `DigitalOfficeRepository.kt`, `AnalyticsDataQualityRepository.kt`, أو منح أي صلاحية جديدة في `LocalPermissionPolicy.kt`.)*

---

## سابعاً: المخاطر والحالات الحدية (Risks & Edge Cases)

1. **تسريب عبر `distinctUntilChanged()` في تدفقات ViewModel:** إذا ظل `ViewModel` يراقب `(schoolId, role)` فقط دون `activeProfileId`، فإن التبديل من `Teacher A` إلى `Teacher B` قد لا يُعيد الاشتراك في المستودع! **يجب تضمين `activeProfileId` في مفتاح `distinctUntilChanged` لكل تدفق متأثر.**
2. **معلم مرتبط بدون أي إسنادات حالية:** يبقى في `EmptyBlockedScope` (أو قوائم فارغة مع رسالة «لا توجد شعب مسندة إليك حالياً في العام الدراسي الحالي»).
3. **إلغاء إسناد شعبة أثناء جلسة نشطة:** لأن التدفق `Flow` يتحدث تلقائياً من `local_teacher_assignments`، تُسحب الشعبة فوراً من واجهة المعلم وتُرفض أي محاولة حفظ متأخرة في المستودع.
4. **معلم في إجازة (`ON_LEAVE`) أو مؤرشف (`isArchived`):** `tchr_demo_03` بحالة `ON_LEAVE`؛ يجب تحديد سياسة صريحة (مؤرشف = حجب كامل؛ `ON_LEAVE` = منع الكتابة أو حجب كامل حسب قرار المالك).
5. **نفس الشعبة، مادة مختلفة (التداخل بين معلمين):** معلم الرياضيات (`tchr_demo_01`) ومعلم العلوم (`tchr_demo_04`) يشتركان في `sec_demo_i1_a`! هذا يعني:
   - في **الحضور اليومي** (لكل شعبة/يوم): كلاهما مسند للشعبة، فهل يُسمح لكليهما برصد حضور الشعبة؟ نعم طالما العزل على مستوى الشعبة.
   - في **الدرجات والملاحظات الصفية**: **يجب العزل بزوج `(sectionId, subjectId)`** وليس `sectionId` فقط!
6. **العام الدراسي غير الحالي:** هل يرى المعلم إسنادات أعوام سابقة مؤرشفة أم العام الدراسي الحالي فقط؟ (نوصي بالعام الدراسي غير المؤرشف / الحالي افتراضياً).
7. **حذف معلم أو ملف موظف مرتبط:** محمي بـ `ON DELETE RESTRICT` على `local_staff_teacher_links`؛ يجب إظهار رسالة عربية واضحة في `TeacherManagementRepository.deleteTeacher` ترشد لفك الربط أو الأرشفة (توافقاً مع `A1`).
8. **حدود نموذج الأمان المحلي (Local-First Disclaimer):** هذا التصميم يحقق عزلاً حقيقياً وموثوقاً داخل طبقة البيانات والمستودعات للتطبيق المحلي، لكنه **لا يغني عن مصادقة وخادم آمن** عند الانتقال للإنتاج السحابي (كما هو موثق في `LocalPermissionPolicy.kt:13-16`).

---

## ثامناً: تقدير الجهد الواقعي وتقسيم التنفيذ إلى حزم صغيرة

| الحزمة | النطاق | الجهد المقدر | الاعتمادية |
| :--- | :--- | :--- | :--- |
| **P3.2.1 — Schema v7 + `MIGRATION_6_7` + `TeacherScopeResolver`** | `LocalStaffTeacherLinkEntity` + فك `UNIQUE(schoolId, roleName)` + `MIGRATION_6_7` + `7.json` + استعلامات DAO + `TeacherScopeResolver` + Seeder الربط الصريح + اختبارات الترحيل والروابط | **5–6 ساعات** | موافقة المالك |
| **P3.2.2 — عزل المستودعات الأساسية + تحديث ViewModels** | `AttendanceRepository` + `StudentManagementRepository` + `SchoolAdminRepository` + `TeacherManagementRepository` (`observeMyTeachingAssignments` و`link`/`unlink`) + `LocalFoundationViewModel` (`activeProfileId` و`switchProfile`) + تحديث الاختبارات المتأثرة | **5–7 ساعات** | بعد P3.2.1 |
| **P3.2.3 — عزل الامتحانات والأدوات والمهام والتقويم ولوحة التحكم** | `GradesExamsRepository` (`assignedPairs`) + `EducationalToolsRepository` + `SchoolTaskRepository` (`profileId`) + `CalendarRepository` + `LocalDashboardRepository` + اختبارات العزل الشامل | **4–6 ساعات** | بعد P3.2.2 |
| **P3.2.4 — واجهة إدارة الربط (للمدير) والتدقيق النهائي** | حوار ربط/فك ربط المعلم للمدير فقط + بطاقة حالة للمعلم غير المرتبط + مبدّل معلم A/B في Demo Mode + تشغيل الحزمة الكاملة للاختبارات وتقرير الإغلاق | **2–3 ساعات** | بعد P3.2.3 |
| **الإجمالي الواقعي** | **عزل كامل ومُختبر من قاعدة البيانات حتى الواجهة** | **16–22 ساعة** | — |

*(بعد اكتمال P3.2، يصبح تنفيذ **P3.3 — الحضور الجماعي (Bulk Attendance)** آمناً بالكامل بجهد 12–16 ساعة كما قُدّر في `P3_1_BULK_ATTENDANCE_ARCHITECTURE_AUDIT.md`.)*

---

## تاسعاً: التوصية النهائية وقرارات المالك المطلوبة

### التوصية الهندسية النهائية
**نعم — التصميم المقترح (الخيار A: `local_staff_teacher_links` + Schema v7 + `TeacherScopeResolver` بنظام Fail-Closed) آمن، غير مدمر، وجاهز للتنفيذ** فور موافقة مالك المشروع على النقاط الست التالية:

1. **اعتماد الخيار A (`local_staff_teacher_links` + فك الفهرس الفريد `schoolId, roleName`)** بدلاً من إعادة بناء `local_staff_profiles`.
2. **نطاق `Grades & Exams` و`Educational Tools`:** اعتماد العزل بزوج **`(sectionId, subjectId)`** (وليس `sectionId` فقط) لمنع تداخل معلمَي مادتين مختلفتين داخل نفس الشعبة (`tchr_demo_01` و`tchr_demo_04` في `sec_demo_i1_a`).
3. **إضافة ملف معلم ثانٍ في Demo Mode:** الموافقة على إضافة `profile_demo_teacher_2` («أ. زينب التميمي») مربوطاً بـ `tchr_demo_02` لتمكين التحقق العملي من التبديل والعزل بين معلمين اثنين.
4. **حالة `ON_LEAVE` (`tchr_demo_03`):** منع الكتابة مع السماح بالقراءة ضمن شعبه، أم حجب كامل؟
5. **نطاق الأعوام الدراسية للمعلم:** تقييد إسنادات المعلم بالعام الدراسي الحالي غير المؤرشف فقط، أم شمول الأعوام السابقة؟
6. **بدء التنفيذ بحزمة `P3.2.1` فقط** والتحقق منها باختبارات الترحيل الحقيقية قبل الانتقال إلى `P3.2.2`.
