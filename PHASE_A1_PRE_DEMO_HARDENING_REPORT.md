# تقرير تحصين ما قبل العرض الترويجي — Phase A.1 (Pre-Demo Hardening)

- **المشروع:** Iraqi School Platform (`منصة المدرسة`)
- **نوع المرحلة:** تحصين مستهدف قبل الاختبار البشري والعرض الترويجي (Pre-Demo Hardening)
- **المرجع:** `PHASE_A_INDEPENDENT_CLOSURE_AUDIT.md`
- **التاريخ:** 2026-12-26
- **الحالة النهائية:** مكتملة وجاهزة لمراجعة مالك المشروع (بانتظار الاعتماد والاختبار البشري على جهاز/Emulator حقيقي)

---

## 1. ملخص نتائج البنود المطلوبة

| البند | الوصف | الحالة | النتيجة والأدلة |
| :--- | :--- | :---: | :--- |
| **حماية نقطة الاستعادة** | الحفاظ على الأرشيف الأصلي في `/tmp` دون تعديل/حذف، وإنشاء نسخة دائمة خارجه مع مطابقة SHA-256 | **تم والتحقق** | النسخة الأصلية `/tmp/iraqi_school_phase_a_restore_20261226` لم تُمس. أُنشئت نسخة دائمة في `.baseline-manifests/phase_a_restore_20261226/` بتطابق SHA-256 كامل لكل الملفات الثلاثة. |
| **P2-01** | منع `TEACHER` من كتم تذكير حدث عام أو قيادي أو خاص بمستخدم آخر في `CalendarRepository.dismissEventReminder` | **تم والإثبات باختبارات** | تم تشديد قاعدة `CalendarTasksPermissionRules.canDismissEventReminder` للمعلم إلى الأحداث التي أنشأها بنفسه فقط (`createdByRole == SchoolRole.TEACHER && createdByProfileId == actorProfileId`)، مع بقاء فحص الصلاحية والنطاق والتدقيق داخل `CalendarRepository.dismissEventReminder` قبل أي تعديل في Room. |
| **P2-03** | معالجة حالة عودة `getProfileById == null` في `LocalFoundationViewModel.switchProfile` لمنع بقاء لوحة المؤشرات عالقة على `Loading` | **تم والإثبات باختبارات** | تم التقاط `previousDashboardState` قبل التحويل إلى `Loading`، وإضافة `recoverDashboardState(...)` لاستعادة حالة `Ready` السابقة (أو الانتقال إلى `LocalDashboardState.Error` عند عدم وجود `Ready`)، مع تنظيف `pendingProfileId` وعرض `UserFeedbackBanner` بلون `FeedbackTone.ERROR` عند عدم العثور على الملف أو حدوث خطأ. |
| **P2-05** | تدقيق وإصلاح `EducationalToolsViewModel` لمنع تسرب الأعوام الدراسية خارج نطاق المعلم | **تم والإثبات باختبارات** | تم استبدال `foundationRepository.observeAcademicYears(school.id)` غير المقيد بـ `admin?.academicYears.orEmpty()` القادمة من `schoolAdminRepository.observeSchoolAdminSnapshot(school.id, role, profileId)` المقيدة بنطاق الدور والملف الشخصي. |
| **P2-04** | تقوية اختبارات التحقق الفعلي من نص `MIGRATION_6_7` في الواجهة، ومن تغيّر أرقام لوحة المؤشرات الفعلية عند `switchProfile` | **تم والإثبات باختبارات** | في `LocalDemoShellUiTest`: فتح `system_diagnostics_toggle` والتحقق من عرض `MIGRATION_6_7` و`الإصدار 7` فعلياً على الشاشة. في `P32PhaseAAcceptanceTest`: التحقق من تغيّر الأرقام الفعلية بين Teacher 1 وTeacher 2 (`approvedLockedExams`: `1→0`، `underReviewExams`: `0→1`، `classroomNotesCount`: `1→0`). |
| **P2-02** | تدقيق **READ-ONLY** حول ترتيب إرجاع `ValidationError` / `NotFound` قبل `Denied` في مستودعات الأدوات والدرجات والتقويم والمهام | **تم التوثيق دون تعديل كود** | لا توجد أي عمليات كتابة غير مصرح بها. الخطر العملي منخفض في تطبيق محلي تجريبي أحادي الجهاز ببيانات اصطناعية؛ التوصية قبوله مؤقتاً كملاحظة P2/P3 موثقة وتأجيل إعادة الترتيب لمرحلة ما بعد العرض. |

