#!/usr/bin/env python3
"""İçerik benzerliği komşuları (V14, KARARLAR #101): eş-okuma verisinden bağımsız, kitabın kendi bilgisinden.

Girdi: app/src/main/assets/catalog.json.gz (Open Library konuları `qualitySubjects`, temalar, kategori, okur kitlesi,
dönem, yazar). Çıktı: app/src/main/resources/icerik_komsu.json.gz, eş-okuma tablosuyla aynı biçim
({"items": {kimlik: [[komşu, benzerlik], ...]}}), kitap başına en çok K komşu.

Yöntem: her kitap bir özellik torbası. Konular küçük harfe çevrilip "--", ",", " - " ile parçalanır; dil/çeviri/baskı
gibi içerik söylemeyen konular atılır. "Reading Level-Grade N" okul düzeyi kovasına çevrilir (yaş sinyali). Temalar 2,
kategori ve okur kitlesi 1,5, yazar 1 ağırlıklı. TF-IDF + kosinüs. Yazarın kendi kitapları komşu olabilir (aynı yazarı
seven için doğal), ama yazar özelliği tek başına benzerlik yaratmasın diye ağırlığı düşük.
Çalışma zamanında ağ yoktur. Gerekli: yalnız Python standart kitaplığı.

Kullanım: python3 tools/icerik/icerik_komsu.py [--k 60] [--esik 0.08]
"""
import argparse, collections, gzip, json, math, pathlib, re

KOK = pathlib.Path(__file__).resolve().parents[2]

GURULTU = re.compile(
    r"(language materials|translations?( into| from)|large type|new york times|staff picks|accelerated reader|"
    r"^fiction$|^novel$|^roman$|^romans?$|^romans, nouvelles|^general$|^literature$|^ficci[oó]n$|^novela$|"
    r"long now manual|internet archive|^in library$|protected daisy|accessible book|^spanish$|^english$|"
    r"^german$|^french$|^juvenile works$|^juvenile literature$|^textbooks?$|^collection:|^series:|^nyt:|"
    r"reviewed|bestseller|^award:|^place:|^person:|^time:)")
DUZEY = re.compile(r"reading level-grade (\d+)")
ESANLAM = [(re.compile(r"\bfiction\b"), ""), (re.compile(r"\bin fiction\b"), ""), (re.compile(r"\bjuvenile\b"), "juvenile"),
           (re.compile(r"\s+"), " ")]


def konu_ozellikleri(konular):
    out = collections.Counter()
    for k in konular or []:
        k = k.lower().strip()
        m = DUZEY.search(k)
        if m:
            g = int(m.group(1))
            out["düzey:" + ("ilk" if g <= 4 else "orta" if g <= 8 else "lise")] += 1
            continue
        for parca in re.split(r"\s*(?:--|,| - |\(|\))\s*", k):
            p = parca.strip(" .")
            if not p or GURULTU.search(p) or len(p) < 3:
                continue
            for r, y in ESANLAM:
                p = r.sub(y, p).strip()
            if len(p) >= 3:
                out["k:" + p] = 1
    return out


def donem(yil):
    if not yil:
        return None
    return "d:<1800" if yil < 1800 else "d:19" if yil < 1900 else "d:1900" if yil < 1950 else "d:1950" if yil < 2000 else "d:2000"


def torba(b):
    f = collections.Counter()
    for k in konu_ozellikleri(b.get("qualitySubjects")):
        f[k] = 1.0
    for i, t in enumerate(b.get("themes") or []):
        f["t:" + t] = 2.0 * (1.0 if i < 3 else 0.6)
    f["c:" + b.get("category", "")] = 1.5
    if b.get("audience"):
        f["a:" + b["audience"]] = 1.5
    d = donem(b.get("year"))
    if d:
        f[d] = 0.7
    f["y:" + b.get("author", "")] = 1.0
    return f


def kur(kitaplar, k=60, esik=0.08):
    torbalar = {b["id"]: torba(b) for b in kitaplar}
    df = collections.Counter(o for t in torbalar.values() for o in t)
    n = len(torbalar)
    # Çok seyrek (yalnız 1 kitapta) ve çok yaygın (kitapların %30'undan fazlasında) özellikler bilgi taşımaz.
    vek = {}
    for i, t in torbalar.items():
        v = {o: w * math.log(n / df[o]) for o, w in t.items() if 2 <= df[o] <= 0.3 * n or o.startswith(("c:", "a:", "t:"))}
        nn = math.sqrt(sum(x * x for x in v.values())) or 1.0
        vek[i] = {o: x / nn for o, x in v.items()}
    ters = collections.defaultdict(list)
    for i, v in vek.items():
        for o, x in v.items():
            ters[o].append((i, x))
    out = {}
    for i, v in vek.items():
        skor = collections.defaultdict(float)
        for o, x in v.items():
            for j, y in ters[o]:
                if j != i:
                    skor[j] += x * y
        en = sorted(((j, s) for j, s in skor.items() if s >= esik), key=lambda p: -p[1])[:k]
        if en:
            out[i] = [[j, round(s, 4)] for j, s in en]
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--k", type=int, default=60)
    ap.add_argument("--esik", type=float, default=0.08)
    ap.add_argument("--cikti", default=str(KOK / "app/src/main/resources/icerik_komsu.json.gz"))
    a = ap.parse_args()
    kitaplar = json.load(gzip.open(KOK / "app/src/main/assets/catalog.json.gz"))["books"]
    items = kur(kitaplar, a.k, a.esik)
    veri = {"version": 1, "method": "tfidf-kosinus konu+tema+kategori+kitle+donem+yazar", "k": a.k, "items": items}
    with gzip.open(a.cikti, "wt", encoding="utf-8", compresslevel=9) as f:
        json.dump(veri, f, ensure_ascii=False, separators=(",", ":"))
    print(f"kitap {len(kitaplar)}, komşulu {len(items)}, {pathlib.Path(a.cikti).stat().st_size // 1024} KB")


if __name__ == "__main__":
    main()
