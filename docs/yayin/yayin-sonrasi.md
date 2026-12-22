# Yayın sonrası süreç (ilk 30 gün)

## İzlenecek ölçütler (haftalık, Play Console)
| Ölçüt | Hedef | Kaynak |
|---|---|---|
| Çökmesiz oturum | ≥ %99,5 | Android vitals |
| ANR oranı | ≤ %0,47 | Android vitals |
| Ortalama değerlendirme | ≥ 4,3 | Değerlendirmeler |
| 1. gün / 7. gün dönüş | izlenir, hedef yok (ilk ay referans) | Play Console → Kullanıcı edinme |
| Geri bildirim e-postaları | her biri 3 iş günü içinde yanıt | Ayarlar → Geri bildirim gönder |

## Düzeltme akışı
`hotfix/1.0.x` dalı (main'den) → düzeltme + test → çıkış kontrolü yeşil → taslak PR → Ekrem birleştirir → sürüm.
Yeni özellik düzeltme sürümüne girmez.

## Değerlendirme yanıt şablonları
**Hata bildirimi (TR):** "Yazdığınız için teşekkürler. Sorunu inceliyoruz; uygulamada Ayarlar → Geri bildirim gönder ile
ayrıntı gönderirseniz daha hızlı çözeriz."
**Bug report (EN):** "Thanks for letting us know. We're looking into it; sending details via Settings → Send feedback
helps us fix it faster."
**Öneri isteği (TR):** "Öneriniz için teşekkürler, listemize ekledik."
**Feature request (EN):** "Thanks for the idea, we've added it to our list."

## 1.1 aday listesi
- Reklamsız sürüm (uygulama içi satın alma) — KARARLAR'da öneri.
- Öneri denetimi sonuçlarıyla motor ayarı (V9.2 verisi biriktikçe).
- Wear OS bileşeni (Galaxy Watch'ta günlük hedef).
- Okul / sınıf modu (öğretmen ve öğrenci okuma grupları).
- Kapak kararı sonucu (tipografik / Open Library).
