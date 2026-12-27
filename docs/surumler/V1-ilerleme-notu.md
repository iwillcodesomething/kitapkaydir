# V1 — Ara not (2026-12-03, çalışma Ekrem'in isteğiyle durduruldu)

## Yapılanlar
- PR #13 birleşmemiş → `v1` dalı `origin/yol-haritasi` tabanından açıldı. PR tabanı `yol-haritasi` olacak.
- CLAUDE.md, DURUM.md, KARARLAR.md, yol-haritasi/README.md, V1.md okundu.
- Kod incelemesi tamamlandı (henüz **kod değişikliği yok**):
  - `tools/catalog/build_catalog.py`: zaten yalnızca trwiki maddesi olan eserleri, sınıf başına ≥3 site bağlantısıyla
    çekiyor. 4120 benzersiz eserden 1748'i giriyor. Başlıca elenme nedenleri: kategori yok 956, yazar yok 613,
    tanıtım/kapak yok 353, İngilizce ad 345. Kategori başına üst sınır `limit // 4`.
  - Open Library önbelleği `subjects` alanı yoksa yeniden sorguluyor → popülerlik alanları eklenince aynı
    mantıkla tüm önbellek yenilenir (~150 dk bütçe; büyük olasılıkla iki çalışma gerekir).
  - Uygulama: Room v3 (`MIGRATION_1_2`, `MIGRATION_2_3`), `CatalogInstaller.parse`, arama `AddBookScreen`
    içinde `foldForSearch().contains` (takma ad/bulanık eşleşme yok); `LibraryScreen` katlamasız arıyor.
  - `RealUserEvalTest` 39 seçimi `contains` ile eşleştiriyor; bir başlıkta yazım hatası var (kapsam listesinde
    doğru başlık kullanılmalı, düzeltme raporda belirtilmeli).
  - Gerileme eşikleri: `ReadSimulationTest` (500 kart ≥ 0.65 assert, V0 ölçümü %76/%79),
    `UserWalkthroughTest` (50 ekran ≥ 55 assert, V0 ölçümü 70).

## Ortam kısıtı
- Bu konteynerden Wikidata ve Open Library'ye erişim yok (curl 000). Veri yalnızca "Katalog üret" iş akışında
  toplanabilir; `catalog.yml` yalnızca `faz-*` dallarında push ile tetikleniyor → `v1` için `workflow_dispatch`
  ile (REST: `actions/workflows/catalog.yml/dispatches`, `ref=v1`) çalıştırılmalı. `android.yml` da `v1` push'unda
  tetiklenmiyor → tetikleyiciye `v*` eklenmeli.

## Planlanan sonraki adımlar (sırayla)
1. `tools/catalog/benchmarks/turk_okur_200.csv` (+ isteğe bağlı `ozgun_baslik` sütunu) ve `kapsam_39.csv` (eski adı ekrem_39; 27.12.2026'dan beri yanıtsız eser listesi).
2. `test_benchmark.py`: mevcut katalog üzerinde eksikleri ölç (yerelde koşar).
3. Veri hattı: trwiki sorgusunda eşik düşürme + çocuk/genç ödülleri + Türk yazarlar + kıyas listesi yazarlarının
   eserleri (yazar QID çözümü → tek SPARQL); OL `ratings_count/readinglog_count/want_to_read_count` →
   `popularity`; `audience/minAge/adult/aliases`; Türkçe başlık önceliği (tr etiketi → OL → curation/kıyas);
   `gelisim` ≥ 80; 3000–5000 kesimi; kalite kapıları testli. Raporda genel sorgu ve editoryal tohum kaynakları
   ayrı sayılacak (dürüst ölçüm).
4. Uygulama: Room v4 + `MIGRATION_3_4` + göç testi; `CatalogInstaller` yeni alanlar; `domain/Search.kt`
   (katlama, takma ad, soyad, Damerau-Levenshtein ≤ 2, sıralama) + `SearchTest.kt` (60+ sorgu);
   `CatalogCoverageTest.kt`, `CatalogQualityTest.kt`; `versionName = "0.11.0-v1"`.
5. CI tetikleyicileri, "Katalog üret" çalıştırma, raporlar, `docs/surumler/V1.md`, DURUM.md, KARARLAR.md, PR.
