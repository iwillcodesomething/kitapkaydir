# KitapKaydır tasarım dili (V9.3)

Kısa, sıcak, kâğıt tonlu. Kitap kapakları öne çıkar, arayüz geri planda kalır. Bu belge kod ile birlikte yürür:
renkler ve yazı tipleri `ui/theme/Theme.kt`, boşluklar `ui/theme/Tasarim.kt`; `TasarimTaramaTest` ve
`ArayuzTaramaTest` kuralları her CI'da denetler (KARARLAR #87).

## 1. Renk
- Açık tema: kâğıt zemin (`#FBF6EE`), mürekkep mavisi birincil (`#1F4E5F`), kiremit ikincil (`#A84F37`), yeşil üçüncül.
  Koyu tema aynı rollerin karşılıkları. Bütün metin çiftleri WCAG AA ≥ 4,5:1 (`ErisilebilirlikTest`).
- Ekran ve bileşen kodunda ham renk (`Color(0x…)`) yok; renk `MaterialTheme.colorScheme` rollerinden gelir.
  İstisnalar: okuma oturumunun karanlık odası (`SessionScreen`, bilinçli olarak temadan bağımsız) ve kitap kapağının
  tür rengi (`Category.color`).
- Kaydırma yönlerinin anlam renkleri `LocalSwipeColors` (okudum yeşil, okumadım gri, istiyorum mavi, emin değilim hardal).

## 2. Yazı
- Başlıklar serif (display, headline, titleLarge), gövde ve etiketler sans. Ölçek `AppTypography`.
- Kitap adı kelimeyi ortadan bölmez: dar alanda `WholeWordText` (gerekirse %20'ye kadar küçülür, yine sığmazsa tek satırda
  üç nokta). Yazar adı tek satır, üç noktayla.
- Metin hiçbir düzende kesilmez: ya sarar ya üç noktayla biter ya da kaydırılabilir bir alandadır.

## 3. Boşluk (4dp ızgara)
| Belirteç | dp | Kullanım |
|---|---|---|
| `Bosluk.xxs` | 2 | ince ayraç |
| `Bosluk.xs` | 4 | simge–yazı, sıkı satır |
| `Bosluk.s` | 8 | aynı gruptaki öğeler |
| `Bosluk.m` | 12 | kart içi, düğmeler arası |
| `Bosluk.l` | 16 | bölüm içi, kart iç kenarı |
| `Bosluk.kenar` | 20 | telefonda ekranın yatay kenar payı |
| `Bosluk.xl` | 24 | bölümler arası |
| `Bosluk.xxl` | 32 | büyük bölüm araları, sayfa altı |

`padding`, `PaddingValues`, `spacedBy` ve `Spacer` içinde 32dp'ye kadar ham sayı yazılmaz. Daha büyük değerler düzen
ölçüsüdür (ayraç girintisi, alt çubuk payı) ve serbesttir. Dokunma hedefi en az `Olcu.dokunma` = 48dp.

## 4. Düzen
- Telefon: tam genişlik, yatay kenar `Bosluk.kenar`. ≥ 600dp: sol gezinme rayı; sekme ve sekme dışı ekranlar en çok
  840dp, ilk açılış 640dp, ortada.
- Alçak ekranda (< 700dp yükseklik) ilk açılışın seçenek çipleri tek satırda yana kayar; sayfa aşağı kaydırma istemez.
- Sığmayan ilk açılış sayfası sert kesilmez, altta solarak biter.

## 5. Bileşenler
- **Kitap kutucuğu** (`BookTile`): kapak + ad (2 satır) + yazar (1 satır) + neden (2 satır). Önerilenler'de altında
  "İlgimi çeker" ve "Bana göre değil" simge düğmeleri (48dp, etiketli).
- **Kart**: `MaterialTheme.shapes.large`, iç kenar `Bosluk.l`.
- **Çip**: tek seçim ve çok seçimde `FilterChip`; aralık `Bosluk.s`.
- **Boş durum** (`EmptyState`): daire içinde simge, başlık, ne yapılacağını söyleyen bir cümle, varsa tek eylem.
  Boş ekran hiçbir zaman sıfırlarla dolu bırakılmaz (Önerilenler, Keşfet, Kütüphanem, Gruplar, Okur kimliği).
- **Geri al**: "Geri al (n)" düğmesi kaydırma destesinin alt sırasında.

## 6. Kapak
- Bugün: Open Library kapağı varsa o, yoksa özgün tipografik kapak (tür rengi, başlık, yazar). Tipografik kapak
  yayınevi kapaklarını taklit etmez.
- **Karar Ekrem'de:** yalnızca tipografik kapak mı, ikisi birlikte mi? (DURUM.md "Ekrem'in kararını bekleyenler".)

## 7. Ses
- Türkçe öncelikli, İngilizce tam karşılık (`L.t`). Kurumsal değil, sıcak ve kısa. Suçlayıcı dil yok ("kaçırdın" değil
  "kaldığın yerden devam").
