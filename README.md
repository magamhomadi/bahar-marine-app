# نظام بحّار للملاحة البحرية للصيادين (Android + Web Admin + CI/CD)

## 1. هيكلة المشروع الكاملة
- `android-app/`: تطبيق الأندرويد (Kotlin + Jetpack Compose + Room + MapLibre Offline + EncryptedSharedPreferences + ForegroundService).
- `src/`: لوحة التحكم الخاصة بالمدير وصفحة التحميل العامة (`/download`) المبنية بـ React + Tailwind CSS + Firebase.
- `firestore.rules` و `storage.rules` و `firebase-blueprint.json`: قواعد الأمان ونموذج البيانات.
- `.github/workflows/build-apk.yml`: أتمتة بناء ملف `app-release.apk` الموقّع عبر GitHub Actions.

---

## 2. خطوات تشغيل المشروع وإصدار أول نسخة APK خطوة بخطوة

### أولاً: تجهيز مفتاح التوقيع (Keystore) وأسرار GitHub Actions
1. أنشئ ملف Keystore لتوقيع التطبيق مرة واحدة على جهازك:
   ```bash
   keytool -genkeypair -v -keystore release-keystore.jks \
     -keyalg RSA -keysize 2048 -validity 10000 -alias bahar_release
   ```
2. حوّل الملف إلى صيغة Base64:
   ```bash
   base64 -w 0 release-keystore.jks > keystore.b64.txt
   ```
3. في مستودع GitHub: انتقل إلى **Settings > Secrets and variables > Actions** وأضف الأسرار التالية:
   - `ANDROID_KEYSTORE_BASE64`: محتوى `keystore.b64.txt`
   - `KEYSTORE_PASSWORD`: كلمة مرور ملف Keystore
   - `KEY_ALIAS`: `bahar_release`
   - `KEY_PASSWORD`: كلمة مرور المفتاح
   - `ACTIVATION_SECRET`: كلمة سر طويلة (مثال: 32 حرفاً) لتوقيع أكواد التفعيل الأوفلاين (نفس الكلمة التي تدخلها في لوحة التحكم عند توليد الأكواد)
   - `SUPPORT_WHATSAPP_PHONE`: رقم الواتساب بصيغة دولية بدون `+` (مثال: `966501234567`)

### ثانياً: استخراج ملف `app-release.apk` تلقائياً
1. ارفع المشروع إلى GitHub (`main`).
2. من تبويب **Actions** شغّل **Build Signed Bahar Release APK** (أو عند كل تعديل داخل `android-app/`).
3. بعد انتهاء البناء بنجاح، ستجد ملف `app-release.apk` جاهزاً للتحميل في **Artifacts** أو في **Releases**.

### ثالثاً: نشر ملف الـ APK في لوحة التحكم وإرساله للصيادين
1. افتح لوحة التحكم وسجّل الدخول بحساب المدير (Google Sign-In).
2. انتقل إلى تبويب **إصدارات APK**.
3. ارفع ملف `app-release.apk` مباشرة إلى Firebase Storage (أو ألصق رابط التحميل المباشر من GitHub Releases) وأدخل رقم الإصدار (مثل `1.2.0`) واضغط **حفظ ونشر الإصدار**.
4. اضغط **نسخ رابط التحميل** أو **إرسال الرابط للعميل عبر واتساب** لإرسال صفحة `/download` الجاهزة للصياد.

### رابعاً: تفعيل الصياد أوفلاين في البحر
1. يثبت الصياد التطبيق ويفتحه، ثم ينسخ **Device ID** الظاهر له (مثال: `BHR-9F2A-771C`) ويرسله لك عبر واتساب.
2. من تبويب **المشتركين** في لوحة التحكم، أضف الصياد واضغط **كود أوفلاين** وأدخل نفس `ACTIVATION_SECRET` واختر المدة (شهر / 3 أشهر / سنة / مفتوح).
3. أرسل الكود الناتج (`BHR1-...`) للصياد عبر واتساب؛ بمجرد لصقه في التطبيق يتفعل فوراً بدون إنترنت وتُحفظ الرخصة مشفرة داخل جهازه.