---

## 2. حماية نقطة الاستعادة (Restore Point Verification)

- **المسار الأصلي (لم يُمس أو يُنقل أو يُحذف أو يُستبدل):** `/tmp/iraqi_school_phase_a_restore_20261226/`
- **النسخة الدائمة الجديدة (خارج `/tmp` ولا تُضمَّن في APK):** `.baseline-manifests/phase_a_restore_20261226/`
- **مطابقة البصمات (SHA-256 متطابقة حرفياً بين الأصل والنسخة الدائمة):**

| الملف | SHA-256 (الأصل والنسخة الدائمة) |
| :--- | :--- |
| `project_snapshot.tar.gz` | `197b1dda526855bae36b4deeec90d6ff6a2dc49a5c00db3b35c944e1838330c1` |
| `files_sha256_manifest.txt` | `8e7ff13542a576a6e9cc88c96c1cd627ff63ea179f401e3f75f59611be3c7735` |
| `SHA256SUMS.txt` | `18ac89913ac656613aebbdebcfbc95388efb5f92983dc694b2fcc775cafa12db` |

- **فحص وجود ملفات البيئة والأسرار دون قراءة محتواها أو كشفه:**
  - `app/google-services.json`: `PRESENT` (لم يُفتح أو يُعدَّل، ومستثنى من الأرشيف)
  - `debug.keystore`: `PRESENT` (لم يُعدَّل، ومستثنى من الأرشيف)
  - `.env.example`: `PRESENT` (لم يُعدَّل، ومستثنى من الأرشيف)

---

## 3. تفاصيل الإصلاحات والملفات المعدّلة

| الملف | السبب | ملخص التعديل |
| :--- | :--- | :--- |
| `app/src/main/java/com/iraqischool/platform/local/security/CalendarTasksPermissionRules.kt` | **P2-01** | تعديل فرع `SchoolRole.TEACHER` في `canDismissEventReminder` (الأسطر 125–148) ليشترط `actorProfileId.isNotBlank() && createdByRole == SchoolRole.TEACHER && createdByProfileId == actorProfileId`. بقيت صلاحيات `PRINCIPAL` و`VICE_PRINCIPAL` و`ADMIN_STAFF` كما هي، وبقي `ACCOUNTANT` مرفوضاً، و`TECH_ADMIN` على أحداثه فقط. يُستدعى هذا التحقق مع `checkTeacherEventScope` وتسجيل التدقيق داخل `CalendarRepository.dismissEventReminder` قبل أي تعديل في Room (لم يُكتفَ بإخفاء الزر من الواجهة). |
| `app/src/main/java/com/iraqischool/platform/local/ui/LocalFoundationViewModel.kt` | **P2-03** | إضافة `previousDashboardState` قبل تعيين `LocalDashboardState.Loading` في `switchRole` و`switchProfile`، وإضافة دالة مساعدة `recoverDashboardState(current, previous, fallbackErrorAr)` لاستعادة `Ready` السابقة عند الفشل/عدم وجود الملف (أو `LocalDashboardState.Error` إذا لم تكن الحالة السابقة `Ready`). عند عودة `getProfileById == null` يتم تصفير `pendingProfileId` وإظهار `UserFeedbackBanner("تعذّر العثور على الملف الشخصي المحدد ضمن هذه المدرسة.", FeedbackTone.ERROR)`. |
| `app/src/main/java/com/iraqischool/platform/local/ui/education/EducationalToolsViewModel.kt` | **P2-05** | إزالة `foundationRepository.observeAcademicYears(school.id)` غير المقيد من `combine(...)` واستبداله بـ `years = admin?.academicYears.orEmpty()` من `schoolAdminRepository.observeSchoolAdminSnapshot(school.id, role, profileId)`، بنفس نمط `CalendarTasksViewModel`. النتيجة: المدير والمعاون يحصلان على جميع الأعوام، المعلم المرتبط يحصل على العام الدراسي ضمن نطاقه فقط، والمعلم غير المرتبط/المنقول/المؤرشف يحصل على قائمة فارغة. |
| `app/src/test/java/com/iraqischool/platform/P32PhaseAAcceptanceTest.kt` | **P2-01 / P2-03 / P2-04 / P2-05** | (1) توسيع تحقق P2-01 لاختبار رفض `t1` و`t2` على `evt_demo_weekly_assembly` و`evt_demo_holiday_newyear` و`evt_demo_parents_day` مع إثبات بقاء `reminderDismissed == false` في Room، ورفض `t2` على `evt_demo_science_fair`، ونجاح `t1` على حدثه الخاص فقط مع بقاء صلاحيات القيادة/الإداري. (2) تقوية اختبار `switchProfile` لمطابقة الأرقام الفعلية بين Teacher 1 وTeacher 2 (`approvedLockedExams`, `underReviewExams`, `classroomNotesCount`) واختبار استعادة `Ready` وعرض رسالة الخطأ عند `switchProfile("profile_does_not_exist")`. (3) إضافة اختبار `switchProfile with missing profile transitions non-Ready dashboard to recoverable Error state`. (4) إضافة اختبار `EducationalToolsViewModel scopes academicYears for linked and unlinked teachers while preserving full list for principal` بإدراج عام دراسي ماضٍ مؤرشف والتحقق من عدم تسربه للمعلم. |
| `app/src/test/java/com/iraqischool/platform/LocalDemoShellUiTest.kt` | **P2-04** | فتح لوحة `system_diagnostics_toggle` داخل `system_tab_demo_settings`، تقديم `mainClock` ثم `waitForIdle()`، والتحقق من ظهور النص الفعلي `MIGRATION_6_7` و`الإصدار 7` في الواجهة المرسومة عبر Compose UI. |

