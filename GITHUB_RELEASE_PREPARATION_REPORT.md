# تقرير التحضير والأمان لإنشاء مستودع GitHub خاص — Phase 1

- **المشروع:** Iraqi School Platform (`منصة المدرسة`)
- **نوع المهمة:** Repository Preparation & Security Audit (**READ-ONLY بالكامل**)
- **التاريخ:** 2026-12-26
- **الهدف:** إعداد المشروع لإنشاء مستودع GitHub **جديد وخاص (`Private`)** مع حماية النسخة الحالية ونقاط الاستعادة والملفات الحساسة.
- **القيود الملتزَم بها:** لم يُنفَّذ `git init` أو `commit` أو `tag` أو `push`، ولم يُعدَّل أي ملف قائم (بما في ذلك `.gitignore`)، ولم يُعَد بناء أو تعديل `app-debug.apk`، ولم تُمس نقاط الاستعادة، ولم تُكشَف أي أسرار أو قيم حساسة.

---

## أولاً: توثيق وحماية النسخ المرجعية (SHA-256)

جميع النسخ المرجعية وملف APK المعتمد سليمة ولم تُمس أو تُعدَّل:

| المرجع | المسار | الحجم | بصمة `SHA-256` | الحالة |
| :--- | :--- | :---: | :--- | :---: |
| **APK المعتمد** | `app/build/outputs/apk/debug/app-debug.apk` | `33,927,038` B (`33M`) | `2c96f7d99717488ec68f0e4d4c9af77170e20f448fddfb1cadebd6ccf81d052f` | سليم ولم يُعدَّل |
| **نسخة APK مطابقة** | `.build-outputs/app-debug.apk` | `33,927,038` B (`33M`) | `2c96f7d99717488ec68f0e4d4c9af77170e20f448fddfb1cadebd6ccf81d052f` | مطابقة ومستثناة من النشر |
| **نقطة الاستعادة الأصلية (`/tmp`)** | `/tmp/iraqi_school_phase_a_restore_20261226/project_snapshot.tar.gz` | `1,280,773` B | `197b1dda526855bae36b4deeec90d6ff6a2dc49a5c00db3b35c944e1838330c1` | سليمة ولم تُمس |
| **المانيفست الأصلي (`/tmp`)** | `/tmp/iraqi_school_phase_a_restore_20261226/files_sha256_manifest.txt` | `33,525` B | `8e7ff13542a576a6e9cc88c96c1cd627ff63ea179f401e3f75f59611be3c7735` | سليم ولم يُمس |
| **ملف المجاميع الأصلي (`/tmp`)** | `/tmp/iraqi_school_phase_a_restore_20261226/SHA256SUMS.txt` | `90` B | `18ac89913ac656613aebbdebcfbc95388efb5f92983dc694b2fcc775cafa12db` | سليم ولم يُمس |
| **النسخة الدائمة للأرشيف** | `.baseline-manifests/phase_a_restore_20261226/project_snapshot.tar.gz` | `1,280,773` B | `197b1dda526855bae36b4deeec90d6ff6a2dc49a5c00db3b35c944e1838330c1` | مطابقة 100% للأصل |
| **النسخة الدائمة للمانيفست** | `.baseline-manifests/phase_a_restore_20261226/files_sha256_manifest.txt` | `33,525` B | `8e7ff13542a576a6e9cc88c96c1cd627ff63ea179f401e3f75f59611be3c7735` | مطابقة 100% للأصل |
| **النسخة الدائمة للمجاميع** | `.baseline-manifests/phase_a_restore_20261226/SHA256SUMS.txt` | `90` B | `18ac89913ac656613aebbdebcfbc95388efb5f92983dc694b2fcc775cafa12db` | مطابقة 100% للأصل |

---

## ثانياً: قائمة الملفات المسموح بنشرها في المستودع الخاص

**الإجمالي قبل إضافة هذا التقرير:** **`254` ملفاً** بحجم إجمالي **`4,464,076` بايت (`4.26 MB`)** — حجم ممتاز وخفيف لمستودع Git. (وبعد إضافة هذا التقرير تصبح **`255` ملفاً**).

