# "Çalışan sürüm" ölçütü

Bir KitapKaydır sürümüne "gerçek ve çalışan sürüm" denmesi için **hepsi** sağlanmalı (KARARLAR #57).
Ön sürüm (pre-release) ve `onizleme-*` önizlemeleri sayılmaz.

| # | Ölçüt | Nasıl doğrulanır |
|---|---|---|
| 1 | Tüm birim, ekran görüntüsü ve erişilebilirlik testleri yeşil; hiçbiri atlanmadan, eşik gevşetilmeden | CI, `main`'e push |
| 2 | Yayın APK'sı (R8, `assembleRelease`) derlenir ve geçerli v2 imzası taşır | CI "Yayın APK'sı imza doğrulaması" adımı (`apksigner verify`) |
| 3 | GitHub Release ön sürüm değil ve "Latest"; sabit bağlantı geçerli APK indirir | `https://github.com/iwillcodesomething/kitapkaydir/releases/latest/download/KitapKaydir.apk` |
| 4 | Eski sürümün üstüne kurulur (artan `versionCode`, aynı imza anahtarı) | CI `versionCode = 1000 + çalışma no`; anahtar değişmedikçe |
| 5 | Uygulama gerçek cihazda açılır; Bugün, Keşfet, Kütüphanem, Kitap ekle çalışır | Robolectric yürüyüş testi (`UserWalkthroughTest`) + Ekrem'in cihaz denemesi (S25+ / Tab S10+) |

İmza: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` gizli değişkenleri tanımlıysa yayın
anahtarıyla, değilse depodaki herkese açık test anahtarıyla imzalanır. Test anahtarlı sürüm telefona ve tablete
kurulur, Google Play'e yüklenemez (Play V7–V9'da gerekir). Sürüm notu hangisi olduğunu yazar.

Sürüm adayı: `v…-surum` dalları push'ta yayın APK'sını da derler ve imzayı doğrular;
`onizleme-<dal>` önizlemesine `KitapKaydir-surum-adayi.apk` olarak eklenir. Kararlı sürüm yalnız `main`'e
birleştirmeyle çıkar; birleştirme Ekrem'in kararıdır.
