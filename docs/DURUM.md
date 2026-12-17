# KitapKaydır — Durum (tek doğruluk kaynağı)

> Her sürüm sonunda güncellenir. Ajan bir şeyi hatırlamıyorsa önce buraya bakar.

**Son güncelleme:** 2026-12-15 — Çok tohumlu ölçümle (40 tohum, tabana göre eşli, pay 0) Türk okur kaynağı 3 yeni turda da bağlanamadı; her varyant yetiskin_35 ve kuyruk_okuru ortalamasını düşürdü, profil-2'nin iki hedefi birlikte tutmadı (#51). Türk okur popülerliği verisi (Türkçe Vikipedi görüntülenmesi, 1.782 eser) eklendi, 3 turda taramaya bağlanmadı: 22. okunan 168–212'ye iniyor ama yetiskin_35 resmi tohumda 76'nın altına düşüyor (#50). profil-2 yedeği eklendi ve ölçüldü (KARARLAR #46); eski 807 kartlık yedek yok, 30. okunan ölçülemez, 25. okunan için 3 motor turu hedefe yaklaşmadı (#47); ölçüt 1–2 Ekrem'in kararıyla 28 okunana oranla uyarlandı (#48): 22. okunan 220 (≤ 180), 26. okunan 289 (≤ 250), kuru seri 50 ✅. Motor v4.1 dalı `v3-5-benzerlik` (→ v3-5, `v3-5-devam` üstüne): derleme zamanı benzer kitap grafiği (KARARLAR #43), ayrıntılı tahminde grafik (#45); 6'lı taramaya bağlanmadı (#44). Ekrem'in isteğiyle V4–V9 yerine V3.5'e dönüldü; yerel `v4` dalı itilmedi. Son doğrulanmış Android CI: 9ed80fd, başarısız.
**Şu anki sürüm:** V3.5 = `0.13.5-v3.5` (v3-5, PR → v3; V3 = `0.13.0-v3` PR #16 → v2; V2 = `0.12.0-v2` PR #15 → v1; `yol-haritasi` → main PR #13 açık; main henüz V0 = `0.10.0-faz10`).
**Sıradaki:** V3.5'in karşılanmamış hedefleri, profil-2 dosyası gelince ölçüt 1, 2, 3, 5 ve 11 ölçümü; ardından V4 — Tasarım, erişilebilirlik, tablet, targetSdk 36 (`docs/yol-haritasi/V4.md`), moderatör kabulünden sonra.
**Çıkış hedefi:** V10 = `1.0.0`, Google Play üretim sürümü.

## Sürüm tablosu

| Sürüm | Konu | Dal / PR | Durum |
|---|---|---|---|
| V0 | Faz 1–10 (alışkanlık çekirdeği, katalog, öneri, tahmin motoru, 6'lı tarama) | main | ✅ |
| V1 | Katalog kapsamı ve arama | v1 / PR #14 | ✅ PR #14 `yol-haritasi`'na birleşti (2026-12-09) |
| V2 | Öneri ve tahmin motoru v3, yaşa duyarlılık | v2 / PR #15 (→ v1) | ✅ 9/10 ölçüt; ölçüt 5 KARŞILANAMADI; moderatör kabulü bekliyor |
| V3 | Alışkanlık döngüsü: hedef, widget, akıllı hatırlatma | v3 / PR #16 (→ v2) | ✅ 7/7 ölçüt; moderatör kabulü bekliyor |
| V3.5 | Motor v4: kuyruk keşfi, kanon katmanı, tanınır başlık | v3-5 / PR #17 (→ v3) | ⚠️ ölçüt 2 (uyarlanmış), 4, 8 (persona), 9, 11 ✅; 1 (uyarlanmış: 22. okunan 220, 26. okunan 289), 3, 5, aşırı uyum KARŞILANAMADI (#48); 6, 7, 10, simülasyon KARŞILANAMADI |
| V4 | Tasarım, erişilebilirlik, tablet, targetSdk 36 | — | ⬜ |
| V5 | Veri güvenliği, yedekleme, isteğe bağlı senkron | — | ⬜ |
| V6 | Çocuk güvenliği, içerik uygunluğu, gizlilik | — | ⬜ |
| V7 | Performans, kararlılık, AAB — **kapalı test başlar** | — | ⬜ |
| V8 | Reklam ve ölçüm (gizlilik dostu) | — | ⬜ |
| V9 | Mağaza hazırlığı, kapalı test geri bildirimleri | — | ⬜ |
| V10 | 1.0.0 çıkış | — | ⬜ |

## Ölçüm geçmişi

| Ölçüt | V0 | V1 | V2 | V3 | V3.5 | V4 | V5 | V6 | V7 | V8 | V9 | V10 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Katalog eser sayısı | 1748 | 3458 (7674611) | 3458 (değişmedi) | 3458 (değişmedi) | 3458 (kanon: 36 başlık, 22 kitle düzeltmesi) | | | | | | | |
| Ekrem'in 39 seçiminden katalogda olan | 23/39 | 39/39 (7674611) | | 39/39 |  | | | | | | | |
| Türk okur kıyas listesi (200) kapsamı | ölçülmedi | 194/200 (7674611) | | 194/200 |  | | | | | | | |
| Gelişim eser sayısı | ölçülmedi | 107 (7674611) | | 107 |  | | | | | | | |
| Yinelenen / Türkçe başlık kaynağı doğrulanmamış / yazarsız | ölçülmedi | 0 / 0 / 0 (7674611) | | 0 / 0 / 0 |  | | | | | | | |
| Aramanın ilk sonuç isabeti | ölçülmedi | 84/84 (%100) (7674611) | | 84/84 (%100) | 88/88 (%100) | | | | | | | |
| Room 3→4 göçü | — | başarılı (7674611) | | başarılı (şema değişmedi, v4) |  | | | | | | | |
| Kullanıcı denemesi 10 / 25 / 50 ekran (100 kitaplık okur) | 25 / 44 / 70 | 20 / 54 / 82 (7674611) | 40 / 76 / 90 (4e7f14f, tohum 20793) | 40 / 76 / 90 (08f524f) | 70 / 84 / 90 (9ed80fd) | | | | | | | |
| Persona denemesi 50 ekran: cocuk_11 / genc_16 / yetiskin_35 | — | — | 94 / 90 / 74 | 94 / 90 / 74 | 84 / 77 / 86 (9ed80fd; taban 92 / 69 / 76) | | | | | | | |
| 12 yaş persona ilk 300 kartta yetişkin kart | — | — | 0/300 | 0/300 | 0/300 | | | | | | | |
| Önerilenler hit@20 (gerçekçi / cocuk / genç / yetişkin) | — | — | %100 / %100 / %100 / %90 | %100 / %100 / %100 / %90 | %100 / %100 / %100 / %90 | | | | | | | |
| Açıklama doğruluğu | — | — | 800/800 | 800/800 | 800/800 | | | | | | | |
| Kapsam göstergesi en büyük hata | — | — | 12 puan | 12 puan | 11 puan (eğri yeniden kestirildi) | | | | | | | |
| Soru ekranında dokunuş kaybı | — | — | 0 | 0 | 0 | | | | | | | |
| Simülasyon 500 kart: zevkli / gerçekçi | %76 / %79 | %77 / %86 (7674611) | %78 / %84 | %78 / %84 | %73 / %76 — katalog kaynaklı okur kayması (KARARLAR #36); bddc331: %75 / %77; v3-5-devam yerel: %77 / %78 (bağımsız 30 okur %80,5 / %84,7, #41); v3-5-benzerlik yerel: %78,5 / %82,6 (bağımsız %81,0 / %83,8, #45) | | | | | | | |
| Gerçek kullanıcı gizlenen okunmuş, ilk 30 kart | 12/16 | 10/19 (7674611) | 10/19 — hedef ≥ 16/19 KARŞILANAMADI | 10/19 (açık iş) | 12/19 — hedef ≥ 13/19 KARŞILANAMADI | | | | | | | |
| V3: 60 günlük seri senaryoları (birebir) | — | — | — | 4/4 senaryo, 60/60 gün (08f524f) |  | | | | | | | |
| V3: bildirim simülasyonu günde en çok / okunmuş günde / sessiz saatte | — | — | — | 1 / 0 / 0 (4 senaryo) |  | | | | | | | |
| V3: yok saymada 7 günde en çok bildirim | — | — | — | 3 |  | | | | | | | |
| V3: widget önizleme (2 boyut × açık/koyu × TR/EN) | — | — | — | 8/8 |  | | | | | | | |
| V3: ağ kapalıyken V3 özellikleri / ağ denemesi | — | — | — | 8/8 / 0 |  | | | | | | | |
| V3: hatırlatma metni TR / EN (yasaklı kelime) | — | — | — | 24 / 24 (0) |  | | | | | | | |
| Keşfet: sevilenlerin ortalama yeri (0 = en üst) | 0.29 | 0.27 (7674611) | | |  | | | | | | | |
| V3.5: genel kurallar yazar / liste / seri (3.+ cilt görünme) | — | — | — | — | %96 / %90 / %0 (taban %62 / %20 / %100) | | | | | | | |
| V3.5: kanon_okuru / kuyruk_okuru / tursever 50 ekran (kuru seri) | — | — | — | — | 75 (12) / 38 (7) / 63 (6) (9ed80fd) | | | | | | | |
| V3.5: profil-2 25. / 30. okunan kartı | — | — | — | — | uyarlanmış 22. / 26. okunan: 220 / 289 (hedef 180 / 250; #48, yerel laboratuvar); Türk okur kaynağıyla en iyi 168 / 287 ya da 186 / 259, bağlanmadı (#50) | | | | | | | |

## Açık işler / bilinen sorunlar

- V3.5: profil-2 eklendi (2026-12-14, 613 kart / 28 okunan; belgedeki 807/33 oturumundan farklı, KARARLAR #46).
  Motor 25. okunanı 249. kartta buluyor (hedef ≤ 180, dosyadaki oturum 254); 30. okunan bu dosyada yok; kuru seri
  324 (hedef ≤ 60); tek yazar 10 (≤ 8); liste kaynağı kazanmıyor; aşırı uyum farkı 21,4 (≤ 15). İki profil-2 testi
  ölçülen değerlerle kırmızı. Eski 807 kartlık yedek yok; 30. okunan bu veriyle ölçülemez. 25. okunan için 3 motor turu
  (seri sırası + yazar soğuması, kitle ağırlığı, popülerlik önseli) hedefe yaklaşmadı, motor değişmedi (KARARLAR #47).
- V3.5: Türk okur popülerliği kaynağı hazır (`domain/TurkPop`, #49/#50) ama taramaya bağlı değil; persona yürüyüşleri tek tohumla
  ölçüldüğü için (12 tohumda yetiskin_35 39–86) çok tohumlu ölçüm de denendi (#51): 40 tohumda hiçbir varyant tabanın
  persona ortalamalarını korumadı. Personaların Türk okur davranışı yok; yeni persona eklemek moderatör kararı (#33).
- V3.5: simülasyon iddiası (V2 ölçüt 4) kanon katmanından sonra kanonik 10 okurda %76 / %73; bağımsız 30 okurda
  gerileme yok (KARARLAR #36) — moderatör kararı bekliyor. CI bu yüzden de kırmızı.
- V3.5: kuyruk_okuru ≥ 70 ve kuru seri ≤ 5 henüz sağlanmadı; tursever 63 ve kuru seri 6; kanon kuru seri 12 (9ed80fd resmi ölçümü). Yeni motorun yerel sonuçları: kanon 76/5, tursever 70/4; kuyruk 37/10, CI doğrulaması henüz yok. Önceki düşük test sınırları iptal; asıl hedefler CI'da zorunlu.
- V3.5: katalog iş akışına kanon katmanı, kaynak doğrulaması ve bağımsız denetim bağlandı; sonraki katalog üretiminde V3 tabanı yeniden ölçülüp ayrı commit'e yazılmadan motor ayarı yapılmaz.
- V3.5 devam: çok eserli yazar sonsal bonusu ayrıntılı sıralamada simülasyonu iyileştirdi (#41) ama kanonik hedef
  (%84 / %78) hâlâ tutmuyor; hızlı taramada kuyruk_okuru 37/100 (statik kahin 21–42, #35) — durma sorununun kalan kısmı.
- Motor v4.1 (#43–#45): benzer kitap grafiği liste-gizleme sınavında tema komşuluğundan iyi (%13,4 / %8,7; kuyruk %7,0 / %5,6)
  ve ayrıntılı tahmine bağlandı; 6'lı taramada üç turda persona yürüyüşlerini geriletti, bağlanmadı. Sentetik personalar konu
  etiketi kullanmadığı için taramadaki asıl sınav profil-2.
- V3.5: 6'lı ekranın son yuvası kısıtsız; bir ekranda aynı yazardan 2 kart olabilir (KARARLAR #34).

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

- [ ] PR #13 (yol-haritasi → main), PR #15 (V2, v2 → v1), PR #16 (V3, v3 → v2) ve V3.5 PR'ı (v3-5 → v3) moderatör incelemesi ve birleştirme kararı (ajan birleştirmez).
- [x] V3.5: `kitapkaydir-yedek.json` → `app/src/test/resources/gercek/profil-2.json` (2026-12-14; eski 807 kartlık yedek yok).
- [x] V3.5: profil-2 hedefleri bu 28 okunanlık dosyaya oranla uyarlandı (2026-12-15, KARARLAR #48).
- [ ] V3.5: KARARLAR #35 (karşılanamayan ölçütler) ve #36 (simülasyon okurları) için onay/karar.
- [ ] V3: Galaxy S25+'ta widget'ı (küçük + orta) ana ekrana koyup 2–3 gün kullanmak ve notu buraya düşmek.
- [ ] İsteğe bağlı (V2.md): oğlunun gerçek okuma listesinden anonim yedek → `RealUserEvalTest`'e ikinci profil.

- [ ] **Kapak kararı:** Önceden "yalnızca tipografik kapak" (2.B) seçilmişti, uygulamada Open Library kapakları da
      gösteriliyor. Hangisi kalacak? (V4'te uygulanır.)
- [ ] Google Play geliştirici hesabı (kişisel; kimlik doğrulama). V7'de kapalı teste **en az 12 test kullanıcısı
      14 gün kesintisiz** gerekir — listeyi şimdiden topla.
- [ ] AdMob hesabı ve uygulama/birim kimlikleri (V8). Firebase projesi isteğe bağlı (V5).
- [ ] Gizlilik politikası için iletişim e-postası (V6).

