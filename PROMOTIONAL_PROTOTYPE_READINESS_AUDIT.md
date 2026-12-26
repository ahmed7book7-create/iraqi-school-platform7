# Comprehensive Promotional Prototype Readiness Audit — تدقيق الجاهزية للنسخة الترويجية

- **المشروع:** منصة المدرسة العراقية (`Iraqi School Platform` / `منصة المدرسة`)
- **النطاق:** النسخة الترويجية المحلية فقط (`Local-First Promotional Prototype`) — **ليست** جاهزية إنتاج سحابي.
- **نوع المهمة:** **`READ-ONLY AUDIT`** (دون تعديل أي كود أو قاعدة بيانات أو تنفيذ Migration أو إنشاء Commit/Tag).
- **تاريخ التدقيق:** 2026-12-26
- **القاعدة والمنهجية:** فحص مباشر للكود الفعلي الحالي ونتائج الاختبارات المصدّرة (XML) والوثائق داخل المستودع؛ **دون** اعتبار وجود الشاشة دليلاً على اكتمال وظيفتها، **ودون** اعتبار نجاح اختبارات JVM/Robolectric دليلاً على تجربة المستخدم الفعلية على جهاز Android.

---

## 1. الملخص التنفيذي الصريح

| المؤشر | القيمة المثبتة | الملاحظة |
| :--- | :--- | :--- |
| **نسبة الإنجاز الصارمة المثبتة آلياً (JVM/Robolectric فقط)** | **`43.0%`** (`43 / 100`) | تحتسب فقط البنود المكتملة 100% والمتحقق منها آلياً (انظر `PROMOTIONAL_PROTOTYPE_ACCEPTANCE_MATRIX.md`). |
| **بنود جزئية (مبنية وتعمل لكنها تنقصها وظائف/إصلاحات)** | **`39.0%`** (`39 / 100`) | أبرزها: الدرجات (بلا إدخال جماعي)، المالية (بلا إيصال PDF)، المكتب الرقمي (مرفقات وصفية فقط)، التقويم (ثغرة `dismissEventReminder`)، وعزل المعلم (`P3.2.1` فقط دون تطبيقه في المستودعات). |
| **بنود غير منفذة** | **`14.0%`** (`14 / 100`) | الحضور الجماعي (`P3.3`)، واجهة ربط المعلمين (`P3.2.4`)، التصدير/الطباعة/المشاركة (`EXPORT`)، إعادة ضبط بيانات العرض (`Demo Reset`). |
| **بنود غير متحقق منها على جهاز فعلي / Emulator** | **`4.0%`** (`4 / 100`) | `androidTest/` يحوي القالب الافتراضي فقط؛ نسبة التحقق على جهاز حقيقي = **`0.0%`**. |
| **إجمالي الاختبارات الآلية الحالية** | **221 / 221 ناجح** (45 ملف XML) | 0 فاشل، 0 أخطاء، 0 متجاهَل — عبر Robolectric 4.16.1 (`@Config(sdk = [36])`) وJVM. |
| **نسخة قاعدة البيانات الحالية** | **Room `SCHEMA_VERSION = 7`** (26 جدولاً) | `exportSchema = true` (`1.json`–`7.json`)، `MIGRATION_1_2..6_7`، بدون `fallbackToDestructiveMigration()`. |
| **حالة Git** | **`.git` غير موجود في الحاوية المستعادة** | `fatal: not a git repository`؛ لم يتم إنشاء Commit أو Tag ولم يُختلق أي SHA. آخر نقاط مرجعية موثّقة في `docs/` و`P3_2_TEACHER_SECTION_ISOLATION_DESIGN.md`: `C1.4 = 73909fc...`، `A1-complete = 3f939e4...`، `baseline-v0 = f22f317...`. |
| **الساعات المتبقية (تقديرية)** | **الفئة A: `15–22.5` س** / **A+B: `55–79.5` س** | مفصّلة دون تكرار في `PROMOTIONAL_PROTOTYPE_REMAINING_EFFORT.md`. |

