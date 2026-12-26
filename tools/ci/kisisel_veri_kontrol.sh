#!/usr/bin/env bash
# Depoya gerçek kullanıcı verisi girmesin: izlenen dosyalarda kişisel yedek, kör liste anahtarı ya da
# uygulamanın yedek dosyası biçimi (exportedAt + userBooks) aranır. Bulunursa CI kırmızı olur.
set -euo pipefail
hata=0
yollar=$(git ls-files | grep -iE '(^|/)gercek/|yedek[^/]*\.json$|kor-liste[^/]*anahtar|\.(keystore|jks)$' | grep -v '^app/test-signing\.keystore$' || true)
if [ -n "$yollar" ]; then echo "Kişisel veri ya da anahtar dosyası izleniyor:"; echo "$yollar"; hata=1; fi
# Yedek biçimindeki JSON dosyaları (kaynak kod değil, veri dosyası)
icerik=$(git ls-files -z -- '*.json' '*.json.gz' | xargs -0 -r grep -lZ -e '"exportedAt"' 2>/dev/null | xargs -0 -r grep -l -e '"userBooks"' || true)
if [ -n "$icerik" ]; then echo "Uygulama yedeği biçiminde veri dosyası izleniyor:"; echo "$icerik"; hata=1; fi
[ $hata -eq 0 ] && echo "Kişisel veri kontrolü: temiz."
exit $hata
