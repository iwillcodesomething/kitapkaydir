#!/usr/bin/env bash
# KitapKaydır: yerel bilgisayarda tek komutla APK / AAB derlemesi (GitHub Actions dakikası harcamaz).
# macOS (Apple Silicon, ör. MacBook Air M4) için yazıldı; Linux'ta da çalışır. Kullanım:
#
#   ./build-local.sh              # hata ayıklama APK'sı (telefona kurulur)
#   ./build-local.sh release      # yayın APK'sı (R8 küçültmesi doğrulanır)
#   ./build-local.sh aab          # Google Play paketi (AAB)
#   ./build-local.sh test         # birim ve ekran görüntüsü testleri
#   ./build-local.sh kur          # eksik JDK 17 / Android SDK araçlarını Homebrew ile kurar (sonra yeniden çalıştırın)
#   ./build-local.sh kontrol      # yalnızca ortamı denetler, derlemez
#
# İmza: KITAPKAYDIR_KEYSTOREPATH, KITAPKAYDIR_KEYSTOREPASSWORD, KITAPKAYDIR_KEYALIAS, KITAPKAYDIR_KEYPASSWORD
# ortam değişkenleri tanımlıysa yayın derlemesi gerçek anahtarla imzalanır; yoksa depodaki herkese açık TEST
# anahtarıyla imzalanır (telefona kurulur, Play'e yüklenemez). Anahtar ve şifreler depoya girmez.
set -euo pipefail

KOMUT="${1:-debug}"
KOK="$(cd "$(dirname "$0")" && pwd)"
cd "$KOK"
CIKTI="$KOK/cikti"
SDK_PAKETLERI=("platform-tools" "platforms;android-35" "build-tools;35.0.0")

bilgi() { printf '\033[1;34m▸ %s\033[0m\n' "$*"; }
uyari() { printf '\033[1;33m! %s\033[0m\n' "$*" >&2; }
hata() { printf '\033[1;31m✗ %s\033[0m\n' "$*" >&2; exit 1; }

isletim="$(uname -s)"

# ---- JDK 17 ----
java17_bul() {
  if [ -n "${JAVA_HOME:-}" ] && "$JAVA_HOME/bin/java" -version 2>&1 | grep -Eq 'version "(17|21)'; then return 0; fi
  if [ "$isletim" = "Darwin" ] && /usr/libexec/java_home -v 17 >/dev/null 2>&1; then
    JAVA_HOME="$(/usr/libexec/java_home -v 17)"; export JAVA_HOME; return 0
  fi
  for d in /opt/homebrew/opt/openjdk@17 /usr/local/opt/openjdk@17 /usr/lib/jvm/java-17-openjdk-amd64 /usr/lib/jvm/temurin-17-jdk-amd64; do
    if [ -x "$d/bin/java" ]; then JAVA_HOME="$d"; [ -d "$d/libexec/openjdk.jdk/Contents/Home" ] && JAVA_HOME="$d/libexec/openjdk.jdk/Contents/Home"; export JAVA_HOME; return 0; fi
  done
  return 1
}

# ---- Android SDK ----
sdk_bul() {
  for d in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$HOME/Library/Android/sdk" "/opt/homebrew/share/android-commandlinetools" "/usr/local/share/android-commandlinetools" "$HOME/Android/Sdk"; do
    if [ -n "$d" ] && [ -d "$d" ]; then ANDROID_HOME="$d"; export ANDROID_HOME; return 0; fi
  done
  return 1
}

sdkmanager_yolu() {
  for s in "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "$ANDROID_HOME/cmdline-tools/bin/sdkmanager" "$(command -v sdkmanager 2>/dev/null || true)"; do
    if [ -n "$s" ] && [ -x "$s" ]; then echo "$s"; return 0; fi
  done
  return 1
}

sdk_eksik() {
  [ -d "$ANDROID_HOME/platforms/android-35" ] && [ -d "$ANDROID_HOME/build-tools/35.0.0" ] && return 1
  return 0
}

