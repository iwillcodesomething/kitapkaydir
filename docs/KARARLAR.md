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
