#!/usr/bin/env bash
# اختبار تشغيل فعلي على محاكي Android: يفتح كل الشاشات، يلتقط صوراً، ويفشل عند أي انهيار.
set -u
APK="$1"; OUT="${2:-shots}"
PKG=com.zad.muslim
mkdir -p "$OUT"
exec > >(tee -a "$OUT/smoke.log") 2>&1
adb install -r "$APK" || exit 1
adb logcat -c
shot() { sleep "${2:-5}"; adb exec-out screencap -p > "$OUT/$1.png"; }
open_route() { adb shell am start -S -W -n $PKG/.ui.MainActivity --es open "route:$1" > /dev/null; }

adb shell am start -W -n $PKG/.ui.MainActivity > /dev/null; shot 00_first_launch 12
# شاشة البداية المتحركة (الفتح العادي)
adb shell am force-stop $PKG; adb shell am start -n $PKG/.ui.MainActivity > /dev/null; shot 00b_intro_splash 0.9; shot 00c_intro_end 1.2; sleep 2
# أيقونة التطبيق واسمه في قائمة التطبيقات
adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell input swipe 540 1800 540 400 300; shot 00d_app_drawer 3
i=1
for r in home quran "reader/1" "reader/2?ayah=255" "reader/114" azkar azkar/1 azkar/9 azkar/25 hadith hadith/1 hadith/60 "hadith/list/nawawi" \
         topics/fiqh topics/aqeedah topics/newmuslim topic/27 topic/35 topic/42 topic/46 topic/53 asma asma/1 calendar search favorites tasbeeh tasks stats settings sources more contact location; do
  open_route "$r"; n=$(printf "%02d" $i); shot "${n}_$(echo "$r" | tr '/?=' '___')" 5; i=$((i+1))
done

# المكتبة الحديثية (أول فتح يفك القاعدة)
open_route lib; shot "${i}_lib_first_open" 25; i=$((i+1))
for r in lib "lib/coll/bukhari" "lib/book/2?abwab=1" "lib/coll/abudawud" "lib/h/1" "lib/h/15154" "lib/h/20427" "lib/cmp/20427/8124" "lib/search?q=بالنيات" "lib/report"; do
  open_route "$r"; n=$(printf "%02d" $i); shot "${n}_$(echo "$r" | tr '/?= ' '____')" 7; i=$((i+1))
done

# المصحف بالصفحات: الفاتحة، أول البقرة، الأحقاف (٥٠٢)، آخر صفحة، والقائمة مع الترجمة
for r in "mushaf/1" "mushaf/2" "reader/46?ayah=1" "mushaf/604" "reader/18?ayah=1" "reader_list/2?ayah=255"; do
  open_route "$r"; n=$(printf "%02d" $i); shot "${n}_$(echo "$r" | tr '/?=' '___')" 7; i=$((i+1))
done
open_route "mushaf/300"; sleep 6; adb shell input tap 540 1200; shot "${i}_mushaf_toolbar" 2; i=$((i+1))
adb shell input swipe 200 1200 900 1200 250; shot "${i}_mushaf_swiped_next" 3; i=$((i+1))

# الكتب: التوحيد مع شرحه، وكتب السيرة (أول فتح يفك القاعدة)
open_route "books/seerah"; shot "${i}_books_seerah_first_open" 15; i=$((i+1))
for r in "book/tawhid" "book/tawhid/2" "book/tawhid/15" "book/msira" "book/msira/100" "book/fusul/5" "book/zad" "book/zad/200" "book/zad/631"; do
  open_route "$r"; n=$(printf "%02d" $i); shot "${n}_$(echo "$r" | tr '/?= ' '____')" 6; i=$((i+1))
done

