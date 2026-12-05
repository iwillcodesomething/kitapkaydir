# KitapKaydır — Durum (tek doğruluk kaynağı)

> Her sürüm sonunda güncellenir. Ajan bir şeyi hatırlamıyorsa önce buraya bakar.

**Son güncelleme:** 2026-12-05 — V1 moderatör düzeltmeleri, tek katalog üretimi ve nihai CI bekleniyor.
**Şu anki sürüm:** V0 = `0.10.0-faz10` (main, 82ac715). Faz 1–10 tamamlandı.
**Sıradaki:** V1 — Katalog kapsamı ve arama (`docs/yol-haritasi/V1.md`).
**Çıkış hedefi:** V10 = `1.0.0`, Google Play üretim sürümü.

## Sürüm tablosu

| Sürüm | Konu | Dal / PR | Durum |
|---|---|---|---|
| V0 | Faz 1–10 (alışkanlık çekirdeği, katalog, öneri, tahmin motoru, 6'lı tarama) | main | ✅ |
| V1 | Katalog kapsamı ve arama | v1 / PR #14 | ⏳ kabul bekliyor |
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
| Katalog eser sayısı | 1748 | 2080 (ara) | | | | | | | | | |
| Ekrem'in 39 seçiminden katalogda olan | 23/39 | 39/39 (ara) | | | | | | | | | |
| Türk okur kıyas listesi (200) kapsamı | ölçülmedi | 191/200 (ara) | | | | | | | | | |
| Gelişim eser sayısı | ölçülmedi | 26 (ara, CI 47564345320) | | | | | | | | | |
| Yinelenen / Türkçe başlık kaynağı doğrulanmamış / yazarsız | ölçülmedi | 0 / 2080 / 0 (ara, CI 47564345320) | | | | | | | | | |
| Aramanın ilk sonuç isabeti | ölçülmedi | 84/84 (%100, ara, CI 47564345320) | | | | | | | | | |
| Room 3→4 göçü | — | başarılı (CI 47564345320) | | | | | | | | | |
| Kullanıcı denemesi 10 / 25 / 50 ekran (100 kitaplık okur) | 25 / 44 / 70 | 18 / 28 / 70 (ara, CI 47564345320) | | | | | | | | | |
| Simülasyon 500 kart: zevkli / gerçekçi | %76 / %79 | %76 / %79 (ara, CI 47564345320) | | | | | | | | | |
| Gerçek kullanıcı gizlenen okunmuş, ilk 30 kart | 12/16 | 11/19 (ara, CI 47564345320; önce 12/19) | | | | | | | | | |
| Keşfet: sevilenlerin ortalama yeri (0 = en üst) | 0.29 | 0.39 (ara, CI 47564345320) | | | | | | | | | |

## Açık işler / bilinen sorunlar

- V1 temiz katalog üretimi 47562940733 bekleniyor. Eski katalog 2080, gelişim 26, 2080 başlık kaynağı doğrulanmamış. CI 47564345320 diğer ölçütleri geçti; V1 kabulü yeni katalog ve son CI bekliyor.

- Modern çocuk/genç kitapları katalogda eksik (Dahl'ın bazıları, Boyne, Kinney, Pilkey, Gaiman, Ishiguro…) → V1.
- "1984" gibi aramalar Türkçe başlıkla ("Bin Dokuz Yüz Seksen Dört") eşleşmiyor → V1.
- Kişisel gelişim kategorisi çok küçük → V1.
- 6'lı taramada ~40. ekrandan sonra eski kronikler/destanlar çıkıyor (Babürname, Heimskringla) → V2.
- Seri/yazar sorusunda testte nadiren bir dokunuş kayboluyor → V2.
- targetSdk 35; Play yeni uygulamalar için 36 istiyor → V4.

## Ekrem'in yapacakları / kararını bekleyenler

- [ ] **Kapak kararı:** Önceden "yalnızca tipografik kapak" (2.B) seçilmişti, uygulamada Open Library kapakları da
      gösteriliyor. Hangisi kalacak? (V4'te uygulanır.)
- [ ] Google Play geliştirici hesabı (kişisel; kimlik doğrulama). V7'de kapalı teste **en az 12 test kullanıcısı
      14 gün kesintisiz** gerekir — listeyi şimdiden topla.
- [ ] AdMob hesabı ve uygulama/birim kimlikleri (V8). Firebase projesi isteğe bağlı (V5).
- [ ] Gizlilik politikası için iletişim e-postası (V6).
