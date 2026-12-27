# ADR-C4.1 — قرارات معمارية الملف الأكاديمي الموحد للطالب

**المشروع:** Iraqi School Platform (`منصة المدرسة`)
**المرحلة:** `PHASE C4.1 — Academic Profile Policies & Security Contracts`
**الحالة:** `APPROVED BY PRODUCT OWNER` (معتمدة كأساس للتنفيذ بدءاً من `C4.2`)
**النطاق:** توثيق القرارات `A–E` وعقود الأمان والبيانات والاحتساب دون تعديل قاعدة البيانات أو المستودعات أو الواجهة في هذه المرحلة.

---

## السياق العام
بعد إغلاق `C3` وإنجاز تدقيق الجاهزية `C4.0`، تقرّر بناء **الملف الأكاديمي الموحد للطالب** لتمكين المعلمين والإدارة من قراءة المستوى الأكاديمي للطالب عبر المواد، مع الحفاظ الصارم على ملكية كل معلم لمادته، ومنع تسريب المسودات أو البيانات الشخصية أو ملاحظات معلمي المواد الأخرى.

أظهر التدقيق الحالي (`Room Schema v7`) وجود خمس فجوات معمارية تتطلب قراراً واضحاً قبل `MIGRATION_7_8`:
1. مستوى اطلاع المعلم على درجات المواد الأخرى.
2. حدود البيانات الشخصية (`PII`) والملاحظات الصفية (`local_classroom_notes`).
3. ملكية المادة وإسناد `(academicYearId, sectionId, subjectId)`.
4. الفترات الدراسية والأوزان والتمييز بين المؤشرات الرسمية والتحليلية.
5. حدود الاطلاع على الأعوام الدراسية السابقة.

---

## القرار A — اطلاع المعلم على المواد الأخرى (ملخص معتمد ومقفل فقط)
- **القرار:** يطّلع المعلم على **ملخص المادة المعتمد والمقفل فقط** (`APPROVED_LOCKED`) للمواد الأخرى التي يدرسها طالب داخل شعبه المسندة.
- **الممنوعات الإلزامية:**
  - لا تظهر تفاصيل الامتحانات الفردية أو درجات كل امتحان في المواد الأخرى.
  - لا تظهر أي بيانات بحالة `DRAFT` أو `UNDER_REVIEW` تخص معلمين آخرين.
  - لا تدخل أي درجات غير معتمدة من مواد أخرى في أي متوسط أو مؤشر تحليلي مشتق.
- **الاستجابة الفورية لإعادة الفتح:** عند إعادة فتح امتحان وإلغاء حالة `APPROVED_LOCKED`، يختفي أثره من ملخص المادة المعروض للمعلمين الآخرين **فوراً** دون انتظار تحديث يدوي أو كاش متأخر.
- **طبقة الإنفاذ:** يُفرض هذا القرار داخل طبقة `Repository` واستعلامات البيانات ومحركات الحساب (`DerivedAnalyticalIndicators`)، **وليس عبر إخفاء عناصر الواجهة فقط**.
- **الآثار المعمارية:** تمثيل المواد داخل نموذج الملف عبر `sealed interface AcademicProfileSubjectEntry` يفصل نوعياً بين `OwnedSubjectEntry` (تفاصيل كاملة للمالك والإدارة) و`ReadOnlyApprovedSummaryEntry` (ملخص فقط دون قائمة امتحانات أو درجات فردية).

---

## القرار B — حماية البيانات الشخصية والملاحظات الصفية
- **القرار:**
  - إخفاء الحقول الحساسة التالية عن `TEACHER` داخل الملف الأكاديمي الموحد:
    - `guardianPhone`
    - `address`
    - `student.notes`
  - إبقاء البيانات الأساسية اللازمة للتدريس فقط (`studentId`, `studentCode`, `fullName`, `gender`, `academicYearLabel`, `gradeLevelNameAr`, `sectionNameAr`, `enrollmentStatus`).
  - تبقى `local_classroom_notes` محصورة بصرامة بمعلم المادة ونطاق `(sectionId, subjectId, academicYearId)` كما يفرض حالياً `EducationalToolsRepository.kt:103`.
  - لا يجوز كشف ملاحظات معلمي المواد الأخرى تحت أي بند في الملف الموحد.
- **الآثار المعمارية:** فصل `AcademicProfileBasicIdentity` عن `AcademicProfileSensitiveContact` (يكون `null` حتماً في مخرجات `TEACHER` من داخل `Repository`، لا مجرد عدم عرض في الواجهة).
- **ملاحظة تبعية مع البنية الحالية:** `StudentManagementRepository.observeStudents` يرجع حالياً `StudentModel` متضمناً `guardianPhone`, `address`, `notes` للمعلم. لا يُعدّل في `C4.1`؛ ويُسجّل كمخاطرة تبعية لتقييم مواءمته في مرحلة لاحقة دون كسر اختبارات `C3` الحالية.

---

