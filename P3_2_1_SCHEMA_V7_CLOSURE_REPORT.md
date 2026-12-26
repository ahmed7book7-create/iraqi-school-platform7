# P3.2.1 — تقرير إغلاق Schema v7 وMIGRATION_6_7 وTeacherScopeResolver

- **المشروع:** منصة المدرسة العراقية (`Iraqi School Platform` / `منصة المدرسة`)
- **الحزمة المنفّذة:** `P3.2.1 — Schema v7 + MIGRATION_6_7 + TeacherScopeResolver` (فقط)
- **تاريخ الإغلاق:** 2026-12-26
- **الحالة:** **مكتملة ومُحقَّقة باختبارات JVM/Robolectric المحلية** — ولم يتم بدء `P3.2.2` أو `P3.2.3` أو `P3.2.4`
- **تنويه بيئة الاختبار:** تم تنفيذ جميع الاختبارات محلياً عبر **Robolectric 4.16.1 (`@Config(sdk = [36])`)** وRoom على SQLite فعلي على القرص/الذاكرة. **لم يُنفَّذ اختبار على جهاز Android حقيقي أو Emulator.**

---

## 1. الملفات التي أُنشئت أو عُدّلت

### أ) ملفات أُنشئت (5 ملفات)
| الملف | الغرض |
| :--- | :--- |
| `app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/7.json` | لقطة مخطط Room المصدّرة آلياً عبر KSP للنسخة 7 (26 جدولاً) دون تعديل `1.json`–`6.json`. |
| `app/src/main/java/com/iraqischool/platform/local/security/TeacherScopeResolver.kt` | مكوّن مركزي بنظام `Fail-Closed` يحسب `TeacherScope` (`FullSchoolScope`, `RoleWithoutTeacherScope`, `Scoped`, `EmptyBlockedScope`). |
| `app/src/main/java/com/iraqischool/platform/local/security/StaffTeacherLinkManager.kt` | عمليات إدارية محققة للربط/فك الربط (`PRINCIPAL` فقط)، التحقق الصريح من تطابق المدرسة والدور وحالة التفعيل/الأرشفة، ومنع تكرار دور `PRINCIPAL` منطقياً. |
| `app/src/main/java/com/iraqischool/platform/local/data/seed/P32TeacherLinksDemoSeeder.kt` | Seeder مستقل ومتكرر بأمان (`idempotent`) لربط `profile_demo_teacher ↔ tchr_demo_01` وإنشاء/ربط `profile_demo_teacher_2 ↔ tchr_demo_02` دون ربط تخميني ودون لمس `tchr_demo_03` أو `tchr_demo_04`. |
| `app/src/test/java/com/iraqischool/platform/P321SchemaAndTeacherScopeTest.kt` | 8 اختبارات Robolectric تغطي Seeder والروابط والأمان و`TeacherScopeResolver`. |

