#!/usr/bin/env python3
"""Doğrulama modeli (V12, KARARLAR #96–#98): motor ayarlarını test okurlarına aşırı uydurmadan denemek için.

Open Library liste dökümünden (CC0) okurları es_listeleme.py ile aynı karma kuralıyla ayırır: test (sha1 % 5 == 0,
CI'daki okurlar_ol_test.json.gz ile aynı okurlar), doğrulama (sha1 % 5 == 1) ve eğitim (geri kalanı). EASE ve kosinüs
eş-okuma tablolarını yalnız eğitim okurlarıyla kurar, doğrulama okurlarını yazar. Çıktı depoya girmez: motor
ayarları önce bu modelle doğrulama okurlarında seçilir, sonra uygulamadaki modelle test okurlarında (CI) doğrulanır.

Kullanım: python3 -I tools/okurveri/dogrulama_modeli.py <döküm> <çıktı_klasörü> [lam] [lam_genis] [liste_ag] [yazar_ag] [k] [evet/hayir]
Çıktı: <klasör>/coread_ol.json.gz, coread_ol_kosinus.json.gz, dogrulama.json (okur başına katalog kimlikleri).
Gerekli: numpy (yalnız bu araç)."""
import sys, json, gzip, hashlib, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import es_listeleme as E

dokum, cikti = sys.argv[1], pathlib.Path(sys.argv[2])
lam = float(sys.argv[3]) if len(sys.argv) > 3 else 50.0
lamg = float(sys.argv[4]) if len(sys.argv) > 4 else 600.0
la = float(sys.argv[5]) if len(sys.argv) > 5 else 2.0
ya = float(sys.argv[6]) if len(sys.argv) > 6 else 15.0
k = int(sys.argv[7]) if len(sys.argv) > 7 else 100
dogrulama = (sys.argv[8] if len(sys.argv) > 8 else "evet") == "evet"

K = pathlib.Path(__file__).resolve().parent
eslesme = json.load(open(K / "olwork_katalog.json", encoding="utf-8"))
baski = json.load(open(K / "baski_eser.json", encoding="utf-8"))
liste = []
tum = E.okurlar(dokum, eslesme, liste, baski)
def h(u): return int(hashlib.sha1(u.encode()).hexdigest(), 16) % 5
test = {u for u in tum if h(u) == 0}
val = {u for u in tum if h(u) == 1} if dogrulama else set()
egitim = {u: v for u, v in tum.items() if u not in test and u not in val}
cikti.mkdir(parents=True, exist_ok=True)
if dogrulama:
    json.dump([tum[u] for u in sorted(val) if len(tum[u]) >= 5], open(cikti / "dogrulama.json", "w"))
items = E.ease(egitim, [ks for u, ks in liste if u in egitim], k, lam=lam, liste_agirlik=la, yazar_agirlik=ya, lam_genis=lamg)
tum_eser = E.okurlar(dokum, eslesme)
okur_eser = {u: v for u, v in tum_eser.items() if u not in test and u not in val}
kos = {"version": 1, "source": "Open Library lists dump (CC0)", "readers": len(okur_eser), "minCoListers": 3, "items": E.komsular(okur_eser, 3, 40)}
with gzip.open(cikti / "coread_ol_kosinus.json.gz", "wt", encoding="utf-8") as f:
    json.dump(kos, f, separators=(",", ":"), sort_keys=True)
model = {"version": 1, "source": "Open Library lists dump (CC0)", "readers": len(egitim), "method": "ease", "items": items}
with gzip.open(cikti / "coread_ol.json.gz", "wt", encoding="utf-8") as f:
    json.dump(model, f, separators=(",", ":"), sort_keys=True)
print(f"okur {len(tum)} test {len(test)} doğrulama {len(val)} eğitim {len(egitim)} komşulu {len(items)}")