## القرار C — ملكية المادة ومنع تعدد المالكين
- **القرار:** اعتماد **معلم مسؤول واحد فقط** لكل `(academicYearId, sectionId, subjectId)`.
- **نتيجة الفحص الأولي للبيانات المتوفرة في الشيفرة المصدرية (`C4.1 Read-Only Audit`):**
  - فحص `P22AcademicDemoSeeder.kt:129–136` أظهر **6 إسنادات** فقط، جميعها فريدة على مستوى `(academicYearId, sectionId, subjectId)` — **0 تعارضات في بيانات البذر**:
    1. `asg_demo_01`: `(yearId, sec_demo_i1_a, subj_demo_math)` -> `tchr_demo_01`
    2. `asg_demo_02`: `(yearId, sec_demo_s4_a, subj_demo_math)` -> `tchr_demo_01`
    3. `asg_demo_03`: `(yearId, sec_demo_p1_a, subj_demo_arab)` -> `tchr_demo_02`
    4. `asg_demo_04`: `(yearId, sec_demo_p6_a, subj_demo_arab)` -> `tchr_demo_02`
    5. `asg_demo_05`: `(yearId, sec_demo_i1_b, subj_demo_eng)` -> `tchr_demo_03`
    6. `asg_demo_06`: `(yearId, sec_demo_i1_a, subj_demo_sci)` -> `tchr_demo_04`
  - فحص اختبارات الوحدة (`app/src/test/`) أظهر إدخالاً وحيداً `asg_past_01` في `P321SchemaAndTeacherScopeTest.kt:380` — **0 تعارضات**.
- **قيد تشغيلي إلزامي قبل فرض `UNIQUE` في `C4.2`:**
  - لأن قاعدة SQLite الفعلية قد تحتوي على بيانات أنشئت وقت التشغيل عبر `TeacherManagementRepository.assignTeacherToSectionSubject` (التي لا تمنع حالياً تعدد المعلمين على `(academicYearId, sectionId, subjectId)` لأن القيد الحالي في `LocalP22Entities.kt:188` هو `UNIQUE(academicYearId, teacherId, sectionId, subjectId)` فقط)، **يُمنع** فرض القيد الفريد أو حذف/تعديل أي إسناد تلقائياً أثناء `MIGRATION_7_8`.
  - يجب تنفيذ استعلام فحص مسبق (Pre-flight Conflict Query):
    ```sql
    SELECT schoolId, academicYearId, sectionId, subjectId, COUNT(*) AS teacherCount
    FROM local_teacher_assignments
    GROUP BY schoolId, academicYearId, sectionId, subjectId
    HAVING COUNT(*) > 1;
    ```
  - عند اكتشاف أي تعارض وقت الترحيل: تتوقف جزئية فرض القيد الفريد ويُصدر تقرير تعارضات (`AssignmentOwnershipConflict`) ليبتّ فيه مالك المدرسة/المنتج. **يُمنع** اختيار مالك عشوائياً.

---

## القرار D — الفترات الدراسية والأوزان وفصل الرسمي عن التحليلي
- **القرار:**
  - اعتماد حقل `academicTerm` في `local_exams` بدءاً من `C4.2` (`TERM_1`, `TERM_2`, `MID_YEAR`, `FINAL_YEAR`, `UNSPECIFIED` كقيمة افتراضية للبيانات القائمة).
  - **عدم** إضافة `weightPercent` في `C4.2` حالياً.
  - **عدم** إنتاج «معدل رسمي / GPA» ما لم تُعتمد سياسة احتساب وأوزان رسمية لاحقاً.
  - فصل صارم على مستوى النماذج والواجهة بين:
    - `OfficialApprovedMetrics`: تُحسب **حصراً** من درجات `APPROVED_LOCKED`.
    - `DerivedAnalyticalIndicators`: مؤشرات إرشادية غير رسمية وموسومة صراحةً بعبارة: **«مؤشر تحليلي غير رسمي — غير موزون»**.

---

## القرار E — حدود الاطلاع على الأعوام الدراسية السابقة
- **القرار:**
  - يطّلع `TEACHER` في `C4` على **العام الدراسي الحالي فقط** وضمن نطاق شعبه/مواده المصرح بها.
  - يستطيع `PRINCIPAL` و`VICE_PRINCIPAL` الاطلاع على السجل الأكاديمي التاريخي للأعوام السابقة وفق صلاحياتهما.
  - **عدم** توسيع `TeacherScopeResolver` للسماح للمعلم بالوصول إلى سنوات سابقة في هذه المرحلة.

---

## ما لا يدخل في نطاق C4.1
- لا تعديل على `Room Schema` أو `LocalSchoolDatabase.kt` أو `LocalSchoolMigrations.kt`.
- لا تعديل على أي `Repository` أو `DAO` حالي.
- لا تعديل على `LocalPermissionPolicy.kt` أو `TeacherScopeResolver.kt`.
- لا واجهات مستخدم أو ربط تنقل.
- لا إضافة `weightPercent` أو معادلات معدل وزاري/رسمي غير معتمد.

---

## خلاصة التوافق مع البنية الحالية
**جميع القرارات الخمسة (`A–E`) قابلة للتنفيذ دون تعارض مع البنية الحالية** مع مراعاة قيد واحد تشغيلي للقرار `C` (وجود فحص تعارض مسبق لبيانات التشغيل الفعلية قبل فرض القيد الفريد على `local_teacher_assignments` لأن الكود الحالي لا يمنع التكرار وقت التشغيل)، وتنبيه تكاملي واحد للقرار `B` (توافق عرض `StudentManagementRepository` الحالي مع سياسة تقليص PII في الملف الموحد دون كسر اختبارات `C3`).