kur() {
  [ "$isletim" = "Darwin" ] || hata "Otomatik kurulum yalnızca macOS içindir. Linux'ta JDK 17 ve Android komut satırı araçlarını paket yöneticinizle kurun."
  command -v brew >/dev/null 2>&1 || hata "Homebrew yok. Önce https://brew.sh adresindeki tek satırlık komutla kurun, sonra yeniden deneyin."
  if ! java17_bul; then bilgi "JDK 17 kuruluyor (Homebrew: temurin@17)"; brew install --cask temurin@17; fi
  if ! sdk_bul; then bilgi "Android komut satırı araçları kuruluyor (Homebrew: android-commandlinetools)"; brew install --cask android-commandlinetools; fi
  sdk_bul || hata "Android SDK klasörü bulunamadı; ANDROID_HOME değişkenini SDK klasörüne ayarlayın."
  SM="$(sdkmanager_yolu)" || hata "sdkmanager bulunamadı ($ANDROID_HOME)."
  bilgi "Android SDK lisansları: aşağıdaki lisansları okuyup kabul etmeniz gerekiyor (y)."
  "$SM" --sdk_root="$ANDROID_HOME" --licenses
  bilgi "SDK paketleri indiriliyor: ${SDK_PAKETLERI[*]}"
  "$SM" --sdk_root="$ANDROID_HOME" "${SDK_PAKETLERI[@]}"
  bilgi "Kurulum tamam. Şimdi: ./build-local.sh"
}

kontrol() {
  local sorun=0
  if java17_bul; then bilgi "JDK 17: $JAVA_HOME"; else uyari "JDK 17 yok → ./build-local.sh kur  (ya da: brew install --cask temurin@17)"; sorun=1; fi
  if sdk_bul; then
    bilgi "Android SDK: $ANDROID_HOME"
    if sdk_eksik; then uyari "SDK paketleri eksik (android-35, build-tools 35.0.0) → ./build-local.sh kur"; sorun=1; fi
  else
    uyari "Android SDK yok → ./build-local.sh kur  (ya da: brew install --cask android-commandlinetools)"; sorun=1
  fi
  return $sorun
}

if [ "$KOMUT" = "kur" ]; then kur; exit 0; fi
if ! kontrol; then
  [ "$KOMUT" = "kontrol" ] && exit 1
  hata "Ortam hazır değil. Önce: ./build-local.sh kur"
fi
[ "$KOMUT" = "kontrol" ] && { bilgi "Ortam hazır."; exit 0; }

# Gradle SDK yolunu local.properties'ten okur (dosya .gitignore'da).
if ! grep -qs '^sdk.dir=' local.properties; then echo "sdk.dir=$ANDROID_HOME" >> local.properties; fi

GRADLE=(./gradlew --console=plain)
mkdir -p "$CIKTI"
surum="$(grep -m1 'versionName = ' app/build.gradle.kts | sed -E 's/.*"(.*)".*/\1/')"
kisa="$(git rev-parse --short HEAD 2>/dev/null || echo yerel)"

imza_notu() {
  if [ -n "${KITAPKAYDIR_KEYSTOREPATH:-}" ]; then bilgi "İmza: gerçek anahtar ($KITAPKAYDIR_KEYSTOREPATH)"
  else uyari "İmza: herkese açık TEST anahtarı (telefona kurulur, Google Play'e yüklenemez)."; fi
}

case "$KOMUT" in
  debug)
    "${GRADLE[@]}" :app:assembleDebug
    cp app/build/outputs/apk/debug/app-debug.apk "$CIKTI/KitapKaydir-$surum-$kisa-debug.apk"
    ;;
  release)
    imza_notu
    "${GRADLE[@]}" :app:assembleRelease
    cp app/build/outputs/apk/release/app-release.apk "$CIKTI/KitapKaydir-$surum-$kisa.apk"
    ;;
  aab)
    imza_notu
    "${GRADLE[@]}" :app:bundleRelease
    cp app/build/outputs/bundle/release/app-release.aab "$CIKTI/KitapKaydir-$surum-$kisa.aab"
    ;;
  test)
    "${GRADLE[@]}" :core:habit:test :app:testDebugUnitTest
    bilgi "Ölçüm raporları: app/build/outputs/screenshots/*.md"
    exit 0
    ;;
  *)
    hata "Bilinmeyen komut: $KOMUT (debug | release | aab | test | kur | kontrol)"
    ;;
esac

bilgi "Çıktı: $CIKTI"
ls -1 "$CIKTI"
bilgi "Telefona kurmak için (USB hata ayıklama açık): \"$ANDROID_HOME/platform-tools/adb\" install -r \"$(ls -t "$CIKTI"/*.apk 2>/dev/null | head -1)\""