### ب) ملفات عُدّلت (9 ملفات)
| الملف | ملخص التعديل |
| :--- | :--- |
| `app/src/main/java/com/iraqischool/platform/local/data/db/LocalSchoolEntities.kt` | تحويل `index_local_staff_profiles_schoolId_roleName` من `unique = true` إلى `unique = false` + إضافة الكيان `LocalStaffTeacherLinkEntity`. |
| `app/src/main/java/com/iraqischool/platform/local/data/db/LocalSchoolDatabase.kt` | إضافة `LocalStaffTeacherLinkEntity::class` ورفع `SCHEMA_VERSION` من `6` إلى `7`. |
| `app/src/main/java/com/iraqischool/platform/local/data/db/LocalSchoolMigrations.kt` | إضافة `MIGRATION_6_7` وإدراجها في `ALL_MIGRATIONS`. |
| `app/src/main/java/com/iraqischool/platform/local/data/db/LocalSchoolDao.kt` | إضافة استعلامات `local_staff_teacher_links`، `insertStaffProfile`، `countStaffProfilesByRole`، `getStaffProfileByIdAnySchool`، `getCurrentActiveAcademicYear` (بجانب `getStaffProfileById` الموجود مسبقاً). |
| `app/src/main/java/com/iraqischool/platform/local/data/db/LocalP22Daos.kt` | إضافة `getTeacherByIdAnySchool`، `getAssignmentsForTeacherInAcademicYear`، `observeAssignmentsForTeacherInAcademicYear` في `TeacherDao`. |
| `app/src/main/java/com/iraqischool/platform/local/ui/LocalAppContainer.kt` | إتاحة `p32TeacherLinksSeeder` و`teacherScopeResolver` فقط (دون تعديل أي مستودع حالي). |
| `app/src/main/java/com/iraqischool/platform/local/ui/LocalFoundationViewModel.kt` | تمرير `p32TeacherLinksSeeder` الاختياري واستدعاء `ensureSeeded` بعد `p26DemoSeeder` فقط (دون تعديل `activeProfile` أو `switchRole` أو لوحة التحكم). |
| `app/src/test/java/com/iraqischool/platform/LocalSchoolDatabaseAndMigrationTest.kt` | تحديث اختبار النسخة المستقبلية من `v7` إلى `v8` (مع بقاء تحقق `6.json` ذي الـ 25 جدولاً كما هو) + إضافة اختبار `MIGRATION_6_7` الشامل. |
| `app/src/test/java/com/iraqischool/platform/P27FinalIntegrationTest.kt` | تحديث اختبار سلسلة الترحيل الكاملة ليتحقق من `v1 → v7` ومطابقة `7.json` (26 جدولاً). |

---

## 2. تفاصيل Schema v7 النهائية

- **إصدار قاعدة البيانات:** `LocalSchoolDatabase.SCHEMA_VERSION = 7`
- **عدد الجداول المصدّرة في `7.json`:** `26` جدولاً (`25` جدولاً من `v6` دون تغيير بنيوي + جدول `local_staff_teacher_links` الجديد).
- **الجدول الجديد `local_staff_teacher_links` (مؤكّد من `7.json`):**
  - `profileId TEXT NOT NULL` — `PRIMARY KEY` + FK إلى `local_staff_profiles(id)` (`ON DELETE RESTRICT`)
  - `schoolId TEXT NOT NULL` — FK إلى `local_schools(id)` (`ON DELETE RESTRICT`)
  - `teacherId TEXT NOT NULL` — `UNIQUE` + FK إلى `local_teachers(id)` (`ON DELETE RESTRICT`)
  - `linkedByProfileId TEXT` (اختياري) — FK إلى `local_staff_profiles(id)` (`ON DELETE RESTRICT`)
  - `linkedAtEpochMs INTEGER NOT NULL`
  - **الفهارس:**
    - `index_local_staff_teacher_links_schoolId` (`unique = false`, `[schoolId]`)
    - `index_local_staff_teacher_links_teacherId` (`unique = true`, `[teacherId]`)
    - `index_local_staff_teacher_links_schoolId_teacherId` (`unique = false`, `[schoolId, teacherId]`)
    - `index_local_staff_teacher_links_linkedByProfileId` (`unique = false`, `[linkedByProfileId]`)
- **فهارس `local_staff_profiles` (مؤكّد من `7.json`):**
  - `index_local_staff_profiles_schoolId` (`unique = false`, `[schoolId]`)
  - `index_local_staff_profiles_schoolId_roleName` (**`unique = false`**, `[schoolId, roleName]`)
- **ملفات المخططات التاريخية `1.json` – `6.json`:** لم تُعدَّل مطلقاً.
- **`fallbackToDestructiveMigration()`:** غير مفعّل.

---

## 3. تفاصيل `MIGRATION_6_7`

