# Kararlar günlüğü

Yalnızca eklenir; eski satır silinmez. Bir kararı değiştirmek için yeni satır yazılır ve eskisine atıf yapılır.

| # | Tarih | Karar | Kim | Gerekçe |
|---|---|---|---|---|
| 1 | 2026-11 | Google Play'de herkese açık yayın; geliştirici hesabı Ekrem adına. | Ekrem | — |
| 2 | 2026-11 | Bulut: Firebase (Supabase değil); isteğe bağlı, uygulama onsuz tam çalışır. | Ekrem | Dış API bağımlılığına karşı. |
| 3 | 2026-11 | Reklam destekli gelir modeli. | Ekrem | — |
| 4 | 2026-11 | Kaydırma: yukarı = "okumak istiyorum"; tarafsız "satın al" bağlantısı. | Ekrem | — |
| 5 | 2026-11 | Küçük özel okuma grupları (aile) v1'de; anonim eş-okuma verisi yalnızca açık izinle; yaş aralığı sorusu isteğe bağlı. | Ekrem | — |
| 6 | 2026-11 | Katalog derleme zamanında Wikidata + Open Library'den üretilir, cihaza gömülür; düşük kaliteli veri yok. | Ekrem | — |
| 7 | 2026-11 | "Okumuş olabileceklerin" hedefi: en az %60, tercihen %70 isabet. | Ekrem | Faz 9–10'da 50 ekranda 70/100 ölçüldü. |
| 8 | 2026-12-03 | Sürüm sayımı yeniden başladı: bugünkü durum V0; V1…V10; **V10 = 1.0.0 Play Store çıkışı**. | Ekrem | — |
| 9 | 2026-12-03 | Çalışma modeli: sohbet "moderatör", geliştirmeyi Claude Code ajanı yapar; hafıza depodaki `CLAUDE.md` + `docs/` dosyalarıdır. | Ekrem | Uzun sohbette unutmayı önlemek. |
| 10 | 2026-12-03 | Kapalı test (12 kişi / 14 gün) V7 derlemesiyle başlar, V9–V10 paralel ilerler. | Moderatör | 14 günlük saat çıkışı geciktirmesin. |
| 11 | 2026-12-05 | V1 geliştirmesi, proje sahibinin bu oturumdaki görevlendirmesiyle geliştirici ajan tarafından yürütülür; ayrı moderatör kanıtla denetler. | Ekrem | PR birleşme kararı değişmedi. |
| 12 | 2026-12-05 | Derleme zamanı genel Open Library konu sorguları için Türkçe baskı dili doğrulanır; katalog başlık kaynağı saklanır. | Geliştirici | Sahte veri eklemeden kapsamı ve denetlenebilirliği artırmak. |
| 13 | 2026-12-05 | Hızlı tarama yanıtları bir ekran için tek Room işlemiyle kaydedilir; gerçek UI hazır olana dek giriş bekletilir ve test yalnızca gerçek seçimi sayar. | Geliştirici | CI yarış durumu; okur üretim kuralları, motor ağırlıkları ve assert eşikleri korunur. |
| 14 | 2026-12-05 | V1.md ölçüt 7'deki %76 hedefi V0'ın gerçekçi değeri (%79) ile çelişiyordu; ilke gereği V0 değerleri hedef alındı (moderatör). | Moderatör | Zevkli ≥ %76, gerçekçi ≥ %79; 50 ekran ≥ 70. |
| 15 | 2026-12-06 | V1 kalite düzeltmesinde son gerçek Wikidata/OL çıktısı yeniden işlenebilir; önceki doğrulanmış kayıtlar kimlik/ISBN ve commit kanıtıyla kurtarılır, tam ağ üretimi seçeneği korunur. | Geliştirici | Düzeltme döngüsünde kaynak verisini tekrar toplamadan aynı kalite kapılarında yeni katalog üretmek; sahte veri yok. |
| 16 | 2026-12-06 | Arşiv tek kart tahmininde düzenlileştirilmiş olasılık modeli + yazar keşif payı; benzer seri yanıtlarının korelasyonu azaltılır. Keşfet'te bilinirlik önseli korunur. | Geliştirici | V1 geniş katalogda V0 regresyonunu giderme; okur üretim kuralı ve eşikler aynen korunur. |
| 17 | 2026-12-09 | moderatör: V2 ölçüt 5 oran olarak uygulanır (≥ %81; 19 gizlenen okunmuş kitap için ≥ 16/19). | Moderatör | V2.md'deki 13/16 hedefi V1'de payda 19'a çıktığı için oranla uygulanır. |
| 18 | 2026-12-09 | V2 ölçüt 7'de "yetişkin kart" = `audience=yetiskin` **ya da** `minAge ≥ 16` **ya da** `adult` (V2.md'deki "ve"den daha katı). | Geliştirici | Katalogda `minAge` hiçbir eserde yok; "ve" ile ölçüt her zaman 0 çıkar, anlamsız olurdu. |
| 19 | 2026-12-09 | Ölçüm testlerinde günlük çeşitlilik tohumu sabittir (`AppViewModel(fixedSeed = 20793)`); uygulamada günün tarihi kalır. | Geliştirici | Aynı okur ve kod farklı günlerde 20/28/86 ile 20/54/82 arasında oynuyordu; 20793 V1 CI gününün tohumu (V1 değerleri birebir yeniden üretilir). |
| 20 | 2026-12-09 | V2 ölçüt 5 (gerçek kullanıcı ≥ %81) **KARŞILANAMADI**: 10/19. Eşik düşürülmedi; testte V1 değerinin (10/19) altına düşmemek zorunlu, V2 hedefi raporda "KARŞILANAMADI" yazar. | Geliştirici | 3 ayrı yaklaşım (yazar etkisi ×2–×5, komşuluk terimi, yazar/kitle özellikli lojistik model) en çok 12/19 verdi ve ölçüt 4'ü (%78 zevkli) bozdu. İlk 30 sırayı kullanıcının yüksek okul-klasiği isabeti nedeniyle gösterilmemiş ~55 okul klasiği dolduruyor; Fatih-Harbiye (popülerlik 3, tema yok), Çizgili Pijamalı Çocuk ve Tom Amca'nın Kulübesi katalog verisiyle 400+ sırada. Tek kişiye göre ayar aşırı uyum olurdu. |
| 21 | 2026-12-09 | Onboarding'e "7–12" yaş bandı eklendi. Bu bantta reklam SDK'sı hiç başlatılmaz; `adult`, `audience=yetiskin` ya da `minAge ≥ 13` kitaplar arşiv destesine ve önerilere girmez; `minAge` > yaş bandının alt sınırı (bandın en küçük okuru korunur) her bantta öneriden ve arşivden çıkar. | Geliştirici | CLAUDE.md çocuk güvenliği ilkesi; V6 sertleştirecek (yaş doğrulama, çocuk modu). |
| 22 | 2026-12-09 | "≈ %X bulundu" kapsam göstergesi: azalma eğrisi regresyonu (sentetik okurlar, tohum 1–9, her biri 100 okunmuş kitap); kanonik okurlarla (tohum 0) sınanır. | Geliştirici | Ölçüt 9. Bilinen sınır: çok uzun okuma geçmişinde kapsamı yüksek gösterebilir (V3+ gerçek kullanım verisiyle yeniden ayarlanabilir). |
| 23 | 2026-12-09 | Seri/yazar soru dialogu dışarı dokunma/geri tuşuyla kaydetmez; işaretleme arka planda kayıt sürerken de çalışır. | Geliştirici | Ölçüt 10 kök nedeni: dışarı dokunma yarım seçimi "okumadım" olarak kaydediyordu; meşgulken dokunuşlar yok sayılıyordu. |
| 24 | 2026-12-09 | Öneri açıklaması skorun katkı terimlerinden üretilir: ilk iki pozitif katkıdan daha özgül olan (seri > eş-okuma > tema > yazar > tür > …) gösterilir. | Geliştirici | Ölçüt 8; uydurma neden yok, testte terim toplamı = skor ve neden ∈ ilk 2 katkı. |
