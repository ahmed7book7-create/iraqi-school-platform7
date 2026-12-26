# تقرير تحصين `.gitignore` — GitHub Release Preparation (Phase 2)

- **المشروع:** Iraqi School Platform (`منصة المدرسة`)
- **نوع المهمة:** Controlled `.gitignore` Hardening
- **المرجع:** `GITHUB_RELEASE_PREPARATION_REPORT.md`
- **التاريخ:** 2026-12-26
- **الملف القائم الوحيد الذي عُدِّل:** `.gitignore`
- **القيود الملتزَم بها:** لم يُعدَّل أي ملف آخر، ولم يُحذَف أو يُنقَل أي ملف أو نقطة استعادة، ولم يُعَد بناء أو تعديل `app-debug.apk`، ولم يُنفَّذ `git init` أو `commit` أو `tag` أو `push`، ولم يُضَف `firebase_applet_config.xml` إلى الاستثناءات.

---

## 1. التغييرات الدقيقة في `.gitignore`

```diff
@@ -15,6 +15,8 @@
 .cxx
 local.properties
 .env
+.env.*
+!.env.example
 .android-preview/
 
 # Signing keys & keystores (never commit)
@@ -40,8 +42,12 @@
 *.aab
 app/release/
 
-# Optional: uncomment before pushing to a public GitHub repo if project binding should stay private
-# app/google-services.json
+# Firebase client binding (restored in CI via GOOGLE_SERVICES_JSON_BASE64)
+app/google-services.json
+
+# Local restore snapshots & copied APK outputs (keep local, do not commit)
+.baseline-manifests/
+.build-outputs/
 
 # Temporary local Base64 export (never commit)
 google-services.json.base64
```

- **بقيت جميع قواعد الحماية السابقة دون تغيير:** `debug.keystore`، `debug.keystore.base64`، `*.jks`، `*.keystore`، `*.p12`، `*.pfx`، `*.pem`، `service-account*.json`، `*firebase-adminsdk*.json`، `credentials*.json`، `google-services.json.base64`، `*.apk`، `*.aab`، `/build`، `app/release/`، `local.properties`، والسجلات المؤقتة.
- **`app/src/main/res/values/firebase_applet_config.xml`:** لم يُضَف إلى `.gitignore` ويبقى ضمن المستودع الخاص وفق المراجعة السابقة.

---

## 2. نتائج التحقق من قواعد `.gitignore` (`25 / 25` ناجحة)

> أُجري الفحص بمحاكاة مطابقة قواعد `.gitignore` بـ Python دون تنفيذ `git init` في أي مكان في مساحة العمل (`GIT_DIR=ABSENT`).

| المسار المفحوص | النتيجة المتوقعة | النتيجة الفعلية | الحالة |
| :--- | :---: | :---: | :---: |
| `app/google-services.json` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `debug.keystore` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `debug.keystore.base64` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `google-services.json.base64` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `.baseline-manifests/` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `.baseline-manifests/phase_a_restore_20261226/project_snapshot.tar.gz` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `.baseline-manifests/phase_a_restore_20261226/files_sha256_manifest.txt` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `.baseline-manifests/baseline-v0.sha256` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `.build-outputs/` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `.build-outputs/app-debug.apk` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `app/build/outputs/apk/debug/app-debug.apk` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `release.apk` / `release.aab` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `.env` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `.env.local` / `.env.production` / `.env.secret` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| **`.env.example`** | **مسموح (`false`)** | **مسموح (`false`)** | **PASS** |
| **`app/src/main/res/values/firebase_applet_config.xml`** | **مسموح (`false`)** | **مسموح (`false`)** | **PASS** |
| `local.properties` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `service-account-prod.json` / `my-firebase-adminsdk-key.json` / `credentials.json` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |
| `signing.jks` / `cert.pem` | مستبعد (`true`) | مستبعد (`true`) | **PASS** |

- **ملاحظة تنفيذية مهمة عند التهيئة لاحقاً:** بما أن Git لم يُهيّأ بعد، تأكد بعد تنفيذ `git init` (أو عبر تكامل GitHub) من تشغيل `git status --ignored` / `git check-ignore -v` للتحقق الفعلي من سلوك Git الحقيقي قبل أول `commit`/`push`.

---

## 3. التحقق من بقاء الملفات الفعلية وسلامة SHA-256

### أ. بقاء جميع الملفات الفعلية دون حذف
- `app/google-services.json`: **EXISTS**
- `debug.keystore`: **EXISTS**
- `debug.keystore.base64`: **EXISTS**
- `.env.example`: **EXISTS**
- `app/src/main/res/values/firebase_applet_config.xml`: **EXISTS**
- `.baseline-manifests/phase_a_restore_20261226/project_snapshot.tar.gz`: **EXISTS**
- `.build-outputs/app-debug.apk`: **EXISTS**
- `app/build/outputs/apk/debug/app-debug.apk`: **EXISTS**
- مجلد `.git`: **`GIT_DIR=ABSENT`** (لم يُنفَّذ `git init`)

### ب. تطابق بصمات SHA-256 (لم يتغير أي ملف مرجعي أو APK)

| الملف | بصمة `SHA-256` الفعلية الآن | مطابقة المرجع |
| :--- | :--- | :---: |
| `app/build/outputs/apk/debug/app-debug.apk` | `2c96f7d99717488ec68f0e4d4c9af77170e20f448fddfb1cadebd6ccf81d052f` | **متطابق 100%** |
| `.build-outputs/app-debug.apk` | `2c96f7d99717488ec68f0e4d4c9af77170e20f448fddfb1cadebd6ccf81d052f` | **متطابق 100%** |
| `/tmp/iraqi_school_phase_a_restore_20261226/project_snapshot.tar.gz` | `197b1dda526855bae36b4deeec90d6ff6a2dc49a5c00db3b35c944e1838330c1` | **متطابق 100%** |
| `/tmp/iraqi_school_phase_a_restore_20261226/files_sha256_manifest.txt` | `8e7ff13542a576a6e9cc88c96c1cd627ff63ea179f401e3f75f59611be3c7735` | **متطابق 100%** |
| `/tmp/iraqi_school_phase_a_restore_20261226/SHA256SUMS.txt` | `18ac89913ac656613aebbdebcfbc95388efb5f92983dc694b2fcc775cafa12db` | **متطابق 100%** |
| `.baseline-manifests/phase_a_restore_20261226/project_snapshot.tar.gz` | `197b1dda526855bae36b4deeec90d6ff6a2dc49a5c00db3b35c944e1838330c1` | **متطابق 100%** |
| `.baseline-manifests/phase_a_restore_20261226/files_sha256_manifest.txt` | `8e7ff13542a576a6e9cc88c96c1cd627ff63ea179f401e3f75f59611be3c7735` | **متطابق 100%** |
| `.baseline-manifests/phase_a_restore_20261226/SHA256SUMS.txt` | `18ac89913ac656613aebbdebcfbc95388efb5f92983dc694b2fcc775cafa12db` | **متطابق 100%** |

---

## 4. الخلاصة ونقطة التوقف

تم تحصين **`.gitignore`** فقط بنجاح والتحقق من جميع القواعد وبقاء جميع الملفات ونقاط الاستعادة وبصمات SHA-256 دون أي تغيير.

**العمل متوقف الآن بانتظار موافقة مالك المشروع قبل إنشاء مستودع GitHub خاص أو تنفيذ أي تهيئة/رفع.**
