# KitapKaydır — Durum (tek doğruluk kaynağı)

> Her sürüm sonunda güncellenir. Ajan bir şeyi hatırlamıyorsa önce buraya bakar.

**Son güncelleme:** 2026-12-22 — V9.1 sürüm adayı (`0.20.0`, dal `v9-1-surum`).
**Kararlı sürüm (main):** `0.19.0` (PR #31, 21.12.2026): V1–V9'un hesap gerektirmeyen kısmı.
**Sürüm adayı:** `0.20.0` = algoritma v2 (PR #32) + çok adımlı geri al ve arayüz düzeltmeleri (PR #33) tek dalda
(`docs/surumler/V9.1.md`). Birleştirme Ekrem'in kararı.
**Ara yol haritası (V9 → V10 arası):** `docs/yol-haritasi/V9-ara.md` — V9.1 birleştirme (0.20.0), V9.2 zevk geri
bildirimi (0.21.0), V9.3 arayüz ikinci tur (0.22.0), V9.4 akıcılık ve R8 (0.23.0), V9.5 kapalı test paketi (0.24.0).
**V9.1–V9.5 durumu (22.12.2026):** hepsi CI'da yeşil, yığılı taslak PR'lar #34 → #35 → #36 → V9.4 → V9.5; birleştirme Ekrem'in.
**1.1 turu:** `docs/yol-haritasi/V11.md` (V11.1–V11.4, 1.0.1–1.1.0). **V12 (gerçek okura isabet):** `docs/yol-haritasi/V12.md`. **V14 (hibrit motor):** `docs/yol-haritasi/V14.md`.
**Sıradaki (Ekrem'e bağlı):** Play Console hesabı ve kapalı test (`docs/yayin/kapali-test.md`); V10 reklam ve 1.0.0.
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
| V5 | Veri güvenliği ve yedekleme | main (PR #31) | ✅ 8/8 ölçüt |
| V6 | Kişisel kütüphane: raflar, notlar, alıntılar, tarihler, ISBN | main (PR #31) | ✅ 8/8 ölçüt |
| V7 | Okuma içgörüleri: yıllık hedef, "Yılım", takvim | main (PR #31) | ✅ 6/6 ölçüt |
| V8 | Çocuk güvenliği ve gizlilik | main (PR #31) | ✅ 9/9 ölçüt (gerçek okur −0,009, kapı içinde) |
| V9 | Performans, kararlılık, AAB, mağaza hazırlığı — **kapalı test başlar** | main (PR #31, `0.19.0`) | ✅ hesap gerektirmeyen kısım; kapalı test Ekrem'de |
| V9.1 | Algoritma v2 + çok adımlı geri al + arayüz düzeltmeleri (`0.20.0`) | `v9-1-surum` (PR #34 taslak) | ✅ CI yeşil |
| V9.2 | Zevk geri bildirimi, öneri denetimi (`0.21.0`) | `v9-2-surum` (PR #35 taslak) | ✅ 5★ 13/14, kapılar aynı |
| V9.3 | Arayüz ikinci tur, tasarım dili (`0.22.0`) | `v9-3-surum` (taslak PR) | ✅ 4 düzende arayüz sorunu 0 |
| V9.4 | Akıcılık: Keşfet arka planda, StrictMode, R8 duman testi (`0.23.0`) | `v9-4-surum` (taslak PR) | ✅ ana iş parçacığında ağır iş 0, R8 duman yeşil |
| V9.5 | Kapalı test paketi taslakları (`0.24.0`) | `v9-5-surum` (taslak PR) | ✅ validate.py 0 hata |
| V10 | Rahatsız etmeyen gelir ve 1.0.0 çıkış | main (`v1.0.0-366`) | ✅ 1.0.0 main'de; Play adımları Ekrem'de |
| V11.1 | Okuma listesi öğrenme sinyali (`1.0.1`) | `v11-1-surum` (PR #40) | ✅ recall@100 0,537 → 0,543 (CI) |
| V11.2 | Test kapsamı kapısı, iki tohumlu duman testi (`1.0.2`) | `v11-2-surum` (PR #41) | ✅ kapsam 0,712; duman 0 ANR |
| V11.3 | Play doldurma listesi, mağaza metinleri (`1.0.3`) | `v11-3-surum` (PR #42) | ✅ validate 0 hata, 4 yer tutucu |
| V11.4 | Kapak seçeneği, 1.1 adayı (`1.1.0`) | `v11-4-surum` (PR #43) | ✅ çıkış 19/19; varsayılan kapak Ekrem'de |
| V12.1 | Türk okur önseli okura göre (`1.1.1`) | `v12-1-surum` (PR #44) | ✅ recall@100 0,633, isabet@100 0,879 (CI); çıkış 19/19 |
| V13.1 | Doğrulama modeli aracı, denenip bağlanmayanlar (KARARLAR #98) | `v13-1-surum` (PR #45) | ✅ uygulama kodu değişmedi |
| V13.2 | Sayaçlarda tek eser, önizleme güncelliği (`1.1.2`) | `v13-2-surum` (PR #46) | ✅ çıkış 19/19, gerçek okur 0,633 / 0,879, duman 0 |
| V14.1 | İçerik benzerliği: hibrit öneri motoru (`1.2.0`) | `v14-1-surum` (PR #47) | ✅ çıkış 19/19, gerçek okur 0,631 / 0,871, Türk okur 0,96 / 0,95 / 0,79, duman 0 |
| V15.1 | İçerik vektörü kapsamı, benzer kitap kalite testi (`1.2.1`) | `v15-1-surum` (PR #48) | ✅ çıkış 19/19, gerçek okur 0,632 / 0,871, benzer kitap 25/27 |
| V16.1 | İçerik tablosu boyutu ve yükleme (`1.2.2`) | `v16-1-surum` (PR #49) | ✅ çıkış 19/19, APK 9,37 → 8,93 MB |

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
- Kör liste 1 sonucu KARARLAR #83; zevk modeli denemesi #84 (bağlanmadı). V9.1'de 0.20.0 adayına girdi.

### 2026-12-22 — çok adımlı geri al ve arayüz düzeltmeleri (dal `v-arayuz-surum`, PR #33)
- `docs/surumler/arayuz-geri-al.md`; V9.1'de 0.20.0 adayına girdi (KARARLAR #85).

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
