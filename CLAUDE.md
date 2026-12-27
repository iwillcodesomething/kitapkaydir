# KitapKaydır — Ajan Çalışma Talimatı (her oturumda ilk okunacak dosya)

Bu dosya Claude Code tarafından her oturumda otomatik yüklenir. Sohbet ne kadar uzarsa uzasın, **projenin hafızası
sohbet değil bu depodaki dosyalardır.** Bir şeyi hatırlamıyorsan tahmin etme; aşağıdaki dosyalara bak.

## 1. Önce bunları oku (sırayla, her görevin başında)

1. `docs/DURUM.md` — Şu an hangi sürümdeyiz, ne bitti, açık işler, son ölçümler. **Tek doğruluk kaynağı.**
2. `docs/KARARLAR.md` — Verilmiş ürün/teknik kararlar. Burada yazan bir kararı tersine çevirme; gerekirse yeni karar satırı aç.
3. `docs/yol-haritasi/README.md` — V1→V10 yol haritası, sürümler arası bağımlılıklar.
4. `docs/yol-haritasi/V<n>.md` — Üzerinde çalıştığın sürümün tam talimatı ve kabul ölçütleri.

Görev bitince **DURUM.md'yi güncellemeden iş bitmiş sayılmaz** (bkz. §6).

## 2. Ürün ilkeleri (değişmez)

- **Amaç:** Türkçe okurlara (çocuk, genç, yetişkin) okuma alışkanlığı kazandırmak. Kitap kaydırarak geçmişini kaydetme,
  zevkine uygun kitap keşfi, affedici haftalık seri.
- **İnternetsiz tam çalışır.** Katalog cihaza gömülüdür. Open Library, Firebase, AdMob yalnızca isteğe bağlı
  zenginleştirmedir; hiçbiri kapalıyken ya da yapılandırılmamışken uygulamanın bir özelliği kırılamaz. Proje sahibi
  dış API bağımlılığına karşıdır: yeni bir çalışma-zamanı API bağımlılığı **ekleme**. Veri, derleme zamanında
  (`tools/catalog`, GitHub Actions) toplanır.
- **Çocuk güvenliği önce gelir.** Yaş bilgisi 13 altıysa: kişiselleştirilmiş reklam yok, satın alma bağlantısı yok,
  yetişkin içerik işaretli kitap yok, yabancılarla grup yok.
- **Dürüst ölçüm.** Her sürümün kabul ölçütü sayısaldır ve CI testiyle doğrulanır. Eşiği tutturmak için testi
  gevşetmek, simülasyonu motorun lehine değiştirmek veya ölçütü düşürmek **yasaktır**; zorunlu kalırsa
  KARARLAR.md'ye gerekçeyle yaz ve PR açıklamasında açıkça belirt.
- **Arayüz dili Türkçe öncelikli**, İngilizce tam karşılıklı (`ui/L.kt` → `L.t("tr", "en")`). Kurumsal değil, sıcak ve kısa.
- Uydurma veri yok: katalogda sahte sayfa sayısı, sahte açıklama, sahte puan olmaz. Bilinmiyorsa boş kalır.

## 3. Mimari haritası

