# V10 — 1.0.0 çıkış (`1.0.0`)

## Amaç
KitapKaydır 1.0.0, Google Play'de üretim kanalında, kademeli dağıtımla yayına girsin; yayın sonrası ilk 30 gün için
izleme ve düzeltme süreci hazır olsun.

## Neden şimdi
Kapalı test 14 günü tamamladı (V7 başlangıç tarihi DURUM.md'de), mağaza malzemeleri hazır (V9).

## Kapsam

1. **Çıkış kontrolü iş akışı** — `.github/workflows/cikis-kontrolu.yml` (elle tetiklenir ve `v*` etiketinde):
   V1–V9'un tüm kabul ölçütü testlerini tek seferde koşar, `cikis-raporu.md` üretir (her ölçüt: hedef / ölçülen /
   durum). Tek kırmızı → çıkış yok.
2. **Son düzeltmeler**: kapalı testin kalan "orta" bulguları; çökme günlüğü/geri bildirimdeki tekrarlayan sorunlar.
   Yeni özellik **yok** (özellik dondurma).
3. **Sürüm**: `versionName = "1.0.0"`, sürüm kodu monoton. İmzalı AAB (yükleme anahtarı) ve `mapping.txt`
   (R8 eşlemesi — Play Console'a çökme çözümlemesi için yüklenecek) CI sürüm eki olarak. Git etiketi `v1.0.0`.
4. **Sürüm notları** TR/EN (≤ 500 karakter) ve `CHANGELOG.md` (V1–V10 özeti).
5. **Kademeli dağıtım planı** — `docs/yayin/dagitim-plani.md`: %10 → (48 saat, çökmesiz oturum ≥ %99.5 ve
   ANR ≤ %0.47 ise) %50 → (72 saat) %100. Durdurma ölçütleri ve geri alma (dağıtımı durdurma + düzeltme sürümü).
6. **Yayın sonrası süreç** — `docs/yayin/yayin-sonrasi.md`: düzeltme dalı akışı (`hotfix/1.0.x` → hızlı inceleme →
   1.0.x), Play değerlendirmelerine yanıt şablonları (TR/EN), ilk 30 günde izlenecek ölçütler (D1/D7 dönüş, haftalık
   aktif okur, çökme oranı, değerlendirme puanı), 1.1 için aday listesi (reklamsız satın alma, Wear OS, okul/sınıf modu).
7. **README** güncel: ürün tanımı, mimari, derleme, sürüm süreci, yol haritası bağlantısı.

## Kabul ölçütleri

| # | Ölçüt | Hedef |
|---|---|---|
| 1 | Çıkış kontrolü iş akışı | **tüm V1–V9 ölçütleri yeşil** |
| 2 | Kapalı test bulguları: yüksek / orta | 0 açık / 0 açık (ya da gerekçeyle 1.0.1'e ertelenmiş) |
| 3 | İmzalı 1.0.0 AAB + mapping.txt | üretildi |
| 4 | Sürüm notları, CHANGELOG, dağıtım planı, yayın sonrası belgesi | var |
| 5 | DURUM.md "Şu anki sürüm: 1.0.0" ve tüm ölçüm geçmişi tablosu dolu | evet |

## Kapsam dışı
Yeni özellik. 1.0 sonrası her şey `docs/yayin/yayin-sonrasi.md` aday listesine.

## Ekrem'e bağlı
1. Play Console → "Üretime erişim başvurusu" (V9 taslak yanıtlarıyla).
2. Onay sonrası 1.0.0 AAB'yi üretim kanalına %10 kademeli dağıtımla yüklemek; `mapping.txt`'yi yüklemek.
3. Dağıtım planındaki eşiklere göre %50 ve %100'e çıkmak.

## Teslim
Dal `v10`. Etiket `v1.0.0` (main'e birleştikten sonra, Ekrem'in onayıyla). `docs/surumler/V10.md`, DURUM.md, PR.
