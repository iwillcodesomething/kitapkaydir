#!/usr/bin/env python3
"""Open Library okur listelerinden (CC0) eş-listeleme komşuları üretir (KARARLAR #60).

Girdi: ol_dump_lists_latest.txt.gz (https://openlibrary.org/data/, CC0) ve olwork_katalog.json
(Open Library eser kimliği → katalog kimliği; Wikidata P648 ve katalogdaki ol: kimliklerinden).
Çıktı: app/src/main/resources/coread_ol.json.gz (öneriler, EASE) ve coread_ol_kosinus.json.gz (kart destesi,
kosinüs) — kitap başına en çok K komşu.
Yöntem (KARARLAR #64, #65): EASE (Steck 2019, kapalı biçimli doğrusal oto-kodlayıcı); satırlar eğitim okurları,
onların tek tek listeleri (2 kat ağırlıklı) ve yazar satırları (15 kat); λ=50 ve λ=600 çözümlerinin karışımı, kitap başına 100 komşu. Satır başına yalnız pozitif en güçlü
K ağırlık tutulur. Ayar, test okurlarından ayrı bir doğrulama kümesinde yapıldı (tools/okurveri/README.md).
Ham döküm depoya girmez; yalnız türetilmiş komşu tablosu girer. Çalışma zamanında ağ yoktur.
Gerekli: numpy (yalnız bu araç; uygulama değil).

Kullanım: python3 tools/okurveri/es_listeleme.py lists.txt.gz [--min-co 3] [--k 40]
"""
import argparse, collections, gzip, hashlib, json, math, pathlib

KOK = pathlib.Path(__file__).resolve().parents[2]

def okurlar(dokum, eslesme, listeler=None, baski=None):
    """baski: Open Library baskı → eser eşlemesi (OL…M → OL…W); verilirse baskı tohumları da sayılır."""
    okur = collections.defaultdict(set)
    for satir in gzip.open(dokum, "rt", encoding="utf-8"):
        p = satir.split("\t", 4)
        if len(p) < 5:
            continue
        try:
            d = json.loads(p[4])
        except ValueError:
            continue
        u = p[1].split("/lists/")[0]
        bu = set()
        for s in d.get("seeds", []):
            k = s.get("key", "") if isinstance(s, dict) else str(s)
            if k.startswith("/works/") and k[7:] in eslesme:
                bu.add(eslesme[k[7:]])
            elif baski and k.startswith("/books/") and baski.get(k[7:]) in eslesme:
                bu.add(eslesme[baski[k[7:]]])
        okur[u] |= bu
        if listeler is not None and len(bu) >= 2:
            listeler.append((u, sorted(bu)))
    return {u: sorted(v) for u, v in okur.items() if len(v) >= 2}

def komsular(okur, min_co, k):
    n = collections.Counter(); ci = collections.Counter()
    for ks in okur.values():
        ks = sorted(ks[:300])
        n.update(ks)
        for i in range(len(ks)):
            for j in range(i + 1, len(ks)):
                ci[(ks[i], ks[j])] += 1
    out = collections.defaultdict(list)
    for (a, b), c in ci.items():
        if c < min_co:
            continue
        s = c / math.sqrt(n[a] * n[b])
        out[a].append((b, s)); out[b].append((a, s))
    return {a: [[b, round(s, 4)] for b, s in sorted(v, key=lambda x: (-x[1], x[0]))[:k]] for a, v in sorted(out.items())}

