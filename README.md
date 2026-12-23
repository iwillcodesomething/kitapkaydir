# KitapKaydır

Okuma alışkanlığı kazandıran, Türkçe odaklı Android uygulaması. Kitap kartlarını kaydırarak geçmiş okumalarını kaydedersin, sana uygun kitapları keşfedersin ve affedici bir haftalık seri ile her gün birkaç sayfa okumaya dönersin.

Ürün kararlarının tamamı **Geliştirme Yönergesi v2** dokümanındadır.

## Durum

Güncel durum, ölçümler ve açık işler: [`docs/DURUM.md`](docs/DURUM.md). Yol haritası: [`docs/yol-haritasi/`](docs/yol-haritasi/)
(V1–V10, ara sürümler V9.1–V9.5). Kararlar: [`docs/KARARLAR.md`](docs/KARARLAR.md). Değişiklikler: [`CHANGELOG.md`](CHANGELOG.md).
Tasarım dili: [`docs/TASARIM.md`](docs/TASARIM.md). Yayın: [`docs/yayin/`](docs/yayin/) (kapalı test, dağıtım planı, yayın sonrası).

Sürüm süreci: her sürüm `v…-surum` dalında; CI bütün testleri, imzalı yayın APK'sını, R8 duman testini ve çıkış kontrolünü
(`tools/cikis/rapor.py` → `cikis-raporu.md`) koşturur. main'e birleştirme ve sürüm etiketi Ekrem'in onayıyla.

## Mimari

- `core/habit` — Saf Kotlin alışkanlık motoru: haftalık seri, dinlenme günü (her 7 okuma gününde 1, en fazla 2), geri dönüş durumları, 66. günde mezuniyet. Tamamı birim testli.
- `app` — Jetpack Compose arayüzü, Room veritabanı, cihaz üzerinde çalışan öneri ve "okumuş olabileceklerin" sıralaması (`domain/Recommender.kt`).

## Derleme

GitHub Actions her gönderimde testleri çalıştırır; APK'lar GitHub Releases'tadır: kararlı sürüm `releases/latest/download/KitapKaydir.apk`, dal önizlemeleri `onizleme-<dal>` sürümlerinde.

### Yerelde tek komutla derleme (Mac, ücretsiz)

GitHub Actions dakikası harcamadan MacBook'ta (Apple Silicon) APK/AAB üretmek için `build-local.sh`:

1. Bir kez, eksik araçları kurun (Homebrew gerekir: https://brew.sh). JDK 17 ve Android komut satırı araçları
   kurulur; Android SDK lisanslarını ekranda okuyup `y` ile kendiniz onaylarsınız:
   ```sh
   ./build-local.sh kur
   ```
2. Derleyin (çıktılar `cikti/` klasörüne kopyalanır, depoya girmez):
   ```sh
   ./build-local.sh            # hata ayıklama APK'sı
   ./build-local.sh release    # yayın APK'sı (R8 doğrulaması)
   ./build-local.sh aab        # Google Play paketi
   ./build-local.sh test       # testler ve ölçüm raporları
   ./build-local.sh kontrol    # yalnızca ortamı denetle
   ```
3. Telefona kurmak için USB hata ayıklamayı açıp betiğin sonunda yazdığı `adb install -r …` komutunu çalıştırın.

Gerçek imza için `KITAPKAYDIR_KEYSTOREPATH`, `KITAPKAYDIR_KEYSTOREPASSWORD`, `KITAPKAYDIR_KEYALIAS`,
`KITAPKAYDIR_KEYPASSWORD` ortam değişkenlerini terminalde tanımlayın; tanımlı değilse herkese açık test anahtarı
kullanılır (telefona kurulur, Play'e yüklenemez). Anahtar dosyası ve şifreler depoya konmaz.

Elle Gradle ile (Android SDK ve JDK 17 gerekir):

```sh
./gradlew :core:habit:test :app:testDebugUnitTest :app:assembleDebug
```

