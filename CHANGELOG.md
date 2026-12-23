# Değişiklik günlüğü

Sürüm notlarının ayrıntısı `docs/surumler/`, kararlar `docs/KARARLAR.md`.

## 1.2.2 (aday, 23.12.2026) — V16.1
- İçerik benzerliği tablosu daha küçük biçimde: 1,1 MB → 0,68 MB, yükleme yaklaşık 430 → 175 ms (masaüstü ölçümü). Öneriler değişmedi (KARARLAR #103).

## 1.2.1 (aday, 23.12.2026) — V15.1
- İçerik benzerliği, kısa Vikipedi açıklamalarındaki tür sözcüklerini (destan, masal, trajedi…) ve konulardan çıkarılan okur kitlesini de kullanır; bilgisi az kitap sayısı 669'dan 377'ye indi. "Buna benzer kitaplar" için 27 kitaplık kalite testi (KARARLAR #102).

## 1.2.0 (aday, 23.12.2026) — V14.1
- Öneri motoruna içerik benzerliği eklendi: sevdiğin kitaplara konu, tema, tür ve okur kitlesi olarak benzeyen kitaplar öne çıkar ("… kitabına benziyor"). "Buna benzer kitaplar" da bunu kullanır (KARARLAR #101).

## 1.1.2 (aday, 23.12.2026) — V13.2
- Okunan sayısı, okur profili ve kilometre taşları aynı eserin iki kaydını ("1984" ve "Bin Dokuz Yüz Seksen Dört") tek kitap sayar (KARARLAR #99).
- CI: dal ucuna yalnız belge eklenince önizleme sürümü artık eskimiş sayılmıyor.

## 1.1.0 (aday, 23.12.2026) — V11
- "İlgimi çeker" dediğin kitaplar önerileri de yönlendirir (eş-okuma sinyali; KARARLAR #92).
- Ayarlar → Kapaklar: kitabın kendi kapağı (varsayılan) ya da yazılı kapak; yazılı kapakta kapak indirilmez.
- İlk açılış destesi, aramalar ve internetten gelen kitapların eşleştirmesi ana iş parçacığından çıktı (ANR düzeltmesi, KARARLAR #91).
- Test kapsamı raporu, iki tohumlu duman testi; Play Console doldurma listesi ve mağaza metinleri.

## 1.0.0 (22.12.2026) — V10
- Çıkış kontrolü: bütün kabul ölçütleri her sürüm adayında tek tabloda (`cikis-raporu.md`); tek kırmızı ölçüt sürümü durdurur.
- R8 eşleme dosyası sürüme eklenir; reklam yalnızca Kütüphanem ve Önerilenler'de (testle).
- Kademeli dağıtım planı ve yayın sonrası süreç belgeleri.

## 0.24.0 — V9.5 kapalı test paketi
Mağaza görselleri (TR/EN, 9:16) ve öne çıkan görsel, Veri güvenliği ve içerik derecelendirmesi taslakları, test kullanıcısı mesajları, geri bildirim taslağında yönlendirme soruları.

## 0.23.0 — V9.4 akıcılık
Keşfet destesi, öneriler ve okur profili arka planda; StrictMode (hata ayıklama); R8 sonrası öykünücüde duman testi; Baseline Profile.

## 0.22.0 — V9.3 arayüz ikinci tur
Tasarım dili (`docs/TASARIM.md`), boşluk belirteçleri, 4 düzende otomatik arayüz kapısı (kesik metin / taşma / bölünmüş kelime / erişilebilirlik 0), küçük ekranda sığan "ne zaman / nerede", okur kimliği boş durumu.

## 0.21.0 — V9.2 zevk geri bildirimi
"Bana göre değil" + neden (yazar / tür / konu / yalnızca bu kitap), cihazda öğrenen ceza katmanı, "İlgimi çeker", öneri denetimi (kör liste).

## 0.20.0 — V9.1
Öneri motoru v2 (Türk okur tanınırlığı, aynı eser birleştirme, düşük puan düzeltmesi), çok adımlı geri al, arayüz düzeltmeleri.

## 0.19.0 — V5–V9
Veri güvenliği ve otomatik yedek (V5), kişisel kütüphane: raflar, alıntılar, okuma tarihleri, ISBN (V6), okuma içgörüleri ve "Yılım" (V7), çocuk güvenliği ve gizlilik (V8), AAB, hız, çökme günlüğü, mağaza metinleri (V9).

## 0.14.0 — V1–V4
Katalog kapsamı ve arama (V1), öneri ve tahmin motoru v3 (V2), alışkanlık döngüsü: hedef, widget, akıllı hatırlatma (V3), tasarım, erişilebilirlik, tablet, targetSdk 36 (V4); gerçek okur verisiyle öneri motoru (EASE, Open Library CC0).