def ease(okur, liste_satirlari, k, lam=50.0, liste_agirlik=2.0, yazar_agirlik=15.0, lam_genis=600.0):
    """EASE: B = I - P·diag(1/diag P), P = (XᵀX + λI)⁻¹; X okur satırları, ağırlıklı liste satırları ve
    yazar satırları (aynı yazarın kataloğdaki eserleri bir satır; yan bilgi, KARARLAR #65)."""
    import numpy as np
    kitaplar = sorted({b for v in okur.values() for b in v})
    ix = {b: i for i, b in enumerate(kitaplar)}; n = len(kitaplar)
    def gram(satirlar):
        X = np.zeros((len(satirlar), n))
        for r, ks in enumerate(satirlar):
            for b in ks[:300]:
                if b in ix: X[r, ix[b]] = 1
        return X.T @ X
    katalog = json.load(gzip.open(KOK / "app/src/main/assets/catalog.json.gz", "rt", encoding="utf-8"))
    yazar = collections.defaultdict(list)
    for b in (katalog["books"] if isinstance(katalog, dict) else katalog):
        if b["id"] in ix:
            yazar[b["author"]].append(b["id"])
    G = gram(list(okur.values())) + liste_agirlik * gram(liste_satirlari) + yazar_agirlik * gram(list(yazar.values()))
    def cozum(l):
        P = np.linalg.inv(G + l * np.eye(n))
        B = -P / np.diag(P); np.fill_diagonal(B, 0)
        return B / np.abs(B).max()
    # İki düzenlileştirme karışımı (KARARLAR #69): λ=50 ilk sıraları, λ=600 ilk 100'ü güçlendirir.
    B = cozum(lam) + cozum(lam_genis)
    out = {}
    for i, a in enumerate(kitaplar):
        sira = np.argsort(-B[i])[:k]
        out[a] = [(kitaplar[j], float(B[i, j])) for j in sira if B[i, j] > 0]
    # Ölçek: ilk komşunun ortanca puanı eski kosinüs tablosunun ortancasına (0,42) hizalanır; öneri motoru
    # puanı okur başına normalleştirir, ama kart sıralayıcı (ReadPredictor) mutlak puanı kullanır.
    ilk = sorted(v[0][1] for v in out.values() if v)
    c = 0.42 / ilk[len(ilk) // 2]
    return {a: [[b, round(s * c, 4)] for b, s in v] for a, v in sorted(out.items()) if v}

def test_okuru(u):
    """Değerlendirme için ayrılan okurlar (yaklaşık %20); modele girmezler."""
    return int(hashlib.sha1(u.encode()).hexdigest(), 16) % 5 == 0

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("dokum")
    ap.add_argument("--min-co", type=int, default=3)
    ap.add_argument("--k", type=int, default=40, help="kosinüs (deste) tablosunda kitap başına komşu")
    ap.add_argument("--k-ease", type=int, default=100, help="EASE (öneri) tablosunda kitap başına komşu")
    a = ap.parse_args()
    eslesme = json.load(open(KOK / "tools/okurveri/olwork_katalog.json", encoding="utf-8"))
    # Baskı tohumları (listelerin yarısından çoğu baskıya işaret eder) eser kimliğine çevrilir: baski_eser.json,
    # Open Library editions dökümünden (CC0) yalnız katalogdaki eserlerin baskıları (KARARLAR #68).
    baski = json.load(open(KOK / "tools/okurveri/baski_eser.json", encoding="utf-8"))
    liste = []
    tum = okurlar(a.dokum, eslesme, liste, baski)
    # Kart destesi tablosu #61'deki gibi yalnız eser tohumlarıyla kurulur (deste ölçümleri bu tabloyla doğrulandı).
    tum_eser = okurlar(a.dokum, eslesme)
    okur_eser = {u: v for u, v in tum_eser.items() if not test_okuru(u)}
    test = [v for u, v in sorted(tum.items()) if test_okuru(u)]
    okur = {u: v for u, v in tum.items() if not test_okuru(u)}
    # Test okurları (adsız, yalnız katalog kimlikleri; kaynak CC0) CI'daki gerçek okur testine gider.
    with gzip.open(KOK / "app/src/test/resources/okurlar_ol_test.json.gz", "wt", encoding="utf-8") as f:
        json.dump({"source": "Open Library lists dump (CC0)", "readers": [r for r in test if len(r) >= 5]}, f, ensure_ascii=False, separators=(",", ":"))
    tablolar = {
        # Öneriler ("ne okuyacağın"): EASE (KARARLAR #64, #65).
        "coread_ol.json.gz": ("ease", ease(okur, [ks for u, ks in liste if u in okur], a.k_ease)),
        # Kart destesi ("okumuş olabileceklerin"): kosinüs eş-listeleme (KARARLAR #60, #61).
        "coread_ol_kosinus.json.gz": ("kosinus", komsular(okur_eser, a.min_co, a.k)),
    }
    for ad, (yontem, items) in tablolar.items():
        model = {"version": 1, "source": "Open Library lists dump (CC0), https://openlibrary.org/data/",
                 "readers": len(okur if yontem == "ease" else okur_eser), "method": yontem, "items": items}
        if yontem == "kosinus":
            model["minCoListers"] = a.min_co
            del model["method"]
        hedef = KOK / "app/src/main/resources" / ad
        with gzip.open(hedef, "wt", encoding="utf-8") as f:
            json.dump(model, f, ensure_ascii=False, separators=(",", ":"), sort_keys=True)
        print(f"{ad}: {yontem}, model okuru {model['readers']}, komşulu kitap {len(items)}, kenar {sum(len(v) for v in items.values())}, {hedef.stat().st_size} bayt")
    print(f"test okuru {len(test)} (≥5 kitap: {sum(1 for r in test if len(r) >= 5)})")

if __name__ == "__main__":
    main()
