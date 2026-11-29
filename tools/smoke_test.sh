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
i=1
for r in home quran "reader/1" "reader/2?ayah=255" "reader/114" azkar azkar/1 azkar/9 azkar/25 hadith hadith/1 hadith/60 "hadith/list/nawawi" \
         topics/fiqh topics/aqeedah topics/newmuslim topic/27 asma asma/1 calendar search favorites tasbeeh zakat tasks stats settings sources more location; do
  open_route "$r"; n=$(printf "%02d" $i); shot "${n}_$(echo "$r" | tr '/?=' '___')" 5; i=$((i+1))
done

# المكتبة الحديثية (أول فتح يفك القاعدة)
open_route lib; shot "${i}_lib_first_open" 25; i=$((i+1))
for r in lib "lib/coll/bukhari" "lib/book/2?abwab=1" "lib/coll/abudawud" "lib/h/1" "lib/h/15154" "lib/h/20427" "lib/cmp/20427/8124" "lib/search?q=بالنيات" "lib/report"; do
  open_route "$r"; n=$(printf "%02d" $i); shot "${n}_$(echo "$r" | tr '/?= ' '____')" 7; i=$((i+1))
done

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

# ويدجت/تنبيهات: إعادة تشغيل وهمية لمستقبل الإقلاع
adb shell am broadcast -a android.intent.action.BOOT_COMPLETED -p $PKG > /dev/null 2>&1 || true
sleep 3
adb shell dumpsys alarm | grep -A2 "$PKG" | head -40 > "$OUT/alarms.txt" || true

adb logcat -d > "$OUT/logcat.txt"
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt"; then
  echo "CRASH DETECTED"; grep -A40 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -120 > "$OUT/crash.txt"; cat "$OUT/crash.txt"; exit 1
fi
echo "SMOKE TEST PASSED ($i screens)"
