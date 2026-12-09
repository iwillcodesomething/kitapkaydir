# KitapKaydır — Durum (tek doğruluk kaynağı)

> Her sürüm sonunda güncellenir. Ajan bir şeyi hatırlamıyorsa önce buraya bakar.

**Son güncelleme:** 2026-12-06 — V1 ölçütleri 7674611 üzerinde yeşil; PR #14 moderatör incelemesine sunuluyor.
**Şu anki sürüm:** V1 = `0.11.0-v1` (v1, PR #14; main henüz V0 = `0.10.0-faz10`).
**Sıradaki:** V2 — Öneri ve tahmin motoru v3 (`docs/yol-haritasi/V2.md`), moderatör kabulünden sonra.
**Çıkış hedefi:** V10 = `1.0.0`, Google Play üretim sürümü.

## Sürüm tablosu

| Sürüm | Konu | Dal / PR | Durum |
|---|---|---|---|
| V0 | Faz 1–10 (alışkanlık çekirdeği, katalog, öneri, tahmin motoru, 6'lı tarama) | main | ✅ |
| V1 | Katalog kapsamı ve arama | v1 / PR #14 | ✅ CI ölçütleri geçti; moderatör kabulü bekliyor |
| V2 | Öneri ve tahmin motoru v3, yaşa duyarlılık | — | ⬜ |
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
| Katalog eser sayısı | 1748 | 3458 (7674611) | | | | | | | | | |
| Ekrem'in 39 seçiminden katalogda olan | 23/39 | 39/39 (7674611) | | | | | | | | | |
| Türk okur kıyas listesi (200) kapsamı | ölçülmedi | 194/200 (7674611) | | | | | | | | | |
| Gelişim eser sayısı | ölçülmedi | 107 (7674611) | | | | | | | | | |
| Yinelenen / Türkçe başlık kaynağı doğrulanmamış / yazarsız | ölçülmedi | 0 / 0 / 0 (7674611) | | | | | | | | | |
| Aramanın ilk sonuç isabeti | ölçülmedi | 84/84 (%100) (7674611) | | | | | | | | | |
| Room 3→4 göçü | — | başarılı (7674611) | | | | | | | | | |
| Kullanıcı denemesi 10 / 25 / 50 ekran (100 kitaplık okur) | 25 / 44 / 70 | 20 / 54 / 82 (7674611) | | | | | | | | | |
| Simülasyon 500 kart: zevkli / gerçekçi | %76 / %79 | %77 / %86 (7674611) | | | | | | | | | |
| Gerçek kullanıcı gizlenen okunmuş, ilk 30 kart | 12/16 | 10/19 (7674611) | | | | | | | | | |
| Keşfet: sevilenlerin ortalama yeri (0 = en üst) | 0.29 | 0.27 (7674611) | | | | | | | | | |

## Açık işler / bilinen sorunlar

- V1: 194/200 kıyas; altı eksik eser (Gulliver'in Gezileri, Görünmez Adam, Bin Muhteşem Güneş, Devlet, Prens, Steve Jobs) sonraki normal katalog zenginleştirmelerinde araştırılacak. Zorunlu 10 eserin tamamı ve Ekrem'in 39 seçimi mevcut.
- Gerçek kullanıcı ilk 30 kartta 10/19; V0 12/16. Arşivde düşük bilinirlikli eserlerin sıralaması ve ilk 10 ekran (20/100; V0 25) → V2.
- Bağımsız denetim: yinelenen/İngilizce başlık/eksik zorunlu 0/0/0.
- 6'lı taramada ~40. ekrandan sonra eski kronikler/destanlar çıkıyor (Babürname, Heimskringla) → V2.
- Seri/yazar sorusunda testte nadiren bir dokunuş kayboluyor → V2.
- targetSdk 35; Play yeni uygulamalar için 36 istiyor → V4.

## Ekrem'in yapacakları / kararını bekleyenler

- [ ] PR #13 ve PR #14'ün moderatör incelemesi ve birleştirme kararı (ajan birleştirmez).

- [ ] **Kapak kararı:** Önceden "yalnızca tipografik kapak" (2.B) seçilmişti, uygulamada Open Library kapakları da
      gösteriliyor. Hangisi kalacak? (V4'te uygulanır.)
- [ ] Google Play geliştirici hesabı (kişisel; kimlik doğrulama). V7'de kapalı teste **en az 12 test kullanıcısı
      14 gün kesintisiz** gerekir — listeyi şimdiden topla.
- [ ] AdMob hesabı ve uygulama/birim kimlikleri (V8). Firebase projesi isteğe bağlı (V5).
- [ ] Gizlilik politikası için iletişim e-postası (V6).
