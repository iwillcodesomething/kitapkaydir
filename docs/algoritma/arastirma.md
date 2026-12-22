# Öneri algoritması araştırması (21 Aralık 2026)

Görev: Ekrem'in "benle O KADAR alakasız kitaplar çıkıyor ki. çoğunun adını bile duymadım" şikâyetini ölçmek, nedenini
bulmak, yeni motoru kurmak. Kişisel veri (profil-2, 618 kart) yalnız yerelde kullanıldı; bu belgede yalnız toplu sayılar var.

## 1. Teşhis

| Ölçüm | Eski motor (0.19.0) |
|---|---|
| Soğuk başlangıç (3 favori + 30 deste kartı) öneri@100: Türk okurca tanınır | %53 |
| Aynı senaryoda öneri@100 tek tür payı | %59 (Harry Potter'dan sonra fantastiğe çöküş) |
| Keşfet destesi 101–300. kart: tanınır / adını duymadım | %27 / %17 |
| Deste (boş başlangıç), ilk 100 kartta bulunan okunan | 8 |
| Tam profille (29 okunan) gizlenen 9 okunanın ilk 100'de bulunma oranı | 0,578 |
| Open Library test okurları recall@100 | 0,642 |

Tanınır = Türkçe Vikipedi maddesi ayda ≥ 100 görüntülenen eser. Adını duymadım = Türkçe maddesi ayda < 5 ve Vikipedi dil
sayısı < 10.

Neden: motorun bütün ayarı Open Library okurlarıyla yapıldı (recall@100). Bu okurlar çoğunlukla İngilizce okuyor ve
kuyruktaki çocuk/genç fantastik serilerini (Savaşçı Kediler, Gölgelerin Efendisi, Aru Shah…) birlikte listeliyor. Ölçüt bu
kitapları "doğru" sayıyordu, çünkü o okurlar gerçekten okumuştu; Türk okur için tanınmıyorlar. Motorda Türkiye'ye özgü tek
sinyal yoktu: popülerlik önseli Vikipedi dil sayısı (küresel).

Doğrulama: Ekrem'in gösterilip okuduğu 28 kartın %96'sının Türkçe maddesi ayda ≥ 100 görüntüleniyor; gösterilip
okumadığı 585 kartın %48'inin. Okunanı ayırmada Türkçe görüntülenme AUC 0,82, dil sayısı 0,77.

## 2. Yöntem notu (kısa literatür)

- İşbirlikçi filtreleme: öğe-öğe kosinüs, EASE (Steck 2019), SLIM, matris ayrıştırma (PureSVD, iALS). Bu projede EASE
  zaten en iyi saf modeldi (KARARLAR #64–#69); veri İngilizce okurlardan geldiği için kaynak alan kayması var.
- Popülerlik yanlılığı ve kalibrasyon (Abdollahpouri vd.; Steck 2018): çoğu çalışma popülerliği azaltmaya çalışır; burada
  sorun tersidir, öneri hedef kitlenin (Türk okur) popülerliğine kalibre edilmemişti. Hedef alan popülerliği önsel olarak
  eklemek, alan uyarlamanın en ucuz biçimidir.
- İçerik tabanlı ve bilgi grafiği (Wikidata yazar, akım, ödül, çeviri): katalogda tema/dönem/uzunluk terimleri var; çeviri
  ilişkisi aynı eser birleştirmede kullanıldı.
- Aktif öğrenme / keşif-sömürü (kaydırma destesinde en bilgilendirici kart): deste (ReadPredictor) zaten UCB ve lojistik
  model kullanıyor; okunan bulma oranı tanınırlık önseliyle 8 → 11 (ilk 100 kart).
- Soğuk başlangıç: az sinyalde önsel baskın olmalı; eski motorda baskın önsel İngilizce okur eş-okuması olduğu için iki
  favoriden sonra tek türe çöküyordu.
- Türkiye pazarı: okul listeleri (MEB 100 Temel Eser, uygulamada `school_classics.txt`), çok yüksek çeviri payı, klasiklerin
  çok yayınevinden basılması. Türkçe Vikipedi ilgisi bunların hepsini tek sayıda yakalıyor.

## 3. Türk okur veri kaynakları

| Kaynak | Lisans | Kapsam | Kullanım |
|---|---|---|---|
| Türkçe Vikipedi görüntülenmeleri (Wikimedia Pageviews API) | CC0 | 1.782 / 3.458 eser | Kullanıldı (`turk_tanin.json.gz`) |
| Wikidata trwiki bağlantıları, etiketler | CC0 | 2.026 Q kaydı | Kullanıldı |
| Open Library Türkçe baskılar, ISBN | CC0 | 2.440 eserde Türk ISBN'i | Katalogda zaten var |
| MEB 100 Temel Eser | kamu listesi (olgu) | ~100 | Zaten var (okul klasikleri) |
| Goodreads, Book-Crossing, Amazon | yalnız akademik | — | Kullanılmadı |
| Kitapyurdu/D&R çok satanlar | ticari kullanım izni yok, ağ kapalı | — | Kullanılmadı |

Daha fazla kazanç getirebilecek veri: Türk yayınevlerinin baskı sayısı (Open Library baskı dökümünde dil = tur, 12,7 GB;
CC0) eser başına "kaç kez basıldı" sinyali verir; Wikidata kaydı olmayan 1.432 Open Library eserinin tanınırlığı şu an
bilinmiyor.

## 4. Yeni ölçüt

`TurkOkurTest` (herkese açık soğuk başlangıç senaryosu) + laboratuvarda profil-2 ölçümleri: tanınır oranı, adını duymadım
oranı, tek tür payı, gizlenen okunanları bulma, eşleşmeyen yazımlar. Open Library ölçütü gerileme koruması olarak kaldı.

## 5. Deneyler (laboratuvar; profil-2 3 tohum, OL 404 test okuru)

| Yaklaşım | Soğuk öneri tanınır | Keşfet 101–300 tanınır / duymadım | profil-2 gizli@100 | Deste okunan@100 | OL r@100 |
|---|---|---|---|---|---|
| Eski motor | 0,53 | 0,27 / 0,17 | 0,578 | 8 | 0,642 |
| + aynı eser birleştirme | 0,53 | 0,27 / 0,17 | 0,600 | 8 | 0,638 |
| + Türk önseli 2/1 | 0,72 | 0,38 | 0,644 | 9 | — |
| **+ Türk önseli 8/4 (seçilen)** | **0,95** | **0,73 / 0,00** | **0,733** | **11** | **0,611** |
| **8/4 + ilişkisiz esere %20 (son, KARARLAR #81)** | **0,95** | **0,66 / 0,00** | **0,667** | **11** | **0,617** |
| Türk önseli 12/6 | 0,97 | 0,84 | 0,756 | 11 | 0,586 |
| Türk önseli 24/12 | 0,99 | 1,00 | 0,778 | 14 | 0,508 |
| 8/4, dil sayısı terimi yok | 0,94 | 0,78 | 0,622 | 11 | 0,600 |
| 8/4 + her 20'de aynı türden ≤ 8 | 0,95 | 0,76 | 0,733 | 11 | 0,591 |

Seçim gerekçesi: 8/4 (son hâlinde profille ilişkisiz eserde %20, persona kuralları için), Türk okur ölçütlerinin kazancının büyük kısmını alıyor; daha yüksek ağırlık öneriyi yalnızca en
ünlülere daraltıyor ve İngilizce okur ölçütünü hızla düşürüyor. Kesin karar Ekrem'in kör listesiyle (aşama 6).

## 6. Kör liste 1 sonucu (22 Aralık 2026)

| | Eski motor (15) | Yeni motor (15) |
|---|---|---|
| Alakasız | 14 | 9 |
| Tanıyorum | 1 | 5 |
| Okudum | 0 | 1 |
| İlgimi çeker | 0 | 0 |

Okuma: yeni motor tanınan kitap getiriyor ama zevke uyan kitap getirmiyor. Liste, 3 favori ve 30 kartlık zayıf bir
profille üretildi; Ekrem'in gerçek puanları (22.12 yedeği) gösterdi ki en güçlü terim (eş-okuma) düşük puanı olumlu
sayıyordu (KARARLAR #82). Sıradaki iş zevk modeli: puanlı yedekle 5★ gizleme ölçütü CI dışı kişisel kapı, "alakasız"
yanıtlarının tema/yazar düzeyinde öğrenilmesi, ünlü ama zevke uzak klasiklerin (Şehnâme, Mantıku't-Tayr) tanınırlık
önselinden ayrılması.

## 7. Zevk modeli denemesi (22 Aralık 2026, KARARLAR #84)

| Ayar | 5★ gizli ilk 100 | 1★ gizli medyan sıra | Kör alakasız ilk 100 | Yarısı "ilgimi çekmedi" verilince kalan |
|---|---|---|---|---|
| PR #32 motoru | 13/14 | 310 | 17/23 | 10/23 |
| + zevk modeli ×1 | 12/14 | 271 | 17/23 | 9/23 |
| + zevk modeli ×2 | 11/14 | 249 | 15/23 | 8/23 |
| + zevk modeli ×4 | 10/14 | 232 | 12/23 | 7/23 |
| katı ilişki kapısı | 12/14 | 218 | 16/23 | — |

Sonuç: Bu veriyle zevk modeli sevilen kitapları bulmayı bozuyor, alakasızı azaltma kazancı küçük. Bağlanmadı. En güçlü
zevk sinyali uygulamanın kendi "ilgimi çekmedi" yanıtı: motor bundan zaten öğreniyor. Daha fazla kazanç için gereken veri:
okurun "ilgimi çeker" yanıtları (kör listede hiç yoktu) ve Türk okurların eş-okuma verisi (uygulamanın isteğe bağlı
anonim eş-okuma katkısı; ticari lisanslı başka Türkçe kaynak bulunamadı).