**الحكم التنفيذي المباشر:** التطبيق **متين معمارياً وبيانياً** ويمتلك قاعدة Room علاقاتية حقيقية و221 اختباراً ناجحاً وواجهة عربية موحدة (`C1.1`–`C1.3`)، **لكنه ليس جاهزاً بعد لعرض ترويجي حي غير محمي أمام مدراء مدارس أو مستثمرين** قبل إغلاق ثلاث فجوات حاسمة (الفئة A): **(1)** تطبيق عزل المعلم في المستودعات وتبديل `activeProfileId` (`P3.2.2`–`P3.2.4`)، **(2)** إصلاح ثغرة `CalendarRepository.dismissEventReminder` وتحديث سطر التشخيص `LocalAuditSystemTab.kt:286`، **(3)** التحقق الفعلي على جهاز Android حقيقي أو Emulator.

---

## 2. مراجعة الأقسام العشرة (استناداً إلى الكود الفعلي)

| # | القسم | الشاشات والحوارات (أسطر) | CRUD والوظائف المنفذة فعلياً | البحث والتصفية | ربط Room | Loading / Empty / Error | الصلاحيات (RBAC) | اختبارات موجودة | ما لا يزال جزئياً / غير مكتمل |
| :-: | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **1** | **إدارة المدرسة** (`school`) | `SchoolAdminScreen` (781) + `SchoolAdminDialogs` (298) + `SchoolAdminViewModel` | **CRUD كامل** للسنوات الدراسية والصفوف والشعب والمواد + تعيين السنة الحالية + أرشفة + حذف آمن (`ConfirmDeleteDialog`). | نعم (`searchQuery`, `showArchived`) | حقيقي (`local_schools`, `local_academic_years`, `local_grade_levels`, `local_sections`, `local_subjects`) | `StandardLoadingState`, `GamifiedEmptyState`, `FeedbackBannerCard`, `SafeAlertDialogFrame`, `ArabicDateField` | `VIEW` للجميع؛ كل التعديلات `PRINCIPAL` فقط (`denyIfNotAllowed`). | `P22RepositoriesAndRbacTest`, `P22ScreensUiTest`, `A1DeletionSafetyTest`, `C11` | **مكتمل وظيفياً.** ملاحظة صغيرة: `LocalAuditSystemTab.kt:286` يذكر `MIGRATION_1_2..5_6` وينسى `MIGRATION_6_7`. ولا يوجد تصدير فعلي. |
| **2** | **إدارة الطلاب** (`students`) | `StudentManagementScreen` (414) + `StudentManagementDialogs` (200) + VM | **CRUD كامل** + نقل طالب بين الشعب + أرشفة + حذف آمن مع فحص الاعتماديات. | نعم (`searchQuery`, `gradeFilterId`, `sectionFilterId`, `statusFilter`, `showArchived`) | حقيقي (`local_students`) | موحدة بالكامل + `ArabicDateField` | `VIEW`: المدير/المعاون/المعلم/الإداري؛ `CREATE`/`UPDATE`: دون المعلم؛ `ARCHIVE`/`EXPORT`: مدير/معاون؛ `DELETE`: مدير فقط. | `P22RepositoriesAndRbacTest`, `P22ScreensUiTest`, `A1DeletionSafetyTest`, `P04EditDialogLifecycleTest` | **مكتمل على مستوى الدور.** **فجوة حرجة:** المعلم ما زال يرى **كل** طلاب المدرسة لعدم تفعيل `TeacherScopeResolver` (`P3.2.2`). ولا يوجد تصدير. |
| **3** | **إدارة المعلمين** (`teachers`) | `TeacherManagementScreen` (465) + `TeacherManagementDialogs` (233) + VM | **CRUD كامل** للمعلمين + إسناد/إزالة `(شعبة، مادة)` + أرشفة + حذف آمن (`removeAssignment` مصحح إلى `DELETE` في A1). | نعم (`searchQuery`, `statusFilter`, `showArchived`) | حقيقي (`local_teachers`, `local_teacher_assignments`) | موحدة بالكامل + `SafeAlertDialogFrame` + `ArabicDateField` | `VIEW`: مدير/معاون/إداري/تقني؛ التعديل/الحذف/الإسناد: `PRINCIPAL` فقط. | `P22RepositoriesAndRbacTest`, `P22ScreensUiTest`, `A1DeletionSafetyTest`, `C12DialogsConsistencyTest` | **فجوة:** لا توجد واجهة للمدير لربط/فك ربط ملف الموظف بسجل المعلم (`P3.2.4`)، ولا دالة للمعلم لعرض إسناداته الخاصة فقط. ولا يوجد تصدير. |
| **4** | **الحضور والغياب** (`attendance`) | `AttendanceScreen` (645) + `AttendanceDialogs` (239) + `AttendanceComponents` + VM | تسجيل حضور **فردي**، تعديل سجل، حذف آمن للمدير فقط. | نعم (`searchQuery`, `sectionFilterId`, `dateFilterIso`, `statusFilter`) | حقيقي (`local_attendance_records`) | موحدة بالكامل + `ArabicDateField` | `VIEW`: مدير/معاون/معلم/إداري؛ `CREATE`/`UPDATE`: مدير/معاون/معلم؛ `DELETE`: مدير. | `P16AAttendanceUiTest` (4)، `P161DailyOperationsIntegrityAuditTest` (22)، `P23RelationalAndRecordsTest`, `P23ScreensUiTest` | **غير مكتمل:** لا يوجد **حضور جماعي لشعبة كاملة (`P3.3`)**. **فجوة حرجة:** المعلم غير معزول حسب شعبه في القراءة أو الكتابة (`P3.2.2`). لا يوجد تصدير. |
| **5** | **الدرجات والامتحانات** (`grades`) | `GradesExamsScreen` (667) + `GradesExamsDialogs` (305) + `GradesExamsComponents` + VM | إنشاء امتحان، إدخال/تحديث درجة **فردية**، سير عمل `DRAFT → UNDER_REVIEW → APPROVED_LOCKED` وإرجاع وإعادة فتح، حذف مقيد (`gradedCount == 0`). | نعم (`searchQuery`, `statusFilter`) | حقيقي (`local_exams`, `local_student_grades`) | موحدة بالكامل + `ArabicDateField` + `ReasonConfirmDialog` | `VIEW`/`CREATE`/`UPDATE`: مدير/معاون/معلم؛ `APPROVE_LOCK`/`ARCHIVE`/`EXPORT`: مدير/معاون؛ `DELETE`: مدير فقط. | `P16BGradesExamsUiTest` (3)، `P23RelationalAndRecordsTest`, `P23ScreensUiTest`, `A1DeletionSafetyTest` | **جزئي:** لا يوجد تعديل لبيانات الامتحان المسودة بعد الإنشاء، ولا إدخال درجات جماعي سريع، ولا تصدير كشوف درجات. **فجوة حرجة:** لا يوجد عزل `(sectionId, subjectId)` للمعلم (`P3.2.3`). |
| **6** | **التقويم والمهام** (`calendar`) | `CalendarTasksScreen` (1007) + `CalendarDialogs` (470) + `CalendarViews` + VM | **CRUD كامل** للأحداث (بما فيها التكرار) والمهام + تغيير حالة المهمة + إغلاق التذكير + أرشفة + حذف آمن. | نعم (`eventSearchQuery`, `taskSearchQuery`, `taskFilterPreset`) | حقيقي (`local_calendar_events`, `local_school_tasks`) | موحدة بالكامل + `ArabicDateField` | `CalendarTasksPermissionRules` مفروضة في جميع العمليات **عدا `dismissEventReminder`**. | `P16CCalendarTasksUiTest` (3)، `P24CalendarTasksRepositoryTest` (5)، `P24CalendarTasksScreensUiTest` (2) | **ثغرة RBAC مؤكدة:** `CalendarRepository.dismissEventReminder` (`L328`) لا يفحص الصلاحيات! **ملاحظة عزل:** فلترة المهام تعتمد على `assigneeRole` لا `profileId`. لا إشعارات نظامية حقيقية (`WorkManager`/`AlarmManager`). |
| **7** | **الإدارة المالية** (`finance`) | `FinancialScreen` (731) + `FinancialDialogs` (545) + VM | إنشاء بنود وفواتير وتحصيل دفعات وإصدار سندات، إلغاء فاتورة وعكس سند محاسبي مع سبب (`ReasonConfirmDialog`)، أرشفة، منع الحذف المباشر للسندات. | نعم (`searchQuery`, `showArchived`, حالة الفاتورة/نوع السند) | حقيقي (`local_finance_categories`, `local_student_invoices`, `local_financial_vouchers`) | موحدة بالكامل + `ArabicDateField` | **عزل صارم:** `PRINCIPAL` و`ACCOUNTANT` فقط (حتى `TECH_ADMIN` مرفوض تماماً). | `P25FinanceAndEduToolsTest` (6)، `P25ScreensUiTest` (4)، `C11` | **جزئي:** لا توجد طباعة أو تصدير **إيصال PDF/مشاركة**، ولا تعديل لبند مالي أو مسودة فاتورة قبل السداد. |
| **8** | **الأدوات التعليمية** (`education`) | `EducationalToolsScreen` (717) + `EducationalToolsDialogs` (498) + VM | إنشاء/حذف خطط دروس (مع تغيير الحالة)، إنشاء/حذف أسئلة، إنشاء/حذف ملاحظات صفية. | نعم (`searchQuery`) | حقيقي (`local_lesson_plans`, `local_question_bank`, `local_classroom_notes`) | موحدة بالكامل + `SafeAlertDialogFrame` + `ArabicDateField` | `VIEW`/`CREATE`/`UPDATE`/`ARCHIVE`: مدير/معاون/معلم؛ `DELETE`/`APPROVE_LOCK`: مدير/معاون. | `P25FinanceAndEduToolsTest`, `P25ScreensUiTest`, `C12DialogsConsistencyTest`, `A1DeletionSafetyTest` | **جزئي:** لا يوجد **تعديل (`UPDATE`)** لمحتوى خطة الدرس أو السؤال أو الملاحظة الصفية بعد الإنشاء. **فجوة حرجة:** المعلم غير معزول حسب شعبه/مواده (`P3.2.3`). |
| **9** | **مكتب المدرسة الرقمي** (`office`) | `DigitalOfficeScreen` (761) + `DigitalOfficeDialogs` (486) + VM | إنشاء مستند (صادر/وارد/تعميم)، انتقال حالة سير العمل، تحويل/إسناد، إضافة بيانات مرفق، حذف ذرّي للمسودة. | نعم (`searchQuery`) | حقيقي (`local_office_documents`, `local_office_attachments`, `local_office_workflow_logs`) | موحدة بالكامل + `ArabicDateField` | `VIEW`: كل الأدوار **عدا `TEACHER`**؛ `CREATE`/`UPDATE`: مدير/معاون/إداري؛ `APPROVE_LOCK`/`ARCHIVE`: مدير/معاون؛ `DELETE`: مدير. | `P26OfficeAndAnalyticsTest` (3)، `P26ScreensUiTest` (5)، `A1DeletionSafetyTest` | **جزئي (محاكاة جزئية):** المرفقات **بيانات وصفية فقط** (`fileName`, `mimeLabel`, `storageRefNote`, `sizeKb` — **بلا اختيار أو حفظ أو فتح ملف فعلي**!). لا يوجد تعديل لمحتوى المسودة ولا تصدير PDF. |
| **10** | **التحليلات وجودة البيانات** (`analytics`) | `AnalyticsDataQualityScreen` (497) + VM | عرض مؤشرات تشغيلية حية (تبويب `METRICS`) + كشف مشاكل جودة البيانات (تبويب `DATA_QUALITY`). | **لا** (تبويبان فقط، **بلا بحث أو تصفية**) | حقيقي (حسابات حية مباشرة من جداول الأقسام 1–9) | موحدة (`StandardLoadingState`, `GamifiedEmptyState`, `FeedbackBannerCard`) | `VIEW`: مدير/معاون/تقني فقط؛ `EXPORT`: مدير/معاون. | `P26OfficeAndAnalyticsTest`, `P26ScreensUiTest`, `C11` | **جزئي:** لا يوجد بحث أو تصفية لمشاكل جودة البيانات، ولا انتقال مباشر (`Drill-down`) للسجل المتأثر، ولا تصدير تقارير. |