---

## 4. نتائج التدقيق READ-ONLY للبند P2-02 (ترتيب التحقق من الصلاحيات)

- **النطاق المفحوص:** `EducationalToolsRepository` (`createLessonPlan`, `createQuestion`, `createClassroomNote`)، و`GradesExamsRepository` (`observeGradesForExam`, `createExam`, `recordOrUpdateStudentGrade`)، و`CalendarRepository` (`updateEvent`, `dismissEventReminder`)، و`SchoolTaskRepository` (`createTask`, `updateTask`, `updateTaskStatus`, `dismissTaskReminder`).
- **النتيجة الأمنية:**
  - **لا توجد أي كتابة غير مصرح بها** في أي من هذه المسارات.
  - في حالات الإدخال غير الصالح، يرجع `ValidationError` قبل `Denied` (مثل حالة `ON_LEAVE`).
  - في حالات المعرف غير الموجود، يرجع `NotFound` قبل `Denied` (نطاق خارج الصلاحية).
- **تقييم المخاطر للنسخة الترويجية:** **منخفض (P2/P3 موثق)** لأن التطبيق يعمل محلياً بالكامل (Local-First) على جهاز واحد وببيانات تجريبية اصطناعية دون واجهات API عن بُعد أو تعدد مستأجرين (Multi-Tenant Server). الأثر يقتصر على دلالة كشف وجود المعرّف (Existence Oracle) عند استدعاء المستودعات برمجياً داخل العملية نفسها.
- **التوصية الهندسية والقرار في Phase A.1:** **عدم تعديل كود P2-02 الآن** وتوثيقه كملاحظة تحسين اختياري في مرحلة التحصين الإنتاجي المستقبلية (تقديم `Denied` قبل `NotFound` و`ValidationError` للعمليات الحساسة).

---

## 5. مقارنة نتائج الاختبارات وإعادة بناء APK

### الاختبارات الآلية (مقارنة XML دقيقة قبل وبعد Phase A.1)

| المقياس | قبل Phase A.1 (Baseline) | بعد Phase A.1 | التغيير |
| :--- | :---: | :---: | :---: |
| إجمالي الحزم (Test Suites) | `46` | `46` | `0` |
| حزم / اختبارات Robolectric | `43` / `216` | `43` / `218` | `+2` اختبارات جديدة |
| حزم / اختبارات Pure JVM | `3` / `10` | `3` / `10` | `0` |
| **إجمالي الاختبارات** | **`226`** | **`228`** | **`+2` (+ تقوية 3 اختبارات قائمة)** |
| **الناجحة (Passed)** | **`226`** | **`228`** | **`+2`** |
| الفاشلة (Failed) | `0` | `0` | `0` |
| الأخطاء (Errors) | `0` | `0` | `0` |
| المتخطاة (Skipped) | `0` | `0` | `0` |

- **تفاصيل الاختبارات الجديدة في `P32PhaseAAcceptanceTest` (أصبحت `7` اختبارات):**
  1. `switchProfile with missing profile transitions non-Ready dashboard to recoverable Error state`
  2. `EducationalToolsViewModel scopes academicYears for linked and unlinked teachers while preserving full list for principal`
