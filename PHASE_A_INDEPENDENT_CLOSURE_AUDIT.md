# تقرير التدقيق المستقل لإغلاق المرحلة A — Iraqi School Platform

- **تاريخ التدقيق:** 2026-12-26
- **نوع المهمة:** مراجعة هندسية مستقلة (**READ-ONLY**) — لم يُعدَّل أي ملف كود أو قاعدة بيانات أو إعداد Gradle أو APK أو نقطة استعادة.
- **الملف الوحيد المُنشأ:** `PHASE_A_INDEPENDENT_CLOSURE_AUDIT.md`
- **حالة Git:** مجلد `.git` **غير موجود** في بيئة الحاوية (`ls: cannot access '.git': No such file or directory`). لم يُنفَّذ `git init` أو أي `commit`/`tag`.
- **القرار النهائي:** **B. ACCEPT WITH CONDITIONS (اعتماد مشروط)**

---

## 1. الملخص التنفيذي

أُجري تدقيق مستقل مباشر على الكود المصدري الفعلي، وملفات الاختبار، وتقارير XML للاختبارات، وملف APK، ونقطة الاستعادة في `/tmp/iraqi_school_phase_a_restore_20261226`، بمقارنتها مع الادعاءات الواردة في التقارير الستة للمرحلة A.

**الخلاصة الجوهرية:**
- **لا توجد عيوب `P0`:** عزل المعلمين مُنفَّذ فعلياً في طبقة المستودعات (لا في الواجهة فقط) عبر `TeacherScopeResolver` بنمط **Fail-Closed** في جميع المستودعات الثمانية المعنية بالنطاق، وتُرفَض طلبات `TEACHER` في المستودعات الأربعة غير المعنية عبر `LocalPermissionPolicy`. كما تبيّن أن العيوب الثلاثة المُعلَن إصلاحها (إضافةً إلى إصلاح تزامن تصفير لوحة التحكم) مُصلَحة فعلياً في الكود.
- **الاختبارات والبناء مُتحقَّق منهما مباشرةً:** `46` مجموعة اختبار، `226` اختباراً (`216` اختبار Robolectric عبر `43` مجموعة + `10` اختبارات JVM Unit عبر `3` مجموعات)، صفر إخفاقات/أخطاء/تخطيات. ملف `app-debug.apk` موجود بحجم `33,927,038` بايت (`33M`) وبصمة SHA-256 مطابقة تماماً للتقرير، وبُني بعد آخر تعديل لملفات الكود المصدري (`main`).
- **نقطة الاستعادة سليمة ومفحوصة:** بصمة SHA-256 للأرشيف مطابقة، وفحص `tar` سليم، و`245/245` ملفاً داخل الأرشيف تطابق `files_sha256_manifest.txt` دون أي ملفات حساسة (`google-services.json`، `debug.keystore`، `.env.example` مستثناة).
- **شرط جوهري قبل العرض أمام مدير مدرسة (`P1-01`):** صفر اختبارات على جهاز Android حقيقي أو Emulator أو ADB. كما رُصدت ملاحظات `P2` موثقة أدناه (أبرزها: سلوك `dismissEventReminder` العام على أحداث المدير، وترتيب فحص التحقق/الوجود قبل فحص النطاق في عدة دوال، وحالة `Loading` عالقة في `switchProfile` عند غياب الملف، وفجوتان محدودتان في دقة اختبارات `P32PhaseAAcceptanceTest.kt`).

---

## 2. نطاق التدقيق والقيود

### أ. المصادر التي تمت مراجعتها
1. التقارير الستة: `P3_2_2_CLOSURE_REPORT.md`، `P3_2_3_CLOSURE_REPORT.md`، `P3_2_4_CLOSURE_REPORT.md`، `PROMOTIONAL_PROTOTYPE_FINAL_READINESS_REPORT.md`، `PROMOTIONAL_PROTOTYPE_FINAL_TEST_REPORT.md`، `PROMOTIONAL_PROTOTYPE_KNOWN_LIMITATIONS.md`.
2. طبقة الأمان والحقن: `TeacherScopeResolver.kt`، `CalendarTasksPermissionRules.kt`، `LocalPermissionPolicy.kt`، `LocalAppContainer.kt`.
3. المستودعات المحلية الـ 13 (الثمانية المعنية بالنطاق + الأربعة غير المعنية + `LocalSchoolFoundationRepository.kt`)، وطبقة قاعدة البيانات (`LocalSchoolDatabase.kt`، `LocalSchoolMigrations.kt`، `7.json`)، و`P32TeacherLinksDemoSeeder.kt`.
4. ViewModels والواجهات المرتبطة: `LocalFoundationViewModel.kt`، `AttendanceViewModel.kt`، `StudentManagementViewModel.kt`، `SchoolAdminViewModel.kt`، `GradesExamsViewModel.kt`، `EducationalToolsViewModel.kt`، `CalendarTasksViewModel.kt`، `LocalAuditSystemTab.kt`، `LocalDemoShellComponents.kt`، `LocalDemoShellScreen.kt`، `MainActivity.kt`.
5. الاختبارات ونتائج XML: `P32PhaseAAcceptanceTest.kt`، وفحص أسماء وبنية `P321SchemaAndTeacherScopeTest.kt`، `P151DashboardIntegrityTest.kt`، `P16AAttendanceUiTest.kt`، `P161DailyOperationsIntegrityAuditTest.kt`، `P24CalendarTasksRepositoryTest.kt`، `P25FinanceAndEduToolsTest.kt`، ومجموع ملفات `app/build/test-results/testDebugUnitTest/TEST-*.xml`.
6. مخرجات البناء ونقطة الاستعادة: `app/build/outputs/apk/debug/app-debug.apk`، `output-metadata.json`، و`/tmp/iraqi_school_phase_a_restore_20261226`.

