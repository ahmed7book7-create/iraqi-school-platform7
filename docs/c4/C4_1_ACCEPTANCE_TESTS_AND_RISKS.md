# قائمة اختبارات القبول والأمان والمخاطر المتبقية (`C4.1`)

**مرتبط بـ:** `ADR-C4.1` وجميع عقود `C4.1`
**الاستخدام:** بوابة القبول الإلزامية قبل اعتماد أي مرحلة تنفيذية (`C4.2`–`C4.7`).

---

## 1. اختبارات القبول والأمان المرتبطة بكل قرار (`A–E`)

### قرار A — اطلاع المعلم على المواد الأخرى (ملخص معتمد ومقفل فقط)
- `TEST-A01`: معلم المادة `math` يستعلم ملف طالب في شعبته -> يرى `OwnedSubjectEntry` الكاملة لـ `math` ويرى `ReadOnlyApprovedSummaryEntry` لـ `science` المعتمدة **دون قائمة الامتحانات أو الدرجات الفردية**.
- `TEST-A02`: إضافة امتحان `DRAFT` في مادة `science` للطالب نفسه -> لا يظهر في عرض معلم `math` ولا يتغير أي مؤشر تحليلي مشتق أو `strengthSubjects` / `improvementFocusSubjects`.
- `TEST-A03`: رفع امتحان `science` إلى `UNDER_REVIEW` -> يظل مخفياً كلياً عن معلم `math`.
- `TEST-A04`: اعتماد وقفل (`APPROVED_LOCKED`) امتحان `science` -> يظهر ملخص `science` المعتمد فورياً لدى معلم `math`.
- `TEST-A05`: **إعادة فتح امتحان `science` (`reopenLockedExamAtomically`)** -> يختفي ملخص `science` (أو يُعاد حسابه من المتبقي المعتمد فقط) **فوراً** من عرض معلم `math` ومن المؤشرات التحليلية المشتقة.
- `TEST-A06`: عدم تطابق `workflowStatus == APPROVED_LOCKED` مع `grade.isLocked == false` -> تُستبعد الدرجة (`fail-closed`).
- `TEST-A07`: منع تسريب تفاصيل درجات المواد الأخرى عبر `local_academic_change_logs` (`GRADE_CREATED`/`GRADE_UPDATED` محجوبة كلياً عن غير المالك، وأحداث `EXAM_APPROVED_LOCKED`/`EXAM_REOPENED` تظهر دون أرقام فردية).

### قرار B — البيانات الشخصية والملاحظات الصفية
- `TEST-B01`: في مخرج `StudentAcademicProfileRepository` لـ `TEACHER` -> `sensitiveContact == null` (يشمل `guardianName`, `guardianPhone`, `address`, `studentNotes`, `dateOfBirthIso`)، وفي مخرجي `StudentManagementRepository.observeStudents` و`getStudentById` تُحجب `guardianName`, `guardianPhone`, `address`, `notes` إلى `""` دائماً (مفحوصة على مستوى المستودع وليس الواجهة).
- `TEST-B02`: تبقى البيانات الأساسية (`fullName`, `studentCode`, `gender`, `gradeLevelNameAr`, `sectionNameAr`, `academicYearLabel`, `enrollmentStatus`) متاحة للمعلم.
- `TEST-B03`: `classroom_notes` الخاصة بمعلم `science` لا تظهر إطلاقاً في مخرج ملف الطالب عند فتحه من قِبل معلم `math`.
- `TEST-B04`: `PRINCIPAL` و`VICE_PRINCIPAL` يحصلان على بيانات الاتصال والملاحظات الصفية كاملة.

### قرار C — ملكية المادة ومنع تعدد المالكين
- `TEST-C01`: فحص `Pre-flight SQL Query` على قاعدة بيانات نظيفة -> يرجع `0` تعارضات ويسمح بإكمال فرض قيد `UNIQUE(academicYearId, sectionId, subjectId)`.
- `TEST-C02`: فحص `Pre-flight SQL Query` على قاعدة بيانات بها إسنادان مختلفان لنفس `(academicYearId, sectionId, subjectId)` -> يوقف فرض القيد الفريد ويصدر تقرير `AssignmentOwnershipConflict` **دون حذف أو تعديل أي إسناد تلقائياً**.
- `TEST-C03`: محاولة `TeacherManagementRepository.assignTeacherToSectionSubject` إسناد معلم ثانٍ لنفس `(academicYearId, sectionId, subjectId)` (في `C4.3+`) -> تُرفض برسالة عربية واضحة.
- `TEST-C04`: عند وجود تعارض تاريخي غير محلول، يُمنع النظام من اختيار مالك عشوائياً لتعديل الدرجات.

### قرار D — الفترات والأوزان وفصل الرسمي عن التحليلي
- `TEST-D01`: `local_exams` بعد `MIGRATION_7_8` تحتوي `academicTerm` بقيمة افتراضية `UNSPECIFIED` ولا تحتوي عمود `weightPercent`.
- `TEST-D02`: `OfficialApprovedMetrics.officialFinalGpaPercent` يساوي دائماً **`null`** مع رسالة تفسيرية لغياب سياسة أوزان رسمية معتمدة.
- `TEST-D03`: `DerivedAnalyticalIndicators` تحمل دائماً `isOfficial == false` و`isWeighted == false` ونص إخلاء مسؤولية واضح بأنه تحليلي غير رسمي.
- `TEST-D04`: عدم خلط درجات `DRAFT` في `OfficialApprovedMetrics`.
- `TEST-D05`: احتساب `unweightedSubjectPercent` كمتوسط نسب مئوية (لا `sum(score)/sum(maxScore)` حتى لا يهيمن امتحان من 100 على اختبار من 10).
- `TEST-D06`: استبعاد الامتحانات ذات `academicTerm == UNSPECIFIED` من مقارنة الاتجاه الزمني `termProgression`.

