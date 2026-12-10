"""V3.5 kanon kaynaklarını indirir ve ham anlık görüntüyü `kaynak/` altına yazar (yalnızca veri hattında, elle çalışır).

Uygulama çalışma zamanında ağa çıkmaz; bu betik derleme öncesi bir kez koşar, çıktısı depoya işlenir. Her anlık
görüntü dosyası kaynağın adresini, erişim tarihini ve (Wikidata için) sorgunun tam metnini taşır; böylece her liste
üyeliği kaynağa kadar izlenebilir. `kanon.py` yalnızca bu dosyaları okur, ağ kullanmaz.

Kaynaklar:
- Wikidata (CC0): ödül kazanan/aday eserler ve kanon listeleri (P166 ödül, P1411 aday, P1343 kaynakça).
- İş Bankası Kültür Yayınları dizi sayfaları (dizideki eser adı + yazar).
- BKM Kitap "en çok satan / en çok okunan" listeleri (sıra, eser adı, yazar).
- İngilizce Vikipedi "List of best-selling books" (ham vikimetin).

Kullanım: python3 tools/catalog/kanon/indir.py [kaynak-kimliği ...]   (kimlik verilmezse hepsi)
"""
from __future__ import annotations

import datetime as dt
import gzip
import html
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
OUT = HERE / "kaynak"
UA_DATA = "KitapKaydirKatalog/1.0 (https://github.com/iwillcodesomething/kitapkaydir)"
UA_WEB = "Mozilla/5.0 (compatible; KitapKaydirKatalog/1.0)"
SPARQL = "https://query.wikidata.org/sparql"

# (kimlik, ad, ödül/liste QID'leri, ilişki özellikleri)
WIKIDATA = [
    ("wd_bilimkurgu_odulleri", "Bilimkurgu roman ödülleri (Hugo, Nebula, Locus, Clarke, Campbell, Philip K. Dick, BSFA) — kazanan ve aday",
     ["Q255032", "Q266012", "Q2576795", "Q708830", "Q1030402", "Q1341487", "Q4836602"], ["P166", "P1411"]),
    ("wd_fantastik_odulleri", "Fantastik roman ödülleri (World Fantasy, Locus Fantastik, Mythopoeic, August Derleth) — kazanan ve aday",
     ["Q898527", "Q607354", "Q135231200", "Q135224870", "Q135231208", "Q4820684"], ["P166", "P1411"]),
    ("wd_npr_bk_fantastik_100", "NPR Top 100 Science Fiction and Fantasy Books (2011)", ["Q20899118"], ["P166", "P1343", "P361"]),
    ("wd_polisiye_odulleri", "Polisiye roman ödülleri (Edgar, CWA Gold Dagger, Agatha, Anthony) — kazanan ve aday",
     ["Q113436830", "Q1157223", "Q390972", "Q572819"], ["P166", "P1411"]),
    ("wd_korku_odulleri", "Korku roman ödülleri (Bram Stoker, Locus Korku) — kazanan ve aday", ["Q221178", "Q3404950"], ["P166", "P1411"]),
    ("wd_edebiyat_odulleri", "Edebiyat ödülleri (Booker, Pulitzer, Goncourt, National Book Award, Women's Prize) — kazanan ve aday",
     ["Q160082", "Q833633", "Q1155483", "Q187300", "Q3873144", "Q18884"], ["P166", "P1411"]),
    ("wd_yuzyilin_kitaplari", "Yüzyılın kitapları (Le Monde 100, 20th Century's Greatest Hits: 100 English-Language Books of Fiction)",
     ["Q40734", "Q4630676"], ["P166", "P1343", "P361"]),
    ("wd_cocuk_genc_odulleri", "Çocuk ve gençlik edebiyatı ödülleri (Newbery, Carnegie, Locus Gençlik, Andre Norton) — kazanan ve aday",
     ["Q622813", "Q1043985", "Q11722414", "Q285568"], ["P166", "P1411"]),
    ("wd_turk_edebiyati", "Türk edebiyatı (Orhan Kemal Roman, Sait Faik Hikâye ödülleri; Edebiyatımızda Sevdiğim Romanlar Kılavuzu)",
     ["Q6096310", "Q18210020", "Q123162567"], ["P166", "P1411", "P1343"]),
]