نُفّذت بالكامل عبر SQL غير مدمر في `LocalSchoolMigrations.kt`:
- `CREATE TABLE IF NOT EXISTS local_staff_teacher_links (...)` مع القيود الأربعة `ON DELETE RESTRICT`.
- إنشاء الفهارس الأربعة للجدول الجديد بما فيها `UNIQUE INDEX` على `teacherId`.
- `DROP INDEX IF EXISTS index_local_staff_profiles_schoolId_roleName` ثم `CREATE INDEX IF NOT EXISTS index_local_staff_profiles_schoolId_roleName ON local_staff_profiles (schoolId, roleName)`.
- **التزام تام بالضوابط:**
  - **صفر `DROP TABLE`** وصفر إعادة بناء لجدول `local_staff_profiles`.
  - **صفر حذف أو تعديل** للبيانات الموجودة.
  - **صفر مطابقة تخمينية** بين `displayName` و`fullName`.
  - بقيت ملفات `TEACHER` القديمة بلا روابط وتخضع لـ `Fail-Closed`.

---

## 4. نتائج اختبارات الترقية من v6 إلى v7

الاختبار `exported Room schema 6 json migrates to v7 via real MIGRATION_6_7 preserving all rows and enforcing FKs without speculative linking` في `LocalSchoolDatabaseAndMigrationTest` **نجح**:
- أنشأ قاعدة بيانات `v6` حقيقية من `6.json` (25 جدولاً) ورقّاها عبر `MIGRATION_6_7` الفعلية.
- تحقّق من بقاء جميع الصفوف دون فقدان أو تغيير في:
  - `local_staff_profiles` (2 صف — منها ملف `TEACHER` قديم يطابق اسمه اسم المعلم حرفياً)
  - `local_teachers` (1 صف)
  - `local_teacher_assignments` (1 صف)
  - `local_school_tasks` (1 صف مرتبط بـ `assigneeProfileId = 'p6_teacher_legacy'`)
  - `local_office_documents` (1 صف مرتبط بـ `assignedProfileId = 'p6_teacher_legacy'`)
- تحقّق من بقاء الملف القديم `p6_teacher_legacy` **غير مرتبط** (`countTeacherLinks == 0`).
- تحقّق من تحويل `index_local_staff_profiles_schoolId_roleName` إلى غير فريد (`unique == 0`) ومن نجاح إدراج ملف `TEACHER` ثانٍ في نفس المدرسة.
- تحقّق في `P27FinalIntegrationTest` من سلسلة الترحيل الكاملة `v1 → v7` ومطابقتها لـ `7.json` (26 جدولاً) بنجاح.

---

## 5. نتائج اختبارات Foreign Keys

ضمن اختبار `MIGRATION_6_7` الحقيقي:
- `PRAGMA foreign_keys` = `1` (مفعّل عند فتح قاعدة البيانات).
- `PRAGMA foreign_key_check` = `0` مخالفات قبل وبعد العمليات.
- **رُفضت جميع الإدراجات اليتيمة:**
  - `profileId` غير موجود ← مرفوض.
  - `teacherId` غير موجود ← مرفوض.
  - `schoolId` غير موجود ← مرفوض.
  - `linkedByProfileId` غير موجود ← مرفوض.
- **رُفضت الروابط المكررة:**
  - تكرار `profileId` (PK) ← مرفوض.
  - تكرار `teacherId` (UNIQUE) ← مرفوض.

---

## 6. نتائج اختبارات الروابط (`StaffTeacherLinkManager`)

ضمن `P321SchemaAndTeacherScopeTest` (**نجحت بالكامل**):
- ربط `profile_demo_teacher ↔ tchr_demo_01` بنجاح.
- ربط `profile_demo_teacher_2 ↔ tchr_demo_02` بنجاح.
- رفض ربط ملف من مدرسة بمعلم من مدرسة أخرى (`ValidationError`).
- رفض ربط جميع الملفات غير الحاملة لدور `TEACHER` (`PRINCIPAL`, `VICE_PRINCIPAL`, `ADMIN_STAFF`, `ACCOUNTANT`, `TECH_ADMIN`).
- رفض ربط معلم مؤرشف (`tchr_demo_04` بعد الأرشفة).
- رفض جميع الأدوار غير `PRINCIPAL` من تنفيذ `linkTeacherProfile` و`unlinkTeacherProfile` (`Denied` مع تسجيل قيد تدقيق).
- التحقق من القاعدة المنطقية لمنع تكرار ملف `PRINCIPAL` لنفس المدرسة عبر `canCreateStaffProfile` مع السماح بتعدد ملفات `TEACHER`.

