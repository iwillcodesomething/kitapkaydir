# 1.2.2 sürüm notları taslağı (main'e birleştirme provası, 26.12.2026)

Kapsam: 1.0.0'dan sonraki taslak PR #40–#49 (1.0.1 → 1.2.2). Play sınırı 500 karakter; yükleme anında
`listeleme/<dil>/surum-notlari.txt` bu metinlerle değiştirilir. GitHub sürümü için ayrıntılı liste aşağıda.

## tr-TR (Play, 500 karakter altı)
KitapKaydır 1.2: Öneriler artık sevdiğin kitapların konusuna, türüne ve okur kitlesine de bakıyor; "Buna benzer kitaplar" daha isabetli. "İlgimi çeker" dediklerin önerileri yönlendirir. Türkiye'de az bilinen kitaplar okuyan okura öneriler daha kişisel. Kapakları dilediğin gibi gör: kitabın kendi kapağı ya da yazılı kapak. Aynı kitabın iki kaydı artık iki kez sayılmıyor. Daha küçük, daha hızlı.

## en-US
KitapKaydır 1.2: suggestions now also look at the subject, genre and audience of the books you love, and "Similar books" is sharper. Books you mark "Interested" steer your suggestions. Readers of lesser-known titles get more personal picks. Choose how covers look: the book's own cover or a typographic one. The same book saved twice is no longer counted twice. Smaller and faster.

## GitHub sürümü (ayrıntı)
- **Öneri motoru:** içerik benzerliği (Open Library konuları, tema, tür, kitle, kısa açıklama) eş-okuma ile birlikte; "X kitabına benziyor" nedeni; "Buna benzer kitaplar" içerik kullanır (KARARLAR #101–#103). Türk okur önseli okura göre ölçeklenir (#96). "İlgimi çeker" eş-okuma sinyali (#92).
- **Ölçüm (V18 yarışı, #105):** test okurlarında recall@100 0,632, isabet@100 0,871; en iyi popülerlik sıralaması (okunma sayısı) 0,338 / 0,594. Ekrem'in yedeğinde gizlenen 26 kitaptan ilk 30'da 15, ilk 100'de 22 (popülerlik 10 / 18).
- **Uygulama:** Ayarlar → Kapaklar (kitabın kapağı varsayılan, yazılı kapak seçeneği) (#95); okunan sayacı aynı eseri bir kez sayar (#99).
- **Kalite:** test kapsamı raporu ve alt sınırları, iki tohumlu duman testi, benzer kitap kalite testi, Play doldurma listesi ve mağaza metinleri.
- **Boyut:** içerik tablosu küçültüldü (APK 8,93 MB).

Açık kararlar (Ekrem): varsayılan kapak; Play Console ve gizlilik sayfasında gerçek geliştirici adı, iletişim e-postası, yürürlük tarihi.
