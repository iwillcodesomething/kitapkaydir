# Türk okur verisi araştırması (26.12.2026, KARARLAR #105'in devamı)

Soru: motorun tavanını (V18: dört işbirlikçi model doğrulamada 0,64–0,66) aşmak için **ticari kullanıma uygun, açık
lisanslı, okur başına okuma/puan verisi** içeren Türkçe ya da Türk okur kaynağı var mı?
Sonuç: **bulunamadı.** Ayar turu açılmadı. Aşağıdaki lisans bilgileri kaynakların kendi sayfalarından okundu; "doğrulanmadı"
yazanlarda sayfa açılamadı ya da lisans görünmüyordu.

| Kaynak | Ne içeriyor | Lisans / koşul | Uygun mu |
|---|---|---|---|
| Open Library liste dökümü — https://openlibrary.org/data/ | Okur listeleri (zaten kullanılıyor) | CC0 | Kullanılıyor. Test hariç 4.881 okurdan yalnız 113'ünün okuduklarının %90'ı Türkiye'de tanınır kitap; Türk okur alt kümesi çok küçük. |
| Open Library okuma günlüğü dökümü — aynı adres | Kitap başına okunma sayıları | CC0 | Okur kimliği yok; yalnız popülerlik verir, denendi, kazanç yok (KARARLAR #98). |
| Hugging Face `AbraMuhara/TurkishBookAgeDataset` — https://huggingface.co/datasets/AbraMuhara/TurkishBookAgeDataset | Türkçe kitap tablosu, 1.000 satırdan az, yaş sınıflandırma görevi | apache-2.0 (sayfada yazılı) | Okur etkileşimi yok; eş-okuma için işe yaramaz. Sütunlar sayfada görünmüyordu (doğrulanmadı). Yaş/kitle bilgisi için ileride bakılabilir. |
| Hugging Face `ytu-ce-cosmos/turkce-kitap` — https://huggingface.co/datasets/ytu-ce-cosmos/turkce-kitap | Türkçe kitap metinleri (JSON, 122 MB) | Görülen sayfada lisans yok (doğrulanmadı) | Okur etkileşimi yok. |
| Kaggle "turkish book dataset" (ardaakdere16), baselight aracılığıyla — https://baselight.app/u/kaggle/dataset/ardaakdere16_turkish_book_dataset | Bilinmiyor | Doğrulanmadı: aracı site kapanmış, sayfa açılmadı | Kullanılmaz; kaynağı ve lisansı bilinmiyor. |
| Mozilla Data Collective "Reading Recommendations List" — https://mozilladatacollective.com/datasets/cmkpzexin005gnq07f2ujqtar | Tek bir okurun 249 kitabı (StoryGraph dışa aktarımı) | CC0, ama sayfada ek kısıt: ticari kullanım yalnız bağımsız kitapçıları ya da StoryGraph'ı destekliyorsa | Tek okur, Türk okur değil, ticari kısıtlı. Uygun değil. |
| 1000Kitap, Goodreads | Türk okurların listeleri ve puanları | Platform kullanım koşulları; açık lisans değil (koşul metinleri bu araştırmada okunmadı) | Kullanılmaz (KARARLAR: yalnız ticari kullanıma uygun veri). |
| Book-Crossing, Goodreads akademik kümeleri | Okur puanları | Yalnız akademik kullanım | Kullanılmaz. |

## Tavanı aşacak veri yolları
1. **Uygulamanın kendi anonim eş-okuma verisi:** depoda hazır bir yol var (`cloud/CoReading.kt`, sunucu modeli
   `CoReadingModel.applyServerModel` ile birleşir), ama sunucu, kullanıcı onayı ve gizlilik metni gerektirir. Ürün kararı
   (Ekrem).
2. **Ekrem'in Keşfet yanıtları ("İlgimi çeker / Bana göre değil"):** cihazda kalır, motor bunlardan öğrenir.

Beklenen kazanç ölçülemez: elde uygun veri yok. Karşılaştırma için, Open Library'de eğitim okuru sayısını ikiye katlamak
benzer kataloglarda recall@100'ü genellikle birkaç puan artırır; bu bir tahmindir, ölçüm değildir.
