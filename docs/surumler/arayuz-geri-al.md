# Çok adımlı geri al ve arayüz düzeltmeleri (22.12.2026)

Ekrem'in notları (21.12.2026): ilk açılış kaydırmasında geri al yok, tek adım da yetmiyor; "ne zaman / nerede
okuyacaksın" ekranının bir kısmı aşağıda kalıyor, yarısı görünüyor; uygulamada estetik durmayan çok yer var.

## Ne değişti
- **Çok adımlı geri al**: her basış bir eylemi geri sarar (tek kart, 6'lı ekran ya da seri sorusu bütün olarak), en çok
  200 adım. Düğmede kaç adım kaldığı yazar ("Geri al (3)"). İlk açılış kaydırmasının alt sırasında ve Keşfet'te.
  Geri alınan kart destenin en üstüne döner; önceden var olan durum (ör. sevilen kitap) silinmez, eski hâline döner.
- **Ne zaman / nerede**: söz kartı üstte, hatırlatma saati anahtarın yanında dokunulabilir; telefonda ve büyük yazıda
  tamamı görünür. Sığmayan ilk açılış sayfaları artık sert kesilmez, solarak biter.
- **Kapaklar**: başlık ve yazar adı kelimeyi ortadan bölmez ("Kuyuc/aklı Yusuf", "Madonn/a", "Sabah/attin Ali" bitti);
  yazı boyu kapağın gerçek çizim genişliğine göre ölçülür.
- **Bugün**: büyük yazıda "Okumaya başla" düğmesi kesilmez. **Önerilenler**: "Tutunamayanl/ar" bitti.
- **Tablet**: ilk açılış 640dp, ayarlar / kitap ayrıntısı / kitap ekle / istatistik / Yılım / gruplar 840dp genişlikte.

## Ölçüm
- `ArayuzTaramaTest`: ilk açılışın 10 adımı + 8 ana ekran × 4 düzen (telefon, 360×640 küçük, 1,3 yazı, yatay tablet)
  = 72 görüntü (`ux-*.png`, önizleme sürümünde). "Önce" görüntüleri `onizleme-v-arayuz-once` sürümünde.
- `GeriAlTest`: 3 kaydırma → 3 geri al sırayla geri sarar, sevilen kitabın puanı korunur, geri alınan kart üste gelir.

## Bilinen
- 360×640 gibi çok küçük ekranda "ne zaman / nerede" adımı hâlâ kaydırma ister (solma ile belli).
- DURUM.md / KARARLAR.md satırları, algoritma dalıyla (PR #32) çakışmasın diye birleştirme sırasında eklenecek.
