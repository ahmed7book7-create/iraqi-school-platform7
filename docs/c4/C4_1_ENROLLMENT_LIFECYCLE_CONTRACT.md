# عقد دورة حياة القيد والتنقل (`Enrollment Lifecycle Contract — C4.1`)

**المرتبط بـ:** `ADR-C4.1` (`C, E`) والجدول المقترح لـ `C4.2`: `local_student_enrollments`
**الهدف:** إنهاء مشكلة الكتابة فوق `local_students.(academicYearId, gradeLevelId, sectionId)` عند نقل أو ترقية الطالب، وضمان حفظ السجل التاريخي الكامل لكل عام وصف وشعبة.

---

## 1. حالات القيد (`EnrollmentRecordStatus`)

| الحالة | المعنى | هل `isCurrent` مسموح؟ |
|---|---|---|
| `ACTIVE` | قيد نشط وحالي في هذه الشعبة والعام | **نعم (`true`)** |
| `TRANSFERRED_OUT` | غادر هذه الشعبة/المدرسة بنقل إلى شعبة/مدرسة أخرى | **لا (`false`) — يحتاج `endDateIso`** |
| `PROMOTED` | أنهى العام/الصف وتمت ترقيته لعام وصف جديد | **لا (`false`) — يحتاج `endDateIso`** |
| `WITHDRAWN` | انسحب من المدرسة | **لا (`false`) — يحتاج `endDateIso`** |
| `GRADUATED` | تخرّج بعد إتمام المرحلة | **لا (`false`) — يحتاج `endDateIso`** |

---

## 2. الانتقالات المسموحة والممنوعة (`State Transition Rules`)

| من حالة | إلى حالة / عملية | الانتقال المسموح | أثر ذري (`@Transaction`) |
|---|---|---|---|
| *(لا يوجد سجل)* | تسجيل طالب جديد (`ENROLL`) | إنشاء سجل `ACTIVE` (`isCurrent = true`, `startDateIso`, `endDateIso = null`) | يُزامن مع صف `local_students` + يُسجّل حدث في `local_academic_change_logs` |
| `ACTIVE` | **نقل شعبة داخل نفس العام** (`TRANSFER_SECTION`) | إغلاق السجل الحالي كـ `TRANSFERRED_OUT` (`isCurrent = false`, `endDateIso`) + إنشاء سجل جديد `ACTIVE` (`isCurrent = true`, `startDateIso`) في الشعبة الهدف | التحقق من سعة الشعبة الهدف وعدم أرشفتها + تحديث مؤشر `local_students` + تسجيل `STUDENT_TRANSFERRED` |
| `ACTIVE` | **ترقية لعام وصف جديد** (`PROMOTE_YEAR`) | إغلاق السجل الحالي كـ `PROMOTED` (`isCurrent = false`, `endDateIso`) + إنشاء سجل جديد `ACTIVE` (`isCurrent = true`) في العام والصف والشعبة الجدد | التحقق من السعة + تحديث مؤشر `local_students` + تسجيل `STUDENT_PROMOTED` |
| `ACTIVE` | **انسحاب** (`WITHDRAW`) | إغلاق السجل الحالي كـ `WITHDRAWN` (`isCurrent = false`, `endDateIso`) | تحديث `local_students.enrollmentStatus = WITHDRAWN` + تسجيل `STUDENT_WITHDRAWN` |
| `ACTIVE` | **تخرج** (`GRADUATE`) | إغلاق السجل الحالي كـ `GRADUATED` (`isCurrent = false`, `endDateIso`) | تحديث `local_students.enrollmentStatus = GRADUATED` + تسجيل `STUDENT_GRADUATED` |
| `WITHDRAWN` / `TRANSFERRED_OUT` / `GRADUATED` / `PROMOTED` | **إعادة قيد** (`RE_ENROLL`) | **لا يُعدّل السجل المغلق!** بل يُنشأ سجل جديد `ACTIVE` (`isCurrent = true`) بتاريخ بدء جديد | الحفاظ الكامل على سلامة التاريخ السابق |
| **أي سجل مغلق** | تعديل صامت لحقل `sectionId`/`gradeLevelId`/`academicYearId` | **ممنوع قطعاً** | السجلات التاريخية غير قابلة للاستبدال (`Immutable Placement`) |