---

## 3. مراجعة الأدوار الستة والصلاحيات على مستوى المستودعات

| الدور | ما يراه (حسب `LocalPermissionPolicy`) | ما يعدّله | هل توجد ثغرة على مستوى المستودع؟ |
| :--- | :--- | :--- | :--- |
| **`PRINCIPAL`** | جميع الأقسام الـ 10 كاملةً. | كل العمليات بما فيها إعدادات المدرسة، الحذف، الاعتماد، الربط/فك الربط، والمالية. | لا — سليم ضمن النموذج المحلي. |
| **`VICE_PRINCIPAL`** | 9 أقسام (**ممنوع من المالية**). | الطلاب، الحضور، الدرجات (مع `APPROVE_LOCK`)، التقويم/المهام، الأدوات التعليمية، المكتب الرقمي (مع `APPROVE_LOCK`)، **دون** تعديل المدرسة/المعلمين/الحذف النهائي. | لا — سليم ضمن النموذج المحلي. |
| **`TEACHER`** | المدرسة، الطلاب، الحضور، الدرجات، التقويم/المهام، الأدوات التعليمية (**ممنوع من** إدارة المعلمين، المالية، المكتب الرقمي، التحليلات). | الحضور (`CREATE`/`UPDATE`)، الدرجات (`CREATE`/`UPDATE` دون `APPROVE_LOCK`)، مهام/أحداث محددة، الأدوات التعليمية. | **نعم — فجوة عزل مؤكدة (`P3.2.2`/`P3.2.3`):** رغم تنفيذ `TeacherScopeResolver` في `P3.2.1`، **صفر مستودعات تستدعيه اليوم!** المعلم يستطيع قراءة وكتابة بيانات **خارج شعبه ومواده**، ويرى مهام معلمين آخرين لأن الفلترة بـ `assigneeRole` لا `profileId`، ولا يملك `LocalFoundationViewModel` تبديلاً بين معلمَين بـ `activeProfileId`. |
| **`ADMIN_STAFF`** | المدرسة، الطلاب، المعلمين، الحضور، التقويم/المهام، المكتب الرقمي (**ممنوع من** الدرجات، المالية، الأدوات التعليمية، التحليلات). | الطلاب (`CREATE`/`UPDATE`)، التقويم/المهام (دون `EXAM_DEADLINE` أو مهام القيادة)، المكتب الرقمي (`CREATE`/`UPDATE`). | لا — (عدا الملاحظة الطفيفة على `dismissEventReminder`). |
| **`ACCOUNTANT`** | المدرسة، التقويم/المهام، المالية، المكتب الرقمي (**ممنوع من** الطلاب، المعلمين، الحضور، الدرجات، الأدوات التعليمية، التحليلات). | المالية فقط (`CREATE`/`UPDATE`/`EXPORT`؛ دون `DELETE`/`APPROVE_LOCK`/`ARCHIVE`). | **نعم — ثغرة طفيفة مؤكدة:** `CalendarRepository.dismissEventReminder` (`L328`) لا يفحص صلاحيات RBAC ويسمح حتى لـ `ACCOUNTANT` بإغلاق تذكير حدث! |
| **`TECH_ADMIN`** | المدرسة، المعلمين (عرض فقط)، التقويم/المهام، المكتب الرقمي (عرض فقط)، التحليلات (عرض فقط) (**ممنوع من** المالية، الطلاب، الحضور، الدرجات، الأدوات التعليمية). | أحداث/مهام تقنية محددة فقط. صفر وصول مالي وصفر تعديل/اعتماد درجات. | لا — سليم (عدا `dismissEventReminder`). |