| المجموعة | عدد الملفات | الوصف / أمثلة | التوصية |
| :--- | :---: | :--- | :---: |
| **ملفات إعداد الجذر (`root_config`)** | `10` | `.env.example`، `.gitignore`، `build.gradle.kts`، `settings.gradle.kts`، `gradle.properties`، `metadata.json`، `firebase.json`، `firebase-blueprint.json`، `firestore.rules`، `firestore.test.js` | **تُضمَّن** (بعد تحديث `.gitignore`) |
| **مغلّف Gradle (`gradle_wrapper`)** | `4` | `gradlew` (قابل للتنفيذ `-rwxr-xr-x`)، `gradle/` (شامل `libs.versions.toml` وملفات الـ wrapper) | **تُضمَّن** |
| **سير عمل CI (`.github/workflows/`)** | `1` | `.github/workflows/build-apk.yml` | **يُضمَّن** |
| **إعدادات وحدة التطبيق (`app/`)** | `3` | `app/.gitignore`، `app/build.gradle.kts`، `app/proguard-rules.pro` | **تُضمَّن** |
| **الكود المصدري والموارد (`app/src/main/`)** | `162` | Kotlin/Compose، `AndroidManifest.xml`، الخطوط `cairo.ttf` و`ibm_plex_sans_arabic.ttf`، الأيقونات والرسوميات (أكبر ملف `img_welcome_hero_...jpg` بحجم `606,908` B)، و`firebase_applet_config.xml` (راجع القسم الرابع) | **تُضمَّن** |
| **مخططات Room (`app/schemas/`)** | `7` | `1.json` إلى `7.json` لـ `LocalSchoolDatabase` (أكبرها `7.json` بحجم `146,747` B) | **تُضمَّن** (ضرورية للترحيلات واختبارات Schema) |
| **اختبارات JVM وRobolectric (`app/src/test/`)** | `48` | جميع مجموعات الاختبار (بما فيها `P32PhaseAAcceptanceTest.kt` و`LocalDemoShellUiTest.kt`) | **تُضمَّن** |
| **مجلد `app/src/androidTest/`** | `1` | `ExampleInstrumentedTest.kt` (القالب الموجود) | **يُضمَّن** |
| **التوثيق والتقارير (`docs/` + الجذر `.md`)** | `18` (`2` + `16`) | تقارير `P3.1`، `P3.2.1–P3.2.4`، `Phase A`، `Phase A.1`، `Phase B.0`، تقارير الجاهزية والقيود، `GITHUB_RECOVERY_AND_RELEASE_AUDIT.md`، `docs/A1_CLOSURE_VERIFICATION.md`، `docs/POST_A1_ROADMAP_REVIEW.md` (+ التقرير الحالي لاحقاً) | **تُضمَّن** (آمنة وخالية من الأسرار، توثق القرارات والقيود) |

> **أكبر 5 ملفات مسموح بنشرها:** صورة الترحيب (`606 KB`) وملفات `app/schemas` الإصدارات `4`–`7` (`81–147 KB`). لا توجد ملفات ثنائية ضخمة ضمن المجموعة المسموح بها.

---

## ثالثاً: قائمة الملفات والمجلدات المستبعدة (لا تدخل المستودع)