---

## 7. نتائج `TeacherScopeResolver`

ضمن `P321SchemaAndTeacherScopeTest` (**نجحت بالكامل**):
- `PRINCIPAL` ← `FullSchoolScope`.
- `VICE_PRINCIPAL` ← `FullSchoolScope`.
- `TEACHER` مرتبط وفعّال (`tchr_demo_01`) ← `Scoped` (`linkedTeacherId = "tchr_demo_01"`, `assignedSectionIds = {sec_demo_i1_a, sec_demo_s4_a}`, `assignedSubjectIds = {subj_demo_math}`, `assignedPairs = {(sec_demo_i1_a, subj_demo_math), (sec_demo_s4_a, subj_demo_math)}`, `academicYearId = year_demo_2025_2026`, `accessMode = READ_WRITE`, `canWrite = true`).
- إسناد عام دراسي سابق (`year_past_2024`) **لا يتسرّب** إلى نطاق العام الحالي؛ والطلب الصريح لعام سابق/مؤرشف يرجع `EmptyBlockedScope(INVALID_ACADEMIC_YEAR)`.
- `TEACHER` غير مرتبط ← `EmptyBlockedScope(LINK_NOT_FOUND)`.
- `TEACHER` بمعرّف فارغ أو `null` ← `EmptyBlockedScope(MISSING_PROFILE_ID)`.
- `TEACHER` بلا إسنادات للعام الحالي ← `Scoped` فارغ (`isEmpty = true`).
- `TEACHER` بحالة `ON_LEAVE` (`tchr_demo_03`) ← `Scoped` بوضع **`READ_ONLY`** (`canWrite = false`).
- `TEACHER` مؤرشف ← `EmptyBlockedScope(TEACHER_ARCHIVED)`.
- `TECH_ADMIN` و`ACCOUNTANT` و`ADMIN_STAFF` ← `RoleWithoutTeacherScope` (صفر صلاحيات إضافية).

---

## 8. نتائج Seeder وإعادة تشغيله (`P32TeacherLinksDemoSeeder`)

ضمن `P321SchemaAndTeacherScopeTest` (**نجحت بالكامل**):
- ينشئ `profile_demo_teacher_2` مرة واحدة ويربط `profile_demo_teacher ↔ tchr_demo_01` و`profile_demo_teacher_2 ↔ tchr_demo_02` مع `linkedByProfileId = profile_demo_principal`.
- لا يربط `tchr_demo_03` ولا `tchr_demo_04` تلقائياً.
- إعادة تشغيل `ensureSeeded` ثلاث مرات إضافية تُرجع `createdProfiles = 0, createdLinks = 0, completed = true` دون أي تكرار في الملفات أو الروابط أو سجلات التدقيق.
- عند وجود بيانات جزئية (لا معلمين، أو وجود `tchr_demo_01` فقط دون `tchr_demo_02`)، لا ينشئ أي رابط خاطئ ولا يُنشئ `profile_demo_teacher_2` ولا يكتب علامة الاكتمال المبكرة `iraqi_demo_p32_teacher_links_v1`، ويستكمل بأمان عند توفر البيانات الناقصة.

---

## 9. عدد الاختبارات الناجحة والفاشلة

تم تشغيل الحزمة الكاملة `./gradlew :app:testDebugUnitTest -Drobolectric.offline=true -Drobolectric.dependency.dir=/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7`:

