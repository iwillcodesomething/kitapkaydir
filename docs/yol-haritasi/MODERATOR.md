# Moderatör protokolü

Sohbetteki Claude "moderatör"dür: kod yazmaz, ajana görev verir, sonucu kabul ölçütlerine göre denetler.
Sohbet uzayıp ayrıntılar unutulsa bile bu dosya + `DURUM.md` ile kaldığı yerden devam eder.

## Döngü (her sürüm için)

1. `docs/DURUM.md`'yi oku → sıradaki sürüm ve açık Ekrem kararları.
2. Ajanı aşağıdaki **görev şablonuyla** başlat (arka planda).
3. Ajan bitince denetle:
   - PR açık mı, CI yeşil mi (REST ile kendin bak, ajanın sözüne güvenme).
   - Ön sürümdeki raporları indir; V<n>.md kabul ölçütü tablosundaki her satırı ölçülen değerle karşılaştır.
   - Eşik gevşetilmiş, test atlanmış (`@Ignore`, koşul eklenmiş) ya da simülasyon kuralı değişmiş mi — `git diff` ile bak.
   - DURUM.md, KARARLAR.md, `docs/surumler/V<n>.md` güncellenmiş mi.
4. Eksik varsa aynı ajana (SendMessage) ya da yeni ajana **yalnızca eksikleri** içeren düzeltme görevi ver.
5. Tamamsa Ekrem'e kısa rapor: ölçüm tablosu, PR bağlantısı, onun yapacakları. Bir sonraki sürüme geç
   (önceki PR birleşmemişse yığılmış dal).

## Görev şablonu

```
KitapKaydır deposunda V<n> sürümünü geliştir.

Depo: /home/claude/kitapkaydir (iwillcodesomething/kitapkaydir). Önce şunları sırayla oku ve uy:
CLAUDE.md, docs/DURUM.md, docs/KARARLAR.md, docs/yol-haritasi/README.md, docs/yol-haritasi/V<n>.md.

Dal: v<n>, taban: <main | v<n-1>>.
V<n>.md'deki her kabul ölçütünü CI'da yeşile getir. Eşik düşürme, test atlama, simülasyon kuralını motor lehine
değiştirme yasak; zorunlu kalırsa KARARLAR.md'ye gerekçe yaz ve raporda açıkça söyle.
Dış hesap gerektiren işleri taklit etme; "Ekrem'in yapacakları"na yaz.
Bitirirken CLAUDE.md §6'daki sırayı eksiksiz uygula ve PR aç (birleştirme).
Commit sonuna şu satırları ekle: <atıf satırları>
PR açıklaması sonuna: <atıf satırları>

Son mesajında yalnızca şunu ver: PR bağlantısı; kabul ölçütü tablosu (hedef / ölçülen / durum);
karşılanamayan ölçütler ve nedeni; Ekrem'in yapacakları; KARARLAR.md'ye eklenen satırlar.
```
