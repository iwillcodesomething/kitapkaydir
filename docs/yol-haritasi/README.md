# Yol haritası: V1 → V10 (1.0.0 Play Store çıkışı)

> **Güncelleme 20 Aralık 2026.** V1–V4 kararlı sürümde (`0.14.0-v4`, derleme 266). Ekrem'in isteğiyle ("bu uygulama
> daha nasıl geliştirilebilir… v10'a kadar yol haritası") V5–V10 yeniden düzenlendi: mağaza yolu korunur, araya
> okurun her gün kullanacağı iki ürün sürümü (V6 kişisel kütüphane, V7 okuma içgörüleri) girer. Eski V6–V10
> kapsamları silinmedi; birleştirilip V8–V10'a taşındı (aşağıdaki tablo).

Her sürüm tek bir dal + PR'dır, tek bir ana temaya odaklanır ve **sayısal kabul ölçütleri** CI'da yeşil olmadan bitmiş
sayılmaz. Ayrıntılı talimatlar `V1.md` … `V10.md` dosyalarındadır.

## Değişmeyen kurallar

- Çalışma zamanında yeni ağ/API bağımlılığı yok; her yeni özellik internetsiz çalışır (veri derleme zamanında üretilir).
- Gerçek kullanıcı verisi (profil-2 gibi) herkese açık depoya girmez.
- Eşik gevşetmek, test atlamak, simülasyonu motor lehine değiştirmek yasak; gerçek okur ölçütü esastır (KARARLAR #61).
- main'e birleştirme ve kararlı sürüm Ekrem'in onayıyla.

## Sürümler

| Sürüm | Tema | Durum | En önemli kabul ölçütü |
|---|---|---|---|
| V1 | Katalog kapsamı ve arama | ✅ kararlı | 3458 eser; Türk okur listesinin 194/200'ü |
| V2 | Öneri ve tahmin motoru v3 | ✅ kararlı | Persona denemesi 50 ekranda ≥ 70/100 |
| V3 | Alışkanlık döngüsü | ✅ kararlı | 60 günlük senaryolar; günde en çok 1 bildirim |
| V4 | Tasarım, erişilebilirlik, tablet, targetSdk 36 | ✅ kararlı (6/8; PR #24 taslak) | targetSdk 36; erişilebilirlik ihlali 0 |
| V4+ | Gerçek okur verisiyle öneri motoru | ✅ kararlı (PR #25) | Gerçek okurda ilk 100'de isabet %89 |
| **V5** | Veri güvenliği ve yedekleme | ⬜ | Hiçbir koşulda okuma kaydı kaybolmaz |
| **V6** | Kişisel kütüphane: raflar, notlar, alıntılar, okuma tarihleri, ISBN ile ekleme | ⬜ yeni | Her kayıt yedekte gidiş-dönüş birebir |
| **V7** | Okuma içgörüleri: yıllık hedef, "Yılım" özeti, takvim ısı haritası, paylaşım kartı | ⬜ yeni | Tüm istatistikler elle hesaplanan beklenenle birebir |
| **V8** | Çocuk güvenliği ve gizlilik (eski V6) | ⬜ | 13 yaş altı profilde yetişkin içerik / dış bağlantı = 0 |
| **V9** | Performans, kararlılık, AAB, mağaza hazırlığı (eski V7 + V9) | ⬜ | R8'li yayın derlemesi duman testi; AAB ≤ 15 MB; mağaza doğrulayıcısı 0 hata |
| **V10** | Rahatsız etmeyen gelir ve 1.0.0 (eski V8 + V10) | ⬜ | Yasak yüzeyde reklam 0; çıkış kontrolü tüm ölçütleri yeşil |

## Bağımlılıklar ve Ekrem'e bağlı işler

- V5–V8 tamamen depoda yapılabilir; dış hesap gerektirmez.
- V9: kapalı test için Play Console hesabı ve en az 12 test kullanıcısı (14 gün). Kod ve kılavuz hazır gelir.
- V10: AdMob kimlikleri (yoksa reklam katmanı kapalı kalır), üretime başvuru.
- Kapak kararı (tipografik / Open Library) hâlâ açık; V6'da kitap ayrıntı ekranı bu karara göre son hâlini alır.

## Sıra

```
V5 ── V6 ── V7 ── V8 ── V9 ──┬── V10
                              └── kapalı test (≥14 gün, 12 kişi) ──┘
```

Her sürüm bir öncekinin dalı üstüne kurulur (yığılmış dallar); Ekrem birleştirdikçe taban main'e kayar.

## Her sürüm talimatının yapısı

Amaç · Neden şimdi · Kapsam · Kabul ölçütleri (sayısal, CI'da) · Kapsam dışı · Ekrem'e bağlı · Teslim.