| Yer | İçerik |
|---|---|
| `core/habit` | Saf Kotlin alışkanlık motoru (haftalık seri, dinlenme günü, geri dönüş, 66. gün). Birim testli. |
| `app/.../data` | Room (v3, `MIGRATION_2_3`), `CatalogInstaller` (asset: `catalog.json(.gz)` — AAPT `.gz` uzantısını siler, iki adı da dene), `LibraryRepository`, `OnlineCatalog`/`OpenLibraryClient` (isteğe bağlı), `DataPorter` (içe/dışa aktarma), `Prefs`. |
| `app/.../domain` | `Recommender` (Keşfet/Önerilenler), `ReadPredictor` ("okumuş olabileceklerin", çevrim içi öğrenen), `Taste` (zevk profili), `DiscoveryPlan`, `SchoolClassics`, `Themes` (`app/src/main/resources/themes.json`, 44 tema). |
| `app/.../ui` | Compose M3. `AppViewModel` (tek ViewModel), `screens/*`, `components/*` (`ArchiveGrid` = 6'lı hızlı tarama + seri/yazar sorusu). |
| `app/.../cloud`, `ads` | Firebase (gruplar, anonim eş-okuma) ve AdMob/UMP — yalnızca yapılandırılmışsa çalışır. |
| `tools/catalog` | Python veri hattı: Wikidata SPARQL + Open Library zenginleştirme → `catalog.json.gz`. `curation.csv` editoryal katman. Testleri `tools/catalog/tests`. |
| `.github/workflows/android.yml` | Testler, ekran görüntüleri, raporlar, APK, main'de otomatik sürüm, dallarda `onizleme-<dal>` ön sürümü. |
| `.github/workflows/catalog.yml` | "Katalog üret" işi (elle tetiklenir; Open Library bütçesi 150 dk). |

Ölçüm testleri (raporlarını `onizleme-<dal>` sürümüne yükler):
`ReadSimulationTest` (simulasyon-raporu.md), `UserWalkthroughTest` (kullanici-denemesi.md + ekran 20–22),
`RealUserEvalTest` (gercek-kullanici-raporu.md — gerçek kullanıcı yanıtları depo dışında, `KITAPKAYDIR_GERCEK_KULLANICI`; yoksa atlanır), `PersonaReportTest`, `LiveOnlineTest`
(yalnızca `LIVE_NETWORK=1`), `ScreenshotTest` (01–13 ekran görüntüleri).

## 4. Ortam notları (zaman kaybettiren tuzaklar)

- Bu ortamda **Android SDK yok**. Derleme ve testler yalnızca GitHub Actions'ta koşar: dala it → çalışmayı REST ile izle.
  - Çalışma: `gh api "repos/iwillcodesomething/kitapkaydir/actions/runs?branch=<dal>&per_page=3"` → `status`/`conclusion`.
  - **GraphQL kapalı.** `gh pr create`, `gh release download` çalışmaz. PR: `gh api repos/iwillcodesomething/kitapkaydir/pulls -f title=… -f head=<dal> -f base=main -F body=@dosya`.
    Rapor/görsel indirme: `gh api repos/…/releases/tags/onizleme-<dal> -q '.assets[]|"\(.id) \(.name)"'` sonra
    `gh api -H "Accept: application/octet-stream" repos/…/releases/assets/<id> > dosya`.
  - Actions günlükleri/secrets bu vekilden okunamaz; başarısız testleri CI'daki "Başarısız testlerin özeti" adımı
    ve ön sürüme yüklenen raporlar üzerinden incele. Gerekirse testin içine tanı mesajı yaz.
- Python veri hattı testleri yerelde koşar: `cd tools/catalog && python3 -m pytest -q tests` (ağ yok; ağ isteyen kod CI'da).
- Kotlin 2.1: inline lambda içinde `break`/`continue` yok — `if` ile yaz.
- Robolectric + Room: testte `allowMainThreadQueries().build()` ile **varsayılan executor** kullan (inline executor
  "different coroutine context" hatası verir).
- Robolectric Maven indirme hatası CI'da bir kez yeniden denenir; tekrar ederse kodla ilgisi yoktur.
- Ağ kısıtlı: pip/npm kurulumu olmayabilir; olanla çalış.

## 5. Git ve teslim kuralları

- Her sürüm ayrı dal: `v1`, `v2`, … Önceki sürümün PR'ı main'e birleşmişse main'den, birleşmemişse önceki sürümün
  dalından aç (yığılmış PR). PR'ı **asla kendin birleştirme**; birleştirme kararı Ekrem'indir.
- Commit ve PR açıklamalarını Türkçe yaz. Sonlarına görevi veren oturumun verdiği atıf satırlarını ekle.
- **Asla commit etme:** gerçek imza anahtarı/parolası, `google-services.json`, `.env`, AdMob gerçek kimlikleri.
  (`app/test-signing.keystore` test anahtarıdır, parolası `android`, depoda kalabilir.)
- Dış hesap gerektiren işi (Play Console, AdMob, Firebase) **taklit etme**; kodu yapılandırma yokken zararsız
  çalışacak şekilde yaz ve "Ekrem'in yapacakları" listesine ekle.
- `versionName`: V1 = `0.11.0-v1`, V2 = `0.12.0-v2`, …, V9 = `0.19.0-v9`, **V10 = `1.0.0`**.

## 6. Bir sürümü bitirme sırası (atlanmaz)

1. `docs/yol-haritasi/V<n>.md` içindeki tüm kabul ölçütleri CI'da yeşil.
2. Ölçüm raporlarını ön sürümden indir, sayıları önceki sürümle karşılaştır (gerileme varsa düzelt ya da gerekçelendir).
3. `docs/surumler/V<n>.md`: ne değişti, ölçüm tablosu (önce/sonra), bilinen sorunlar, Ekrem'in yapacakları.
4. `docs/DURUM.md`: "Şu anki sürüm", ölçüm geçmişi tablosu, açık işler, Ekrem'e sorular — güncelle.
5. Yeni karar verdiysen `docs/KARARLAR.md`'ye tarihli satır ekle.
6. PR aç; açıklamada kabul ölçütleri tablosu (hedef / ölçülen / durum).
