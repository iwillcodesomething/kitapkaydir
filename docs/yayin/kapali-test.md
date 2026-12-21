# Kapalı test kılavuzu (Ekrem için)

Google Play'de yeni kişisel geliştirici hesapları, üretime çıkmadan önce **en az 12 test kullanıcısıyla 14 gün kesintisiz kapalı test** ister. Bu adımlar yalnızca senin yapabileceğin işlerdir; uygulama tarafı hazırdır.

## 1. Hesap ve uygulama
1. Play Console'da kişisel geliştirici hesabı (kimlik doğrulaması tamamlanmış olmalı).
2. "Uygulama oluştur": ad `KitapKaydır: Okuma Takibi`, varsayılan dil Türkçe, uygulama, ücretsiz.
3. **Uygulama imzalama:** Play App Signing açık kalsın. Yükleme anahtarı = KitapKaydır sürümlerini imzalayan mevcut anahtarın (CN=Ekrem; GitHub gizli değişkeni `KEYSTORE_BASE64`). Bu anahtarı kaybetme.

## 2. Paket
- main'e birleştirilen her sürümde GitHub Releases'a `KitapKaydir-<sürüm>-<numara>-play.aab` eklenir (gerçek anahtarla imzalı). Play'e bu dosya yüklenir; telefona kurulmaz.
- Sürüm kodu her derlemede artar (1000 + CI numarası), yeni paket eskisinin üstüne yüklenebilir.

## 3. Kapalı test kanalı
1. Test → Kapalı test → "Kanal oluştur" (ör. `aile-ve-arkadaslar`).
2. Test kullanıcıları: e-posta listesi oluştur, **en az 12, öneri 15–16** Gmail adresi (düşenlere karşı pay).
3. Sürüm oluştur → AAB'yi yükle → sürüm notu: `docs/yayin/listeleme/tr-TR/surum-notlari.txt`.
4. İncelemeye gönder. Onaydan sonra "Katılım bağlantısı"nı kopyala.

## 4. Test kullanıcılarına gönderilecek mesaj
> Merhaba! Oğlumla birlikte geliştirdiğimiz kitap uygulaması KitapKaydır'ı Google Play'de yayımlamadan önce 14 gün denememiz gerekiyor. Şu bağlantıdan "Test kullanıcısı ol"a dokunup uygulamayı Play Store'dan kurar mısın: [katılım bağlantısı]. 14 gün boyunca uygulamayı silmemen yeterli; ara sıra açıp birkaç kitap kaydırırsan çok iyi olur. Bir sorun görürsen Ayarlar → "Geri bildirim gönder" ile bana yazabilirsin. Teşekkürler!

## 5. 14 günü bozmamak için
- Katılımcı sayısı hiçbir gün 12'nin altına düşmesin; Play Console → Kapalı test → "Test kullanıcıları" sayısını her gün kontrol et.
- Test süresinde yeni sürüm yüklemek sayımı sıfırlamaz; ama kanalı silmek ya da duraklatmak sıfırlar.
- Başlangıç ve bitiş tarihlerini `docs/DURUM.md`'ye yaz.

## 6. Test bitince
Play Console "Üretime erişim başvurusu" sorar (kaç kişi test etti, ne geri bildirim geldi, ne düzeltildi). Gelen geri bildirimleri bana ilet; yanıt taslağını hazırlarım.