ISKULTUR = [
    ("is_hay_roman", "İş Kültür — Hasan Âli Yücel Klasikleri (roman)", "https://www.iskultur.com.tr/kitap/hasan-ali-yucel-klasikleri/hay-roman"),
    ("is_modern_klasikler", "İş Kültür — Modern Klasikler (roman)", "https://www.iskultur.com.tr/kitap/modern-klasikler/roman-modern-klasikler"),
    ("is_turk_edebiyati_klasikleri", "İş Kültür — Türk Edebiyatı Klasikleri", "https://www.iskultur.com.tr/kitap/turk-edebiyati-klasikleri"),
]

BKM = [
    ("bkm_dunya_klasigi_50", "BKM Kitap — En Çok Satan 50 Dünya Klasiği", "en-cok-satan-50-dunya-klasigi"),
    ("bkm_dunya_klasikleri_top50", "BKM Kitap — Dünya Klasikleri TOP 50", "dunya-klasikleri-top-50"),
    ("bkm_bilimkurgu", "BKM Kitap — En Çok Okunan Bilim Kurgu Kitapları", "en-cok-okunan-bilim-kurgu-kitaplari"),
    ("bkm_fantastik", "BKM Kitap — En Çok Satan Fantastik Kitaplar", "en-cok-satan-fantastik-kitaplar-4183"),
    ("bkm_gerilim", "BKM Kitap — En Çok Satan Gerilim Kitapları", "en-cok-satan-gerilim-kitaplari"),
    ("bkm_gizemli", "BKM Kitap — En Çok Satan Gizemli Kitaplar", "en-cok-satan-gizemli-kitaplar"),
    ("bkm_seri_katil", "BKM Kitap — En Çok Satan Seri Katil Kitapları", "en-cok-satan-seri-katil-kitaplari"),
    ("bkm_kisisel_gelisim", "BKM Kitap — En Çok Satan Kişisel Gelişim Kitapları", "en-cok-satan-kisisel-gelisim-kitaplari"),
    ("bkm_biyografi", "BKM Kitap — En Çok Satan Biyografi Kitapları", "en-cok-satan-biyografi-kitaplari"),
    ("bkm_tarih_100", "BKM Kitap — En Çok Satan 100 Tarih Kitabı", "en-cok-satan-100-tarih-kitabi"),
]

WIKIPEDIA = [
    ("wp_en_cok_satan", "Vikipedi — List of best-selling books (tüm zamanlar)", "en.wikipedia.org", "List_of_best-selling_books"),
]


def today() -> str:
    return dt.date.today().isoformat()


def get(url: str, ua: str, data: bytes | None = None, accept: str = "*/*", tries: int = 6) -> tuple[str, str]:
    for i in range(tries):
        try:
            req = urllib.request.Request(url, data=data, headers={"User-Agent": ua, "Accept": accept})
            with urllib.request.urlopen(req, timeout=120) as r:
                return r.geturl(), r.read().decode("utf-8", errors="replace")
        except Exception as e:  # 429/5xx: bekle ve yeniden dene
            if isinstance(e, urllib.error.HTTPError) and e.code == 404:
                raise  # sayfalama sonu: yeniden denenmez
            if i == tries - 1:
                raise
            print(f"  yeniden deneme ({e})", file=sys.stderr)
            time.sleep(15 * (i + 1))
    raise RuntimeError("ulaşılamadı")


def save(name: str, obj: dict) -> None:
    OUT.mkdir(exist_ok=True)
    with gzip.GzipFile(OUT / f"{name}.json.gz", "wb", mtime=0) as f:
        f.write(json.dumps(obj, ensure_ascii=False, indent=1).encode("utf-8"))