### ب. القيود المطبقة
- لم يُعدَّل أي ملف قائم في المشروع أو قاعدة البيانات أو Gradle أو APK أو نقطة الاستعادة.
- لم تُقرأ أو تُطلب أي أسرار أو محتويات `google-services.json`.
- لم يُجرَ أي اختبار تشغيل على جهاز Android حقيقي أو Emulator أو ADB لعدم توفرهما في البيئة.

### ج. دلالة حالات التحقق المستخدمة
- **Verified:** تم التحقق منه مباشرةً في الكود أو الملفات أو مخرجات XML/SHA-256.
- **Reported:** ورد في تقرير سابق ولم يتم التحقق منه بشكل مباشر ومستقل.
- **Not Verified:** تعذّر التحقق منه في هذه البيئة (مثل التشغيل الفعلي على جهاز Android أو استعادة الأرشيف الكاملة).
- **Failed:** ثبت وجود إخفاق أو عدم تطابق مع الادعاء.

---

## 3. جدول التحقق من ادعاءات التقارير الستة

| المصدر | الادعاء | الحالة | الدليل المستقل |
|---|---|---|---|
| `P3_2_2` / `P3_2_3` / `P3_2_4` | حقن مثيل مشترك من `TeacherScopeResolver` في المستودعات الثمانية المعنية بالنطاق | **Verified** | `LocalAppContainer.kt:54–57, 68–165` يحقن `teacherScopeResolver` في المستودعات الثمانية. |
| `P3_2_2` | عزل `Attendance` و`StudentManagement` و`SchoolAdmin` بنمط Fail-Closed وفرض `ON_LEAVE` قراءة فقط | **Verified** | تم فحص الملفات الثلاثة كاملةً سطراً بسطر؛ جميع مسارات `TEACHER` تمر عبر `TeacherScopeResolver`. |
| `P3_2_3` | عزل `GradesExams` و`EducationalTools` بالثنائي `(sectionId, subjectId)` أو `subjectId` وحجب `exam_demo_sci_draft` عن `tchr_demo_01` | **Verified** | `GradesExamsRepository.kt:79,153,214,302,357,431` و`EducationalToolsRepository.kt:92–104,453–464` و`P32PhaseAAcceptanceTest.kt:264–293`. |
| `P3_2_3` | إصلاح `CalendarRepository.dismissEventReminder` وتدقيق السماح/الرفض | **Verified** (مع ملاحظة `P2-01`) | `CalendarRepository.kt:388–423` يستدعي `canDismissEventReminder` و`checkTeacherEventScope` و`audit`. يُلاحظ أن المعلم `ACTIVE` يستطيع إغلاق تذكير حدث عام أنشأه المدير. |
| `P3_2_3` | عزل المهام في `SchoolTaskRepository` بـ `profileId` بدلاً من الدور | **Verified** | `SchoolTaskRepository.kt:68–77,171,223,295,348,454` و`CalendarTasksPermissionRules.kt:148–193`. |
| `P3_2_3` | المستودعات الأربعة (`TeacherManagement`، `Financial`، `DigitalOffice`، `AnalyticsDataQuality`) ترفض `TEACHER` عند المدخل | **Verified** | فحص استدعاءات `authGuard.check` / `LocalPermissionPolicy.evaluate` ومطابقتها مع `LocalPermissionPolicy.kt:80–93,167–175,203–242`. |
| `P3_2_3` | ملاحظة أن `EducationalToolsRepository.createQuestion` يفحص التحقق قبل النطاق عند `ON_LEAVE` | **Verified** (وأوسع مما ذُكر — انظر `P2-02`) | لوحظ النمط نفسه أيضاً في `createLessonPlan` و`createClassroomNote` و`GradesExamsRepository.createExam` و`CalendarRepository.updateEvent` و`SchoolTaskRepository.createTask`. |
| `P3_2_4` | `LocalFoundationViewModel.activeProfile` يعتمد حصرياً على `activeSession.activeProfileId` و`Triple(...)` للوحة التحكم | **Verified** | `LocalFoundationViewModel.kt:55–59, 167`. |
| `P3_2_4` | إصلاح تزامن تصفير لوحة التحكم قبل استدعاء `suspend` | **Verified** (مع حالة حدّية `P2-03`) | `LocalFoundationViewModel.kt:228–230, 278–279`. |
| `P3_2_4` | إضافة `MIGRATION_6_7` إلى نص التفاصيل التقنية في `LocalAuditSystemTab.kt:286–289` | **Verified** (نصاً فقط؛ الاختبار لا يفحص الواجهة — انظر `P2-04`) | `LocalAuditSystemTab.kt:289` يتضمن `MIGRATION_6_7` صراحةً. |
| `P3_2_4` | تمرير `session.activeProfileId` من ViewModels الوحدات الست دون Fallback بالدور لـ `TEACHER` | **Verified** | تم فحص الملفات الستة جميعها؛ `CalendarTasksViewModel.kt:232–234` و`EducationalToolsViewModel.kt:169–171` يمنعان Fallback لـ `TEACHER`. |
| `FINAL_READINESS` | `SCHEMA_VERSION = 7`، `26` جدولاً، `exportSchema = true`، `PRAGMA foreign_keys = ON`، بدون `fallbackToDestructiveMigration()` | **Verified** | `LocalSchoolDatabase.kt:20–50, 71–78` و`app/schemas/.../7.json` (`version=7, tables=26`)؛ لا يوجد استدعاء لـ `fallbackToDestructiveMigration()` في `app/src/main/`. |
| `FINAL_READINESS` | الأرقام المالية التجريبية (`1,350,000` / `450,000` / `900,000` / `800,000` د.ع) | **Verified** (عبر الاختبارات الموثقة) | `P25FinanceAndEduToolsTest.kt:122–135` ناجح (`6/6`). |
| `FINAL_READINESS` | عدم وجود زر `Demo Reset` في النسخة المحلية | **Verified** | بحث `demoReset|resetDemo|إعادة ضبط` في `local/` أعاد صفر نتائج. |
| `FINAL_TEST_REPORT` | `46` مجموعة، `226/226` ناجح، `0` فشل/خطأ/تخطي | **Verified** | أُعيد حسابها مباشرةً من `app/build/test-results/testDebugUnitTest/TEST-*.xml`. |
| `FINAL_TEST_REPORT` | `app-debug.apk` بحجم `33M` وبصمة SHA-256 `53d6b834...` | **Verified** | `33,927,038` بايت (`33M`) وبصمة مطابقة تماماً؛ `mtime` أحدث من آخر تعديل `main .kt`. |
| `FINAL_TEST_REPORT` | «جميع المجموعات الـ 34 المتبقية ناجحة» | **Verified** | كل XML في المجلد الـ 46 بدون إخفاقات أو أخطاء أو تخطيات. |
| `FINAL_TEST_REPORT` | لم يُجرَ اختبار على جهاز Android حقيقي أو Emulator أو ADB | **Verified** (كإفصاح) / **Not Verified** (تشغيلياً) | لا يوجد Emulator/ADB؛ `app/src/androidTest/` يحتوي `ExampleInstrumentedTest.kt` فقط. |
| `KNOWN_LIMITATIONS` | بقايا `"قريباً"` في `RoleHomeScreen.kt` والملفات السبعة الكبيرة للواجهة | **Verified** | `RoleHomeScreen.kt:129,475`؛ والملفات السبعة تتراوح بين `645` و`1007` سطراً (`5,309` إجمالاً). |
| `KNOWN_LIMITATIONS` | إغلاق العيوب الأربعة الرئيسية + نص الترحيل + التزامن | **Verified** (مع ملاحظات `P2-01`–`P2-04`) | موثّق في الأقسام 4 و5 أدناه. |