| الحزمة / الاختبار | الإجمالي | الناجحة | الفاشلة | الأخطاء | المتجاهَلة |
| :--- | ---: | ---: | ---: | ---: | ---: |
| `LocalSchoolDatabaseAndMigrationTest` | 10 | 10 | 0 | 0 | 0 |
| `P27FinalIntegrationTest` | 3 | 3 | 0 | 0 | 0 |
| `P321SchemaAndTeacherScopeTest` | 8 | 8 | 0 | 0 | 0 |
| **إجمالي الحزمة الكاملة (`testDebugUnitTest`)** | **221** | **221** | **0** | **0** | **0** |

---

## 10. حالة Build

- `compile_applet`: **Build succeeded - the applet is compiled** (نجح بعد تنفيذ تعديلات الكود الرئيسية).
- `:app:testDebugUnitTest` (يتضمن تجميع `compileDebugKotlin` و`compileDebugUnitTestKotlin` وتشغيل كافة الـ 221 اختباراً): **BUILD SUCCESSFUL**.

---

## 11. حالة Git وCommit SHA

- عند فحص المستودع بعد استعادة بيئة الحاوية عقب خطأ النظام، أعاد الأمر `git -c safe.directory=/app/applet status --short`:
  `fatal: not a git repository (or any of the parent directories): .git`
- بناءً على ذلك: **لم يتم إنشاء أي Commit أو Tag جديد، ولم يتم تنفيذ `git init` أو افتراض أي SHA غير حقيقي.**
- النقاط المرجعية السابقة الموثّقة في `P3_2_TEACHER_SECTION_ISOLATION_DESIGN.md` (قبل غياب `.git` في الحاوية المستعادة):
  - `HEAD` (`main` — C1.4): `73909fc46c2c285a432ecfb75f9cf0d68e505f9f`
  - `A1-complete`: `3f939e487236438fa6bb016d641883936812492f`
  - `baseline-v0`: `f22f317ab7ba594c1d1a9511023a13b789a1ff74`

---

## 12. المشكلات أو الانحرافات عن التصميم

1. **غياب `.git` في الحاوية المستعادة:** أثر فقط على عدم توفر أوامر Git (`status`/`commit`/`rev-parse`) في هذه الجلسة؛ جميع الملفات والمخططات والكود والاختبارات محفوظة بالكامل على القرص.
2. **تشغيل Robolectric بدون إنترنت:** تطلب تمرير `-Drobolectric.offline=true -Drobolectric.dependency.dir=/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7` بسبب استخدام الجار المخزّن محلياً لـ API 36.
3. **قرار تنفيذي محافظ في `P32TeacherLinksDemoSeeder`:** تم وضع `profile_demo_teacher_2` والروابط الصريحة في Seeder مستقل (`P32TeacherLinksDemoSeeder`) بدلاً من تعديل `IraqiDemoSchoolSeeder` مباشرةً، حفاظاً على توافق الاختبارات القائمة التي تتحقق من إنشاء 6 ملفات فقط عبر `SEED_KEY_V1` (`LocalPermissionAndRepositoryTest` و`LocalSchoolDatabaseAndMigrationTest`).
4. **صفر انحرافات معمارية عن قرارات المالك الستة المعتمدة.**

---

## 13. تأكيد عدم بدء أي حزمة لاحقة

- لم يتم تعديل: `AttendanceRepository`، `StudentManagementRepository`، `SchoolAdminRepository`، `TeacherManagementRepository`، `GradesExamsRepository`، `EducationalToolsRepository`، `SchoolTaskRepository`، `CalendarRepository`، `LocalDashboardRepository`، `FinancialRepository`، `DigitalOfficeRepository`، `AnalyticsDataQualityRepository`.
- لم يتم تعديل `LocalPermissionPolicy.kt`.
- لم تُبنَ شاشة إدارة ربط المعلمين، ولم يُنفّذ الحضور الجماعي (`P3.3`).
- لم تتغيّر أي قرارات خاصة بـ `P1.8` أو `B2` أو `S1`.
- **تم التوقف بعد إغلاق `P3.2.1` بانتظار مراجعة مالك المشروع وموافقته على `P3.2.2`.**
