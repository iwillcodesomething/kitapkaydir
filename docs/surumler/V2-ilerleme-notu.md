# V2 — İlerleme notu (devir için; her commit'te güncellenir)

**Dal:** v2 (taban v1 / 8384f5a; PR #14 birleşmedi → yığılmış PR, taban dalı `v1`).
**Durum:** DEVAM EDİYOR.

## Yapılanlar
- personalar.md + `app/src/test/.../Personas.kt` (ilk commit; SABİT, bir daha değiştirilmez).

## Son ölçümler
- V1 tabanı (8384f5a, CI): deneme 10/25/50 = 20/54/82; simülasyon zevkli %77 / gerçekçi %86; gerçek kullanıcı 10/19.
- Yerel JVM benzetimi (gerçek domain kodu, Robolectric'siz) CI ile birebir: aynı okur + tohum 20793 → 20/54/82.

## Önemli bulgular
- Kullanıcı denemesi `AppViewModel.seed = LocalDate.now().toEpochDay()` ile güne bağlı: aynı okur farklı günde
  farklı sonuç (tohum 20431 → 20/28/86, 20793 → 20/54/82). Testlerde sabit tohum gerekli.
- Katalogda `minAge` hiç yok; `audience` 937 eserde (cocuk 659, genc 183, yetiskin 95); etiketler gürültülü
  (Hamlet/Macbeth "cocuk").

## Kalan işler
ReadPredictor v3 (kitle özelliği, kuyruk cezası, grup soğutma, durma kartı, kapsam göstergesi), dokunuş kaybı,
Recommender v3 (katkı terimli açıklama, minAge, ilgimi çekmedi soğuması, soğuk başlangıç), testler
(persona denemeleri, RecommendationEvalTest, açıklama, kapsam), sürüm belgeleri, PR.

## Denenip işe yaramayanlar
—

## Sıradaki adım
Motor ayarı yerel benzetimde (scratchpad lab; gerçek kaynak dosyalarına sembolik bağ).
