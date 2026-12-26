"""V18 model yarışı (KARARLAR #105): eğitim okurlarından farklı işbirlikçi filtreleme tabloları kurar.

Okur ayrımı tools/okurveri/README.md ile aynı (sha1 % 5: 0 test, 1 doğrulama). Modeller:
  rp3 <alfa> <beta> <liste_ag> <yazar_ag>   RP3β grafik yürüyüşü (Paudel ve ark. 2016)
  ease                                      EASE (es_listeleme.ease, uygulamadaki ayarlar)
  okur_sayisi[_son]                         Popülerlik tabanı: her kitabı okuyan okur sayısı (kişiselleştirme yok).
                                            _son → app/src/test/resources/okur_sayisi_ol.json.gz (GercekOkurTest tabanı)
Ad "_son" ile biterse test hariç herkesle kurulur (uygulamaya girecek tablo), yoksa yalnız eğitim okurlarıyla.
Çıktı <veri>/m_<ad>/coread_ol.json.gz; deste tablosu <veri>/m_taban'dan kopyalanır. Çıktılar depoya girmez.
Kullanım: VERI=<klasör, lists.txt.gz ve m_taban içerir> python3 -I tools/okurveri/model_yarisi.py <model> [parametreler]
Gerekli: numpy (yalnız bu araç)."""
import sys, json, gzip, hashlib, pathlib, pickle, collections, shutil
import os
KOK = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(KOK / "tools/okurveri"))
import es_listeleme as E
import numpy as np

V = pathlib.Path(os.environ.get("VERI", "veri"))
PK = V / "v18_egitim.pkl"
if PK.exists():
    egitim, liste_eg, tum_test, val = pickle.load(open(PK, "rb"))
else:
    K = KOK / "tools/okurveri"
    eslesme = json.load(open(K / "olwork_katalog.json", encoding="utf-8"))
    baski = json.load(open(K / "baski_eser.json", encoding="utf-8"))
    liste = []
    tum = E.okurlar(str(V / "lists.txt.gz"), eslesme, liste, baski)
    h = lambda u: int(hashlib.sha1(u.encode()).hexdigest(), 16) % 5
    test = {u for u in tum if h(u) == 0}; val = {u for u in tum if h(u) == 1}
    egitim = {u: v for u, v in tum.items() if u not in test and u not in val}
    liste_eg = [ks for u, ks in liste if u in egitim]
    tum_test = {u: v for u, v in tum.items() if u not in test}  # son model: test hariç herkes
    liste_tum = [ks for u, ks in liste if u not in test]
    pickle.dump((egitim, liste_eg, (tum_test, liste_tum), val), open(PK, "wb"))
    egitim, liste_eg, tum_test, val = pickle.load(open(PK, "rb"))

katalog = json.load(gzip.open(KOK / "app/src/main/assets/catalog.json.gz", "rt", encoding="utf-8"))["books"]

def matris(okur, listeler, la, ya):
    kitaplar = sorted({b for v in okur.values() for b in v})
    ix = {b: i for i, b in enumerate(kitaplar)}
    satir = [(ks, 1.0) for ks in okur.values()] + [(ks, la) for ks in listeler]
    if ya > 0:
        yz = collections.defaultdict(list)
        for b in katalog:
            if b["id"] in ix: yz[b["author"]].append(b["id"])
        satir += [(ks, ya) for ks in yz.values()]
    X = np.zeros((len(satir), len(kitaplar)), dtype=np.float32); w = np.zeros(len(satir), dtype=np.float32)
    for r, (ks, a) in enumerate(satir):
        for b in ks[:300]:
            if b in ix: X[r, ix[b]] = 1
        w[r] = a
    return kitaplar, X, w

def rp3(okur, listeler, alfa=1.0, beta=0.5, la=1.0, ya=0.0):
    kitaplar, X, w = matris(okur, listeler, la, ya)
    Xw = X * w[:, None]
    Pui = Xw / np.maximum(Xw.sum(1, keepdims=True), 1e-9)          # okur → kitap
    Piu = (Xw / np.maximum(Xw.sum(0, keepdims=True), 1e-9)).T       # kitap → okur
    W = Piu @ Pui
    if alfa != 1.0: W = np.power(W, alfa)
    pop = Xw.sum(0)
    W = W / np.power(np.maximum(pop, 1e-9), beta)[None, :]
    np.fill_diagonal(W, 0)
    return kitaplar, W

def tablo(kitaplar, W, k=100):
    out = {}
    for i, a in enumerate(kitaplar):
        s = np.argsort(-W[i])[:k]
        v = [(kitaplar[j], float(W[i, j])) for j in s if W[i, j] > 0]
        if v: out[a] = v
    ilk = sorted(v[0][1] for v in out.values())
    c = 0.42 / ilk[len(ilk) // 2]
    return {a: [[b, round(s * c, 5)] for b, s in v] for a, v in sorted(out.items())}

def yaz(ad, items, n):
    d = V / ("m_" + ad); d.mkdir(exist_ok=True)
    with gzip.open(d / "coread_ol.json.gz", "wt", encoding="utf-8") as f:
        json.dump({"version": 1, "readers": n, "method": ad, "items": items}, f, separators=(",", ":"))
    shutil.copy(V / "m_taban/coread_ol_kosinus.json.gz", d / "coread_ol_kosinus.json.gz")
    print(ad, "komşulu", len(items))

if __name__ == "__main__":
    ad = sys.argv[1]; p = [float(x) for x in sys.argv[2:]]
    okur, lst = (egitim, liste_eg) if not ad.endswith("_son") else tum_test
    if ad.startswith("okur_sayisi"):
        say = collections.Counter(b for ks in okur.values() for b in set(ks))
        hedef = KOK / "app/src/test/resources/okur_sayisi_ol.json.gz" if ad.endswith("_son") else V / "okur_sayisi_egitim.json.gz"
        with gzip.open(hedef, "wt", encoding="utf-8") as f:
            json.dump({"version": 1, "readers": len(okur), "counts": dict(sorted(say.items()))}, f, separators=(",", ":"))
        print(ad, len(okur), "okur,", len(say), "kitap →", hedef)
    elif ad.startswith("rp3"):
        kit, W = rp3(okur, lst, *p)
        yaz(ad, tablo(kit, W), len(okur))
    elif ad.startswith("ease"):
        it = E.ease(okur, lst, 100, *p) if p else E.ease(okur, lst, 100)
        yaz(ad, it, len(okur))
