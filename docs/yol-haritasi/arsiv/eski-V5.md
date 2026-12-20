# V5 — Veri güvenliği, yedekleme ve isteğe bağlı senkron (`0.15.0-v5`)

## Amaç
Kullanıcının yüzlerce kaydırmayla kurduğu okuma geçmişi **hiçbir koşulda kaybolmasın**: güncelleme, telefon
değişimi, uygulama silme, bozuk dosya, yarıda kesilen içe aktarma.

## Neden şimdi
Kapalı testten (V7) önce veri kaybı riskleri kapanmalı; testçinin 300 kaydırması kaybolursa geri dönmez.
Ayrıca hesap açılabilen her uygulama için Play "hesap silme" zorunluluğu var.

## Kapsam

1. **Şema göçleri**: Room `exportSchema = true`, `app/schemas/` depoda. v1→güncel her yol için `MigrationTestHelper`
   testi (v1→v4, v2→v4, v3→v4 …). Yıkıcı göç (`fallbackToDestructiveMigration`) **yasak** — varsa kaldır.
2. **Yerel otomatik yedek**: Android Auto Backup kurallarını gözden geçir (`backup_rules.xml`,
   `data_extraction_rules.xml`): veritabanı ve tercihler dahil, önbellek/katalog hariç. Cihaz-cihaz aktarım testi
   (Robolectric `BackupManager` mümkün değilse kural dosyası birim testi).
3. **İçe/dışa aktarma** (`DataPorter`): sürümlü JSON şeması (`formatVersion`), eski sürüm dosyalarını okuyabilme,
   birleştirme modu (mevcutla birleştir / yerine koy), yarıda kesilirse işlem geri alınır (tek transaction).
   Ekrem'in gerçek yedeği (`app/src/test/resources/` altındaki adsız kopya) ile gidiş-dönüş testi.
   CSV dışa aktarma (Excel/Sheets ile açılabilir: başlık, yazar, durum, tarih, puan).
4. **Bozulma dayanıklılığı**: veritabanı açılamazsa uygulama çökmez; kullanıcıya "son yedekten geri yükle" seçeneği
   sunulur; açılışta katalog kurulumu yarıda kaldıysa yeniden dener (idempotent).
5. **Firebase senkron (yalnızca `google-services.json` varsa ve kullanıcı açarsa)**: anonim/Google oturumu,
   kayıt başına `updatedAt` ile son-yazan-kazanır çakışma çözümü, çevrim dışı kuyruk. Yapılandırma yoksa ayar hiç
   görünmez. **Hesap silme**: uygulama içinden tek ekran + web'den silme sayfası (`hosting/hesap-sil.html`,
   talimat + iletişim) — Play politikası.
6. **Uçak modu testi**: tüm akışlar ağ kapalı (OkHttp/URLConnection engelli) iken uçtan uca.

## Kabul ölçütleri

| # | Ölçüt | Hedef |
|---|---|---|
| 1 | Göç testleri — her eski şemadan güncele | hepsi yeşil, kayıt sayısı ve içerik birebir |
| 2 | Yıkıcı göç kullanımı | 0 |
| 3 | İçe/dışa aktarma gidiş-dönüş (Ekrem yedeği + 5000 kayıtlı sentetik) | birebir eşit |
| 4 | Yarıda kesilen içe aktarma sonrası veritabanı | işlem öncesiyle aynı |
| 5 | Bozuk veritabanı dosyasıyla açılış | çökme yok, kurtarma ekranı |
| 6 | Ağ kapalı uçtan uca akış testi | yeşil |
| 7 | Firebase yapılandırması yokken senkron/hesap arayüzü | görünmez (test) |
| 8 | V1–V4 ölçütleri | gerilemez |

## Kapsam dışı
Gruplar özelliğinde yenilik (yalnızca veri güvenliği), çok cihazlı canlı senkron arayüzü cilası.

## Ekrem'e bağlı
Firebase'i açmak isterse: Firebase projesi + `google-services.json` dosyasını GitHub secret olarak eklemek
(depoya değil). İstemezse uygulama tamamen yerel kalır — bu da geçerli bir 1.0 seçeneğidir.

## Teslim
Dal `v5`. `versionName = "0.15.0-v5"`. `docs/surumler/V5.md`, DURUM.md, PR.