### قرار E — الأعوام الدراسية السابقة والأدوار غير الأكاديمية
- `TEST-E01`: طلب `TEACHER` للملف الأكاديمي لعام دراسي غير حالي (`academicYearId != current`) -> يرجع **`Denied`** من داخل المستودع.
- `TEST-E02`: `TEACHER` يرى فقط الموضع الحالي للطالب ضمن العام الدراسي الحالي في `enrollmentHistory` (`DEC-02` الخيار أ)، بينما `PRINCIPAL` و`VICE_PRINCIPAL` و`ADMIN_STAFF` يرون السجل التاريخي لجميع الأعوام.
- `TEST-E03`: `TEACHER` غير مرتبط / `TRANSFERRED` / مؤرشف -> `EmptyBlockedScope` (`Denied`).
- `TEST-E04`: `TEACHER` في حالة `ON_LEAVE` -> `READ_ONLY` فقط، وتُرفض أي عملية كتابة.
- `TEST-E05`: `ACCOUNTANT` و`TECH_ADMIN` -> `Denied` على جميع مسارات الملف الأكاديمي وسجل التغييرات.
- `TEST-E06`: `ADMIN_STAFF` -> يرى الهوية والاتصال والحضور وتاريخ القيد فقط، ولا يرى الدرجات أو المؤشرات أو الملاحظات الصفية.

### اختبارات الترحيل (`MIGRATION_7_8`) ودورة حياة القيد
- `TEST-M01`: الترحيل من `Schema v7` إلى `v8` لا يفقد أي سجل في أي جدول، ويُنشئ `local_student_enrollments` لكل طالب مع معالجة خاصة للطالب بحالة `TRANSFERRED` (مثل `std_demo_07`).
- `TEST-M02`: نقل طالب من شعبة أ إلى ب يغلق القيد الأول (`TRANSFERRED_OUT`, `isCurrent = false`, `endDateIso`) وينشئ الثاني (`ACTIVE`, `isCurrent = true`) ذرياً مع تحديث `local_students` وإدراج `STUDENT_TRANSFERRED`.
- `TEST-M03`: ترقية طالب لعام جديد تحافظ على درجات وحضور العام السابق مرتبطين بالعام/الشعبة الأصلية.
- `TEST-M04`: تسجيل/تعديل درجة امتحان في الشعبة السابقة لطالب نُقل لاحقاً خلال نفس العام يعمل بالتحقق من `local_student_enrollments` دون تعارض خاطئ مع `local_students.sectionId`.

---

## 2. المخاطر والقرارات غير المحسومة قبل `C4.2`

| الرقم | المخاطرة / النقطة غير المحسومة | الأثر | الإجراء المطلوب قبل / أثناء C4.2–C4.4 |
|---|---|---|---|
| **R1** | تبعية `StudentManagementRepository.observeStudents` و`getStudentById` خارج شاشة الملف الموحد | **محسوم وموحّد** | طُبّق نفس حجب `guardianName`, `guardianPhone`, `address`, `notes` للمعلم عبر `StudentManagementRepository.observeStudents` و`getStudentById` و`StudentAcademicProfileRepository.observeStudentProfile` |
| **R2** | حقل `guardianName` للمعلم في الملف الموحد وإدارة الطلاب | **محسوم (الخيار أ)** | اعتُمد رسمياً حجب `guardianName` عن `TEACHER` إلى جانب `guardianPhone` و`address` و`notes` تطبيقاً لمبدأ أقل امتياز، وتوحيد الحجب عبر المسارات الثلاثة |
| **R3** | بيانات التشغيل الفعلية على الأجهزة عند فرض `UNIQUE(academicYearId, sectionId, subjectId)` | عالٍ عند وجود تكرار فعلي | إلزامية تشغيل استعلام `Pre-flight` قبل إعادة بناء جدول `local_teacher_assignments`؛ وإيقاف فرض القيد وتصدير تقرير تعارضات عند وجود أي تكرار |
| **R4** | معالجة الطالب `std_demo_07` ذي الحالة `TRANSFERRED` في `Backfill` الخاص بـ `MIGRATION_7_8` | متوسط | التأكد في `C4.2` من حفظ حالته كـ `TRANSFERRED_OUT` دون تحويله بالخطأ إلى `ACTIVE` |
| **R5** | غياب سياسة أوزان رسمية (يومي/شهري/نصف السنة/نهائي) | متوقع (مغطى بقرار D) | الإبقاء على `officialFinalGpaPercent = null` والتمييز الصريح للمؤشرات التحليلية غير الموزونة إلى حين اعتماد سياسة وزارية/مدرسية |
| **R6** | عدم وجود طبقة خادم حالياً (`Local-First`) | متوسط (بيئة محلية) | تظل جميع العقود الحالية محمية داخل التطبيق المحلي وممهّدة لنقلها كما هي إلى قواعد أمان الخادم مستقبلاً |
