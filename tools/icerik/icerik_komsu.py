#!/usr/bin/env python3
"""İçerik benzerliği komşuları (V14, KARARLAR #101): eş-okuma verisinden bağımsız, kitabın kendi bilgisinden.

Girdi: app/src/main/assets/catalog.json.gz (Open Library konuları `qualitySubjects`, temalar, kategori, okur kitlesi,
dönem, yazar). Çıktı: app/src/main/resources/icerik_komsu.json.gz, sürüm 2: {"ids": [kimlik, ...], "rows": [[sıra, benzerlik×1000, ...], ...]}
(satır i, ids[i] kitabının komşuları), kitap başına en çok K komşu.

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


DURAK = set("bir ve ile ilk yılında yayımladığı yayımlanan eseri eser kitabı kitap tarafından yazılan yazdığı olan "
             "adlı için gibi en çok da de bu ilgili üzerine kurulu".split())
EKLER = ("larının", "lerinin", "ları", "leri", "nın", "nin", "nun", "nün", "ının", "inin", "unun", "ünün", "sı", "si", "su",
         "sü", "ı", "i", "u", "ü", "lar", "ler")


def aciklama_ozellikleri(b):
    """Wikidata kısa açıklamasındaki tür sözcükleri (destan, masal, trajedi, felsefi…); yazar adı ve yıllar atılır."""
    metin = (b.get("description") or "").lower()
    yazar = set(re.findall(r"\w+", (b.get("author") or "").lower()))
    out = set()
    for w in re.findall(r"[a-zçğıöşü]+", metin):
        if len(w) < 4 or w in DURAK or any(w.startswith(y[:5]) for y in yazar if len(y) >= 4):
            continue
        for e in EKLER:
            if w.endswith(e) and len(w) - len(e) >= 4:
                w = w[: -len(e)]
                break
        out.add("ac:" + w)
    return out


def kitle_cikar(b):
    """Okur kitlesi boşsa Open Library konularından (children's, juvenile, young adult) tahmin edilir; yalnız bu tabloda."""
    if b.get("audience"):
        return b["audience"]
    s = " ".join(b.get("qualitySubjects") or []).lower()
    if "children" in s or "juvenile" in s or "picture book" in s:
        return "cocuk"
    if "young adult" in s or "teen" in s:
        return "genc"
    return None


# Seri özelliği (2,0) denendi: profil-2 gizli@100 0,756 → 0,733; kapalı (KARARLAR #102).
SECENEK = {"aciklama": 0.8, "seri": 0.0, "kitle_cikar": True}


def torba(b):
    f = collections.Counter()
    for k in konu_ozellikleri(b.get("qualitySubjects")):
        f[k] = 1.0
    if SECENEK["aciklama"]:
        for k in aciklama_ozellikleri(b):
            f[k] = SECENEK["aciklama"]
    if SECENEK["seri"] and b.get("series"):
        f["s:" + b["series"]] = SECENEK["seri"]
    for i, t in enumerate(b.get("themes") or []):
        f["t:" + t] = 2.0 * (1.0 if i < 3 else 0.6)
    f["c:" + b.get("category", "")] = 1.5
    kitle = kitle_cikar(b) if SECENEK["kitle_cikar"] else b.get("audience")
    if kitle:
        f["a:" + kitle] = 1.5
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
            out[i] = [[j, round(s, 3)] for j, s in en]
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--k", type=int, default=60)
    ap.add_argument("--esik", type=float, default=0.08)
    ap.add_argument("--aciklama", type=float, default=SECENEK["aciklama"])
    ap.add_argument("--seri", type=float, default=SECENEK["seri"])
    ap.add_argument("--kitle-cikarma", type=int, default=1)
    ap.add_argument("--cikti", default=str(KOK / "app/src/main/resources/icerik_komsu.json.gz"))
    a = ap.parse_args()
    SECENEK.update(aciklama=a.aciklama, seri=a.seri, kitle_cikar=bool(a.kitle_cikarma))
    kitaplar = json.load(gzip.open(KOK / "app/src/main/assets/catalog.json.gz"))["books"]
    items = kur(kitaplar, a.k, a.esik)
    # Sürüm 2 (V16): kimlikler bir kez listelenir, komşular [sıra, benzerlik×1000] düz dizisidir; 1,1 MB → ~0,7 MB.
    ids = sorted(set(items) | {j for v in items.values() for j, _ in v})
    sira = {k: i for i, k in enumerate(ids)}
    rows = [[x for j, s in items.get(k, []) for x in (sira[j], int(round(s * 1000)))] for k in ids]
    veri = {"version": 2, "method": "tfidf-kosinus konu+aciklama+tema+kategori+kitle+donem+yazar", "k": a.k,
            "ids": ids, "rows": rows}
    with gzip.open(a.cikti, "wt", encoding="utf-8", compresslevel=9) as f:
        json.dump(veri, f, ensure_ascii=False, separators=(",", ":"))
    zayif = sum(1 for b in kitaplar if sum(1 for k in torba(b) if k.startswith(("k:", "t:", "ac:", "s:"))) < 3)
    print(f"kitap {len(kitaplar)}, komşulu {len(items)}, {pathlib.Path(a.cikti).stat().st_size // 1024} KB; "
          f"zayıf vektör (<3 konu/tema/açıklama/seri) {zayif}")


if __name__ == "__main__":
    main()