---

## 4. مصفوفة تغطية Teacher Isolation

| المستودع | اتصال `TeacherScopeResolver` | العمليات المحمية لـ `TEACHER` | سلوك غير المرتبط/المؤرشف/المنقول/غياب `profileId` | سلوك `ON_LEAVE` | تغطية الاختبارات | النتيجة |
|---|---|---|---|---|---|---|
| `AttendanceRepository` | **نعم** (اختياري مع `observeOrFailClosed`/`resolveOrFailClosed`) | قراءة: `observeAttendanceRecords` (شعبة+عام). كتابة: `recordAttendance`, `updateAttendanceRecord` (شعبة+عام). حذف: مرفوض بالدور. | **Fail-Closed (`Denied`)** | قراءة مسموحة؛ إنشاء/تعديل مرفوضان | `P32PhaseAAcceptanceTest`, `P161`, `P16A`, `P22`, `P23` | **Verified** |
| `StudentManagementRepository` | **نعم** (مع Fail-Closed) | قراءة: `observeStudents`, `getStudentById` (شعبة+عام). إنشاء/تعديل/نقل/أرشفة/حذف: مرفوضة بالدور (`VIEW` فقط). | **Fail-Closed (`Denied`)** | قراءة النطاق مسموحة؛ لا كتابة | `P32PhaseAAcceptanceTest`, `P22`, `P23` | **Verified** |
| `SchoolAdminRepository` | **نعم** (غير قابل للـ `null` بقيمة افتراضية) | قراءة: `observeSchoolAdminSnapshot` (الأعوام/الصفوف/الشعب/المواد/الطلاب/الإسنادات/العدادات). جميع عمليات التعديل مرفوضة بالدور. | **Fail-Closed (`Denied`)** | قراءة النطاق مسموحة؛ لا كتابة | `P32PhaseAAcceptanceTest`, `P22` | **Verified** |
| `GradesExamsRepository` | **نعم** (مع Fail-Closed) | قراءة: `observeExams`, `observeGradesForExam`, `observeStudentGradeSummaries` بالثنائي `(sectionId, subjectId)`. كتابة: `createExam`, `recordOrUpdateStudentGrade`, `submitExamForReview`. اعتماد/إرجاع/إعادة فتح/حذف: مرفوضة بالدور. | **Fail-Closed (`Denied`)** (مع ملاحظة `NotFound` قبل النطاق في `P2-02`) | قراءة النطاق مسموحة؛ جميع الكتابات مرفوضة | `P32PhaseAAcceptanceTest`, `P161`, `P16B`, `P23` | **Verified** |
| `EducationalToolsRepository` | **نعم** (مع Fail-Closed) | قراءة: `observeToolsSnapshot` (الخطط: زوج أو مادة؛ الأسئلة: مادة؛ الملاحظات: زوج). كتابة: `createLessonPlan`, `updateLessonPlanStatus`, `createQuestion`, `createClassroomNote`. حذف: مرفوض بالدور. | **Fail-Closed (`Denied`)** (مع ملاحظة ترتيب التحقق `P2-02`) | قراءة النطاق مسموحة؛ جميع الكتابات مرفوضة للنص الصالح | `P32PhaseAAcceptanceTest`, `P25FinanceAndEduToolsTest` | **Verified** |
| `CalendarRepository` | **نعم** (مع Fail-Closed) | قراءة: `observeEvents` (عام حالي + عام أو شعبه)، `observeLinkedExams` (زوج). كتابة: `createEvent`, `updateEvent` (ملفه+نطاقه)، `dismissEventReminder`. أرشفة/حذف: مرفوضان بالدور. | **Fail-Closed (`Denied`)** (مع ملاحظة `P2-01` و`P2-02`) | قراءة النطاق مسموحة؛ الإنشاء/التعديل/إغلاق التذكير مرفوضة | `P32PhaseAAcceptanceTest`, `P24CalendarTasksRepositoryTest` | **Verified** |
| `SchoolTaskRepository` | **نعم** (مع Fail-Closed) | قراءة: `observeTasks` (`assigneeProfileId`/`createdByProfileId` + عام حالي/عام). كتابة: `createTask` (لنفسه فقط)، `updateTask`، `updateTaskStatus`، `dismissTaskReminder`. أرشفة/حذف: مرفوضان بالدور. | **Fail-Closed (`Denied`)** (مع ملاحظة `P2-02`) | قراءة مهامه مسموحة؛ جميع الكتابات مرفوضة | `P32PhaseAAcceptanceTest`, `P24CalendarTasksRepositoryTest` | **Verified** |
| `LocalDashboardRepository` | **نعم** (مع Fail-Closed) | `observeDashboard` يصفي الطلاب والحضور والامتحانات والخطط والأسئلة والملاحظات والمهام والأحداث؛ يعيد `null` للمالية والمكتب الرقمي وإدارة المعلمين. | عند `EmptyBlockedScope`: جميع الملخصات `null` + تنبيه تحذيري واحد | قراءة النطاق ضمن الملخصات فقط | `P32PhaseAAcceptanceTest`, `P13DashboardTest`, `P151DashboardIntegrityTest` | **Verified** |
| `TeacherManagementRepository` | غير مطلوب | جميع الدوال (عرض/إنشاء/تعديل/أرشفة/حذف/إسناد) تخضع لـ `LocalPermissionPolicy` — `TEACHER` **مرفوض كلياً**. | مرفوض بالدور | مرفوض بالدور | `P22RepositoriesAndRbacTest` (حسب المصفوفة) | **Verified** |
| `FinancialRepository` | غير مطلوب | محصورة بـ `PRINCIPAL` و`ACCOUNTANT` فقط — `TEACHER` و`TECH_ADMIN` وبقية الأدوار **مرفوضون**. | مرفوض بالدور | مرفوض بالدور | `P25FinanceAndEduToolsTest` | **Verified** |
| `DigitalOfficeRepository` | غير مطلوب | `TEACHER` **مرفوض كلياً**؛ والوثائق السرية (`isConfidential`) محصورة بـ `PRINCIPAL` و`VICE_PRINCIPAL`. | مرفوض بالدور | مرفوض بالدور | `P26OfficeAndAnalyticsTest` | **Verified** |
| `AnalyticsDataQualityRepository` | غير مطلوب | `TEACHER` **مرفوض كلياً**؛ القراءة محصورة بـ `PRINCIPAL` و`VICE_PRINCIPAL` و`TECH_ADMIN` مع حجب المصادر غير المصرح بها. | مرفوض بالدور | مرفوض بالدور | `P26OfficeAndAnalyticsTest` | **Verified** |
| `LocalSchoolFoundationRepository` | غير مطلوب | تعديل بيانات المدرسة وإضافة الأعوام الدراسية محصور بـ `PRINCIPAL` فقط عبر `authGuard`. | مرفوض بالدور | مرفوض بالدور | `LocalPermissionAndRepositoryTest` | **Verified** |