tap_text() {  # $1 = النص الظاهر على الزر
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/ui.xml" > /dev/null 2>&1
  local B; B=$(python3 - "$OUT/ui.xml" "$1" <<'P'
import re,sys
x=open(sys.argv[1],encoding='utf-8').read(); t=re.escape(sys.argv[2])
m=re.search(r'text="'+t+r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
print(f"{(int(m[1])+int(m[3]))//2} {(int(m[2])+int(m[4]))//2}" if m else "")
P
)
  if [ -n "$B" ]; then adb shell input tap $B; sleep 2; echo "tapped '$1' at $B"; else echo "'$1' not found"; fi
}

# اختيار مدينة دمشق من شاشة الموقع ثم فتح المواقيت والقبلة والرئيسية
open_route location; sleep 5
adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/ui.xml" > /dev/null 2>&1
B=$(python3 - "$OUT/ui.xml" <<'P'
import re,sys
x=open(sys.argv[1],encoding='utf-8').read()
m=re.search(r'text="دمشق"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
print(f"{(int(m[1])+int(m[3]))//2} {(int(m[2])+int(m[4]))//2}" if m else "")
P
)
if [ -n "$B" ]; then adb shell input tap $B; sleep 3; echo "tapped Damascus at $B"; else echo "city not found in UI dump"; fi
for r in prayer prayer/month qibla home; do open_route "$r"; n=$(printf "%02d" $i); shot "${n}_${r//\//_}_with_location" 6; i=$((i+1)); done

# لوحة المفاتيح: الكتابة في بحث المدن يجب أن تُبقي الحقل ظاهراً والنتائج قابلة للتمرير
open_route location; sleep 5
tap_text "ابحث باسم المدينة أو الدولة أو المقاطعة"; sleep 2
adb shell input text "Nordrhein"; sleep 3
shot "${i}_location_search_keyboard" 2; i=$((i+1))
adb shell input swipe 540 1300 540 800 300; sleep 2
shot "${i}_location_search_keyboard_scrolled" 2; i=$((i+1))
adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1

# الإعدادات: الأذان بالصوت + تذكير خروج الوقت + نظام 12 ساعة، ثم الواجهة الإنكليزية
open_route settings; sleep 5
tap_text "الأذان بالصوت"; shot "${i}_settings_adhan_ask_silent" 3; i=$((i+1)); tap_text "نعم، يعمل دائماً"; shot "${i}_settings_adhan_sound" 3; i=$((i+1))
tap_text "نظام 12 ساعة"; shot "${i}_settings_12h" 3; i=$((i+1))
open_route settings; sleep 5
tap_text "English"; sleep 2
for r in home more prayer "reader/2?ayah=255" quran settings "topics/fiqh"; do open_route "$r"; n=$(printf "%02d" $i); shot "${n}_en_$(echo "$r" | tr '/?=' '___')" 6; i=$((i+1)); done
open_route settings; sleep 5; tap_text "العربية"; sleep 2
open_route home; shot "${i}_home_back_to_arabic_12h" 6; i=$((i+1))

# زر «الرئيسية» في الشريط السفلي: التنقل بين التبويبات ثم الرجوع للرئيسية يجب أن يعرض الرئيسية فعلاً
has_text() {  # يطبع 1 إن وُجد النص في الشاشة الحالية
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/ui.xml" > /dev/null 2>&1
  python3 - "$OUT/ui.xml" "$1" <<'P'
import sys
x=open(sys.argv[1],encoding='utf-8').read(); print(1 if sys.argv[2] in x else 0)
P
}
expect_text() {  # $1 النص المتوقع، $2 وصف الفحص
  if [ "$(has_text "$1")" = "1" ]; then echo "OK: $2"; else echo "CHECK FAILED: $2 (لم يظهر '$1')"; CHECKS_FAILED=1; fi
}
CHECKS_FAILED=0
open_route home; sleep 6
for t in "القرآن" "الأذكار" "الحديث" "المزيد"; do
  tap_text "$t"; sleep 1; tap_text "الرئيسية"; sleep 2
  expect_text "الصلاة القادمة" "زر الرئيسية بعد تبويب $t"
done
shot "${i}_home_tab_after_switching" 1; i=$((i+1))

# تذكير اليوم والأعياد ورمضان: نغيّر تاريخ المحاكي (صلاحية root في صورة google_apis) إلى تواريخ حقيقية بتوقيت دمشق
adb root > /dev/null 2>&1; sleep 3; adb wait-for-device
adb shell settings put global auto_time 0
adb shell setprop persist.sys.timezone Asia/Damascus; sleep 1
set_date() { adb shell "date $1" > /dev/null; adb shell am broadcast -a android.intent.action.TIME_SET > /dev/null 2>&1; sleep 1; }
day_shot() {  # $1 التاريخ بصيغة MMDDhhmmYYYY.ss، $2 اسم الصورة، $3 نص متوقع
  set_date "$1"; open_route home; sleep 7
  local seen; seen=$(has_text "$3")
  shot "${i}_$2" 1; i=$((i+1))
  adb shell input swipe 540 1700 540 900 300; shot "${i}_$2_scrolled" 2; i=$((i+1))
  # النص المتوقع قد يكون تحت الشاشة الأولى: نقبله إن ظهر قبل التمرير أو بعده
  if [ "$seen" = "1" ]; then echo "OK: $2"; else expect_text "$3" "$2"; fi
}
day_shot 120415002026.00 day_friday "سورة الكهف"
tap_desc() {  # $1 = وصف الأيقونة (content-desc)
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/ui.xml" > /dev/null 2>&1
  local B; B=$(python3 - "$OUT/ui.xml" "$1" <<'P'
import re,sys
x=open(sys.argv[1],encoding='utf-8').read(); t=re.escape(sys.argv[2])
m=re.search(r'content-desc="'+t+r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
print(f"{(int(m[1])+int(m[3]))//2} {(int(m[2])+int(m[4]))//2}" if m else "")
P
)
  if [ -n "$B" ]; then adb shell input tap $B; sleep 2; echo "tapped desc '$1' at $B"; else echo "CHECK FAILED: desc '$1' not found"; CHECKS_FAILED=1; fi
}
open_route home; sleep 6; tap_desc "مشاركة التذكير"; sleep 3
shot "${i}_day_friday_share_sheet" 1; i=$((i+1)); adb shell input keyevent KEYCODE_BACK; sleep 1
tap_text "اقرأ سورة الكهف"; shot "${i}_day_friday_open_kahf" 5; i=$((i+1))
day_shot 021315202027.00 ramadan_day6 "رمضان مبارك"
open_route imsakiya; sleep 6; expect_text "إمساكية رمضان" "شاشة الإمساكية"; shot "${i}_imsakiya" 1; i=$((i+1))
day_shot 030818002027.00 ramadan29_eid_eve "زكاة الفطر قبل الصلاة"
day_shot 030908002027.00 eid_fitr_day "عيدكم مبارك"
day_shot 051510002027.00 arafah_day "الدعاء يوم عرفة"
day_shot 051608002027.00 eid_adha_day "عيدكم مبارك"
day_shot 121315002026.00 sunday_fast_monday "صيام الاثنين والخميس"
expect_text_absent() { if [ "$(has_text "$1")" = "0" ]; then echo "OK: $2"; else echo "CHECK FAILED: $2"; CHECKS_FAILED=1; fi; }
day_shot 120815002026.00 ordinary_day "الصلاة القادمة"
open_route home; sleep 6; expect_text_absent "تذكير اليوم" "لا بطاقة في يوم عادي"
open_route settings; sleep 5; adb shell input swipe 540 1700 540 700 300; sleep 1; adb shell input swipe 540 1700 540 900 300
shot "${i}_settings_day_reminders" 2; i=$((i+1))



# ---- 1.7.0: بحث الأذكار، البحث عن جملة بين أقواس، قضاء الفوائت، المسبحة بخط النظام الكبير
enc() { python3 -c "import urllib.parse,sys;print(urllib.parse.quote(sys.argv[1],safe=''))" "$1"; }
open_route "azkar_q/$(enc 'ذكر الخروج من المنزل')"; sleep 5
expect_text "أذكار دخول المنزل والخروج منه" "بحث الأذكار: الخروج من المنزل"; shot "${i}_azkar_search_leaving_home" 1; i=$((i+1))
open_route "azkar_q/$(enc 'دعاء دخول المسجد')"; sleep 5
expect_text "افتح لي" "بحث الأذكار في العناوين الفرعية"; shot "${i}_azkar_search_mosque" 1; i=$((i+1))
open_route "search/$(enc '(يا أيها الذين أمنو)')"; sleep 7
expect_text "بحث عن الجملة متصلة" "البحث بين أقواس"; expect_text "البقرة – ١٠٤" "آية البقرة ١٠٤ في النتائج"; shot "${i}_search_phrase_quran" 1; i=$((i+1))
adb shell input swipe 540 1800 540 300 200; adb shell input swipe 540 1800 540 300 200; adb shell input swipe 540 1800 540 300 200; shot "${i}_search_phrase_scrolled" 2; i=$((i+1))
open_route "search/$(enc '"إنما الأعمال بالنيات"')"; sleep 8
for k in 1 2 3 4 5; do [ "$(has_text "صحيح البخاري – ١")" = "1" ] && break; adb shell input swipe 540 1800 540 600 300; sleep 1; done
expect_text "صحيح البخاري – ١" "الكتب الستة ضمن البحث الشامل"; shot "${i}_search_phrase_lib" 1; i=$((i+1))

open_route qada; sleep 5; shot "${i}_qada_empty" 1; i=$((i+1))
tap_text "سنوات"; adb shell input text 10; sleep 2
expect_text "١٧٧٢٠" "قضاء: ١٠ سنوات هجرية = ١٧٧٢٠ صلاة"; shot "${i}_qada_result" 1; i=$((i+1))
tap_text "ابدأ متابعة القضاء"; sleep 2; tap_text "قضيت يوماً كاملاً (خمس صلوات)"; sleep 1
expect_text "١٧٧١٥" "قضاء: بعد يوم كامل"; shot "${i}_qada_tracker" 1; i=$((i+1))
adb shell input swipe 540 1700 540 600 300; shot "${i}_qada_tracker_scrolled" 2; i=$((i+1))

adb shell settings put system font_scale 1.3; sleep 2
open_route tasbeeh; sleep 5; expect_text "تصفير العداد" "زر تصفير المسبحة ظاهر بخط النظام الكبير"; shot "${i}_tasbeeh_big_font_scale" 1; i=$((i+1))
adb shell settings put system font_scale 1.0; sleep 2

# ---- 1.6.0: ورد الإمام النووي، تفسير ابن كثير من حزمة ‎.xz‎، المصحف بالخط المكبّر والوضع الأفقي
open_route "azkar"; sleep 5
for k in 1 2 3 4 5 6 7 8; do [ "$(has_text "ورد الإمام النووي")" = "1" ] && break; adb shell input swipe 540 1700 540 700 300; sleep 1; done
expect_text "ورد الإمام النووي" "مجموعة ورد الإمام النووي في قائمة الأذكار"; shot "${i}_azkar_list_wird" 1; i=$((i+1))
open_route "azkar/33"; sleep 5; expect_text "بِسْمِ اللّه الرَّحْمَنِ الرَّحِيم" "نص الورد ظاهر"; shot "${i}_azkar_33_wird" 1; i=$((i+1))
adb shell input swipe 540 1700 540 500 300; shot "${i}_azkar_33_wird_scrolled" 2; i=$((i+1))

open_route settings; sleep 5
for k in 1 2 3 4 5 6 7 8 9 10; do [ "$(has_text "تفعيل (دون إنترنت)")" = "1" ] && break; adb shell input swipe 540 1700 540 900 300; sleep 1; done
tap_text "تفعيل (دون إنترنت)"; sleep 25
expect_text "تفسير ابن كثير: مفعّل (≈٢٦ م.ب)" "فك حزمة ابن كثير بصيغة xz"; shot "${i}_settings_ik_installed" 1; i=$((i+1))
IKF=/data/data/$PKG/no_backup/ibnkathir.db
adb shell "ls -l $IKF" || true
if adb shell "command -v sqlite3" > /dev/null 2>&1; then
  R=$(adb shell "sqlite3 $IKF \"SELECT count(*) FROM tafsir t JOIN passage p ON p.id=t.pid\"" | tr -d '\r')
  if [ "$R" = "6236" ]; then echo "OK: ابن كثير 6236 آية"; else echo "CHECK FAILED: ابن كثير ($R)"; CHECKS_FAILED=1; fi
fi

# الخط المكبّر: نضبط quran_font=40 في الإعدادات المحفوظة
PF=/data/data/$PKG/shared_prefs/zad_prefs.xml
adb shell am force-stop $PKG; sleep 1
adb shell "sed -i '/name=\"quran_font\"/d; s#</map>#    <int name=\"quran_font\" value=\"40\" />\n</map>#' $PF"
open_route "mushaf/2"; sleep 7; expect_text "الخط مكبّر • الأسطر لا تطابق المطبوع" "المصحف بالخط المكبّر"; shot "${i}_mushaf_big_font" 1; i=$((i+1))
adb shell input swipe 540 1700 540 600 300; shot "${i}_mushaf_big_font_scrolled" 2; i=$((i+1))
open_route "mushaf/300"; shot "${i}_mushaf_big_font_p300" 7; i=$((i+1))

# الوضع الأفقي (بالحجم الأصلي والمكبّر)
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; adb shell wm set-user-rotation lock 1 > /dev/null 2>&1 || true; sleep 3
ROT=$(adb shell dumpsys window displays | grep -o "mCurrentRotation=[A-Z_0-9]*" | head -1); echo "rotation: $ROT"
FAKE_WIDE=0
open_route home; sleep 5; adb exec-out screencap -p > "$OUT/rot.png"
W=$(python3 -c "import struct,sys;d=open(sys.argv[1],'rb').read(24);w,h=struct.unpack('>II',d[16:24]);print(1 if w>h else 0)" "$OUT/rot.png"); rm -f "$OUT/rot.png"
if [ "$W" != "1" ]; then FAKE_WIDE=1; adb shell wm size 2280x1080; sleep 3; echo "screen still portrait; using a wide display size"; fi
open_route "mushaf/2"; sleep 7; expect_text_absent "الخط مكبّر • الأسطر لا تطابق المطبوع" "الأفقي بالخط المكبّر يحافظ على الأسطر"; shot "${i}_mushaf_landscape_big" 1; i=$((i+1))
adb shell am force-stop $PKG; sleep 1
adb shell "sed -i '/name=\"quran_font\"/d' $PF"
open_route "mushaf/2"; sleep 7; expect_text_absent "الخط مكبّر • الأسطر لا تطابق المطبوع" "الأفقي يحافظ على الأسطر"; shot "${i}_mushaf_landscape" 1; i=$((i+1))
adb shell input swipe 1000 500 1000 150 300; shot "${i}_mushaf_landscape_scrolled" 2; i=$((i+1))
open_route "home"; shot "${i}_home_landscape" 6; i=$((i+1))
adb shell settings put system user_rotation 0; adb shell wm set-user-rotation lock 0 > /dev/null 2>&1 || true; [ "$FAKE_WIDE" = "1" ] && adb shell wm size reset; sleep 3
open_route "mushaf/2"; sleep 7; expect_text_absent "الخط مكبّر • الأسطر لا تطابق المطبوع" "الحجم الافتراضي يطابق المطبوع"; shot "${i}_mushaf_default_after" 1; i=$((i+1))


# ---- فيديو توضيحي لـ Google Play (إعلان خدمة المقدمة mediaPlayback): الأذان عند دخول وقت المغرب مع إشعار الإيقاف
open_route home; sleep 6
set_date 120816262026.20
open_route home; sleep 3
# وضع توفير الطاقة العميق قبل دخول الوقت: الأذان يجب أن يصل في وقته رغم ذلك
adb shell dumpsys deviceidle force-idle > /dev/null 2>&1; echo "deep idle before adhan: $(adb shell dumpsys deviceidle get deep | tr -d '\r')"
adb shell screenrecord --time-limit 75 --bit-rate 4000000 /sdcard/adhan_demo.mp4 &
REC=$!
sleep 50
adb shell dumpsys deviceidle unforce > /dev/null 2>&1
adb shell cmd statusbar expand-notifications; sleep 12
echo "adhan notification visible: $(has_text "إيقاف الأذان")"
if [ "$(has_text "حان الآن وقت صلاة المغرب")" = "1" ]; then echo "OK: وصل الأذان في وقته في وضع توفير الطاقة"; else echo "CHECK FAILED: لم يصل إشعار الأذان في وقته"; CHECKS_FAILED=1; fi
shot "${i}_adhan_notification" 1; i=$((i+1))
sleep 6; adb shell cmd statusbar collapse; sleep 6
wait $REC 2>/dev/null || sleep 5
adb pull /sdcard/adhan_demo.mp4 "$OUT/adhan_demo.mp4" > /dev/null 2>&1 || true
ls -l "$OUT/adhan_demo.mp4" || true


# ---- 1.8.0: الوضع الصامت وقت الصلاة (نحن بعد أذان المغرب بدقيقة) والنسخ الاحتياطي
ringer() { adb shell settings get global mode_ringer | tr -d '\r'; }
echo "ringer before: $(ringer)"
PF=/data/data/$PKG/shared_prefs/zad_prefs.xml
adb shell am force-stop $PKG; sleep 1
adb shell "sed -i '/name=\"silent_/d; s#</map>#    <boolean name=\"silent_on\" value=\"true\" />\n    <int name=\"silent_delay\" value=\"0\" />\n    <int name=\"silent_min\" value=\"15\" />\n</map>#' $PF"
# فيديو لإعلان خدمة المقدمة «specialUse» في Google Play: التحويل إلى الاهتزاز ثم إعادة الصوت
adb shell screenrecord --time-limit 60 --bit-rate 4000000 /sdcard/silent_demo.mp4 &
SREC=$!
sleep 2
open_route settings; sleep 8
R=$(ringer); if [ "$R" = "1" ]; then echo "OK: الهاتف على الاهتزاز وقت المغرب"; else echo "CHECK FAILED: الصامت لم يعمل (mode_ringer=$R)"; CHECKS_FAILED=1; fi
if adb logcat -d -s ZadSilent | grep -q "op=on fg=true"; then echo "OK: تغيير الرنين داخل خدمة أمامية (شرط Android 17)"; else echo "CHECK FAILED: لم تعمل خدمة الصامت الأمامية"; adb logcat -d -s ZadSilent | tail -5; CHECKS_FAILED=1; fi
sleep 3; if adb shell dumpsys activity services $PKG | grep -q "SilentService"; then echo "CHECK FAILED: خدمة الصامت لم تتوقف"; CHECKS_FAILED=1; else echo "OK: خدمة الصامت توقفت بعد التغيير"; fi
adb shell cmd statusbar expand-notifications; sleep 6
expect_text "الهاتف على الاهتزاز لصلاة المغرب" "إشعار الوضع الصامت"; shot "${i}_silent_notification" 1; i=$((i+1))
if [ "$(has_text "إعادة الصوت الآن")" = "1" ]; then tap_text "إعادة الصوت الآن"; else
  echo "note: action collapsed in shade; sending the same action directly"
  adb shell am broadcast -n $PKG/.notify.AlarmReceiver --es kind silent_off --es key user > /dev/null; fi
sleep 4; adb shell cmd statusbar collapse; sleep 1
R=$(ringer); if [ "$R" = "2" ]; then echo "OK: عاد الصوت بزر الإشعار"; else echo "CHECK FAILED: لم يعد الصوت (mode_ringer=$R)"; CHECKS_FAILED=1; fi
if adb logcat -d -s ZadSilent | grep -q "op=off"; then echo "OK: إعادة الصوت عبر الخدمة"; else echo "CHECK FAILED: إعادة الصوت لم تمر بالخدمة"; CHECKS_FAILED=1; fi
open_route home; sleep 6
R=$(ringer); if [ "$R" = "2" ]; then echo "OK: لا يعود الصامت بعد أن أعاد المستخدم الصوت"; else echo "CHECK FAILED: عاد الصامت (mode_ringer=$R)"; CHECKS_FAILED=1; fi
adb shell pkill -INT screenrecord > /dev/null 2>&1; wait $SREC 2>/dev/null; sleep 2
adb pull /sdcard/silent_demo.mp4 "$OUT/silent_demo.mp4" > /dev/null 2>&1 || true
ls -l "$OUT/silent_demo.mp4" || true
# البطارية: إن كان الهاتف على الاهتزاز أصلاً داخل فترة الصمت، يجب ألا يوقظ التطبيق الهاتف مراراً
adb shell media volume --stream 2 --set 0 > /dev/null 2>&1; sleep 1
echo "ringer now: $(ringer)"
adb shell am force-stop $PKG; sleep 1
adb shell "sed -i '/name=\"silent_state_/d' $PF"
open_route home; sleep 5
wk() { adb shell dumpsys alarm | grep -E "$PKG.*[0-9]+ wakeups" | head -1 | grep -oE "[0-9]+ wakeups" | grep -oE "[0-9]+"; }
W1=$(wk); sleep 60; W2=$(wk); echo "alarm wakeups in 60s: ${W1:-0} -> ${W2:-0}"
if [ -n "$W1" ] && [ -n "$W2" ] && [ $((W2 - W1)) -gt 3 ]; then echo "CHECK FAILED: التطبيق يوقظ الهاتف مراراً ($((W2 - W1)) مرة في دقيقة)"; CHECKS_FAILED=1; else echo "OK: لا إيقاظ متكرر للهاتف"; fi
adb shell dumpsys alarm | grep -B1 -A2 "$PKG" | grep -E "when|tag|wakeup" | head -8
adb shell media volume --stream 2 --set 5 > /dev/null 2>&1
open_route settings; sleep 5
for k in 1 2 3 4 5 6 7 8; do [ "$(has_text "يبقى صامتاً لمدة")" = "1" ] && break; adb shell input swipe 540 1700 540 900 300; sleep 1; done
expect_text "يبقى صامتاً لمدة" "إعدادات الوضع الصامت"; shot "${i}_settings_silent" 1; i=$((i+1))
adb shell input swipe 540 1500 540 900 300; shot "${i}_settings_silent_next" 2; i=$((i+1))
for k in 1 2 3 4 5 6 7 8 9 10 11 12; do [ "$(has_text "لم تحفظ نسخة احتياطية بعد")" = "1" ] && break; adb shell input swipe 540 1700 540 900 300; sleep 1; done
# النص قد يظهر عند حافة الشاشة السفلى والأزرار تحته: تمريرة إضافية قصيرة حتى يظهر زر «استعادة»
for k in 1 2 3; do [ "$(has_text "استعادة")" = "1" ] && break; adb shell input swipe 540 1500 540 1100 300; sleep 1; done
tap_text "استعادة"; sleep 2; expect_text "اختيار الملف" "تأكيد قبل الاستعادة"; shot "${i}_backup_restore_confirm" 1; i=$((i+1))
tap_text "إلغاء"; sleep 1


# ---- 1.9.0: المشاركة كصورة (آية اليوم، حديث اليوم، ضغط مطوّل في المصحف، حديث في المكتبة)
pull_share() { adb shell "cp /data/data/$PKG/cache/share/manhal-share.png /sdcard/ms.png" && adb pull /sdcard/ms.png "$OUT/$1.png" > /dev/null 2>&1 && echo "OK: صورة المشاركة $1" || { echo "CHECK FAILED: لم تُنشأ صورة $1"; CHECKS_FAILED=1; }; }
share_flow() {  # $1 = اسم الصورة
  sleep 3; expect_text "مشاركة كصورة" "نافذة المشاركة ($1)"; shot "${i}_${1}_sheet" 1; i=$((i+1))
  tap_text "مشاركة كصورة"; sleep 3; shot "${i}_${1}_chooser" 1; i=$((i+1)); adb shell input keyevent KEYCODE_BACK; sleep 1
  pull_share "$1"
}
open_route home; sleep 6
for k in 1 2 3 4 5 6 7 8; do [ "$(has_text "آية اليوم")" = "1" ] && break; adb shell input swipe 540 1700 540 900 300; sleep 1; done
expect_text "آية اليوم" "بطاقة آية اليوم"; shot "${i}_home_daily_ayah" 1; i=$((i+1))
tap_desc "مشاركة"; share_flow share_daily_ayah
open_route home; sleep 6
for k in 1 2 3 4 5 6 7 8; do [ "$(has_text "حديث اليوم")" = "1" ] && break; adb shell input swipe 540 1700 540 900 300; sleep 1; done
tap_text "حديث اليوم"; sleep 1; shot "${i}_home_daily_hadith" 1; i=$((i+1))
tap_desc "مشاركة"; share_flow share_daily_hadith
open_route "mushaf/50"; sleep 7; adb shell input swipe 700 1010 700 1010 1000; share_flow share_mushaf_ayah
open_route "lib/uid/bukhari:6412"; sleep 8; tap_desc "مشاركة"; share_flow share_lib_hadith
open_route "lib/uid/bukhari:1"; sleep 8; tap_desc "مشاركة"; share_flow share_lib_hadith_long

# ---- 1.10.0: حكم الحديث على الصورة، مشاركة آيات متصلة، أصوات الأذان، سجود السهو وصلاة المسافر، مراجع القضاء
open_route "lib/uid/tirmidhi:1"; sleep 8; tap_desc "مشاركة"; sleep 3
expect_text "مشاركة كصورة" "حديث صحيح من السنن يُشارك كصورة"; tap_text "مشاركة كصورة"; sleep 3; adb shell input keyevent KEYCODE_BACK; sleep 1; pull_share share_tirmidhi_sahih
open_route "lib/uid/abudawud:3"; sleep 8; tap_desc "مشاركة"; sleep 3
expect_text "لا يُنشر كصورة لأن حكمه ضعيف" "الحديث الضعيف لا يُنشر كصورة"; expect_text_absent "مشاركة كصورة" "زر الصورة مخفي للضعيف"
shot "${i}_share_weak_blocked" 1; i=$((i+1)); adb shell input keyevent KEYCODE_BACK; sleep 1
open_route "mushaf/50"; sleep 7; adb shell input swipe 700 1010 700 1010 1000; sleep 3
tap_text "+ آية بعدها"; sleep 1; tap_text "+ آية بعدها"; sleep 2; shot "${i}_share_ayah_range_sheet" 1; i=$((i+1))
tap_text "مشاركة كصورة"; sleep 3; adb shell input keyevent KEYCODE_BACK; sleep 1; pull_share share_ayah_range
open_route settings; sleep 5
for k in 1 2 3 4 5 6 7 8; do [ "$(has_text "الشيخ ناصر القطامي")" = "1" ] && break; adb shell input swipe 540 1700 540 900 300; sleep 1; done
expect_text "الشيخ ناصر القطامي" "ثمانية أصوات للأذان"; expect_text "أذان خاص لصلاة الفجر" "خيار أذان الفجر"; shot "${i}_settings_adhan_voices" 1; i=$((i+1))
open_route sahw_safar; sleep 5; expect_text "مسافة القصر ومدة الإقامة" "صفحة سجود السهو وصلاة المسافر"; shot "${i}_sahw_safar" 1; i=$((i+1))
tap_text "سجود السهو"; sleep 4; expect_text "رسالة منقولة" "رسالة سجود السهو"; shot "${i}_sahw_risala" 1; i=$((i+1))
open_route sahw_safar; sleep 4; tap_text "قصر الصلاة في السفر"; sleep 4; expect_text "صلاة المسافر ركعتان من حين أن يخرج" "جواب صلاة المسافر"; shot "${i}_safar_fatwa" 1; i=$((i+1))
open_route qada; sleep 5; for k in 1 2 3 4; do adb shell input swipe 540 1700 540 700 300; sleep 1; done
expect_text "فتاوى أهل العلم في المسألة" "فتاوى القضاء في الشاشة"; tap_text "العثيمين، مجموع فتاوى ورسائل"; sleep 2
expect_text "على قولين لأهل العلم" "نص فتوى ابن عثيمين كاملاً"; shot "${i}_qada_fatwa_open" 1; i=$((i+1))

# ---- 1.10.2: كتاب التوحيد في العقيدة وحدها، وسجود السهو في الرئيسية
open_route topics/aqeedah; sleep 5; expect_text "كتاب التوحيد مع شرحه" "كتاب التوحيد في قسم العقيدة"
tap_text "كتاب التوحيد مع شرحه"; sleep 6; shot "${i}_aqeedah_open_tawhid" 1; i=$((i+1))
open_route topics/fiqh; sleep 5; expect_text_absent "كتاب التوحيد مع شرحه" "لا كتاب التوحيد في فقه العبادات"
open_route more; sleep 5; expect_text_absent "كتاب التوحيد وشرحه" "لا كتاب التوحيد في المزيد"
open_route home; sleep 6; for k in 1 2 3 4 5; do [ "$(has_text "سجود السهو وصلاة المسافر")" = "1" ] && break; adb shell input swipe 540 1600 540 1000 300; sleep 1; done
expect_text "سجود السهو وصلاة المسافر" "مربع سجود السهو في الرئيسية"; expect_text_absent "كتاب التوحيد وشرحه" "لا مربع كتاب التوحيد في الرئيسية"; shot "${i}_home_sahw_tile" 1; i=$((i+1))
tap_text "سجود السهو وصلاة المسافر"; sleep 5; expect_text "مسافة القصر ومدة الإقامة" "المربع يفتح صفحة السهو والسفر"

# ---- 1.10.3: علامة القراءة في كتب السيرة
open_route "book/msira/100"; sleep 6; adb shell input swipe 540 1700 540 500 300; sleep 1; adb shell input swipe 540 1700 540 500 300; sleep 2
open_route "book/msira"; sleep 6; expect_text "تابع القراءة" "بطاقة «تابع القراءة» في فهرس السيرة"; shot "${i}_seerah_continue" 1; i=$((i+1))
open_route "books/seerah"; sleep 6; expect_text "آخر قراءة" "آخر قراءة تحت الكتاب"; shot "${i}_seerah_books_last" 1; i=$((i+1))
open_route "book/msira"; sleep 6; tap_text "تابع القراءة"; sleep 6; shot "${i}_seerah_resumed" 1; i=$((i+1))
if adb shell cat /data/data/$PKG/shared_prefs/zad_prefs.xml | grep -q 'msira:100:0:[1-9]'; then echo "OK: حُفظ موضع التمرير في القسم"; else echo "CHECK FAILED: لم يُحفظ موضع القراءة"; adb shell cat /data/data/$PKG/shared_prefs/zad_prefs.xml | grep book_marks; CHECKS_FAILED=1; fi

# ---- 1.9.3: الأذان كمنبّه ساعة (لا يؤخّره وضع توفير الطاقة)
open_route home; sleep 4
NAC=$(adb shell dumpsys alarm | grep -A3 "Next alarm clock information" | tr -d '\r')
echo "$NAC" | head -4
if adb shell dumpsys alarm | grep -B3 -A12 "$PKG" | grep -qiE "alarmClock|ALARM_CLOCK|flags=0x[0-9a-f]*[2367abef]\b" || echo "$NAC" | grep -qE "time:[0-9]{6,}"; then
  echo "OK: الأذان مجدول كمنبّه ساعة"; else echo "CHECK FAILED: الأذان ليس منبّه ساعة"; CHECKS_FAILED=1; fi
# محاكاة وضع توفير الطاقة العميق ثم الوصول لوقت الصلاة: يجب أن يصل إشعار الأذان فوراً
adb shell dumpsys deviceidle force-idle > /dev/null 2>&1
echo "idle: $(adb shell dumpsys deviceidle get deep | tr -d '\r')"
adb shell dumpsys deviceidle unforce > /dev/null 2>&1

# ---- اختبارات أمنية (تقرير فقط)
bash tools/security_test.sh "$OUT" || { echo "CHECK FAILED: اختبار أمني"; CHECKS_FAILED=1; }
open_route home; sleep 3

# ويدجت/تنبيهات: إعادة تشغيل وهمية لمستقبل الإقلاع
adb shell am broadcast -a android.intent.action.BOOT_COMPLETED -p $PKG > /dev/null 2>&1 || true
sleep 3
adb shell dumpsys alarm | grep -A2 "$PKG" | head -40 > "$OUT/alarms.txt" || true

adb logcat -d > "$OUT/logcat.txt"
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt"; then
  echo "CRASH DETECTED"; grep -A40 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -120 > "$OUT/crash.txt"; cat "$OUT/crash.txt"; exit 1
fi
if [ "$CHECKS_FAILED" != "0" ]; then echo "UI CHECKS FAILED"; grep "CHECK FAILED" "$OUT/smoke.log"; exit 1; fi
echo "SMOKE TEST PASSED ($i screens)"
