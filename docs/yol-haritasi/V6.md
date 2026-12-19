# V6 — Çocuk güvenliği, içerik uygunluğu ve gizlilik (`0.16.0-v6`)

## Amaç
Uygulama bir çocuğun eline güvenle verilebilsin ve Google Play'in Aile (Families) politikası, veri güvenliği
beyanı ve KVKK beklentileriyle uyumlu olsun.

## Neden şimdi
Hedef kitle çocukları da kapsıyor (uygulama Ekrem'in oğlu için yazıldı). Play'de hedef kitlede 13 yaş altı
seçilirse Aile politikası tüm uygulamaya uygulanır: reklam SDK'sı, veri toplama, dış bağlantılar. Bu, mağaza
beyanından (V9) **önce** kodda çözülmeli.

## Kapsam

1. **Yaş bandı**: ilk açılıştaki isteğe bağlı yaş sorusu bantlara bağlanır: `<13`, `13–17`, `18+`, `belirtilmedi`.
   `belirtilmedi` için güvenli varsayılan = `13–17` kuralları (kişisel reklam yok, yetişkin içerik yok).
   Yaş bandı Ayarlar'dan yükseltilmek istenirse basit ebeveyn kapısı (ör. "bu işlemi bir yetişkin yapsın":
   rastgele çarpma sorusu) — gerçek doğrulama iddiası yok.
2. **İçerik uygunluğu**: V1'in `adult`, `minAge`, `audience` alanları uygulanır:
   - `<13`: `adult` = gizli; `minAge` > 12 gizli; Keşfet/Önerilenler/6'lı tarama/arama hepsinde.
   - `13–17`: `adult` gizli.
   - `curation.csv`'ye `adult`/`minAge` elle düzeltme sütunları; Wikidata'da sinyal yoksa (`minAge` boş) çocuk
     bandında yalnızca `audience=cocuk|genc` ve ders listesi eserleri gösterilir (beyaz liste yaklaşımı).
3. **Dış bağlantılar**: `<13` bandında "satın al" bağlantısı, dış web bağlantıları ve paylaşım gizli. Diğer
   bantlarda dış bağlantı öncesi "uygulamadan çıkıyorsun" bildirimi.
4. **Gruplar**: `<13` bandında yalnızca davet koduyla aile grubu; herkese açık/yabancı keşfi yok. Takma ad
   zorunlu, gerçek ad istenmez, profil fotoğrafı yok.
5. **Reklam yapılandırması** (`ads/Ads.kt`): `<13` ve `belirtilmedi` → `tagForChildDirectedTreatment(true)`,
   `maxAdContentRating = G`, kişiselleştirme kapalı; `13–17` → `tagForUnderAgeOfConsent(true)`, `PG`;
   `18+` → UMP onayına göre. Reklam SDK'sı **yalnızca** Play'in Aile programı onaylı SDK'larından (AdMob onaylı).
6. **Veri envanteri**: `docs/gizlilik/veri-envanteri.md` — her SDK ve uygulama kodu hangi veriyi topluyor,
   nereye gidiyor, isteğe bağlı mı (Play "Veri güvenliği" formunun birebir taslağı). Analitik varsa V8'e kadar kapalı.
7. **Gizlilik politikası**: `hosting/gizlilik.html` (TR) ve `hosting/privacy.html` (EN): veri sorumlusu (Ekrem —
   ad ve e-posta yer tutucu, Ekrem dolduracak), toplanan veri, çocuklar bölümü, saklama, silme, KVKK hakları,
   iletişim. Uygulama içinde Ayarlar → "Gizlilik" ekranı aynı metnin özetini çevrim dışı gösterir.

## Kabul ölçütleri

| # | Ölçüt | Hedef |
|---|---|---|
| 1 | `<13` profilde 1000 kart/öneri/arama sonucu içinde `adult=true` veya `minAge>12` | **0** |
| 2 | `<13` profilde satın al / dış bağlantı / paylaşım öğesi (UI testi tüm ekranlar) | **0** |
| 3 | `<13` ve `belirtilmedi` reklam isteklerinde çocuk bayrağı | %100 (birim test, istek yapılandırması) |
| 4 | Kişiselleştirilmiş reklam isteği, onay yokken | 0 |
| 5 | `<13` profilde grup keşfi / yabancı görünürlüğü | 0 |
| 6 | Veri envanterinde SDK listesi = Gradle bağımlılık ağacındaki ağ SDK'ları (betikle karşılaştırma) | eşleşir |
| 7 | Gizlilik sayfaları TR/EN, uygulama içi özet | var, bağlantılar test edilir |
| 8 | V2 `cocuk_11` personası 50 ekran (filtreler açıkken) | ≥ 70/100 korunur |
| 9 | V1–V5 ölçütleri | gerilemez |

## Kapsam dışı
Hukuki görüş (ajan avukat değildir: metinler taslaktır, Ekrem gözden geçirir). Gerçek yaş doğrulaması.

## Ekrem'e bağlı
Gizlilik politikasındaki iletişim adı/e-postası; Play'de hedef yaş grubu kararı (öneri: "13 yaş altı dahil" —
oğlu hedef kitlede); metinleri okuyup onaylamak.

## Teslim
Dal `v6`. `versionName = "0.16.0-v6"`. `docs/surumler/V6.md`, `docs/gizlilik/*`, DURUM.md, PR.