> **التحقق الصريح من `P3.2`:** نُفّذت **الحزمة `P3.2.1` فقط** (Schema v7 + `MIGRATION_6_7` + `local_staff_teacher_links` + `TeacherScopeResolver` + `StaffTeacherLinkManager` + `P32TeacherLinksDemoSeeder` + الاختبارات). **لم يُنفّذ العزل داخل أي مستودع (`0/15`) ولا تبديل `activeProfileId` في الواجهة (`P3.2.2`–`P3.2.4`).**

---

## 4. مراجعة تجربة العمليات اليومية (من منظور الكود الفعلي)

| العملية اليومية | الحالة الحالية | أبرز عائق في العرض الحي |
| :--- | :--- | :--- |
| إنشاء طالب وتعديله | **منفذة** (مع `ArabicDateField` + تأكيد حذف + تحقق تكرار) | لا توجد معوقات كبرى (عدا عزل المعلم). |
| تسجيل الحضور | **جزئية من منظور العملية اليومية** | تسجيل **فردي طالب بطالب فقط** — بطيء وممل أمام مدير أو معلم يتابع شعبة من 35 طالباً. |
| إنشاء امتحان وإدخال الدرجات | **جزئية** | لا تعديل لبيانات الامتحان المسودة، وإدخال الدرجة طالب بطالب (لا إدخال جماعي)، ولا تصدير كشف درجات. |
| إدارة المعلمين وتكليفاتهم | **منفذة** (عدا واجهة ربط الهوية) | لا توجد واجهة للمدير لربط ملف `TEACHER` بسجل المعلم (`P3.2.4`). |
| إنشاء مهمة ومتابعتها | **منفذة (بملاحظة)** | ثغرة `dismissEventReminder` وفلترة المهام بالدور لا `profileId`. |
| تسجيل عملية مالية وإصدار إيصال | **جزئية** | القيد والسند والمنطق المحاسبي والعكس **منفذة بدقة**، لكن **لا يوجد إصدار/طباعة/مشاركة إيصال PDF**. |
| إدارة المستندات والتعاميم | **جزئية** | المرفقات وصفية فقط (`storageRefNote`) بلا ملف فعلي، ولا تعديل لمحتوى المسودة. |
| عرض التحليلات | **جزئية** | أرقام حية صحيحة، لكن بلا بحث/تصفية في مشاكل الجودة ولا `Drill-down` ولا تصدير. |

