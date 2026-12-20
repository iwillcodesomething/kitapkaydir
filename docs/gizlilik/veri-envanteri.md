# Veri envanteri (V8)

Google Play "Veri güvenliği" formunun taslağıdır. Hukuki görüş değildir; Ekrem gözden geçirir.
`app/src/test/java/com/kitapkaydir/app/CocukGuvenligiTest.kt` bu dosyadaki SDK tablosunu `app/build.gradle.kts`
bağımlılıklarıyla karşılaştırır: ağ kullanabilen her SDK burada olmalı, buradaki her SDK projede bulunmalı.

## Cihazda kalan veriler (hiçbiri cihazdan gönderilmez)

| Veri | Nerede | Not |
|---|---|---|
| Kitap durumları, puanlar, notlar | Room veritabanı | Silme: Ayarlar → Tüm verilerimi sil |
| Okuma oturumları (süre, sayfa, not, ruh hali) | Room | |
| Raflar, alıntılar, okuma tarihleri (V6) | Room | |
| Yıllık hedef, haftalık/günlük hedef, okuma anı, yaş aralığı (V3, V7) | SharedPreferences | Yaş aralığı yalnızca bant olarak (ör. 13–17) |
| Günlük otomatik yedekler (V5) | Uygulama dosya alanı `yedekler/` | Android'in kendi bulut yedeğine (Google hesabı) dahildir; uygulama sunucusu yoktur |
| Barkod görüntüsü | Saklanmaz | Google kod tarayıcısı cihazda çözer; uygulamaya yalnızca numara gelir, görüntü cihazdan çıkmaz |
| Yerel çökme günlüğü (V9) | Uygulama dosya alanı `cokmeler/`, son 5 çökme | Gönderilmez; kullanıcı "Geri bildirim gönder" e-posta taslağına ekleyebilir |
| Paylaşım görselleri | Önbellek `paylasim/` | Yalnızca kullanıcı paylaşınca sistem paylaşım sayfasına verilir; 13 yaş altında yalnızca galeriye kaydedilir |

## SDK tablosu

| SDK (`libs.` takma adı) | Ne zaman etkin | Gönderilen veri | Amaç | İsteğe bağlı mı |
|---|---|---|---|---|
| `libs.coil.compose` | Kapak gösterilirken | Kapak kimliği (Open Library kapak adresi), IP | Kitap kapağı yükleme | Evet (internet yoksa özgün tipografik kapak) |
| `libs.play.services.code.scanner` | Yalnızca "Barkod okut" dokunulunca | Uygulamaya dönen: ISBN numarası. Google Play hizmetleri tarama modülünü indirebilir | Barkoddan ISBN | Evet |
| `libs.play.services.ads` | 13 yaş üstü ve reklam birimi tanımlıysa, onaydan sonra | Reklam kimliği (kişiselleştirme yalnızca 18+ ve onay varsa), cihaz bilgisi | Reklam (Kütüphanem, Önerilenler) | 13 yaş altında hiç başlamaz |
| `libs.ump` | Reklamla birlikte | Onay durumu | AB/İngiltere reklam onayı | Reklamla aynı |
| `libs.firebase.auth` | Yalnızca `google-services.json` ile derlenirse; gruba katılınca ya da anonim katkı açılınca | Anonim, cihaza özel kimlik | Grup ve katkı için ad gerektirmeyen kimlik | Evet |
| `libs.firebase.firestore` | Aynı | Grup: grup adı, takma ad, bu haftanın okuma günü/dakikası. Anonim katkı: okunan katalog kitaplarının kimlikleri (ad yok, not/tarih yok) | Okuma grupları, "okuyanlar bunu da okudu" | Evet; 13 yaş altında katkı yüklenmez |
| `libs.firebase.crashlytics` | Firebase varsa, yalnızca yayın sürümünde ve kullanıcı Ayarlar'da açtıysa (V9; varsayılan kapalı, 13 yaş altında kapalı) | Çökme yığını, cihaz modeli, uygulama sürümü | Hata düzeltme | Evet |

## Uygulamanın kendi ağ istekleri

| İstek | Gönderilen | Ne zaman |
|---|---|---|
| Open Library arama (`openlibrary.org/search.json`) | Aranan kelime ya da ISBN | Katalogda az sonuç varsa ya da ISBN katalogda yoksa; 13 yaş altında kapalı |
| Katalog güncellemesi (`hosting/`) | Yok (dosya indirme) | Haftada bir, Wi‑Fi'de |

Analitik SDK'sı yoktur.
