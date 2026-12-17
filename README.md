# KitapKaydır

Okuma alışkanlığı kazandıran, Türkçe odaklı Android uygulaması. Kitap kartlarını kaydırarak geçmiş okumalarını kaydedersin, sana uygun kitapları keşfedersin ve affedici bir haftalık seri ile her gün birkaç sayfa okumaya dönersin.

Ürün kararlarının tamamı **Geliştirme Yönergesi v2** dokümanındadır.

## Durum

| Faz | Kapsam | Durum |
| --- | --- | --- |
| 1 — Alışkanlık çekirdeği | Haftalık seri motoru, Bugün ekranı, okuma oturumu, hızlı kayıt, dört yönlü kaydırma, Önerilenler, Kütüphanem, kitap detayı | Bu dalda |
| 2 — Gerçek katalog | `tools/catalog/` veri hattı (Wikidata + Open Library), gömülü katalog, kapaklar, ISBN | Sırada |
| 3 — Tam deneyim | İlk açılış akışı, istatistikler, bildirimler, ayarlar, içe/dışa aktarma, İngilizce | Planlı |
| 4 — Bulut ve gelir | Firebase, okuma grupları, anonim eş-okuma, AdMob | Planlı |
| 5 — Kalite ve yayın | Tablet düzenleri, erişilebilirlik, imzalı AAB, Play kapalı testi | Planlı |

> **Örnek katalog:** Faz 1, test amaçlı ve açıkça etiketlenmiş 61 eserlik küçük bir katalogla çalışır (`SampleCatalog.kt`). Yalnızca eser adı, yazar, ilk yayın yılı ve seri bilgisi içerir; sayfa sayısı ve tanıtım metni bilinçli olarak boştur. Kapaklar uygulamaya ait özgün tipografik tasarımlardır.

## Mimari

- `core/habit` — Saf Kotlin alışkanlık motoru: haftalık seri, dinlenme günü (her 7 okuma gününde 1, en fazla 2), geri dönüş durumları, 66. günde mezuniyet. Tamamı birim testli.
- `app` — Jetpack Compose arayüzü, Room veritabanı, cihaz üzerinde çalışan öneri ve "okumuş olabileceklerin" sıralaması (`domain/Recommender.kt`).

## Derleme

GitHub Actions her gönderimde birim testlerini çalıştırır ve hata ayıklama APK'sını üretir. APK, iş akışı çalışmasının **Artifacts** bölümünden indirilir (`kitapkaydir-debug-apk`).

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

### Gerçek kullanıcı ölçümü (gizli)

Profil-2 yedeği açık depoda tutulmaz. CI'ın bu ölçümü yapabilmesi için bir kez:

1. Mac'te Terminal: `gzip -9c kitapkaydir-yedek.json | base64 | pbcopy` (yedek panoya kopyalanır).
2. GitHub'da depo → Settings → Secrets and variables → Actions → New repository secret. Ad: `KITAPKAYDIR_PROFIL2`, değer: yapıştır.

Değişken yoksa profil-2 ölçütleri "dosya yok" diye kırmızı kalır (KARARLAR #54). Yerelde dosyayı
`app/src/test/resources/gercek/profil-2.json` olarak koymak yeter; bu klasör depoya girmez.