---

## 5. مراجعة الاختبارات والتناقضات بين التقارير والكود

### أ) نتائج الاختبارات الحالية (من `app/build/test-results/testDebugUnitTest/TEST-*.xml`)
- **عدد ملفات الاختبار (XML):** **45 ملفاً** (46 ملف `.kt` في `app/src/test` لأن `TestCryptoSupport.kt` مساعد).
- **إجمالي الاختبارات:** **221 اختباراً** — **`221` ناجح / `0` فاشل / `0` أخطاء / `0` متجاهَل**.
- **البيئة:** JVM + Robolectric 4.16.1 (`@Config(sdk = [36])`). **لا توجد اختبارات جهاز حقيقي أو Emulator** (`app/src/androidTest/` يحوي القالب الافتراضي `ExampleInstrumentedTest.kt` فقط).

### ب) تناقضات موثّقة بين التقارير السابقة والكود الحالي
1. **`docs/POST_A1_ROADMAP_REVIEW.md` قديم جزئياً:** يذكر أن 7 شاشات تستخدم `CircularProgressIndicator` الخام، و5 حوارات تستخدم `AlertDialog(` الخام، و0 `DatePicker` عربي — بينما **الكود الحالي بعد C1.1–C1.3 أصلح هذه الفجوات الثلاث بالكامل** (صفر `CircularProgressIndicator` خام خارج الإطار الموحد، صفر `AlertDialog(` خام، و`ArabicDateField` مفعّل في 10 ملفات).
2. **`LocalAuditSystemTab.kt:286` متأخر عن الكود:** يعرض `SCHEMA_VERSION = 7` ديناميكياً، **لكنه يسرد نصياً `MIGRATION_1_2..MIGRATION_5_6` فقط ويغفل `MIGRATION_6_7`**.
3. **شاشة `RoleHomeScreen.kt` القديمة (خارج `local/`):** لا تزال تحوي نصوص `"قريباً"` (سطر 129 و475)، لكنها غير مرتبطة بـ `LocalSchoolDatabase`.
4. **غياب `.git` في الحاوية المستعادة:** أثر استرجاع الحاوية بعد خطأ نظام أدى لاختفاء `.git/`؛ تقارير المراحل السابقة تشير إلى SHAs حقيقية لم يعد ممكناً التحقق منها محلياً حالياً.

