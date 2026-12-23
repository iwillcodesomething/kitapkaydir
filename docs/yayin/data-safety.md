# Google Play "Veri güvenliği" formu taslağı (V9.5)

Kaynak: `docs/gizlilik/veri-envanteri.md` (SDK tablosu `CocukGuvenligiTest` ile bağımlılıklara karşı denetlenir).
Hukuki görüş değildir; formu Play Console'da Ekrem doldurur ve gönderir.

## Genel sorular
| Soru | Önerilen yanıt | Gerekçe |
|---|---|---|
| Uygulama gerekli kullanıcı verilerini topluyor ya da paylaşıyor mu? | **Evet** (yalnızca isteğe bağlı özellikler açıksa) | Reklam (18+ ve onay), isteğe bağlı gruplar/katkı ve çökme raporu |
| Toplanan veriler aktarım sırasında şifreleniyor mu? | **Evet** | Bütün ağ istekleri HTTPS (Firebase, AdMob, Open Library) |
| Kullanıcı veri silme isteyebilir mi? | **Evet** | Ayarlar → "Tüm verilerimi sil" (cihazdaki veriler ve yedekler); bulut verisi grup/katkıdan çıkınca silinir |
| Aile politikasına uyum | Hedef kitlede 13 yaş altı varsa "Aileler" programı soruları ayrıca yanıtlanır | V8 çocuk güvenliği: 13 altında reklam SDK'sı başlamaz, katkı ve internet araması kapalı |

## Veri türleri
| Veri türü (Play) | Toplanıyor mu | Paylaşılıyor mu | Zorunlu / isteğe bağlı | Amaç |
|---|---|---|---|---|
| Uygulama etkinliği → Uygulama içi etkileşimler (okunan kitap kimlikleri) | Evet, yalnızca anonim katkı açılırsa | Hayır | İsteğe bağlı | Uygulama işlevi ("okuyanlar bunu da okudu") |
| Uygulama etkinliği → Diğer kullanıcı içeriği (grup adı, takma ad, haftalık okuma günü/dakikası) | Evet, yalnızca gruba katılınca | Grup üyeleriyle (uygulama içinde) | İsteğe bağlı | Uygulama işlevi (okuma grupları) |
| Uygulama bilgileri ve performans → Kilitlenme günlükleri | Evet, yalnızca kullanıcı Ayarlar'da açarsa (13 altı kapalı) | Hayır | İsteğe bağlı | Analiz (hata düzeltme) |
| Cihaz veya diğer kimlikler → Reklam kimliği | Evet, yalnızca reklam birimi tanımlıysa, 13 yaş üstü ve onaydan sonra | Evet (Google AdMob) | İsteğe bağlı (13 altında hiç) | Reklam |
| Cihaz veya diğer kimlikler → Firebase anonim kimliği | Evet, grup ya da katkı açılınca | Hayır | İsteğe bağlı | Uygulama işlevi |
| Konum, kişiler, fotoğraf, mesaj, sağlık, finans | **Hayır** | — | — | — |

## Cihazda kalan (forma girmez, açıklamada belirtilebilir)
Kitap durumları, puanlar, notlar, alıntılar, okuma oturumları, raflar, okuma tarihleri, hedefler, "Bana göre değil"
yanıtları ve öneri denetimi sonuçları cihazda kalır; uygulamanın kendi sunucusu yoktur. Otomatik yedekler Android'in
Google hesabı yedeğine dahildir (Play formu bunu toplama saymaz).

## Ekrem'e kalan seçim
- AdMob 1.0'da açılacak mı? Açılmazsa reklam satırları "Hayır" olur (V10, KARARLAR).
- Firebase projesi kurulmazsa grup/katkı/çökme satırları da "Hayır" olur.