def wikidata(sid: str, name: str, targets: list[str], props: list[str]) -> None:
    values = " ".join(f"wd:{t}" for t in targets)
    paths = "|".join(f"wdt:{p}" for p in props)
    query = (
        "SELECT ?w ?hedef ?tr ?en ?yazar WHERE {\n"
        f"  VALUES ?hedef {{ {values} }}\n"
        f"  ?w {paths} ?hedef .\n"
        "  OPTIONAL { ?w rdfs:label ?tr FILTER(lang(?tr) = \"tr\") }\n"
        "  OPTIONAL { ?w rdfs:label ?en FILTER(lang(?en) = \"en\") }\n"
        "  OPTIONAL { ?w wdt:P50 ?a . ?a rdfs:label ?yazar FILTER(lang(?yazar) = \"en\") }\n"
        "}")
    _, body = get(SPARQL, UA_DATA, urllib.parse.urlencode({"query": query}).encode(), "application/sparql-results+json")
    rows = {}
    for b in json.loads(body)["results"]["bindings"]:
        qid = b["w"]["value"].rsplit("/", 1)[1]
        r = rows.setdefault(qid, {"qid": qid, "tr": "", "en": "", "yazar": [], "hedef": []})
        for k in ("tr", "en"):
            if k in b and not r[k]:
                r[k] = b[k]["value"]
        if "yazar" in b and b["yazar"]["value"] not in r["yazar"]:
            r["yazar"].append(b["yazar"]["value"])
        h = b["hedef"]["value"].rsplit("/", 1)[1]
        if h not in r["hedef"]:
            r["hedef"].append(h)
    items = sorted(rows.values(), key=lambda r: int(r["qid"][1:]))
    save(sid, {"id": sid, "ad": name, "kaynak": SPARQL, "lisans": "CC0", "erisim": today(), "sorgu": query, "kayitlar": items})
    print(f"{sid}: {len(items)} eser")


def iskultur(sid: str, name: str, url: str) -> None:
    items, seen = [], set()
    for p in range(1, 40):
        try:
            _, t = get(url + (f"?sayfa={p}" if p > 1 else ""), UA_WEB)
        except urllib.error.HTTPError as e:
            if e.code == 404 and p > 1:
                break  # son sayfadan sonrası
            raise
        new = [(html.unescape(a).strip(), html.unescape(b).strip())
               for a, b in re.findall(r'<h3>(.*?)</h3><p class="yazar">(.*?)</p>', t)]
        new = [x for x in new if x not in seen]
        if not new:
            break
        for x in new:
            seen.add(x)
            items.append({"baslik": x[0], "yazar": x[1]})
        time.sleep(1)
    save(sid, {"id": sid, "ad": name, "kaynak": url, "erisim": today(), "kayitlar": items})
    print(f"{sid}: {len(items)} eser")


def bkm(sid: str, name: str, slug: str) -> None:
    base = f"https://www.bkmkitap.com/{slug}"
    items, seen, final = [], set(), base
    for p in range(1, 15):
        try:
            final, t = get(base + (f"?pg={p}" if p > 1 else ""), UA_WEB)
        except urllib.error.HTTPError as e:
            if e.code == 404 and p > 1:
                break
            raise
        new = []
        for raw in re.findall(r"PRODUCT_DATA\.push\(JSON\.parse\('(.*?)'\)\)", t):
            d = json.loads(raw.encode("utf-8").decode("unicode_escape").encode("latin-1").decode("utf-8"))
            if d["id"] in seen:
                continue
            seen.add(d["id"])
            new.append({"sira": len(items) + len(new) + 1, "baslik": html.unescape(d["name"]).strip(),
                        "yazar": html.unescape(d.get("model") or "").strip(), "yayinevi": d.get("brand") or "",
                        "kategori": d.get("category") or "", "isbn": d.get("code") or ""})
        if not new:
            break
        items += new
        time.sleep(1)
    if final.split("?")[0] != base:
        raise SystemExit(f"{sid}: {base} başka sayfaya yönlendi ({final}); liste kaynağı değil")
    save(sid, {"id": sid, "ad": name, "kaynak": base, "erisim": today(), "kayitlar": items})
    print(f"{sid}: {len(items)} eser")


def wikipedia(sid: str, name: str, host: str, title: str) -> None:
    url = f"https://{host}/w/index.php?title={urllib.parse.quote(title)}&action=raw"
    _, t = get(url, UA_DATA)
    save(sid, {"id": sid, "ad": name, "kaynak": f"https://{host}/wiki/{title}", "lisans": "CC BY-SA 4.0",
               "erisim": today(), "vikimetin": t})
    print(f"{sid}: {len(t)} karakter")


def main(want: list[str]) -> None:
    jobs = ([(s[0], wikidata, s) for s in WIKIDATA] + [(s[0], iskultur, s) for s in ISKULTUR] +
            [(s[0], bkm, s) for s in BKM] + [(s[0], wikipedia, s) for s in WIKIPEDIA])
    for sid, fn, args in jobs:
        if want and sid not in want:
            continue
        fn(*args)
        time.sleep(3)


if __name__ == "__main__":
    main(sys.argv[1:])
