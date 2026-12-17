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

Yerelde (Android SDK ve JDK 17 gerekir):

```sh
./gradlew :core:habit:test :app:testDebugUnitTest :app:assembleDebug
```

### Gerçek kullanıcı ölçümü (gizli)

Profil-2 yedeği açık depoda tutulmaz. CI'ın bu ölçümü yapabilmesi için bir kez:

1. Mac'te Terminal: `gzip -9c kitapkaydir-yedek.json | base64 | pbcopy` (yedek panoya kopyalanır).
2. GitHub'da depo → Settings → Secrets and variables → Actions → New repository secret. Ad: `KITAPKAYDIR_PROFIL2`, değer: yapıştır.

Değişken yoksa profil-2 ölçütleri "dosya yok" diye kırmızı kalır (KARARLAR #54). Yerelde dosyayı
`app/src/test/resources/gercek/profil-2.json` olarak koymak yeter; bu klasör depoya girmez.

