# Play Console doldurma listesi (V11.3, 23.12.2026)

Bu liste Play Console'daki her bölümü sırayla ve önerilen yanıtıyla verir. Hukuki görüş değildir; bütün adımları
Ekrem atar ve gönderir. Köşeli parantezli alanlar bilerek boş bırakılmış **yer tutuculardır**: gerçek bilgi yalnız
Ekrem'in onayıyla girilir (`tools/store/validate.py` bunları uyarı olarak listeler).

| Yer tutucu | Nereye girer |
|---|---|
| `[GELİŞTİRİCİ ADI]` | Geliştirici hesabı, gizlilik sayfası başlığı |
| `[İLETİŞİM E-POSTASI]` | Mağaza ayarları → iletişim e-postası, gizlilik sayfası, uygulama içi geri bildirim alıcısı |
| `[GİZLİLİK SAYFASI ADRESİ]` | Uygulama içeriği → Gizlilik politikası |
| `[YÜRÜRLÜK TARİHİ]` | Gizlilik sayfası |

## 1. Uygulamayı oluştur
- Uygulama adı: **KitapKaydır** (`listeleme/tr-TR/baslik.txt`)
- Varsayılan dil: **Türkçe (tr-TR)**; ikinci dil İngilizce (en-US)
- Uygulama mı oyun mu: **Uygulama** · Ücretsiz mi ücretli mi: **Ücretsiz**
- Beyanlar (Geliştirici Program Politikaları, ABD ihracat yasaları): Ekrem okur ve işaretler.

## 2. Mağaza girişi
- Kısa ve tam açıklama, sürüm notları: `listeleme/<dil>/` (sınırlar `validate.py` ile denetli)
- Ekran görüntüleri ve öne çıkan görsel: önizleme sürümündeki `magaza-<dil>-*.png` (CI üretir, `validate.py --gorseller` denetler)
- Uygulama simgesi 512×512: depoda henüz yok; uygulama simgesinden üretilecek (Ekrem onaylar)
- Kategori: **Kitaplar ve Kaynaklar** · Etiketler: okuma, kitap takibi
- İletişim e-postası: `[İLETİŞİM E-POSTASI]` · Web sitesi: isteğe bağlı (boş bırakılabilir)

## 3. Uygulama içeriği
| Bölüm | Önerilen yanıt | Kaynak |
|---|---|---|
| Gizlilik politikası | `[GİZLİLİK SAYFASI ADRESİ]` | `docs/gizlilik/` |
| Uygulama erişimi | Tüm işlevler kısıtlama olmadan kullanılabilir (hesap yok) | |
| Reklamlar | AdMob kimliği tanımlıysa **Evet**, değilse **Hayır** | KARARLAR #90 |
| İçerik derecelendirmesi | IARC anketi | `icerik-derecelendirmesi.md` |
| Hedef kitle | 13 yaş ve üstü önerilir; 13 altı seçilirse "Aileler" politikası soruları | `data-safety.md`, V8 |
| Haber uygulaması | Hayır | |
| COVID-19, sağlık, finans özellikleri | Hayır | |
| Devlet uygulaması | Hayır | |
| Veri güvenliği | Form taslağı | `data-safety.md` |
| Reklam kimliği beyanı | AdMob açıksa **Evet, reklam için**; değilse **Hayır** | |

## 4. Test
- Kapalı test: en az 12 test kullanıcısı, 14 gün (`kapali-test.md`); davet metni `test-kullanicisi-mesaji.md`.
- Yüklenecek paket: main yayınındaki `KitapKaydir-<sürüm>-<derleme>-play.aab`; R8 eşleme dosyası aynı yayında
  (`...-mapping.txt`, Android vitals → Eşleme dosyaları).

## 5. Üretim
- Kademeli dağıtım ve durdurma ölçütleri: `dagitim-plani.md`; yayın sonrası izleme: `yayin-sonrasi.md`.
