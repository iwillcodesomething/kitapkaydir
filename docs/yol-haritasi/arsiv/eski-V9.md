# V9 — Mağaza hazırlığı ve kapalı test geri bildirimleri (`0.19.0-v9`)

## Amaç
Play Store listelemesi, görseller, beyanlar ve politika yanıtları eksiksiz hazır olsun; kapalı testten gelen
sorunlar kapansın.

## Neden şimdi
Kapalı test sürüyor (V7'de başladı). Üretim başvurusunda Google kapalı testin nasıl yürüdüğünü ve uygulamanın
hazır olup olmadığını soruyor; listeleme ve beyanların bu sırada tamamlanması gerekiyor.

## Kapsam

1. **Kapalı test geri bildirimleri**: gelen e-postaları/Ekrem'in notlarını `docs/yayin/kapali-test-bulgular.md`'ye
   işle (her bulgu: kaynak, ciddiyet, karar, düzeltme commit'i). Ciddiyet "yüksek" olanların tamamı kapanır.
   Play "Lansman öncesi raporu" (pre-launch report) bulguları Ekrem tarafından iletilirse aynı tabloya.
2. **Mağaza metinleri** — `docs/yayin/listeleme/tr-TR/` ve `en-US/`:
   - Uygulama adı (≤ 30), kısa açıklama (≤ 80), tam açıklama (≤ 4000), sürüm notları (≤ 500).
   - Abartısız, doğrulanabilir iddialar ("3000+ kitap", "internetsiz çalışır"); rakip adı yok, anahtar kelime
     doldurma yok, "en iyi/1 numara" yok (Play meta veri politikası).
3. **Görseller** — `docs/yayin/listeleme/gorseller/` (V4 ekran görüntüsü matrisinden betikle):
   - Telefon ekran görüntüleri: 4–8 adet, 1080×1920 ve üzeri, 16:9 / 9:16.
   - 7" ve 10" tablet ekran görüntüleri (tablet listelemesi için).
   - Özgün öne çıkan görsel 1024×500 (marka renkleri + tipografi; telifli öğe yok).
   - Yüksek çözünürlüklü ikon 512×512, 32-bit PNG.
   - Ekran görüntülerinde gerçek kitap kapağı fotoğrafı yerine tipografik kapaklar (telif güvenliği).
4. **Beyan taslakları** — `docs/yayin/beyanlar.md`: İçerik derecelendirmesi (IARC) anket yanıtları, Hedef kitle
   ve içerik, Veri güvenliği formu (V6/V8 envanterinden), Reklam içeriyor = evet, Aile politikası beyanları,
   hesap silme URL'si (V5), gizlilik politikası URL'si.
5. **Barındırma**: `hosting/` altındaki gizlilik ve hesap silme sayfaları Firebase Hosting ya da GitHub Pages ile
   yayına hazır (iş akışı veya kılavuz). URL'ler sabit ve uygulama içi bağlantılarla aynı.
6. **Doğrulama betiği** — `tools/store/validate.py`: metin uzunlukları, görsel boyut/oran/biçim, ikon alfa kanalı,
   yasaklı ifadeler, iki dilde dosya eksiksizliği. CI'da koşar.
7. **Üretim başvurusu yanıt taslağı** — `docs/yayin/uretim-basvurusu.md`: kapalı testte kaç kişi, ne test edildi,
   hangi geri bildirimler alındı ve nasıl düzeltildi, neden hazır (Google'ın sorduğu sorulara Türkçe/İngilizce
   taslak; Ekrem kendi deneyimiyle düzenler).

## Kabul ölçütleri

| # | Ölçüt | Hedef |
|---|---|---|
| 1 | `tools/store/validate.py` | 0 hata (TR ve EN) |
| 2 | Kapalı test "yüksek" ciddiyetli bulgular | **0 açık** |
| 3 | Beyan taslakları tüm bölümler | dolu; "Ekrem onayı" kutuları işaretlenmeye hazır |
| 4 | Gizlilik / hesap silme URL'leri uygulama içi bağlantılarla aynı | test |
| 5 | V1–V8 ölçütleri; AAB ≤ 15 MB | gerilemez |

## Kapsam dışı
Tanıtım videosu, ücretli kullanıcı edinimi, ASO deneyleri.

## Ekrem'e bağlı
Play Console'da listeleme alanlarını doldurmak (metin ve görseller hazır gelir), beyan formlarını taslaklara göre
göndermek, kapalı test bulgularını iletmek, sayfaları yayınlamak (Firebase Hosting için `firebase deploy` ya da
GitHub Pages'i açmak).

## Teslim
Dal `v9`. `versionName = "0.19.0-v9"`. `docs/surumler/V9.md`, `docs/yayin/*`, DURUM.md, PR.
