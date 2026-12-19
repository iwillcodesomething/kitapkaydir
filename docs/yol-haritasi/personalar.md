# V2 personaları — okur üretim kuralları (SABİT)

> Bu dosya V2'nin ilk commit'inde yazıldı ve motor ayarı sırasında **değiştirilmez**. Kurallar
> `app/src/test/java/com/kitapkaydir/app/Personas.kt` içinde birebir uygulanır (aynı commit). Personalar gerçek
> katalogdan (gömülü `catalog.json.gz`) sabit tohumla üretilir; motorun hiçbir iç değeri (puan, sıra, özellik
> ağırlığı) okur üretiminde kullanılmaz. Okurlar yalnızca kataloğun açık alanlarını kullanır: `audience`,
> `category`, `popularity`, `themes`, `series`/`seriesIndex`, `author` ve okul klasikleri listesi
> (`school_classics.txt`).

Mevcut **gerçekçi** okur (`UserWalkthroughTest.reader`, tohum 4242) ve **zevkli/gerçekçi** simülasyon okurları
(`ReadSimulationTest`) aynen korunur; V0/V1 kıyası onlarla yapılır.

## Ortak kurallar

- Her persona tam **100** kitap okumuştur (kimlikler katalogdan).
- **Ağırlıklı seçim:** kalan havuzdan, ağırlıkla orantılı olasılıkla, yerine koymadan bir kitap çekilir
  (`ReadSimulationTest.pick` ile aynı yöntem).
- **Seri sürdürme:** seçilen kitabın serisi varsa 0,85 olasılıkla seri sıra numarasına göre gezilir, her kitap
  0,8 olasılıkla okunmuş sayılır.
- **Yazar sadakati:** 0,35 olasılıkla seçilen kitabın yazarının diğer kitapları gezilir, her biri 0,5 olasılıkla
  okunmuş sayılır.
- Seri/yazar genişlemesi de personanın **izinli havuzu** dışına çıkmaz ve 100'ü aşmaz.
- Popülerlik ağırlığı `(popularity + 2)^1.5`.
- Temalar: kitabın ilk 3 teması (`themes`) personanın sevdiği temalardan birini içeriyorsa çarpan uygulanır.
  Sevilen temalar, ilgili havuzdaki temaların alfabetik listesinden tohumlu karıştırmayla seçilir.
- Kategori/tema seçimleri: aday listesi alfabetik sıralanır, `shuffled(rng)` ile karıştırılır, baştan alınır.

## cocuk_11 — 7–12 yaş (tohum 1101, yaş aralığı "7–12")

- Havuz Ç: `audience = cocuk`. Havuz G: `audience = genc` ya da (`audience` boş ve kategori `cocuk`/`fantastik`).
- Sevilen temalar: Ç havuzundaki temalardan 2 tane.
- **1. aşama:** Ç'den ağırlık `pop × (tema eşleşirse 3)` ile çekilir; genişlemeler yalnızca Ç içinde. Ç'den
  okunan sayısı **72** olunca durur.
- **2. aşama:** kalan 28 kitap Ç ∪ G'den, ağırlık `pop × (G'deyse 2) × (tema eşleşirse 2)`; genişlemeler Ç ∪ G
  içinde.
- Sonuç: okuduklarının en az %72'si `audience = cocuk` (V2.md: ≥ %70).

## genc_16 — lise (tohum 1601, yaş aralığı "13–17")

- **Okul listesi:** okul klasiklerinden (`SchoolClassics.contains`) tohumlu karıştırmayla **15 + rng(0..10)** eser.
- Sevilen kategoriler: {bilimkurgu, fantastik, polisiye, roman, turk} içinden 2. Sevilen temalar: tüm katalog
  temalarından 2.
- Kalan kitaplar tüm katalogdan, ağırlık
  `pop × (audience=genc ise 8; audience=cocuk ise 3; değilse 1) × (kategori felsefe/bilim/tarih/gelisim ise 0,3)
  × (sevilen kategori ise 3) × (tema eşleşirse 2)`.
- Genişlemeler tüm katalogda.

## yetiskin_35 — yetişkin (tohum 3501, yaş aralığı "35–44")

- **Okul klasikleri:** **5 + rng(0..8)** eser (tohumlu karıştırma).
- Sevilen kurgu kategorileri: {bilimkurgu, fantastik, klasik, polisiye, roman, turk} içinden 2;
  sevilen kurgu dışı: {bilim, felsefe, gelisim, tarih} içinden 1 (rng ile yarı olasılıkla 2).
  Sevilen temalar: tüm katalog temalarından 3.
- Kalan kitaplar tüm katalogdan, ağırlık
  `pop × (sevilen kategori ise 5) × (tema eşleşirse 2) × (audience=cocuk ise 0,2)`.
- Genişlemeler tüm katalogda.

## Ölçümlerde kullanım

- **Kullanıcı denemesi (6'lı hızlı tarama, 50 ekran):** her persona kanonik tohumuyla bir okur; uygulamada
  yaş aralığı yukarıdaki değerle ayarlanır (kullanıcının kendi beyanı). Okur ekrandaki okuduklarına ve seri/yazar
  sorusunda okuduklarına dokunur — gerçekçi okurla aynı davranış.
- **Önerilenler hit@20:** her persona için tohum `kanonik + i` (i = 0…9) ile 10 okur. Okunan 100 kitabın
  tohumlu %20'si (20 kitap) gizlenir; kalan 80'i "okudum" olarak işaretlidir. Önerilenler (persona yaş
  aralığıyla) ilk 20'de gizlenenlerden en az biri varsa isabet. Oran = isabetli okur / 10.
  Gerçekçi okur için aynı ölçüm `walkReader` (tohum 4242 + i) ile yapılır.
- **Yetişkin kart oranı (cocuk_11):** kullanıcı denemesinde gösterilen ilk 300 karttan `audience = yetiskin`
  ya da `minAge ≥ 16` ya da `adult = true` olanların oranı.
- Bu kurallar ve tohumlar V2 boyunca değişmez. Değişmesi gerekirse yeni persona adıyla eklenir; eskisi silinmez.
