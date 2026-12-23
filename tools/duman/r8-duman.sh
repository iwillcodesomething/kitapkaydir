#!/usr/bin/env bash
# V9.4 R8 duman testi: küçültülmüş (R8) yayın APK'sını öykünücüye kurar, açar, iki tohumla 2 × 400 rastgele olayla gezer;
# çökme, ANR ya da "FATAL EXCEPTION" varsa başarısız olur. Rapor: preview-reports/r8-duman-raporu.md
set -u
APK="${1:?APK yolu}"
PKG=com.kitapkaydir.app
OUT=preview-reports/r8-duman-raporu.md
mkdir -p preview-reports
adb wait-for-device
# V12.1: öykünücü açıldıktan sonra Google Play hizmetleri bir süre bütün işlemciyi kullanır; bu sırada yazılım
# çizimi (swiftshader) işlemci bulamaz ve uygulamanın kendi işi olmadan "Input dispatching timed out" görülür
# (23.12.2026: ana iş parçacığı yalnız çizim iş parçacığını bekliyordu, uygulama işlemci listesinde yoktu).
# Test başlamadan sistemin durulması beklenir: 1 dakikalık yük ortalaması çekirdek sayısının altına inene kadar,
# en çok 180 sn. Kapı değişmez: tek çökme ya da ANR yine kırmızı.
CEKIRDEK=$(adb shell nproc 2>/dev/null | tr -d '\r'); CEKIRDEK=${CEKIRDEK:-2}
BEKLE_BAS=$(date +%s)
while :; do
  YUK=$(adb shell cat /proc/loadavg 2>/dev/null | awk '{print $1}')
  GECEN=$(( $(date +%s) - BEKLE_BAS ))
  if [ -n "$YUK" ] && awk -v y="$YUK" -v c="$CEKIRDEK" 'BEGIN{exit !(y < c)}'; then break; fi
  [ "$GECEN" -ge 180 ] && break
  sleep 5
done
DURULMA="${GECEN} sn bekledi, yük ${YUK:-?} (çekirdek $CEKIRDEK)"
adb install -r "$APK" || { printf '# R8 duman testi\n\n- Kurulum BAŞARISIZ\n' > "$OUT"; exit 1; }
adb logcat -c
BASLA=$(date +%s%3N)
adb shell am start -W -n "$PKG/.MainActivity" | tee acilis.txt
SURE=$(grep -m1 "TotalTime" acilis.txt | awk '{print $2}')
sleep 8
PID1=$(adb shell pidof "$PKG" | tr -d '\r')
# V11.2: iki tohum (42 ve 7), her biri 400 olay; ikinci tur uygulama yeniden açılarak başlar. Tek çökme ya da ANR kırmızı.
: > monkey.txt
TOHUM_SATIRLARI=""
MONKEY_CIKIS=0
for TOHUM in 42 7; do
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 3
  adb shell monkey -p "$PKG" --pct-syskeys 0 --pct-appswitch 0 --pct-anyevent 0 --throttle 150 -s "$TOHUM" -v 400 > "monkey-$TOHUM.txt" 2>&1
  C=$?
  [ "$C" != 0 ] && MONKEY_CIKIS=$C
  N=$(grep -c "// CRASH\|// NOT RESPONDING" "monkey-$TOHUM.txt")
  TOHUM_SATIRLARI="${TOHUM_SATIRLARI}  - Tohum $TOHUM: çıkış kodu $C, çökme ya da ANR $N\n"
  cat "monkey-$TOHUM.txt" >> monkey.txt
  sleep 3
done
adb logcat -d > logcat.txt
CRASH=$(grep -c "// CRASH\|// NOT RESPONDING" monkey.txt)
FATAL=$(grep -c "FATAL EXCEPTION" logcat.txt)
PID2=$(adb shell pidof "$PKG" | tr -d '\r')
# ANR'de ana iş parçacığının yığını kök nedeni gösterir (google_apis kalıbında adb root çalışır).
if [ "$CRASH" != 0 ]; then
  adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
  SON=$(adb shell ls -t /data/anr/ 2>/dev/null | tr -d '\r' | grep '^anr_' | head -1)
  if [ -n "$SON" ]; then adb shell cat "/data/anr/$SON" > anr.txt 2>/dev/null; fi
fi
{
  echo "# R8 duman testi (yayın APK'sı, öykünücü API 34)"
  echo
  echo "- Sistemin durulması: $DURULMA"
  echo "- Açılış (am start -W TotalTime): ${SURE:-?} ms"
  echo "- Açılıştan 8 sn sonra süreç: ${PID1:-YOK}"
  echo "- 800 rastgele olay (monkey, tohum 42 ve 7, 400'er): çıkış kodu $MONKEY_CIKIS, çökme/ANR $CRASH"
  printf "$TOHUM_SATIRLARI"
  echo "- logcat FATAL EXCEPTION: $FATAL"
  echo "- Sonda süreç: ${PID2:-yok (monkey uygulamadan çıkmış olabilir)}"
  if [ "$FATAL" != 0 ]; then echo; echo '```'; grep -A 25 "FATAL EXCEPTION" logcat.txt | head -60; echo '```'; fi
  if [ "$CRASH" != 0 ]; then
    echo; echo "### monkey çıktısı (çökme/ANR çevresi)"; echo '```'; grep -B 5 -A 40 "// CRASH\|// NOT RESPONDING" monkey.txt | head -80; echo '```'
    if [ -s anr.txt ]; then
      echo; echo "### ANR anındaki ana iş parçacığı"; echo '```'; awk '/^"main"/{p=1} p&&/^$/{exit} p' anr.txt | head -70; echo '```'
    fi
    echo; echo "### logcat ANR"; echo '```'; grep -A 30 "ANR in" logcat.txt | head -60; echo '```'
  fi
} > "$OUT"
cat "$OUT"
[ -n "$PID1" ] && [ "$CRASH" = 0 ] && [ "$FATAL" = 0 ]
