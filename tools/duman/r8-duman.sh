#!/usr/bin/env bash
# V9.4 R8 duman testi: küçültülmüş (R8) yayın APK'sını öykünücüye kurar, açar, 400 rastgele dokunuşla gezer;
# çökme, ANR ya da "FATAL EXCEPTION" varsa başarısız olur. Rapor: preview-reports/r8-duman-raporu.md
set -u
APK="${1:?APK yolu}"
PKG=com.kitapkaydir.app
OUT=preview-reports/r8-duman-raporu.md
mkdir -p preview-reports
adb wait-for-device
adb install -r "$APK" || { printf '# R8 duman testi\n\n- Kurulum BAŞARISIZ\n' > "$OUT"; exit 1; }
adb logcat -c
BASLA=$(date +%s%3N)
adb shell am start -W -n "$PKG/.MainActivity" | tee acilis.txt
SURE=$(grep -m1 "TotalTime" acilis.txt | awk '{print $2}')
sleep 8
PID1=$(adb shell pidof "$PKG" | tr -d '\r')
adb shell monkey -p "$PKG" --pct-syskeys 0 --pct-appswitch 0 --pct-anyevent 0 --throttle 150 -s 42 -v 400 > monkey.txt 2>&1
MONKEY_CIKIS=$?
sleep 3
adb logcat -d > logcat.txt
CRASH=$(grep -c "// CRASH\|// NOT RESPONDING" monkey.txt)
FATAL=$(grep -c "FATAL EXCEPTION" logcat.txt)
PID2=$(adb shell pidof "$PKG" | tr -d '\r')
{
  echo "# R8 duman testi (yayın APK'sı, öykünücü API 34)"
  echo
  echo "- Açılış (am start -W TotalTime): ${SURE:-?} ms"
  echo "- Açılıştan 8 sn sonra süreç: ${PID1:-YOK}"
  echo "- 400 rastgele olay (monkey, tohum 42): çıkış kodu $MONKEY_CIKIS, çökme/ANR $CRASH"
  echo "- logcat FATAL EXCEPTION: $FATAL"
  echo "- Sonda süreç: ${PID2:-yok (monkey uygulamadan çıkmış olabilir)}"
  if [ "$FATAL" != 0 ]; then echo; echo '```'; grep -A 25 "FATAL EXCEPTION" logcat.txt | head -60; echo '```'; fi
  if [ "$CRASH" != 0 ]; then
    echo; echo "### monkey çıktısı (çökme/ANR çevresi)"; echo '```'; grep -B 5 -A 40 "// CRASH\|// NOT RESPONDING" monkey.txt | head -80; echo '```'
    echo; echo "### logcat ANR"; echo '```'; grep -A 30 "ANR in" logcat.txt | head -60; echo '```'
  fi
} > "$OUT"
cat "$OUT"
[ -n "$PID1" ] && [ "$CRASH" = 0 ] && [ "$FATAL" = 0 ]