**التحقق من بقية الأدوار (`LocalPermissionPolicy.kt` + `TeacherScopeResolver.kt`):**
- `PRINCIPAL` و`VICE_PRINCIPAL`: يحصلان على `FullSchoolScope` (مع بقاء التعديلات الإدارية/الحذف/المالية مقيدة بمصفوفة `LocalPermissionPolicy`).
- `ADMIN_STAFF`، `ACCOUNTANT`، `TECH_ADMIN`: يحصلون على `RoleWithoutTeacherScope` — صفر صلاحيات إضافية.
- `TECH_ADMIN`: ممنوع في `LocalDashboardRepository.kt:106–116` و`LocalPermissionPolicy.kt` من الطلاب والحضور والدرجات والمالية والأدوات التعليمية والوثائق السرية.

---

## 5. مراجعة العيوب الثلاثة (مع إصلاح التزامن الإضافي)

### العيب 1: ثغرة الصلاحيات والتدقيق في `CalendarRepository.dismissEventReminder`
- **الموقع:** `CalendarRepository.kt:388–423` و`CalendarTasksPermissionRules.kt:132–146`.
- **المشكلة السابقة:** كانت الدالة تُغلق تذكير الحدث دون فحص RBAC أو نطاق المعلم أو تسجيل Audit Log.
- **التغيير المُجرى:** إضافة `canDismissEventReminder` (تمنع `ACCOUNTANT` وتُقيّد `TECH_ADMIN` بأحداثه و`TEACHER` بأحداثه أو غير أحداث المعلمين ضمن نطاقه)، وإضافة `checkTeacherEventScope` (تمنع `ON_LEAVE` والنطاق المخالف)، وتسجيل `DISMISS_EVENT_REMINDER` للسماح والرفض.
- **الاختبار المغطي:** `P32PhaseAAcceptanceTest.kt:362, 427–440`.
- **التحقق المستقل:** **Verified** — الكود يمنع `ACCOUNTANT` و`TECH_ADMIN` (أحداث غيره) و`TEACHER` الآخر و`ON_LEAVE`، ويسجّل التدقيق.
- **أثر جانبي محتمل (`P2-01`):** القاعدة `createdByRole != SchoolRole.TEACHER || createdByProfileId == actorProfileId` تسمح لأي معلم `ACTIVE` بإغلاق تذكير حدث عام أنشأه المدير (`sectionId == null`)، ما يعدّل `reminderDismissed = true` **عالمياً في قاعدة البيانات** لجميع الأدوار على الجهاز.