### ج) الاختبارات المفقودة
- اختبارات عزل معلمين اثنين داخل المستودعات (`P3.2.2`/`P3.2.3`) — لم تُنفّذ لأن العزل نفسه لم يُبنَ بعد.
- اختبار صلاحية `CalendarRepository.dismissEventReminder` لـ `ACCOUNTANT`.
- اختبارات الحضور الجماعي (`P3.3`)، التصدير الفعلي (`EXPORT`)، وإعادة ضبط بيانات العرض (`Demo Reset`).
- اختبارات `androidTest` / Espresso / جهاز Android فعلي (اللمس، RTL، تكبير الخط 2.0x، Light/Dark/Calm، الأداء، إعادة فتح التطبيق).

---

## 6. الخلاصة النهائية والتوصيات

- **ما الذي أنجزناه؟** بنية Room صلبة (Schema v7، 26 جدولاً، 7 ملفات مخطط مصدّرة، 0 مسح تدميري)، 10 وحدات متصلة بـ Room فعلياً، 6 أدوار بـ RBAC في المستودعات، أمان حذف شامل (`A1`)، واجهة عربية موحدة وحوارات موحدة ومنتقي تاريخ عربي (`C1.1`–`C1.3`)، وأساس هوية المعلم (`P3.2.1`)، مع **221 / 221** اختباراً آلياً ناجحاً.
- **ما الذي تبقى؟** (مفصل في `PROMOTIONAL_PROTOTYPE_REMAINING_EFFORT.md`):
  - **أقل نطاق مقنع وآمن للعرض (الفئة A — `15–22.5 ساعة`):** إكمال عزل المعلمين في المستودعات وتبديل الملف (`P3.2.2`–`P3.2.4`)، إصلاح ثغرة `dismissEventReminder` وسطر `LocalAuditSystemTab.kt:286`، وإجراء اختبار يدوي فعلي على جهاز Android حقيقي/Emulator.
  - **تحسينات عالية القيمة للعرض (الفئة B — `40–57 ساعة`):** الحضور الجماعي (`P3.3`)، الإدخال الجماعي للدرجات، التصدير/إيصالات PDF، `Demo Reset`، نماذج التعديل الناقصة، وبحث/`Drill-down` التحليلات.
- **ما الذي يجب ألا ننفذه الآن؟** أي بنية إنتاج سحابي (`Backend`, `Multi-tenant`, `FCM`, بوابات دفع، `Auth` خارجي، أو تفكيك كبير للملفات الضخمة قبل العرض).

**تم التوقف بعد تسليم التقارير الأربعة — بانتظار مراجعة صاحب المشروع.**