| المسار / النمط | النوع / الحجم | سبب الاستبعاد | الوضع الحالي في `.gitignore` |
| :--- | :--- | :--- | :---: |
| `app/google-services.json` | ملف إعداد Firebase (`1,351` B) | ربط المشروع ومفاتيح العميل؛ يُستعاد في CI عبر `GOOGLE_SERVICES_JSON_BASE64` | **معلَّق (`#`) — يلزم إصلاحه!** |
| `debug.keystore` | مفتاح توقيع (`2,650` B) | سر / شهادة توقيع | مستثنى (`debug.keystore` + `*.keystore`) |
| `debug.keystore.base64` | مفتاح توقيع مرمّز Base64 (`3,536` B) | **سر حساس جداً** | مستثنى (`debug.keystore.base64`) |
| `.env` / `.env.*` (عدا `.env.example`) | متغيرات بيئة وأسرار | حماية المفاتيح المحلية | `.env` مستثنى (يُوصى بإضافة `.env.*` + `!.env.example`) |
| `google-services.json.base64` | تصدير Base64 مؤقت | سر مؤقت | مستثنى |
| `local.properties` | إعداد SDK محلي | خاص بجهاز المطوّر | مستثنى |
| `.baseline-manifests/` | أرشيف استعادة `project_snapshot.tar.gz` (`1.28 MB`) + مانيفستات | أرشيف ثنائي محلي لا يجب رفعه لتاريخ Git | **غير مستثنى — يلزم إضافته!** |
| `.build-outputs/` | نسخة `app-debug.apk` (`33M`) | مخرجات بناء ثنائية | **المجلد غير مذكور** (الـ APK مستثنى عبر `*.apk`) — يُوصى بإضافة المجلد |
| `app/build/` و`build/` و`.gradle/` و`.kotlin/` | مخرجات وكاش البناء | تُولَّد تلقائياً | مستثناة |
| `*.apk`, `*.aab`, `app/release/` | حزم التثبيت والنشر | مخرجات ثنائية ضخمة | مستثناة |
| `*.jks`, `*.keystore`, `*.p12`, `*.pfx`, `*.pem` | مفاتيح وشهادات | أسرار توقيع وتشفير | مستثناة |
| `service-account*.json`, `*firebase-adminsdk*.json`, `credentials*.json` | بيانات اعتماد خادم | **أسرار عالية الحساسية** | مستثناة |
| `*-debug.log`, `firestore-debug.log`, `firebase-debug.log` | سجلات مؤقتة | بيانات تشغيل محلية | مستثناة |
| `.android-preview/`, `.idea/...`, `*.iml`, `.DS_Store` | ملفات بيئة العمل | غير مرتبطة بالمشروع | مستثناة |

---

## رابعاً: تعديلات `.gitignore` المقترحة (لم تُطبَّق بعد)

بمراجعة `.gitignore` الحالي (49 سطراً)، يُقترح **تطبيق التعديلات الدقيقة التالية فقط** بعد موافقتك:

1. **إلغاء التعليق عن `app/google-services.json` (السطر 45):**
   - قبل: `# app/google-services.json`
   - بعد: `app/google-services.json`
2. **إضافة استبعاد مجلدات اللقطات المرجعية ومخرجات البناء المنسوخة:**
   ```gitignore
   # Local restore snapshots & copied APK outputs (keep local, do not commit)
   .baseline-manifests/
   .build-outputs/
   ```
3. **تشديد قواعد ملفات البيئة (اختياري لكن مستحسن):**
   ```gitignore
   # Keep .env.example template only; ignore all local .env overrides
   .env.*
   !.env.example
   ```
4. **ملاحظة حول `app/build.gradle.kts`:** يبقى `app/google-services.json` خارج المستودع؛ وسير عمل CI يوفره تلقائياً عبر السرّ، بينما يبقى الملف موجوداً محلياً في مساحة عمل AI Studio دون أي حذف.

---

## خامساً: نتيجة مراجعة إعدادات Firebase (دون كشف أي قيم)

### 1. ملف `app/src/main/res/values/firebase_applet_config.xml` (`205` B)
الفحص الهيكلي أظهر أنه يحتوي على **عنصر واحد فقط**:

| اسم العنصر (`name`) | التصنيف | هل هو سر / مفتاح خاص؟ | استخدامه في الكود | التوصية |
| :--- | :--- | :---: | :--- | :--- |
| `firestore_database_id` (`translatable="false"`) | معرّف نصي لقاعدة بيانات Firestore مسمّاة (طول `54` محرفاً، بصيغة `slug`) | **لا** — ليس API key ولا مفتاحاً خاصاً ولا OAuth secret ولا كلمة مرور | **مطلوب فعلياً** في `FirestoreConfig.kt:14` (`context.getString(R.string.firestore_database_id)`) ويرفض التطبيق الرجوع إلى `(default)` بدونه | **يُضمَّن في المستودع الخاص (`Private`)** ليتمكن Gradle وCI من البناء بنجاح دون فشل المورد. أما عند التفكير بمستودع **عام (`Public`)** فيفضّل استبداله بآلية حقن عبر CI/Gradle حفاظاً على خصوصية ربط قاعدة البيانات. |

