# Yol haritası: V1 → V10 (1.0.0 Play Store çıkışı)

Her sürüm tek bir PR'dır, tek bir ana temaya odaklanır ve **sayısal kabul ölçütleri** CI'da yeşil olmadan bitmiş sayılmaz.
Ayrıntılı talimatlar `V1.md` … `V10.md` dosyalarındadır; her biri ajana tek başına verilebilecek kadar eksiksizdir.

## Mantık

Önce **ürünün kalbi** (doğru katalog + isabetli öneri/tahmin), sonra **alışkanlık döngüsü**, sonra **kalite**
(tasarım, veri güvenliği, çocuk güvenliği, performans), en son **gelir ve mağaza**. Kapalı test 14 gün sürdüğü için
V7 derlemesiyle başlar; V8–V9 bu sürede geliştirilir, V10 test geri bildirimleriyle kapanır.

| Sürüm | Tema | Kalbi | En önemli kabul ölçütü |
|---|---|---|---|
| V1 | Katalog kapsamı ve arama | Modern çocuk/genç + Türk okur listesi | 200 kitaplık Türk okur listesinin ≥ %90'ı katalogda; Ekrem'in 39 seçiminden ≥ 35 |
| V2 | Öneri ve tahmin motoru v3 | Yaşa duyarlı, açıklamalı öneri | 50 ekranda ≥ 80/100; 3 yaş personasının her biri ≥ 70/100 |
| V3 | Alışkanlık döngüsü | Hedef, ana ekran widget'ı, akıllı hatırlatma | 60 günlük senaryo testleri; günde en fazla 1 bildirim |
| V3.5 | Motor v4: kuyruk keşfi | Kanon/liste sinyali, yazar doygunluğu, seri, tekrar oynatma | Gerçek profil-2'de 30. okunan ≤ 250. kart (taban 365) |
| V4 | Tasarım, erişilebilirlik, tablet, targetSdk 36 | Play zorunluluğu + Tab S10+ | targetSdk 36; yazı ölçeği %200'de kesilme yok; tüm dokunma hedefleri ≥ 48dp |
| V5 | Veri güvenliği ve yedekleme | Hiçbir okuma kaydı kaybolmaz | Tüm şema sürümlerinden göç testi; içe/dışa aktarma gidiş-dönüş birebir |
| V6 | Çocuk güvenliği ve gizlilik | Aile politikası uyumu | 13 yaş altı profilde yetişkin içerik / satın alma / kişisel reklam = 0 |
| V7 | Performans, kararlılık, AAB | Kapalı test başlar | R8 açık yayın derlemesi; AAB ≤ 15 MB; 5000 kitapta sıralama < 150 ms |
| V8 | Reklam ve ölçüm | Rahatsız etmeyen gelir | Okuma oturumu/ilk açılış/çocuk modunda reklam = 0; onaysız reklam yükleme = 0 |
| V9 | Mağaza hazırlığı | Listeleme, görseller, beyanlar | Tüm mağaza görselleri ve metinleri betikle doğrulanır |
| V10 | 1.0.0 çıkış | Tam regresyon + üretim başvurusu | V1–V9 tüm kapıları tek "çıkış kontrolü" iş akışında yeşil |

## Bağımlılıklar

- V2, V1'in genişlemiş kataloğuna dayanır (yeni eserlerin popülerlik ve yaş sinyalleri).
- V6, V1'in katalogdaki `adult`/yaş alanlarına ve V2'nin yaş bantlarına dayanır.
- V7 kapalı test için Ekrem'in Play Console hesabı ve 12 test kullanıcısı gerekir — **en kritik dış bağımlılık.**
- V8, Ekrem'in AdMob kimliklerine bağlıdır; kimlik yoksa kod test kimlikleri/boş değerle zararsız çalışır.
- V9 gizlilik politikası URL'si V6'da yazılan metnin barındırılmasını gerektirir.

## Takvim önerisi (her sürüm ~2–4 gün ajan çalışması)

```
V1 ── V2 ── V3 ── V3.5 ── V4 ── V5 ── V6 ── V7 ──┬── V8 ── V9 ── V10
                                          └── kapalı test (≥14 gün, 12 kişi) ──┘
```

## Her sürüm talimatının yapısı

Amaç · Neden şimdi · Kapsam (numaralı işler, dosya yolları) · Kabul ölçütleri (sayısal, CI'da) · Yazılacak testler ·
Kapsam dışı · Ekrem'e bağlı işler · Teslim.
