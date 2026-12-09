# V2 — İlerleme notu (devir için; her commit'te güncellenir)

**Dal:** v2 (taban v1 / 8384f5a; PR #14 birleşmedi → yığılmış PR, taban dalı `v1`).
**Durum:** DEVAM EDİYOR — ölçüm raporları 9e28f46 ve 6ca107d'de beklendiği gibi. Kırmızılar yalnızca yeni
`RecommendationEvalTest` yaş/soğuma testinde: (1) minAge üst sınırla karşılaştırılıyordu → alt sınır (6ca107d);
(2) test, Önerilenler'in yazar başına 2 kitap sınırını hesaba katmıyordu → test düzeltildi (bu commit, yerelde koşturuldu).
Belgeler yazıldı: docs/surumler/V2.md, DURUM.md, KARARLAR.md #17–#24.

## Yapılanlar
- fbe7809: personalar.md + `app/src/test/.../Personas.kt` (SABİT, bir daha değiştirilmez).
- Motor/arayüz/test commit'i (bu not ile aynı commit):
  - `ReadPredictor`: kitle (`audience`) özelliği + yaş bandı önseli; 7–12'de yetişkin kitlesi/adult/minAge≥13 süzülür;
    altılı taramada seri/yazar sorusu beklenen değeri (GROUP_VALUE 0.6), sayfa içi kategori çeşitliliği (2.0),
    lojistik model artık hızlı taramada da karışıyor; ayrıntılı sıralamada komşuluk (tema/yazar/tür benzerliği, 2.0).
  - `ScanCoverage`: "≈ %X bulundu" göstergesi (azalma eğrisi regresyonu, tohum 1–9 okurlarla uyduruldu, 0 ile sınandı)
    ve durma önerisi (son 3 ekranda ızgara isabeti ≤ 1).
  - `Recommender`: katkı terimleri (`terms`) + açıklama = ilk 2 katkıdan özgül olan; `Ages.suitable` (minAge > yaş üst
    sınırı ya da 7–12'de yetişkin → öneriye girmez); "ilgimi çekmedi" azalan ceza + 7 gün/3 ret tema soğuması.
  - `AppViewModel`: `fixedSeed` (testlerde 20793), tarama sayaçları/kapsam, `toggleRelated` meşgulken de çalışır,
    sevilen kitap araması/işaretleme. Soru dialogu dışarı dokununca kaydetmez (dokunuş kaybı kök nedeni).
  - Onboarding: "7–12" yaş, "En sevdiğin 1–3 kitap" adımı. MainActivity: 7–12'de reklam SDK'sı başlatılmaz.
  - Testler: UserWalkthroughTest 4 okur (ölçüt 1,2,3,7,9,10), ReadSimulationTest V2 eşikleri (4),
    RealUserEvalTest V2 satırı + V1 gerilememe (5), yeni RecommendationEvalTest (6, 8, yaş/soğuma).
  - versionName 0.12.0-v2 (versionCode 6).

## Son ölçümler (yerel JVM benzetimi = CI ile birebir; tohum 20793)
| Ölçüt | Hedef | Yerel |
|---|---|---|
| 1 gerçekçi 50 ekran | ≥ 80 | 90 |
| 2 gerçekçi 10 ekran | ≥ 32 | 40 |
| 3 cocuk_11 / genc_16 / yetiskin_35 50 ekran | ≥ 70 | 94 / 90 / 74 |
| 4 simülasyon gerçekçi / zevkli | ≥ %80 / %78 | %84,2 / %78,4 |
| 5 gerçek kullanıcı | ≥ 16/19 | 10/19 — KARŞILANAMADI (aşağıya bkz.) |
| 6 hit@20 | ≥ %60 | 10/10, 10/10, 10/10, 9/10 |
| 7 cocuk_11 yetişkin kart | ≤ %5 | 0/300 |
| 8 açıklama doğruluğu | %100 | 300/300 |
| 9 kapsam hatası | ≤ ±15 | en büyük 12 |
| 10 dokunuş kaybı | 0 | 0 (CI 9e28f46, 4 okur) |

CI 9e28f46 (onizleme-v2) raporları yerel değerlerle birebir: deneme 40/76/90, 94/90/74; kapsam hatası en çok 12;
hit@20 10/10/10/9; açıklama 800/800; simülasyon %84/%78; gerçek kullanıcı 10/19 (KARŞILANAMADI).

## Denenip işe yaramayanlar (ölçüt 5 — gerçek kullanıcı)
1. Yazar etkisini artırmak (×2…×5): en iyi 11/19; Sefiller/Küçük Prens ilk 30'dan düşüyor, simülasyon geriliyor.
2. Komşuluk (tema/yazar benzerliği) ağırlığı 2–5: en iyi 11/19.
3. Lojistik modele yazar + kitle özelliği, karışım 0.85: en iyi 12/19, zevkli simülasyon %75'e düşüyor (ölçüt 4 kırılır).
Kök neden: ilk 30 sırayı ~55 gösterilmemiş okul klasiği dolduruyor (kullanıcının okul klasiği isabeti yüksek);
Fatih-Harbiye (popülerlik 3, tema yok), Çizgili Pijamalı Çocuk, Tom Amca'nın Kulübesi yapısal olarak 400+ sırada.
Eşiğe dokunulmadı; KARARLAR.md'ye gerekçe yazılacak, PR'da "KARŞILANAMADI".

## Kalan işler
Bu commit'in CI'ı yeşil → onizleme-v2 raporlarıyla tablo denetimi → PR (head v2, base v1) → not "TAMAMLANDI" commit'i (CI yeşil).

## Denenip işe yaramayanlar (genel)
- Kapsam tahmininde model tabanlı kalan-okunmuş toplamı (popülerlik/kategori oranlarıyla): kalanı 2–3 kat fazla tahmin etti.
- Leslie (yakalama–azalma) regresyonu: 25. ekranda hata 50+ puan. Seçilen: derinlik + son 8 ekran bulma hızı regresyonu.

## Sıradaki adım
Push sonrası `gh api "repos/iwillcodesomething/kitapkaydir/actions/runs?branch=v2&per_page=3"` ile CI izle;
başarısızsa "Başarısız testlerin özeti" adımı + onizleme-v2 raporları.