### 2. بقية ملفات Firebase والبيئة
- **`app/google-services.json`:** يحتوي إعدادات عميل Firebase وربط المشروع و`default_web_client_id` المستخدم في `CredentialManagerAuthHelper.kt:282`. **التوصية:** **يُستبعد تماماً من المستودع** (بتعديل `.gitignore`) ويُحقن في CI فقط عبر `GOOGLE_SERVICES_JSON_BASE64`.
- **`firebase.json`:** يحتوي فقط مفتاحَي `firestore` و`emulators` (إعدادات هيكلية — لا أسرار). **التوصية:** **يُضمَّن**.
- **`firebase-blueprint.json`:** يحتوي مخطط الكيانات (`entities`, `firestore`) — لا أسرار. **التوصية:** **يُضمَّن**.
- **`firestore.rules` و`firestore.test.js`:** قواعد أمان Firestore واختباراتها. **التوصية:** **تُضمَّن** (ممارسة قياسية).
- **`.env.example`:** `7` أسطر تعليقات إرشادية فقط (**`0`** متغيرات مفعّلة غير معلّقة). **التوصية:** **يُضمَّن**.
- **`metadata.json`:** مفاتيح `name` و`description` و`requestFramePermissions` و`majorCapabilities` فقط — لا أسرار. **التوصية:** **يُضمَّن**.
- **مسح أنماط الأسرار داخل الكود (`app/src`, `.github`, `docs`):** **`0` تطابقات**.

---

## سادساً: نتيجة مراجعة GitHub Actions Workflow (`.github/workflows/build-apk.yml`)

| جانب الفحص | النتيجة | ملاحظة / توافق مع المشروع |
| :--- | :---: | :--- |
| **المحفّزات (`on`)** | **سليم** | `push` على `main` مع `paths-ignore: ["**/*.md"]` + تشغيل يدوي `workflow_dispatch`. |
| **الصلاحيات (`permissions`)** | **آمن** | `contents: read` (الحد الأدنى). |
| **JDK وAndroid SDK** | **متوافق** | `JDK 21 (Temurin)`، `platforms;android-37.0`، `build-tools;37.0.0` (يطابق `compileSdk = 37`, `targetSdk = 37`, `JavaVersion.VERSION_11` في `app/build.gradle.kts`). |
| **`gradlew`** | **جاهز** | قابل للتنفيذ (`-rwxr-xr-x`) مع `chmod +x gradlew` كضمان إضافي. |
| **`debug.keystore`** | **آمن** | يولّد مفتاح debug مؤقت داخل CI إذا لم يوجد (لا يحتاج أسراراً). *تنبيه:* لتجربة Google Sign-In على APK مبني في CI، يجب تسجيل SHA-1/SHA-256 للمفتاح في Firebase Console أو حقن keystore مطابق. |
| **`GOOGLE_SERVICES_JSON_BASE64`** | **إلزامي لنجاح CI** | يفشل البناء برسالة واضحة إذا لم يُعرَّف السر في المستودع. عند وجوده: يفك الترميز، يتحقق من صلاحية JSON، يضع `chmod 600`، و**يحذف الملف دائماً** (`if: always()`). |
| **الاختبارات والبناء** | **متوافق مع ملاحظة** | يشغّل `./gradlew :app:testDebugUnitTest --no-daemon --stacktrace` ثم `./gradlew :app:assembleDebug --no-daemon --stacktrace`. *ملاحظة:* في أول تشغيل قد يحتاج وقتاً إضافياً لتنزيل تبعيات Robolectric على `ubuntu-latest` (ثم تُخزَّن عبر `setup-gradle@v4`). |
| **مخرجات البناء (Artifacts)** | **سليم** | يرفع `iraqi-school-platform-debug-apk` لمدة `30` يوماً، وتقارير الاختبارات عند الفشل لمدة `14` يوماً. |

---

## سابعاً: خطوات إنشاء المستودع الجديد الخاص (بعد موافقة المالك)

