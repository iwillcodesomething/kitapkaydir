# KitapKaydır — Durum (tek doğruluk kaynağı)

> Her sürüm sonunda güncellenir. Ajan bir şeyi hatırlamıyorsa önce buraya bakar.

**Son güncelleme:** 2026-12-09 — V2 tamamlandı: 10 ölçütten 9'u CI'da yeşil, ölçüt 5 (gerçek kullanıcı) KARŞILANAMADI (KARARLAR #20).
**Şu anki sürüm:** V2 = `0.12.0-v2` (v2, PR #15 → v1; PR #14 `yol-haritasi`'na birleşti, `yol-haritasi` → main PR #13 açık; main henüz V0 = `0.10.0-faz10`).
**Sıradaki:** V3 — Alışkanlık döngüsü: hedef, widget, akıllı hatırlatma (`docs/yol-haritasi/V3.md`), moderatör kabulünden sonra.
**Çıkış hedefi:** V10 = `1.0.0`, Google Play üretim sürümü.

## Sürüm tablosu

| Sürüm | Konu | Dal / PR | Durum |
|---|---|---|---|
| V0 | Faz 1–10 (alışkanlık çekirdeği, katalog, öneri, tahmin motoru, 6'lı tarama) | main | ✅ |
| V1 | Katalog kapsamı ve arama | v1 / PR #14 | ✅ PR #14 `yol-haritasi`'na birleşti (2026-12-09) |
| V2 | Öneri ve tahmin motoru v3, yaşa duyarlılık | v2 / PR #15 (→ v1) | ✅ 9/10 ölçüt; ölçüt 5 KARŞILANAMADI; moderatör kabulü bekliyor |
| V3 | Alışkanlık döngüsü: hedef, widget, akıllı hatırlatma | — | ⬜ |
| V4 | Tasarım, erişilebilirlik, tablet, targetSdk 36 | — | ⬜ |
| V5 | Veri güvenliği, yedekleme, isteğe bağlı senkron | — | ⬜ |
| V6 | Çocuk güvenliği, içerik uygunluğu, gizlilik | — | ⬜ |
| V7 | Performans, kararlılık, AAB — **kapalı test başlar** | — | ⬜ |
| V8 | Reklam ve ölçüm (gizlilik dostu) | — | ⬜ |
| V9 | Mağaza hazırlığı, kapalı test geri bildirimleri | — | ⬜ |
| V10 | 1.0.0 çıkış | — | ⬜ |

## Ölçüm geçmişi

| Ölçüt | V0 | V1 | V2 | V3 | V4 | V5 | V6 | V7 | V8 | V9 | V10 |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Katalog eser sayısı | 1748 | 3458 (7674611) | 3458 (değişmedi) | | | | | | | | |
| Ekrem'in 39 seçiminden katalogda olan | 23/39 | 39/39 (7674611) | | | | | | | | | |
| Türk okur kıyas listesi (200) kapsamı | ölçülmedi | 194/200 (7674611) | | | | | | | | | |
| Gelişim eser sayısı | ölçülmedi | 107 (7674611) | | | | | | | | | |
| Yinelenen / Türkçe başlık kaynağı doğrulanmamış / yazarsız | ölçülmedi | 0 / 0 / 0 (7674611) | | | | | | | | | |
| Aramanın ilk sonuç isabeti | ölçülmedi | 84/84 (%100) (7674611) | | | | | | | | | |
| Room 3→4 göçü | — | başarılı (7674611) | | | | | | | | | |
| Kullanıcı denemesi 10 / 25 / 50 ekran (100 kitaplık okur) | 25 / 44 / 70 | 20 / 54 / 82 (7674611) | 40 / 76 / 90 (4e7f14f, tohum 20793) |
| Persona denemesi 50 ekran: cocuk_11 / genc_16 / yetiskin_35 | — | — | 94 / 90 / 74 |
| 12 yaş persona ilk 300 kartta yetişkin kart | — | — | 0/300 |
| Önerilenler hit@20 (gerçekçi / cocuk / genç / yetişkin) | — | — | %100 / %100 / %100 / %90 |
| Açıklama doğruluğu | — | — | 800/800 |
| Kapsam göstergesi en büyük hata | — | — | 12 puan |
| Soru ekranında dokunuş kaybı | — | — | 0 | | | | | | | | |
| Simülasyon 500 kart: zevkli / gerçekçi | %76 / %79 | %77 / %86 (7674611) | %78 / %84 | | | | | | | | |
| Gerçek kullanıcı gizlenen okunmuş, ilk 30 kart | 12/16 | 10/19 (7674611) | 10/19 — hedef ≥ 16/19 KARŞILANAMADI | | | | | | | | |
| Keşfet: sevilenlerin ortalama yeri (0 = en üst) | 0.29 | 0.27 (7674611) | | | | | | | | | |

## Açık işler / bilinen sorunlar

- V1: 194/200 kıyas; altı eksik eser (Gulliver'in Gezileri, Görünmez Adam, Bin Muhteşem Güneş, Devlet, Prens, Steve Jobs) sonraki normal katalog zenginleştirmelerinde araştırılacak. Zorunlu 10 eserin tamamı ve Ekrem'in 39 seçimi mevcut.
- Gerçek kullanıcı ilk 30 kartta 10/19 (V2 hedefi ≥ 16/19 KARŞILANAMADI; 3 yaklaşım denendi, gerekçe KARARLAR #20 ve docs/surumler/V2.md). İkinci gerçek profil gelirse yeniden ele alınır. İlk 10 ekran sorunu V2'de çözüldü (20 → 40).
- Bağımsız denetim: yinelenen/İngilizce başlık/eksik zorunlu 0/0/0.
- V2: 12 yaş personada ilk 300 kartta yetişkin kart 0; yetişkin okurda geç ekranlarda kurgu dışı/klasik kuyruk sürüyor (yetiskin_35 50 ekranda 74, eşiğe en yakın).
- Katalogda `minAge` hiçbir eserde yok; `audience` etiketleri gürültülü (Hamlet/Macbeth "cocuk") → V6.
- Kapsam göstergesi ~100 kitaplık sentetik okurlarla ayarlı; uzun geçmişte yüksek gösterebilir (KARARLAR #22).
- Seri/yazar sorusunda dokunuş kaybı V2'de giderildi (4 okurda 0).
- targetSdk 35; Play yeni uygulamalar için 36 istiyor → V4.

## Ekrem'in yapacakları / kararını bekleyenler

- [ ] PR #13 (yol-haritasi → main) ve PR #15 (V2, v2 → v1) moderatör incelemesi ve birleştirme kararı (ajan birleştirmez).
- [ ] İsteğe bağlı (V2.md): oğlunun gerçek okuma listesinden anonim yedek → `RealUserEvalTest`'e ikinci profil.

- [ ] **Kapak kararı:** Önceden "yalnızca tipografik kapak" (2.B) seçilmişti, uygulamada Open Library kapakları da
      gösteriliyor. Hangisi kalacak? (V4'te uygulanır.)
- [ ] Google Play geliştirici hesabı (kişisel; kimlik doğrulama). V7'de kapalı teste **en az 12 test kullanıcısı
      14 gün kesintisiz** gerekir — listeyi şimdiden topla.
- [ ] AdMob hesabı ve uygulama/birim kimlikleri (V8). Firebase projesi isteğe bağlı (V5).
- [ ] Gizlilik politikası için iletişim e-postası (V6).
