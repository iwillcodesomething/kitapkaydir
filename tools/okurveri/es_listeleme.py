#!/usr/bin/env python3
"""Open Library okur listelerinden (CC0) eş-listeleme komşuları üretir (KARARLAR #60).

Girdi: ol_dump_lists_latest.txt.gz (https://openlibrary.org/data/, CC0) ve olwork_katalog.json
(Open Library eser kimliği → katalog kimliği; Wikidata P648 ve katalogdaki ol: kimliklerinden).
Çıktı: app/src/main/resources/coread_ol.json.gz — kitap başına en çok K komşu, kosinüs benzerliği.
Ham döküm depoya girmez; yalnız türetilmiş komşu tablosu girer. Çalışma zamanında ağ yoktur.

Kullanım: python3 tools/okurveri/es_listeleme.py lists.txt.gz [--min-co 2] [--k 40]
"""
import argparse, collections, gzip, hashlib, json, math, pathlib

KOK = pathlib.Path(__file__).resolve().parents[2]

def okurlar(dokum, eslesme):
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
        for s in d.get("seeds", []):
            k = s.get("key", "") if isinstance(s, dict) else str(s)
            if k.startswith("/works/") and k[7:] in eslesme:
                okur[u].add(eslesme[k[7:]])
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

def test_okuru(u):
    """Değerlendirme için ayrılan okurlar (yaklaşık %20); modele girmezler."""
    return int(hashlib.sha1(u.encode()).hexdigest(), 16) % 5 == 0

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("dokum")
    ap.add_argument("--min-co", type=int, default=3)
    ap.add_argument("--k", type=int, default=40)
    a = ap.parse_args()
    eslesme = json.load(open(KOK / "tools/okurveri/olwork_katalog.json", encoding="utf-8"))
    tum = okurlar(a.dokum, eslesme)
    test = [v for u, v in sorted(tum.items()) if test_okuru(u)]
    okur = {u: v for u, v in tum.items() if not test_okuru(u)}
    items = komsular(okur, a.min_co, a.k)
    # Test okurları (adsız, yalnız katalog kimlikleri; kaynak CC0) CI'daki gerçek okur testine gider.
    with gzip.open(KOK / "app/src/test/resources/okurlar_ol_test.json.gz", "wt", encoding="utf-8") as f:
        json.dump({"source": "Open Library lists dump (CC0)", "readers": [r for r in test if len(r) >= 5]}, f, ensure_ascii=False, separators=(",", ":"))
    model = {"version": 1, "source": "Open Library lists dump (CC0), https://openlibrary.org/data/",
             "readers": len(okur), "minCoListers": a.min_co, "items": items}
    hedef = KOK / "app/src/main/resources/coread_ol.json.gz"
    with gzip.open(hedef, "wt", encoding="utf-8") as f:
        json.dump(model, f, ensure_ascii=False, separators=(",", ":"), sort_keys=True)
    print(f"test okuru {len(test)} (≥5 kitap: {sum(1 for r in test if len(r) >= 5)}), model okuru {len(okur)}, komşulu kitap {len(items)}, çift {sum(len(v) for v in items.values()) // 2} → {hedef.name} {hedef.stat().st_size} bayt")

if __name__ == "__main__":
    main()
