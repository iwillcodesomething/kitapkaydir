# V7 — Performans, kararlılık, AAB ve kapalı test başlangıcı (`0.17.0-v7`)

## Amaç
Yayın derlemesi küçük, hızlı ve çökmesiz olsun; Play'e yüklenebilir imzalı AAB üretilsin ve **14 günlük kapalı test
saati bu sürümle başlasın**.

## Neden şimdi
Yeni kişisel geliştirici hesapları üretime başvurmadan önce en az 12 test kullanıcısıyla 14 gün kesintisiz kapalı
test yapmak zorunda. Bu saat çıkışın kritik yolu; V8–V9 bu süre içinde geliştirilir.

## Kapsam

1. **Yayın derlemesi**: `isMinifyEnabled = true`, `isShrinkResources = true`, R8 tam mod. Room, Glance,
   kotlinx-serialization/JSON, Firebase, AdMob için keep kuralları. **Yayın derlemesi üzerinde duman testi**:
   Robolectric `testReleaseUnitTest` (ya da `minifiedDebug` varyantı) — katalog kurulumu, kaydırma, oturum, içe
   aktarma çalışıyor mu (R8 sonrası yansıma hatalarını yakalar).
2. **AAB**: CI'da `bundleRelease` (imza secret'ları varsa imzalı) → ön sürüme ve main sürümüne `.aab` eki.
   Sürüm kodu monoton (CI derleme numarası). Boyut bütçesi testi.
3. **Açılış hızı**: katalog kurulumu ve ilk sıralama ana iş parçacığında değil; ilk çerçeveye kadar iş envanteri
   (ana iş parçacığında disk/ağ = 0, StrictMode debug'da açık ve testte ihlal 0). Baseline Profile üretimi için
   `baselineprofile` modülü (cihaz gerektirdiğinden CI'da üretilemiyorsa elle üretilip commit'lenecek şekilde hazırla,
   DURUM.md'ye not).
4. **Ölçek testi**: 5000 eserlik katalog + 3000 kaydırma + 500 oturumlu sentetik kullanıcı: Keşfet sıralaması,
   ReadPredictor güncellemesi, istatistik ekranı hesapları JVM'de ölçülür.
5. **Kararlılık**: Crashlytics yalnızca Firebase varsa ve kullanıcı açarsa (varsayılan kapalı; V6 envanterine
   işlenir). Yakalanmamış istisna için yerel çökme günlüğü (son 5 çökme, Ayarlar → "Sorun bildir" ile e-postaya
   eklenebilir — `mailto:`, API yok). ANR riski: ana iş parçacığında uzun iş taraması.
6. **Uygulama içi geri bildirim**: Ayarlar → "Geri bildirim gönder": cihaz modeli, Android sürümü, uygulama sürümü
   ve isteğe bağlı çökme günlüğüyle `mailto:` taslağı. Kapalı test boyunca tek geri bildirim kanalı.
7. **Kapalı test kılavuzu**: `docs/yayin/kapali-test.md` — Ekrem için adım adım: Play Console'da uygulama oluşturma,
   uygulama imzalama (Play App Signing; yükleme anahtarı = mevcut keystore), kapalı test kanalı, test kullanıcısı
   e-posta listesi, katılım bağlantısı, test kullanıcılarına gönderilecek kısa Türkçe mesaj, 14 günü bozmamak
   için kurallar (12'nin altına düşmemek; her gün sayım).

## Kabul ölçütleri

| # | Ölçüt | Hedef |
|---|---|---|
| 1 | R8 açık yayın derlemesi + duman testi | yeşil |
| 2 | AAB boyutu | **≤ 15 MB** (katalog dahil) |
| 3 | Sıralama (Keşfet destesi, 5000 eser, 3000 kaydırma) JVM medyan | **< 150 ms** |
| 4 | ReadPredictor ekran güncellemesi | < 50 ms |
| 5 | StrictMode ihlali (debug testleri) | 0 |
| 6 | Ana iş parçacığında katalog kurulumu | 0 |
| 7 | CI'da imzalı AAB üretimi (secret varsa) / imzasız (yoksa) | ikisi de hatasız |
| 8 | V1–V6 ölçütleri | gerilemez |

## Kapsam dışı
Reklam (V8), mağaza görselleri (V9).

## Ekrem'e bağlı — **kritik yol**
1. Play Console kişisel geliştirici hesabı (kimlik doğrulaması tamam olmalı).
2. Uygulamayı oluştur, V7 AAB'sini **kapalı test** kanalına yükle.
3. En az 12 (öneri: 15–16, düşenlere karşı pay) test kullanıcısının Gmail adresi; katılım bağlantısını gönder.
4. 14 gün boyunca katılımı koru. Tarihleri DURUM.md'ye yaz (ajan V9–V10'u buna göre planlar).

## Teslim
Dal `v7`. `versionName = "0.17.0-v7"`. `docs/surumler/V7.md`, `docs/yayin/kapali-test.md`, DURUM.md, PR.
