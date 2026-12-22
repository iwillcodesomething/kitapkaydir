# 1.0.0 kademeli dağıtım planı (V10)

Bütün adımlar Play Console'da Ekrem'in. Ölçütler Play Console → Android vitals'tan okunur.

| Aşama | Kullanıcı payı | En az süre | Geçme ölçütü | Durdurma ölçütü |
|---|---|---|---|---|
| 1 | %10 | 48 saat | çökmesiz oturum ≥ %99,5 ve ANR ≤ %0,47 | çökmesiz oturum < %99 ya da ANR > %0,47 ya da veri kaybı bildirimi |
| 2 | %50 | 72 saat | aynı ölçütler + 1★ değerlendirmelerde tekrarlayan bir hata yok | aynı |
| 3 | %100 | — | — | — |

## Durdurma ve geri alma
1. Play Console → Üretim → "Dağıtımı durdur" (yeni kurulumlar eski sürümü alır; güncelleyenler yeni sürümde kalır).
2. Sorunu `hotfix/1.0.x` dalında düzelt; CI çıkış kontrolü yeşil olunca 1.0.x sürüm adayı.
3. 1.0.x'i aynı kademelerle (%10 → %50 → %100) yayımla.
Veri kaybı şüphesinde: kullanıcıya Ayarlar → Yedekler'den geri yükleme yolu (V5) anlatılır; otomatik günlük yedek son 7 gün.

## Yükleme listesi
- `KitapKaydir-1.0.0-<n>-play.aab` (GitHub sürümü, gerçek anahtarla imzalı)
- `KitapKaydir-1.0.0-<n>-mapping.txt` → Play Console → App bundle explorer → "Eşleme dosyası yükle"
- Sürüm notları: `docs/yayin/listeleme/<dil>/surum-notlari.txt`