### العيب 2: تسريب المهام بين المعلمين بسبب الفلترة بالدور في `SchoolTaskRepository`
- **الموقع:** `SchoolTaskRepository.kt:68–77, 171, 223–229, 295–303, 348–354, 454–468` و`CalendarTasksPermissionRules.kt:148–193`.
- **المشكلة السابقة:** كان الوصول للمهام يُفلتر على أساس `assigneeRole` / `createdByRole` ما يسمح للمعلم برؤية مهام معلم آخر أو تعديلها.
- **التغيير المُجرى:** عزل القراءة والتعديل وتغيير الحالة وإغلاق التذكير حصرياً بـ `assigneeProfileId` / `createdByProfileId` (ومنع إسناد المعلم مهمة لغير نفسه، ورفض `actorProfileId` الفارغ، وفرض `checkTeacherTaskWriteScope`).
- **الاختبار المغطي:** `P32PhaseAAcceptanceTest.kt:363–365, 442–455`.
- **التحقق المستقل:** **Verified** — لا يمكن للمعلم 2 رؤية أو تعديل أو تغيير حالة أو إغلاق تذكير أو إسناد مهمة للمعلم 1، وتمر `LocalDashboardRepository.kt:243–254` بنفس الدالة.
- **أثر جانبي محتمل (`P2-02`):** التحقق من وجود المهمة (`getTaskById`) يسبق فحص نطاق المعلم، فيعود `NotFound` لمعرّف غير موجود بدلاً من `Denied` للمعلم المحجوب.

### العيب 3: غياب `MIGRATION_6_7` من نص التفاصيل التقنية في `LocalAuditSystemTab.kt`
- **الموقع:** `LocalAuditSystemTab.kt:289`.
- **المشكلة السابقة:** النص التشخيصي كان يسرد `MIGRATION_1_2` إلى `MIGRATION_5_6` دون `MIGRATION_6_7`.
- **التغيير المُجرى:** إضافة `وMIGRATION_6_7` إلى سلسلة النص المعروض.
- **التحقق المستقل:** **Verified** في الكود (`LocalAuditSystemTab.kt:289`).
- **فجوة اختبارية (`P2-04`):** رغم أن اسم الاختبار `P32PhaseAAcceptanceTest.kt:417` يذكر `migration list text`، فإن الكود الفعلي للسطرين `458–459` يتحقق من `LocalSchoolMigrations.ALL_MIGRATIONS` و`SCHEMA_VERSION == 7` فقط، **ولا يفحص النص المعروض في `LocalAuditSystemTab` عبر Compose**.

### إصلاح إضافي (رابع) مكتشف أثناء الاختبار: تزامن تصفير لوحة التحكم عند التبديل
- **الموقع:** `LocalFoundationViewModel.kt:228–230, 278–279`.
- **التغيير المُجرى:** تعيين `pendingRole`/`pendingProfileId` وتصفير `dashboardState = LocalDashboardState.Loading` **قبل** استدعاء `suspend` لجلب الملف من Room.
- **التحقق المستقل:** **Verified**، مع ملاحظة حالة حدّية واحدة موثقة في `P2-03` (`switchProfile` إذا أعاد `getProfileById` قيمة `null` تبقى `dashboardState` على `Loading`).

---

## 6. مراجعة الاختبارات والبناء

