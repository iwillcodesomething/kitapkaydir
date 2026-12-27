#!/usr/bin/env bash
# Depoya gerçek kullanıcı verisi girmesin: izlenen dosyalarda kişisel yedek, kör liste anahtarı, uygulamanın yedek
# dosyası biçimi (exportedAt + userBooks; .json ve .json.gz) ve okur yanıtı tablosu (durum + puan sütunları) aranır.
# Bulunursa CI kırmızı olur. Yerelde: bash tools/ci/kisisel_veri_kontrol.sh
set -eu  # pipefail yok: grep -q erken kapanınca okuyucu SIGPIPE alır, bu "bulundu" demektir
hata=0
yollar=$(git ls-files | grep -iE '(^|/)gercek/|yedek[^/]*\.json(\.gz)?$|kor-liste[^/]*anahtar|\.(keystore|jks)$' | grep -v '^app/test-signing\.keystore$' || true)
if [ -n "$yollar" ]; then echo "Kişisel veri ya da anahtar dosyası izleniyor:"; echo "$yollar"; hata=1; fi

yedek_mi() {  # $1: dosya; düz ya da gzip JSON
  local oku=cat; case "$1" in *.gz) oku="gzip -dc";; esac
  $oku -- "$1" 2>/dev/null | tr -d '\n' | grep -q '"exportedAt"' &&
    $oku -- "$1" 2>/dev/null | grep -q '"userBooks"'
}
icerik=""
while IFS= read -r -d '' f; do [ -f "$f" ] || continue; yedek_mi "$f" && icerik+="$f"$'\n'; done < <(git ls-files -z -- '*.json' '*.json.gz')
if [ -n "$icerik" ]; then echo "Uygulama yedeği biçiminde veri dosyası izleniyor:"; printf '%s' "$icerik"; hata=1; fi

tablo=""
while IFS= read -r -d '' f; do
  [ -f "$f" ] || continue
  baslik=$(grep -v '^#' -- "$f" | head -1 | tr 'A-Z' 'a-z')
  case ",$baslik," in *,durum,*) case ",$baslik," in *,puan,*) tablo+="$f"$'\n';; esac;; esac
done < <(git ls-files -z -- '*.csv' '*.tsv')
if [ -n "$tablo" ]; then echo "Okur yanıtı tablosu (durum + puan) izleniyor:"; printf '%s' "$tablo"; hata=1; fi

[ $hata -eq 0 ] && echo "Kişisel veri kontrolü: temiz."
exit $hata
