# Okur verisi araçları (Open Library, CC0)

Ham dökümler depoya girmez; yalnız türetilmiş tablolar girer. Çalışma zamanında ağ yoktur.

| Araç | Ne yapar |
|---|---|
| `es_listeleme.py` | Liste dökümünden uygulamanın eş-okuma tablolarını kurar (EASE: öneriler, kosinüs: kart destesi) ve test okurlarını yazar (`okurlar_ol_test.json.gz`). |
| `dogrulama_modeli.py` | Ayar denemeleri için: doğrulama okurlarını ayırır, tabloları onlarsız kurar (çıktı depoya girmez). |
| `olwork_katalog.json`, `baski_eser.json` | Open Library eser/baskı kimliği → katalog kimliği eşlemesi. |

## Okur ayrımı
`sha1(kullanıcı) % 5`: 0 → test (CI kapısı, modele hiç girmez), 1 → doğrulama (yalnız denemelerde), diğerleri → eğitim.
Uygulamadaki model test dışındaki bütün okurlarla eğitilir; bu yüzden doğrulama okurları uygulama modeliyle
ölçülemez (sızıntı: recall@100 0,82 görünür).

## Ayar yaparken
1. `dogrulama_modeli.py` ile tabloları kur, motoru bu tablolarla doğrulama okurlarında ölç (gizli %20, tohum 1000 + i,
   GercekOkurTest ile aynı kurgu).
2. Kazanan ayarı uygulama modeliyle test okurlarında, Türk okur kapılarında (`TurkOkurTest`), personalarda ve Ekrem'in
   yedeğinde (5★ gizli bulma) doğrula. Doğrulamada kazanıp testte kazanmayan ayar bağlanmaz (KARARLAR #98).

Dökümler: `https://openlibrary.org/data/ol_dump_lists_latest.txt.gz` (liste), okuma günlüğü
(`ol_dump_reading-log_latest.txt.gz`) okur kimliği içermez, eş-okuma için kullanılamaz.