### أ. الأعداد الفعلية من ملفات XML (`app/build/test-results/testDebugUnitTest/TEST-*.xml`)
- **عدد مجموعات الاختبار (Suites):** `46` (**Verified**)
- **إجمالي الاختبارات:** `226` (**Verified**)
- **الناجحة:** `226` | **الفاشلة (`failures`):** `0` | **الأخطاء (`errors`):** `0` | **المتخطاة (`skipped`):** `0` (**Verified**)
- **تصنيف الاختبارات الفعلي:**
  - **Robolectric (JVM):** `43` مجموعة / `216` اختباراً.
  - **Pure JVM Unit:** `3` مجموعات / `10` اختبارات (`EmailHasherAndValidatorsTest` [5]، `ExampleUnitTest` [1]، `PermissionPolicyTest` [4]).
  - **Instrumented / Emulator / Real Device (`androidTest`):** **`0` اختبارات مُنفّذة** (يوجد `ExampleInstrumentedTest.kt` فقط دون تنفيذ لعدم توفر Emulator/ADB).

### ب. ملاحظات على كفاية اختبارات الصلاحيات (فجوات الاختبار)
- **مغطّى بشكل جيد:** عزل المعلم 1 مقابل 2 (شعبة + مادة في الشعبة نفسها `sec_demo_i1_a`)، حالة `ON_LEAVE` عبر المستودعات، غياب `actorProfileId`، `teacherScopeResolver = null`، ملف مدرسة أخرى، `TRANSFERRED`، `isArchived`، تبديل الأدوار الستة السريع (`P151DashboardIntegrityTest`)، وإصلاح `dismissEventReminder` و`SchoolTaskRepository`.
- **فجوات اختبارية محددة (`P2-04`):**
  1. عدم اختبار نص `LocalAuditSystemTab.kt:289` فعلياً عبر Compose UI في `P32PhaseAAcceptanceTest.kt`.
  2. اختبار `switchProfile` (`P32PhaseAAcceptanceTest.kt:503–512`) يثبت تغيّر `activeProfile.id` وعودة الحالة `Ready` لكنه لا يؤكد تغيّر أرقام لوحة التحكم فعلياً من بيانات المعلم 1 إلى المعلم 2 (كلاهما لديه `3` طلاب، بينما يختلف `classroomNotesCount`: `1` مقابل `0`).
  3. لا يوجد اختبار مباشر في `P32PhaseAAcceptanceTest.kt` لمحاولة المعلم 1 تعديل سجل حضور المعلم 2 عبر `updateAttendanceRecord(recordId)` (مختبر لأدوار غير مخولة في `P161:345` فقط).
  4. لا يوجد اختبار يوثق صراحةً قرار السماح/الرفض عند إغلاق معلم `ACTIVE` لتذكير حدث عام أنشأه المدير.

### ج. التحقق من ملف APK والتوقيت
- **المسار:** `app/build/outputs/apk/debug/app-debug.apk` (**Verified**)
- **الحجم الدقيق:** `33,927,038` بايت (`33M` عبر `ls -lh`) (**Verified**)
- **SHA-256:** `53d6b83411cea817b08152a2d49e7d58d91a29bc604a45c76f906b25c9d90f5e` (**Verified** — مطابق تماماً للتقرير)
- **توقيت البناء مقارنةً بالكود والاختبارات (`UTC`):**
  - أحدث تعديل في `app/src/main/**/*.kt`: `2026-12-26 09:40:44` (`LocalFoundationViewModel.kt`)
  - وقت إنشاء `app-debug.apk`: `2026-12-26 09:44:21` (**أحدث من الكود المصدري — `APK_AFTER_MAIN = True`**)
  - أحدث تعديل في `app/src/test/**/*.kt`: `2026-12-26 09:46:07` (`P32PhaseAAcceptanceTest.kt`)
  - وقت تقارير XML للاختبارات: `2026-12-26 09:47:10` (**أحدث من الكود والاختبارات**)
- **ملاحظة:** نجاح `assembleDebug` **لا يثبت** نجاح التشغيل الفعلي على جهاز Android (**Not Verified**).

---

## 7. تدقيق نقطة الاستعادة

- **الموقع:** `/tmp/iraqi_school_phase_a_restore_20261226` (**Verified**)
- **الملفات الموجودة:** `project_snapshot.tar.gz` (`1.3M`)، `files_sha256_manifest.txt` (`245` سطراً)، `SHA256SUMS.txt` (`90` بايت).
- **بصمة الأرشيف:** المتوقعة = الفعلية = `197b1dda526855bae36b4deeec90d6ff6a2dc49a5c00db3b35c944e1838330c1` (**Verified**).
- **سلامة الأرشيف ومطابقة المانيفست:** `tar -tzf` سليم (`318` إدخالاً: مجلدات + `245` ملفاً عادياً)، والفحص الكامل لكل ملف داخل الأرشيف في الذاكرة أعاد: `MATCHED=245, MISMATCHED=0, MISSING_IN_TAR=0, EXTRA_IN_TAR=0` (**Verified**).
- **استثناء الملفات الحساسة:** تأكد وجود `app/google-services.json` و`debug.keystore` و`.env.example` في مساحة العمل وعدم وجود أي منها داخل الأرشيف أو المانيفست (**Verified**).
- **مقارنة النسخة المرجعية بالحالة الحالية:** من أصل `245` ملفاً في المانيفست: **`209` ملفات دون تغيير**، **`36` ملفاً معدّلاً** (تشمل ملفات `P3.2.2–P3.2.4` والاختبارات و`PROMOTIONAL_PROTOTYPE_KNOWN_LIMITATIONS.md`)، **`0` ملفات مفقودة**، إضافةً إلى `1` ملف اختبار جديد (`P32PhaseAAcceptanceTest.kt`) و`5` تقارير جديدة في الجذر (**Verified**).
- **القيود والأثر:**
  - لم تُجرَ تجربة فك ضغط وبناء كاملة من الأرشيف حفاظاً على قيد READ-ONLY (**Not Verified**).
  - غياب `.git` يعني فقدان تاريخ Commits والفروقات التفصيلية (diff) لكل سطر داخل الحاوية.
  - وجود نقطة الاستعادة داخل `/tmp` يعرضها للزوال عند إعادة إنشاء الحاوية ما لم تُنسخ خارجها.

