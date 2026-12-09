# V2 — İlerleme notu (devir için; her commit'te güncellenir)

**Dal:** v2 → PR #15 (taban `v1`; PR #14 `yol-haritasi`'na birleşti, main V1'i içermiyor).
**Durum:** TAMAMLANDI — 9/10 ölçüt CI'da yeşil; ölçüt 5 (gerçek kullanıcı) KARŞILANAMADI (KARARLAR #20).

## Yapılanlar
- fbe7809: personalar.md + `Personas.kt` (sabit tohum; sonra değiştirilmedi).
- 9e28f46: ReadPredictor v3, ScanCoverage, Recommender v3, AppViewModel tohum/kapsam/dokunuş düzeltmesi, onboarding
  (7–12, sevilen kitaplar), testler, versionName 0.12.0-v2.
- 6ca107d: minAge yaş bandının alt sınırıyla; KARARLAR #17–#24.
- 4e7f14f: RecommendationEvalTest düzeltmesi; docs/surumler/V2.md, DURUM.md. **Ölçüm commit'i** —
  [CI 48243727869](https://github.com/iwillcodesomething/kitapkaydir/actions/runs/48243727869) success.
- PR #15 açıldı (taslak değil). Bu commit: not kapanışı + DURUM/V2.md PR bilgisi.

## Son ölçümler (4e7f14f, onizleme-v2)
| # | Hedef | Ölçülen | Durum |
|---|---|---|---|
| 1 | ≥ 80 | 90 | ✅ |
| 2 | ≥ 32 | 40 | ✅ |
| 3 | ≥ 70 ×3 | 94 / 90 / 74 | ✅ |
| 4 | ≥ %80 / %78 | %84 / %78 | ✅ |
| 5 | ≥ 16/19 | 10/19 | ❌ KARŞILANAMADI |
| 6 | ≥ %60 | %100 / %100 / %100 / %90 | ✅ |
| 7 | ≤ %5 | 0/300 | ✅ |
| 8 | %100 | 800/800 | ✅ |
| 9 | ≤ ±15 | en çok 12 | ✅ |
| 10 | 0 | 0 | ✅ |

## Denenip işe yaramayanlar
- Ölçüt 5: yazar etkisi ×2–×5 (11/19), komşuluk ağırlığı 2–5 (11/19), yazar/kitle özellikli lojistik + 0.85 karışım
  (12/19, zevkli %75 → ölçüt 4 bozulur).
- Kapsam: model tabanlı kalan-okunmuş toplamı (kalanı 2–3 kat fazla tahmin), Leslie azalma regresyonu (25. ekranda 50+ puan hata).
- V2.md'deki "alt %30 kuyruk cezası" ve "özellik grubu soğutma" ayrıca eklenmedi (yerelde ölçütleri iyileştirmedi;
  kuyruk sorunu kitle özelliği ve yaş süzgeciyle çözüldü).

## Sıradaki adım
V3 (`docs/yol-haritasi/V3.md`), moderatör kabulünden sonra. Laboratuvar: yerel JVM benzetimi (scratchpad; gerçek domain
dosyalarına sembolik bağ) CI ile birebir sonuç veriyor — motor ayarında önce orada denenmeli.