- **الاختبارات القائمة التي تم تقويتها:**
  1. `bug fixes verified - dismissEventReminder RBAC, task profile-ID isolation, and migration list text` (إثبات P2-01 في المستودع وقاعدة Room)
  2. `LocalFoundationViewModel tracks activeProfile strictly by activeProfileId and re-scopes dashboard on switchProfile` (إثبات P2-04 بتغيّر أرقام اللوحة + P2-03 عند ملف مفقود من حالة `Ready`)
  3. `LocalDemoShellUiTest` (إثبات P2-04 بظهور `MIGRATION_6_7` و`الإصدار 7` داخل واجهة Compose الفعلية)
- **أمر التشغيل الناجح:**
  `./gradlew :app:testDebugUnitTest -Drobolectric.offline=true -Drobolectric.dependency.dir=/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7` (`BUILD SUCCESSFUL in 1m 11s`)

### إعادة بناء ملف التثبيت (`app-debug.apk`)

| البند | قبل Phase A.1 | بعد Phase A.1 |
| :--- | :---: | :---: |
| الأمر | `./gradlew :app:assembleDebug` | `./gradlew :app:assembleDebug` (`BUILD SUCCESSFUL in 6s`) |
| المسار | `app/build/outputs/apk/debug/app-debug.apk` | `app/build/outputs/apk/debug/app-debug.apk` |
| الحجم | `33,927,038` bytes (`33M`) | `33,927,038` bytes (`33M`) |
| SHA-256 | `53d6b83411cea817b08152a2d49e7d58d91a29bc604a45c76f906b25c9d90f5e` | `2c96f7d99717488ec68f0e4d4c9af77170e20f448fddfb1cadebd6ccf81d052f` |

### التحقق من سلامة المخطط والحدود

- `LocalSchoolDatabase.SCHEMA_VERSION` ما زال **`7`** دون أي تغيير في Schema أو Migrations.
- ملفات `app/schemas/com.iraqischool.platform.local.data.db.LocalSchoolDatabase/` من `1.json` إلى `7.json` جميعها موجودة وسليمة.
- لم تُضف أي ميزات جديدة (لا Bulk Attendance، لا Bulk Grades، لا Demo Reset، ولا تغيير معماري).

---

## 6. القيود والملاحظات المتبقية وحدود البيئة

1. **حدود بيئة التحقق (مهم وصريح):**
   - مجلد **`.git` مفقود** في مساحة العمل (لم يُنفَّذ `git init` أو أي commit/tag).
   - **لا يتوفر جهاز Android حقيقي ولا Android Emulator ولا ADB** في هذه البيئة؛ لذا فإن جميع نتائج الاختبارات هي **JVM / Robolectric محلية فقط**، ولم يُجرَ أي اختبار تفاعلي بشري أو تشغيل فعلي على جهاز.
2. **عيوب وملاحظات متبقية خارج نطاق Phase A.1:**
   - **P1 (من تقرير التدقيق المستقل):** عدم إجراء اختبار بشري فعلي على جهاز حقيقي/Emulator بعد — خطوة إلزامية قبل العرض الترويجي.
   - **P2-02:** إرجاع `ValidationError` / `NotFound` قبل `Denied` في بعض دوال المستودعات الأربعة (موثق أعلاه، منخفض الخطورة حالياً).
   - ملاحظات التطوير الترويجي غير المطلوبة في هذه المرحلة (مثل إعادة ضبط البيانات التجريبية، الحضور الجماعي، الدرجات الجماعية) ما زالت خارج النطاق كما هو متفق عليه.
   - تحذيرات تجميع اختبارات Compose غير الحرجة (`createComposeRule` deprecated وتحذيرات `!!` قديمة في `P151DashboardIntegrityTest.kt`) لم تُعدَّل تجنباً لتوسيع النطاق.

---

## 7. الحكم الهندسي على إتمام Phase A.1

**مكتملة ومستوفية لجميع شروط التحصين البرمجي لـ Phase A.1.**  
تمت معالجة P2-01 وP2-03 وP2-05 وتقوية اختبارات P2-04 وتأمين نسخة دائمة من نقطة الاستعادة وتوثيق تقييم P2-02 وإعادة بناء `app-debug.apk` واجتياز جميع الاختبارات الآلية (`46/46` حزمة، `228/228` اختبار) دون أخطاء.

**الخطوة التالية:** التوقف بانتظار مراجعة واعتماد مالك المشروع قبل الانتقال إلى الاختبار البشري على جهاز حقيقي/Emulator أو أي مرحلة تطوير لاحقة.