---

## 8. قائمة العيوب والملاحظات (`P0`–`P3`)

### P0 — عيوب مانعة للاعتماد
- **لا يوجد.**

### P1 — متطلبات مهمة قبل العرض أمام مدير مدرسة
- **P1-01 (غير مُتحقَّق تشغيلياً):**
  - **الوصف:** لم يُختبر التطبيق على جهاز Android حقيقي أو Emulator أو ADB.
  - **الدليل:** صفر نتائج Instrumented Tests في XML؛ `ExampleInstrumentedTest.kt` فقط في `androidTest/`.
  - **الموقع:** بيئة التنفيذ / `app/build/outputs/apk/debug/app-debug.apk`.
  - **الأثر:** خطر ظهور عيوب بصرية/RTL/لوحة مفاتيح/تكبير خط `2.0x`/TalkBack/أداء أثناء العرض الحي.
  - **التوصية:** تنفيذ قائمة الفحص البشري المكونة من 12 بنداً في `PROMOTIONAL_PROTOTYPE_FINAL_TEST_REPORT.md` على جهاز Android فعلي قبل أي عرض أمام مديري المدارس.

### P2 — نواقص مقبولة مع التوثيق
- **P2-01:** `dismissEventReminder` يسمح لأي معلم `ACTIVE` بإغلاق تذكير حدث عام أنشأه المدير (`CalendarTasksPermissionRules.kt:142–143` و`CalendarRepository.kt:388–423`) مما يعدّل `reminderDismissed = true` عالمياً لجميع الأدوار. **التوصية:** توثيق هذا السلوك أو تحويل التذكيرات إلى حالة لكل مستخدم في إصدار إنتاجي لاحق.
- **P2-02:** التحقق من المدخلات أو البحث عن الكيان يسبق فحص نطاق المعلم في: `EducationalToolsRepository` (`createLessonPlan`, `createQuestion`, `createClassroomNote`)، `GradesExamsRepository` (`observeGradesForExam`, `createExam`, `recordOrUpdateStudentGrade`)، `CalendarRepository` (`updateEvent`, `dismissEventReminder`)، `SchoolTaskRepository` (`createTask`, `updateTask`, `updateTaskStatus`, `dismissTaskReminder`). **الأثر:** لا يُكتب أي سجل غير مصرح، لكن المعلم `ON_LEAVE` أو المحجوب قد يتلقى `ValidationError`/`NotFound` بدلاً من `Denied`. **التوصية:** تقديم فحص النطاق على فحص المدخلات والوجود في حزمة تحسين مستقبلية.
- **P2-03:** في `LocalFoundationViewModel.kt:278–284`، إذا أعاد `repository.getProfileById` قيمة `null` أثناء `switchProfile` تبقى `dashboardState` على `Loading` دون استرجاع. **الأثر:** منخفض (الواجهة تعرض فقط الملفات القادمة من القاعدة). **التوصية:** استرجاع الحالة أو إظهار خطأ عند غياب الملف.
- **P2-04:** فجوات تغطية في `P32PhaseAAcceptanceTest.kt`: (أ) عدم فحص نص `LocalAuditSystemTab.kt:289` عبر Compose؛ (ب) عدم التحقق من تغيّر مقاييس لوحة التحكم الرقمية عند `switchProfile`؛ (ج) عدم وجود اختبار مباشر لمحاولة معلم تعديل سجل حضور معلم آخر بـ `updateAttendanceRecord`. **التوصية:** تعزيز الاختبارات عند أقرب جولة تعديل لاحقة.
- **P2-05:** `EducationalToolsViewModel.kt:156` يشترك في `foundationRepository.observeAcademicYears(school.id)` غير المصفّاة بدلاً من أعوام `schoolAdminRepository` المصفّاة. **الأثر:** إظهار أسماء أعوام سابقة فقط دون أي تسريب للطلاب/الدرجات (والمستودع يرفض الكتابة في الأعوام السابقة).
- **P2-06:** غياب `.git` وتخزين نقطة الاستعادة في `/tmp` المؤقت، وعدم تنفيذ استعادة اختبارية كاملة للأرشيف. **التوصية:** حفظ نسخة خارجية من `/tmp/iraqi_school_phase_a_restore_20261226` وتهيئة مستودع Git خارج الحاوية أو عند التصدير.
- **P2-07:** غياب زر `Demo Reset` في الواجهة (`local/`). **الأثر:** تبقى التعديلات التجريبية محفوظة حتى مسح بيانات التطبيق من إعدادات الجهاز. **التوصية:** مسح بيانات التطبيق قبل العرض الفعلي والإفصاح عن ذلك.
- **P2-08:** `LocalDemoShellComponents.kt:305` يعود بصرياً لأول ملف للدور إذا كان `activeProfileId` غير مطابق، و`SchoolAdminRepository.kt:61` يستخدم `observePrimarySchool()` (آمن لمحلي ذي مدرسة واحدة فقط). **الأثر:** تجميلي/معماري منخفض.