---

## 3. القيود المعمارية الثابتة (`Invariants`)
1. **قيد السجل الحالي الوحيد:** لكل `(schoolId, studentId)` يوجد **على الأكثر سجل واحد** بقيمة `isCurrent == true`.
2. **التزامن الذري مع `local_students`:** تبقى الأعمدة `academicYearId`, `gradeLevelId`, `sectionId` على `local_students` مؤشراً سريعاً متطابقاً دائماً مع سجل `isCurrent == true` (يُحدَّثان معاً في `@Transaction` واحد لضمان عدم كسر المستودعات القديمة أثناء الانتقال).
3. **ربط الامتحانات والحضور بعد النقل داخل نفس العام:**
   - بدلاً من الفحص الصارم الخاطئ `student.sectionId != exam.sectionId`، يُعتمد في `C4.3` فحص ما إذا كان للطالب سجل قيد (`local_student_enrollments`) يربطه بـ `(exam.academicYearId, exam.sectionId)` يتقاطع زمنياً مع `exam.examDateIso` (أو أي سجل قيد فعلي في تلك الشعبة ضمن العام الدراسي نفسه).
   - **قاعدة الحفاظ على البيانات التاريخية:** نقل الطالب من شعبة أ إلى ب لا يحذف ولا يعيد ربط درجاته أو حضوره المسجلة في أ؛ بل تبقى منسوبة إلى أ تاريخياً وتظهر في ملفه الأكاديمي تحت الفترة/الشعبة الصحيحة.
4. **رؤية تاريخ القيد حسب `Decision E`:**
   - `TEACHER`: يرى سجلات `local_student_enrollments` الخاصة بـ **العام الدراسي الحالي فقط** وبما يرتبط بنطاق شعبه.
   - `PRINCIPAL` / `VICE_PRINCIPAL`: يريان تاريخ القيد الكامل عبر جميع الأعوام.
   - `ADMIN_STAFF`: يرى تاريخ القيد الإداري دون أي درجات أو مؤشرات.
5. **قاعدة الترحيل (`MIGRATION_7_8` Backfill):**
   - لكل طالب موجود في `local_students`، يُنشأ سجل قيد ابتدائي (`id = 'enr_init_' || student.id`) باستخدام `academicYearId`, `gradeLevelId`, `sectionId`.
   - **`endDateIso = NULL` لكل الصفوف المرحّلة (قرار `C4.2.1`):** لا يُستخدم `updatedAtEpochMs` بوصفه تاريخ انتهاء قيد لأنه يتغير عند أي تعديل روتيني على بيانات الطالب ولا يمثل تاريخ نقل/انسحاب/تخرج/انتهاء قيد صريح.
   - **الطالب المؤرشف بحالة `ACTIVE` (`isArchived = 1`):** يبقى `enrollmentStatus = 'ACTIVE'` (دون اختلاق حالة `WITHDRAWN` أو إضافة حالة جديدة) مع **`isCurrent = 0`** و**`endDateIso = NULL`** وسبب موثّق في `reasonAr`.
   - **الطالب المنقول/المنسحب/المتخرج:** (`TRANSFERRED` -> `TRANSFERRED_OUT`, `WITHDRAWN` -> `WITHDRAWN`, `GRADUATED` -> `GRADUATED`) مع `isCurrent = 0` و`endDateIso = NULL`.
   - *(ملاحظة مهمة من فحص البذر: الطالب `std_demo_07` في `P22AcademicDemoSeeder.kt:145` يحمل الحالة `TRANSFERRED` فيُرحّل كـ `TRANSFERRED_OUT` مع `isCurrent = 0` و`endDateIso = NULL`.)*
6. **منع الحذف الصعب (`ON DELETE RESTRICT`):** لا يُحذف سجل قيد تاريخي أبداً؛ الحذف الفعلي محظور بمفتاح أجنبي `RESTRICT`.
