# منهل المسلم | Manhal Al Muslim

> الاسم السابق: «زاد المسلم». معرّف التطبيق `com.zad.muslim` لم يتغير، فالتحديث يُثبَّت فوق النسخ السابقة.

> علمٌ نافع، وذكرٌ دائم، وعبادةٌ على بصيرة.

تطبيق Android أصلي (Kotlin + Jetpack Compose + SQLite) باللغة العربية، يعمل **دون إنترنت بالكامل** بعد التثبيت. بلا إعلانات، وبلا جمع بيانات.

- **التحميل:** من صفحة [Releases](../../releases/latest) ← `ManhalAlMuslim-v1.3.0-release.apk`
- **حالة المحتوى بدقة:** [`docs/CONTENT_STATUS.md`](docs/CONTENT_STATUS.md)

## المكتبة الحديثية (الكتب الستة كاملة)
البخاري ومسلم وأبو داود والترمذي والنسائي وابن ماجه: أكثر من ٣٤٬٠٠٠ رواية بالنص الكامل، مع أحكام المحققين، والتخريج الآلي، والروايات المتعددة، ومقارنة الألفاظ، والشروح الكلاسيكية، وبحث FTS دون إنترنت.
البناء: `python3 tools/build_hadith_library.py --cache .cache/hadith --out out/hadith_library.db --sharh out/hadith_sharh.db` ثم `python3 tools/verify_hadith_library.py out/hadith_library.db docs/HADITH_LIBRARY_REPORT.md`.
التقرير: [`docs/HADITH_LIBRARY_REPORT.md`](docs/HADITH_LIBRARY_REPORT.md). البنية تدعم إضافة الموطأ ومسند أحمد وسنن الدارمي والأدب المفرد لاحقاً كمصنَّفات إضافية (`collection.is_core = 0`).

## الأقسام
القرآن (عثماني، فهارس السور والأجزاء والأحزاب، بحث، علامات، ملاحظات، حفظ آخر موضع، ورد يومي) • ثلاثة تفاسير موثقة • 32 قسماً للأذكار بعدّاد يُعاد يومياً • الأربعون النووية • 250 حديثاً من الصحيحين • أسماء الله الحسنى • العقيدة والفقه والمسلم الجديد (نصوص أصلية) • مواقيت الصلاة (18 طريقة حساب، الحنفي/الجمهور، خطوط العرض العليا، ضبط يدوي، جدول شهري) • القبلة (بوصلة مع تصحيح الانحراف المغناطيسي) • التقويم الهجري (أم القرى ±2 يوم) • تنبيهات الصلاة والأذكار (تُعاد بعد إعادة التشغيل) • ويدجت • بحث شامل يتجاهل التشكيل والهمزات • مسبحة • حاسبة زكاة • مهام عبادية • إحصائيات • وضع ليلي • حجم الخط • نسخ ومشاركة مع المصدر • نسخ احتياطي واستعادة.

## البناء

### سحابياً (الطريقة المعتمدة)
كل `push` إلى `main` يشغّل GitHub Actions: يتحقق من سلامة المحتوى، ويبني APK بنسخة Release موقّعة، وينشره في Releases. سجل البناء يُنشر في فرع `ci-logs`.

### محلياً
المتطلبات: JDK 17، Android SDK (platform 35)، Gradle 8.9.
```bash
gradle :app:assembleRelease
# الناتج: app/build/outputs/apk/release/app-release.apk
```

## التوقيع (مهم)
لا يُحفظ أي مفتاح توقيع في المستودع (لأنه عام). ضع المفتاح الدائم في **Settings ← Secrets and variables ← Actions**:
- `KEYSTORE_BASE64` – ناتج `base64 -w0 release.jks`
- `KEYSTORE_PASSWORD` و`KEY_PASSWORD` و`KEY_ALIAS` (= `zad`)

إن لم توجد هذه الأسرار يوقّع البناء بمفتاح مؤقت لمرة واحدة (يعمل ويُثبَّت، لكن التحديث التالي لن يُثبَّت فوقه إلا بعد إلغاء التثبيت). احتفظ بالمفتاح الدائم نفسه دائماً.

## تحديث المحتوى
```bash
python3 tools/build_content.py --cache .cache --out out/zad.db --ibnkathir out/ibnkathir.db
python3 tools/verify_content.py out/zad.db .cache
gzip -9 -n -c out/zad.db > app/src/main/assets/zad.db.gz
gzip -9 -n -c out/ibnkathir.db > app/src/main/assets/ibnkathir.db.gz
```
السكربت يجلب كل النصوص من مصادرها المنشورة ويتحقق من كل إحالة آلياً، ويسجل ما أُسقط في `meta.build_log`. لإصدار تحديث للمستخدمين دون إعادة تثبيت: ارفع `CONTENT_VERSION` في السكربت، وانشر الحزمة مع `content.json`.

## هيكل البيانات
قاعدة المحتوى (للقراءة فقط): `surah`, `ayah`, `tafsir`, `zikr_group`, `zikr`, `hadith`, `asma`, `topic`, `topic_item`, `sources`, `review`, `meta`.
قاعدة المستخدم (منفصلة): `favorite`, `bookmark`, `note`, `zikr_progress`, `zikr_group_done`, `page_read`, `task_def`, `task_done`, `history` + الإعدادات.
النصوص الأصلية منفصلة عن الشروح (`tafsir`، `hadith.sharh`).

## التراخيص
النصوص: انظر جدول `sources` داخل التطبيق. الخطوط: Amiri Quran وCairo وNoto Naskh Arabic (SIL OFL 1.1، في `licenses/`).
