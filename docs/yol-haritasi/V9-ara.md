# V9 → V10 ara sürümleri (V9.1–V9.5)

0.19.0 (V9) ile 1.0.0 (V10) arasında, hesap gerektirmeyen işler. Her biri ayrı dal (`v9-<n>-surum`, CI imzalı sürüm
adayı APK'sı üretir) ve taslak PR; her biri bir öncekinin üstüne kurulur. main'e birleştirme ve kalıcı sürüm Ekrem'in
kararı. Test eşikleri gevşetilmez (KARARLAR #61). Çalışma anında ağ/API bağımlılığı eklenmez.

| Sürüm | `versionName` | Konu | Kabul ölçütleri |
|---|---|---|---|
| V9.1 | `0.20.0` | PR #32 (algoritma v2) + PR #33 (çok adımlı geri al, arayüz) tek sürüm adayında | `TurkOkurTest`, `GercekOkurTest` (recall@100 ≥ 0,60, isabet@100 ≥ 0,85), `GeriAlTest`, `ArayuzTaramaTest`, persona testleri yeşil; imzalı aday APK 0.19.0'ın üstüne kurulur |
| V9.2 | `0.21.0` | Zevk geri bildirimi: "Bana göre değil" + neden (yazar / tür / konu), cihazda öğrenen ceza katmanı; "İlgimi çeker" istek listesine; uygulama içi "Öneri denetimi" kör liste (T/O/İ/A, sonuçlar cihazda ve yedekte). Destede "okumadım" denen kartlar önerilerde olduğu gibi kalır (Ekrem, 22.12.2026) | Ekrem'in puanlı yedeğinde 5★ gizli bulma ≥ 13/14; yazar nedeni seçilince o yazar ilk 20'de 0; gerçek okur ve Türk okur kapıları gerilemez |
| V9.3 | `0.22.0` | Arayüz ikinci tur: `docs/TASARIM.md` (renk, tipografi, boşluk, bileşenler), bütün ekranlar ona geçer; boş durumlar; kitap ayrıntısı ekranı | 4 düzende (telefon, 360×640, 1,3 yazı, tablet) kesik metin / taşma / bölünmüş kelime 0; erişilebilirlik ihlali 0; 360×640'ta "ne zaman / nerede" kaydırma istemez. Kapak tasarımı kararı Ekrem'in |
| V9.4 | `0.23.0` | Akıcılık: Keşfet destesi arka plan iş parçacığında, hata ayıklama derlemesinde StrictMode, R8 sonrası duman testi, Baseline Profile | Ana iş parçacığında katalog kurulumu / deste hesabı 0; R8 duman testi yeşil; deste < 150 ms |
| V9.5 | `0.24.0` | Kapalı test paketi taslakları: mağaza görselleri, Data safety ve içerik derecelendirmesi taslakları, test kullanıcısı mesajı, uygulama içi geri bildirim (mailto, adres yer tutucu) | `tools/store/validate.py` 0 hata |

V9.5'ten sonra V10 (1.0.0) Ekrem'in Play Console / AdMob hesabını bekler.