### P3 — تحسينات مستقبلية خارج الاعتماد الحالي
- **P3-01:** توحيد دوال `checkTeacher*WriteScope` المكررة في المستودعات، وتجزئة ملفات الواجهة السبعة الكبيرة (`5,309` سطراً إجمالاً)، وإزالة بقايا نصوص `"قريباً"` من الشاشة القديمة غير المستخدمة `RoleHomeScreen.kt:129,475`.

---

## 9. الجاهزية الترويجية والقيود الواجب إعلانها أثناء العرض

### أ. تصنيف الوظائف الفعلي
- **منفّذة وتعمل محلياً (Local-First):** جميع الوحدات العشر، عزل المعلمين في المستودعات الثمانية ورفض `TEACHER` في الأربع الأخرى، تبديل الأدوار الستة وملفَّي المعلمين، وسجل التدقيق المحلي، والترحيلات حتى `SCHEMA_VERSION = 7`.
- **محاكية محلياً فقط:** نظام الأدوار وتبديل المستخدمين (لا توجد مصادقة خادم/OAuth مطلوبة للتنقل المحلي)، والتذكيرات داخل التطبيق فقط، والمرفقات الوصفية (`Metadata-only`) في المكتب الرقمي، والبيانات الاصطناعية (`بيانات افتراضية تجريبية`).
- **غير منفّذة / مؤجلة:** الحضور الجماعي (`P3.3`)، إدخال الدرجات الجماعي، تصدير/طباعة `PDF`/`CSV`، المرفقات الثنائية الفعلية، المزامنة السحابية وتعدد المدارس، النسخ الاحتياطي السحابي، الإشعارات النظامية (`WorkManager`/`FCM`)، زر `Demo Reset`، وبعض نماذج التعديل المشار إليها في `PROMOTIONAL_PROTOTYPE_KNOWN_LIMITATIONS.md`.
- **لم يتم التحقق منها:** سلوك التطبيق الفعلي على هاتف/جهاز لوحي Android (الأداء، `RTL` الفعلي، لوحة المفاتيح، `TalkBack`، تكبير الخط `2.0x`، الوضع الداكن والهادئ، حفظ البيانات بعد `Force Stop`).

### ب. تناقضات أو إغفالات رُصدت بين التقارير والكود
- لا توجد تناقضات جوهرية في العزل أو الأرقام أو البناء.
- رُصدت ثلاث فجوات توثيق/اختبار صغيرة فقط: (1) اسم اختبار `migration list text` في `P32PhaseAAcceptanceTest.kt` لا يفحص النص الفعلي في `LocalAuditSystemTab.kt`؛ (2) انتشار نمط التحقق قبل النطاق في `createLessonPlan`/`createClassroomNote`/`createExam`/`updateEvent`/`createTask` وليس `createQuestion` وحدها؛ (3) عدم ذكر أثر `dismissEventReminder` العام على أحداث المدير في `PROMOTIONAL_PROTOTYPE_KNOWN_LIMITATIONS.md`.

### ج. ما يجب الإفصاح عنه صراحةً أمام مدير المدرسة
1. التطبيق يعمل **محلياً بالكامل** بـ **بيانات اصطناعية تجريبية**؛ ليست هناك مصادقة خادم أو مزامنة سحابية في هذه النسخة.
2. لا تتوفر في هذه النسخة عمليات جماعية (`P3.3` / درجات جماعية) أو طباعة/تصدير `PDF`/`CSV` أو مرفقات ملفات فعلية أو إشعارات خارج التطبيق.
3. إغلاق تذكير حدث مدرسي عام من معلم نشط يخفي التذكير في القاعدة المحلية على الجهاز.
4. يجب إتمام الفحص البشري على هاتف Android فعلي قبل أي عرض رسمي، ومسح بيانات التطبيق قبل العرض لإظهار الحالة النظيفة.

---

## 10. القرار النهائي

> ### **B. ACCEPT WITH CONDITIONS — اعتماد مشروط للمرحلة A**

**مبررات القرار:**
- لا توجد عيوب `P0` تهدد سلامة البيانات أو تسمح بتجاوز عزل المعلمين في طبقة المستودعات؛ جميع ادعاءات التنفيذ الرئيسية والعيوب الثلاثة (بالإضافة لإصلاح التزامن) والاختبارات الـ `226/226` وملف `app-debug.apk` ونقطة الاستعادة تم التحقق منها مباشرةً (`Verified`).
- لم يُختَر **A. ACCEPT** بسبب شرطين أساسيين قبل العرض الحي: غياب أي اختبار تشغيل على جهاز Android حقيقي أو Emulator (`P1-01`)، وضرورة الإفصاح/الانتباه لملاحظات `P2` الموثقة أعلاه (ولا سيما `P2-01` و`P2-02` و`P2-04` و`P2-06` و`P2-07`).
- لم يُختَر **C. REJECT** لعدم وجود أي إخفاق وظيفي أو أمني جوهري في نطاق Phase A.

**انتهى التدقيق المستقل دون تعديل أي ملف قائم في المشروع. العمل متوقف الآن بانتظار قرار مالك المشروع.**