1. **نسخ نقطة الاستعادة خارج بيئة الحاوية:** نزّل `.baseline-manifests/phase_a_restore_20261226/` واحفظها في مكان آمن على جهازك/تخزينك الاحتياطي المستقل وتحقق من `SHA256SUMS.txt`.
2. **اعتماد وتطبيق تعديلات `.gitignore`** الموضّحة في القسم الرابع (`app/google-services.json`، `.baseline-manifests/`، `.build-outputs/`، وقواعد `.env.*`).
3. **إنشاء مستودع GitHub جديد بخصوصية `Private`** (دون إنشاء `README` أو `.gitignore` جاهز يسبب تعارضاً).
4. **الدفع الأول النظيف** (عبر تكامل GitHub المدمج في AI Studio، أو بتصدير ZIP وتنفيذ `git init` محلياً على جهازك — مع **فحص إلزامي لـ `git status`** قبل أول Commit للتأكد من غياب: `app/google-services.json`، `debug.keystore`، `debug.keystore.base64`، `*.apk`، `.baseline-manifests/`، و`.build-outputs/`).
5. **إعداد السر `GOOGLE_SERVICES_JSON_BASE64` على GitHub:**
   - من جهازك الآمن، حوّل `app/google-services.json` إلى Base64 دون لصقه في أي ملف أو محادثة.
   - أضفه في `Settings → Secrets and variables → Actions → New repository secret` باسم **`GOOGLE_SERVICES_JSON_BASE64`**.
6. **تشغيل `workflow_dispatch` والتحقق من CI:** تأكد من اجتياز `Unit Tests & Debug APK` وظهور `iraqi-school-platform-debug-apk` وحذف الملف المؤقت بنهاية المهمة.
7. **توسيم النقطة المرجعية الجديدة:** إنشاء وسم مثل `promotional-prototype-phase-a1` لتوثيق حالة `Phase A.1 / B.0`.

---

## ثامناً: مخاطر النشر المتبقية

| الخطر | المستوى | التخفيف المقترح |
| :--- | :---: | :--- |
| **احتمال تسرب `app/google-services.json` أو `.baseline-manifests/` إن لم يُعدَّل `.gitignore` قبل الرفع** | **مرتفع** (إذا أُهمل) | **إلزامي:** تعديل `.gitignore` وفحص `git status` قبل أول `commit`/`push`. |
| **كشف معرّف قاعدة البيانات `firestore_database_id` في `firebase_applet_config.xml`** | **منخفض (Private) / متوسط (Public)** | إبقاء المستودع **`Private`**؛ ومراجعته أو حقنه خارجياً قبل أي تحويل لمستودع عام. |
| **فشل أول تشغيل لـ GitHub Actions** | **متوسط** | إضافة `GOOGLE_SERVICES_JSON_BASE64` قبل التشغيل، ومراعاة مهلة تنزيل Robolectric (`timeout-minutes: 30` كافية غالباً). |
| **عدم عمل Google Sign-In في APK المبني بـ CI** | **منخفض حالياً** (المسار الترويجي محلي) | مفتاح `debug.keystore` المؤقت في CI لا يطابق SHA-1 المسجّل في Firebase؛ عند اختبار المسار السحابي مستقبلاً يُستخدم مفتاح مطابق أو تُسجَّل بصمته. |
| **فقدان تاريخ Git السابق (`baseline-v0` / `A1-complete` / `C1.4`)** | **معلوم ومقبول** | لا يمكن استعادته من داخل الحاوية؛ تُحفظ التقارير و`baseline-v0-info.txt` كمرجع توثيقي داخل المستودع الجديد. |
| **أمن النسخة الترويجية المحلية عند العرض** | **معلوم** | إبقاء الإفصاح الواضح بأنها نسخة `Local-First` تجريبية ببيانات اصطناعية وإتمام اختبار `Phase B.0` البشري على جهاز حقيقي. |

---

## الخلاصة

المشروع **جاهز هندسياً لإنشاء مستودع GitHub جديد خاص (`Private`)** بمجموع **`254` ملفاً نظيفاً (`4.26 MB`)** بعد تنفيذ خطوة واحدة أساسية فقط: **تحديث `.gitignore` لاستبعاد `app/google-services.json` و`.baseline-manifests/` و`.build-outputs/`** (وتعريف السر `GOOGLE_SERVICES_JSON_BASE64` في GitHub لتشغيل CI).

**توقف التقرير هنا بوضع READ-ONLY دون أي تعديل على المشروع أو تنفيذ أوامر Git، بانتظار موافقة مالك المشروع.**
