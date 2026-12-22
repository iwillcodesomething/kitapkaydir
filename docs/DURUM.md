# KitapKaydır — Durum (tek doğruluk kaynağı)

> Her sürüm sonunda güncellenir. Ajan bir şeyi hatırlamıyorsa önce buraya bakar.

**Son güncelleme:** 2026-12-20 — V1–V4 ve gerçek okur motoru kararlı sürümde (`0.14.0-v4`, derleme 266, PR #22, #23, #25).
Yol haritası V5–V10 yeniden düzenlendi (`docs/yol-haritasi/README.md`).
**Şu anki sürüm:** `0.14.0-v4` (main, kararlı). V4 kalan işleri taslak PR #24'te (tasarım taraması).
V5 (veri güvenliği) taslak PR #26'da, 8/8 ölçüt (`docs/surumler/V5.md`); birleştirme Ekrem'in kararı.
V6 (kişisel kütüphane) taslak PR #27'de, 8/8 ölçüt (`docs/surumler/V6.md`).
V7 (okuma içgörüleri) taslak PR #28'de, 6/6 ölçüt (`docs/surumler/V7.md`).
V8 (çocuk güvenliği ve gizlilik) taslak PR #29'da, 9/9 ölçüt; gerçek okur ölçümü kapı içinde hafif düştü (`docs/surumler/V8.md`, KARARLAR #74).
V9'un hesap gerektirmeyen kısmı (AAB, hız, çökme günlüğü, geri bildirim, mağaza metinleri, kapalı test kılavuzu) taslak PR'da (`docs/surumler/V9.md`).
**Sıradaki:** Ekrem: Play Console hesabı ve kapalı test (`docs/yayin/kapali-test.md`); V10 reklam birimi ve 1.0.0.
**Çıkış hedefi:** V10 = `1.0.0`, Google Play üretim sürümü.

## Sürüm tablosu

| Sürüm | Konu | Dal / PR | Durum |
|---|---|---|---|
| V0 | Faz 1–10 (alışkanlık çekirdeği, katalog, öneri, tahmin motoru, 6'lı tarama) | main | ✅ |
| V1 | Katalog kapsamı ve arama | main | ✅ kararlı |
| V2 | Öneri ve tahmin motoru v3, yaşa duyarlılık | main | ✅ kararlı (ölçüt 5 karşılanamadı, KARARLAR #20) |
| V3 | Alışkanlık döngüsü: hedef, widget, akıllı hatırlatma | main | ✅ kararlı |
| V4 | Tasarım, erişilebilirlik, tablet, targetSdk 36 | main (PR #22, #23); PR #24 taslak | ✅ 6/8 ölçüt |
| V4+ | Gerçek okur verisiyle öneri motoru (EASE, Open Library CC0) | main (PR #25) | ✅ ilk 100'de isabet %89 |
| V5 | Veri güvenliği ve yedekleme | `v5-veri-guvenligi` (PR #26 taslak) | ✅ 8/8 ölçüt |
| V6 | Kişisel kütüphane: raflar, notlar, alıntılar, tarihler, ISBN | `v6-kutuphane` (PR #27 taslak) | ✅ 8/8 ölçüt |
| V7 | Okuma içgörüleri: yıllık hedef, "Yılım", takvim | `v7-icgoruler` (PR #28 taslak) | ✅ 6/6 ölçüt |
| V8 | Çocuk güvenliği ve gizlilik | `v8-cocuk-guvenligi` (PR #29 taslak) | ✅ 9/9 ölçüt (gerçek okur −0,009, kapı içinde) |
| V9 | Performans, kararlılık, AAB, mağaza hazırlığı — **kapalı test başlar** | `v9-yayin-hazirligi` (taslak) | 🔄 hesap gerektirmeyen kısım hazır; kapalı test Ekrem'de |
| V10 | Rahatsız etmeyen gelir ve 1.0.0 çıkış | — | ⬜ |

## Ölçüm geçmişi

| Ölçüt | V0 | V1 | V2 | V3 | V4 | V5 | V6 | V7 | V8 | V9 | V10 |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Katalog eser sayısı | 1748 | 3458 (7674611) | 3458 (değişmedi) | 3458 (değişmedi) | | | | | | | |
| Ekrem'in 39 seçiminden katalogda olan | 23/39 | 39/39 (7674611) | | 39/39 | | | | | | | |
| Türk okur kıyas listesi (200) kapsamı | ölçülmedi | 194/200 (7674611) | | 194/200 | | | | | | | |
| Gelişim eser sayısı | ölçülmedi | 107 (7674611) | | 107 | | | | | | | |
| Yinelenen / Türkçe başlık kaynağı doğrulanmamış / yazarsız | ölçülmedi | 0 / 0 / 0 (7674611) | | 0 / 0 / 0 | | | | | | | |
| Aramanın ilk sonuç isabeti | ölçülmedi | 84/84 (%100) (7674611) | | 84/84 (%100) | | | | | | | |
| Room 3→4 göçü | — | başarılı (7674611) | | başarılı (şema değişmedi, v4) | | | | | | | |
| Kullanıcı denemesi 10 / 25 / 50 ekran (100 kitaplık okur) | 25 / 44 / 70 | 20 / 54 / 82 (7674611) | 40 / 76 / 90 (4e7f14f, tohum 20793) | 40 / 76 / 90 (08f524f) | | | | | | | |
| Persona denemesi 50 ekran: cocuk_11 / genc_16 / yetiskin_35 | — | — | 94 / 90 / 74 | 94 / 90 / 74 | | | | | | | |
| 12 yaş persona ilk 300 kartta yetişkin kart | — | — | 0/300 | 0/300 | | | | | | | |
| Önerilenler hit@20 (gerçekçi / cocuk / genç / yetişkin) | — | — | %100 / %100 / %100 / %90 | %100 / %100 / %100 / %90 | | | | | | | |
| Açıklama doğruluğu | — | — | 800/800 | 800/800 | | | | | | | |
| Kapsam göstergesi en büyük hata | — | — | 12 puan | 12 puan | | | | | | | |
| Soru ekranında dokunuş kaybı | — | — | 0 | 0 | | | | | | | |
| Simülasyon 500 kart: zevkli / gerçekçi | %76 / %79 | %77 / %86 (7674611) | %78 / %84 | %78 / %84 | | | | | | | |
| Gerçek kullanıcı gizlenen okunmuş, ilk 30 kart | 12/16 | 10/19 (7674611) | 10/19 — hedef ≥ 16/19 KARŞILANAMADI | 10/19 (açık iş) | | | | | | | |
| V3: 60 günlük seri senaryoları (birebir) | — | — | — | 4/4 senaryo, 60/60 gün (08f524f) | | | | | | | |
| V3: bildirim simülasyonu günde en çok / okunmuş günde / sessiz saatte | — | — | — | 1 / 0 / 0 (4 senaryo) | | | | | | | |
| V3: yok saymada 7 günde en çok bildirim | — | — | — | 3 | | | | | | | |
| V3: widget önizleme (2 boyut × açık/koyu × TR/EN) | — | — | — | 8/8 | | | | | | | |
| V3: ağ kapalıyken V3 özellikleri / ağ denemesi | — | — | — | 8/8 / 0 | | | | | | | |
| V3: hatırlatma metni TR / EN (yasaklı kelime) | — | — | — | 24 / 24 (0) | | | | | | | |
| Keşfet: sevilenlerin ortalama yeri (0 = en üst) | 0.29 | 0.27 (7674611) | | | | | | | | | |

### 2026-12-21 — öneri algoritması v2 (dal `algoritma-v2`, taslak PR)
- Türk okur tanınırlığı önseli (KARARLAR #77), aynı eser birleştirme (#78), Türk okur ölçütü (#79), denenenler (#80); ayrıntı `docs/algoritma/arastirma.md`.
- Soğuk başlangıç öneri@100 tanınır 0,53 → 0,95; Keşfet 101–300 "adını duymadım" 0,17 → 0,00; Ekrem'in yedeğinde gizlenen okunanları bulma 0,578 → 0,733; Open Library okurları recall@100 0,642 → 0,611 (eşik 0,60).
- İlk açılış favori aramasında "1984" sonuç vermeme hatası düzeltildi (arayüz kitaplığı toplamıyordu).
- Bekleyen: Ekrem'in 30 önerilik kör listesi (aşama 6), birleştirme onayı.

## Açık işler / bilinen sorunlar

- V1: 194/200 kıyas; altı eksik eser (Gulliver'in Gezileri, Görünmez Adam, Bin Muhteşem Güneş, Devlet, Prens, Steve Jobs) sonraki normal katalog zenginleştirmelerinde araştırılacak. Zorunlu 10 eserin tamamı ve Ekrem'in 39 seçimi mevcut.
- V2 ölçüt 5: gerçek kullanıcı 10/19 — ikinci gerçek profil (oğlunun listesi) gelince yeniden değerlendirilecek; Fatih-Harbiye vb. eserlerin popülerlik/tema verisi zayıf. (Hedef ≥ 16/19 KARŞILANAMADI; 3 yaklaşım denendi, gerekçe KARARLAR #20 ve docs/surumler/V2.md.)
- V3: widget cihazda denenmedi (Robolectric önizlemesi köşe yuvarlamasını çizmiyor); Ekrem'in 2–3 günlük denemesi bekleniyor.
- V3: hatırlatma saati yalnızca süreli oturumlardan öğrenilir; hızlı kayıt (0 dk) medyana girmez.
- Bağımsız denetim: yinelenen/İngilizce başlık/eksik zorunlu 0/0/0.
- V2: 12 yaş personada ilk 300 kartta yetişkin kart 0; yetişkin okurda geç ekranlarda kurgu dışı/klasik kuyruk sürüyor (yetiskin_35 50 ekranda 74, eşiğe en yakın).
- Katalogda `minAge` hiçbir eserde yok; `audience` etiketleri gürültülü (Hamlet/Macbeth "cocuk") → V6.
- Kapsam göstergesi ~100 kitaplık sentetik okurlarla ayarlı; uzun geçmişte yüksek gösterebilir (KARARLAR #22).
- Seri/yazar sorusunda dokunuş kaybı V2'de giderildi (4 okurda 0).
- targetSdk 35; Play yeni uygulamalar için 36 istiyor → V4.

## Ekrem'in yapacakları / kararını bekleyenler

- [ ] PR #13 (yol-haritasi → main), PR #15 (V2, v2 → v1) ve V3 PR'ı (v3 → v2) moderatör incelemesi ve birleştirme kararı (ajan birleştirmez).
- [ ] V3: Galaxy S25+'ta widget'ı (küçük + orta) ana ekrana koyup 2–3 gün kullanmak ve notu buraya düşmek.
- [ ] İsteğe bağlı (V2.md): oğlunun gerçek okuma listesinden anonim yedek → `RealUserEvalTest`'e ikinci profil.

- [ ] **Kapak kararı:** Önceden "yalnızca tipografik kapak" (2.B) seçilmişti, uygulamada Open Library kapakları da
      gösteriliyor. Hangisi kalacak? (V4'te uygulanır.)
- [ ] Google Play geliştirici hesabı (kişisel; kimlik doğrulama). V7'de kapalı teste **en az 12 test kullanıcısı
      14 gün kesintisiz** gerekir — listeyi şimdiden topla.
- [ ] AdMob hesabı ve uygulama/birim kimlikleri (V8). Firebase projesi isteğe bağlı (V5).
- [ ] Play Console mağaza kaydı için iletişim e-postası (gizlilik sayfası kişisel bilgi içermez, iletişim GitHub Issues; KARARLAR #76).
