# V8 — Reklam ve ölçüm: rahatsız etmeyen gelir (`0.18.0-v8`)

## Amaç
Reklam destekli model (KARARLAR #3), okuma alışkanlığını **bozmadan** gelir üretsin; kapalı testten çıkacak dersler
için gizlilik dostu, asgari ölçüm olsun.

## Neden şimdi
V6 çocuk ve onay kurallarını koydu, V7 kapalı testi başlattı. Reklamın kullanıcı davranışına etkisi kapalı testte
görülmeli — V10'dan önce ayar fırsatı kalsın.

## Kapsam

1. **Reklam yerleşimi kuralları** (`ads/AdPolicy.kt` — saf Kotlin, birim testli tek karar noktası):
   - **Asla**: okuma oturumu, ilk açılış/onboarding, 6'lı tarama ve kaydırma destesinin ortası, seri kutlaması,
     widget, bildirim, 13 yaş altı bant için geçiş (interstitial) reklam.
   - **İzinli**: Önerilenler ve Kütüphanem listesinde yerel (native) reklam — her 8 öğede en fazla 1, "Reklam"
     etiketi açık; İstatistikler altında banner. Geçiş reklamı yalnızca 18+ bantta, oturum **sonrası** özet
     ekranından çıkarken, en fazla 3 günde 1.
   - Yeni kullanıcıya ilk 3 gün reklam yok (alışkanlık kurulurken).
   - Ağ yoksa ya da reklam yüklenemezse yer boşluk bırakmadan kapanır.
2. **Onay**: UMP akışı (AB/BK/İsviçre ve gerekli bölgeler); onay yoksa yalnızca kişiselleştirilmemiş reklam ya da
   hiç reklam. Ayarlar'da "Gizlilik seçenekleri" girişi (UMP privacy options) — zorunlu.
3. **Kimlikler**: debug = Google test kimlikleri; release = Gradle özelliği/secret'tan; yoksa reklam modülü tamamen
   devre dışı (çökme yok, boşluk yok). Gerçek kimlik depoya girmez.
4. **Ölçüm (isteğe bağlı, varsayılan kapalı)**: Firebase Analytics yalnızca yapılandırılmışsa **ve** kullanıcı
   açık izin verirse. En fazla 10 olay: `onboarding_done`, `swipe_session`(sayı), `reading_session`(dk),
   `goal_met`, `streak_week`, `recommendation_open`, `want_to_read`, `ad_impression`(yer), `export`, `widget_added`.
   Kitap adı, serbest metin, kişisel veri **gönderilmez**. 13 yaş altı bantta analitik kapalı.
   Analitik yoksa da Ekrem kapalı testi değerlendirebilsin: Ayarlar → "Kullanım özetini paylaş" (yerelde
   hesaplanan D1/D7 dönüş, haftalık dakika — kullanıcı kendi isteğiyle e-postayla gönderir).
5. **Veri envanteri ve gizlilik metni** (V6 dosyaları) bu değişikliklerle güncellenir.

## Kabul ölçütleri

| # | Ölçüt | Hedef |
|---|---|---|
| 1 | `AdPolicy` testleri: yasak yüzeylerde reklam kararı | **0** (her yüzey × her yaş bandı × gün 0–30) |
| 2 | Onaysız kişiselleştirilmiş reklam isteği | 0 |
| 3 | İlk 3 gün reklam | 0 |
| 4 | Native reklam yoğunluğu | ≤ 1 / 8 öğe |
| 5 | Geçiş reklamı sıklığı (18+) | ≤ 1 / 3 gün, yalnızca oturum sonrası |
| 6 | Reklam kimliği yokken uygulama | çökme yok, boş yer yok (UI testi) |
| 7 | Analitik olay yükünde kitap adı/serbest metin | 0 (test: olay parametre beyaz listesi) |
| 8 | Veri envanteri = gerçek SDK listesi | eşleşir |
| 9 | V1–V7 ölçütleri; AAB ≤ 15 MB | gerilemez |

## Kapsam dışı
Uygulama içi satın alma / reklamsız sürüm (1.0 sonrası değerlendirilir; KARARLAR'a öneri olarak yaz).

## Ekrem'e bağlı
AdMob hesabı, uygulama kimliği, reklam birimi kimlikleri (native + banner + interstitial) → GitHub secret.
Firebase Analytics isteniyorsa V5'teki Firebase kurulumu. AdMob'da çocuklara yönelik ayarları onaylamak.

## Teslim
Dal `v8`. `versionName = "0.18.0-v8"`. Kapalı test kanalına güncelleme olarak yüklenebilir AAB.
`docs/surumler/V8.md`, DURUM.md, PR.
