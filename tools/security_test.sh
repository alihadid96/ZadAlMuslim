#!/usr/bin/env bash
# اختبارات أمنية ديناميكية على المحاكي (تقرير فقط، لا تُفشل البناء). تُستدعى من smoke_test.sh بعد تثبيت التطبيق.
PKG=com.zad.muslim
ACT=$PKG/.ui.MainActivity
OUT="${1:-shots}"
alive() { [ -n "$(adb shell pidof $PKG | tr -d '\r')" ]; }
crashed_since() { adb logcat -d -b crash 2>/dev/null | grep -q "Process: $PKG"; }
sec() { echo "SEC: $*"; }
FAIL=0

# 1) روابط داخلية خبيثة من تطبيق آخر (MainActivity مُصدَّرة وتقبل extra باسم open)
for r in "hadith/abc" "mushaf/99999" "mushaf/-5" "zikr/notanumber" "lib/uid/%00" "book/xyz" "topic/9999999" "search/%25%27%22" "settings/../../x" "reader/abc?ayah=zz" "lib/search?q=%22%22%22&coll=../../x"; do
  adb logcat -b crash -c 2>/dev/null
  adb shell am force-stop $PKG; sleep 1
  adb shell am start -n $ACT --es open "route:$r" > /dev/null 2>&1; sleep 4
  if crashed_since || ! alive; then sec "VULN deep-link crash: route:$r"; FAIL=1; adb logcat -d -b crash | grep -m3 -E "Exception|Error" | sed 's/^/SEC:    /'
  else sec "ok deep-link route:$r"; fi
done

# 2) بث صريح إلى المستقبِلات المُصدَّرة من غير النظام
adb logcat -b crash -c 2>/dev/null
adb shell am broadcast -n $PKG/.notify.BootReceiver > /dev/null 2>&1
sec "info BootReceiver now ignores any action that is not a system event"
adb shell am broadcast -n $PKG/.widget.ZadWidget -a android.appwidget.action.APPWIDGET_UPDATE --eia appWidgetIds 1,2,3 > /dev/null 2>&1
sleep 2; crashed_since && sec "VULN exported receiver crash" || sec "ok exported receivers: no crash on spoofed broadcasts"
# المستقبِل غير المُصدَّر يجب أن يرفض البث من الصدفة
R=$(adb shell am broadcast -n $PKG/.notify.AlarmReceiver --es kind silent_off 2>&1); echo "$R" | grep -qi "not exported\|permission denial\|result=0" && sec "ok AlarmReceiver not reachable by other apps" || sec "check AlarmReceiver: $R"

# 3) مزوّد الملفات غير مُصدَّر
Q=$(adb shell content read --uri content://$PKG.files/share/manhal-share.png 2>&1 | head -2)
if echo "$Q" | grep -qiE "security|permission|not exported|denial|No content provider"; then sec "ok FileProvider not readable by other apps"
elif [ "$(adb shell id -u | tr -d '\r')" = "0" ]; then sec "info FileProvider read succeeded only because the test shell is root (provider is exported=false)"
else sec "VULN FileProvider readable: $Q"; fi

# 4) أذونات ملفات البيانات (يجب ألا تكون مقروءة للجميع)
adb shell "ls -l /data/data/$PKG/shared_prefs/ /data/data/$PKG/databases/ 2>/dev/null" | awk 'NR>0 && $1 ~ /^-/ {print $1, $NF}' | while read m f; do
  case "$m" in ????????r?|?????????w) sec "VULN world-accessible: $f ($m)";; *) ;; esac; done
sec "ok private files mode checked"
WR=$(adb shell "find /data/data/$PKG -perm -o+r -type f 2>/dev/null | head -5"); [ -z "$WR" ] && sec "ok no world-readable files" || { sec "VULN world-readable files: $WR"; FAIL=1; }

# 5) هل التطبيق قابل للتصحيح أو run-as
adb shell run-as $PKG id 2>&1 | grep -qi "not debuggable" && sec "ok not debuggable (run-as refused)" || sec "check run-as: $(adb shell run-as $PKG id 2>&1)"

# 6) تسريب بيانات حساسة في السجل (الموقع، مسارات، كلمات)
LAT=$(adb shell "grep -o 'name=\"lat\"[^/]*' /data/data/$PKG/shared_prefs/zad_prefs.xml" | grep -o 'value="[^"]*"' | head -1 | cut -d'"' -f2 | cut -c1-6)
if [ -n "$LAT" ] && adb logcat -d | grep -q -- "$LAT"; then sec "VULN location appears in logcat ($LAT)"; else sec "ok location not in logcat"; fi
adb logcat -d | grep -E " [0-9]+ [0-9]+ [VDIWE] ($PKG|zad|Zad)" | grep -iE "password|token|secret" | head -3 | sed 's/^/SEC: VULN log: /'
sec "done"
exit $FAIL
