"""Türk okur popülerliği kaynağını indirir: Türkçe Vikipedi madde görüntülenmeleri (yalnızca veri hattında).

Uygulama çalışma zamanında ağa çıkmaz; bu betik derleme öncesi elle ya da `turk-pop.yml` iş akışıyla bir kez koşar,
ham anlık görüntü depoya işlenir (`kaynak/trwiki_goruntulenme.json.gz`). `turk_pop.py` yalnızca bu dosyayı okur.

Kaynaklar (adresler ve erişim tarihi anlık görüntüde yazılı):
- Wikidata (CC0): eserin Türkçe Vikipedi maddesi (sitelink `trwiki`).
- Wikimedia Pageviews REST API: o maddenin son 12 tam aydaki kullanıcı görüntülenmeleri (bot ve örümcek hariç).

Kullanım: python3 tools/catalog/turk/indir.py [--limit N]
"""
from __future__ import annotations

import argparse
import datetime as dt
import gzip
import json
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
CATALOG = ROOT / "app/src/main/assets/catalog.json.gz"
OUT = HERE / "kaynak" / "trwiki_goruntulenme.json.gz"
UA = "KitapKaydirKatalog/1.0 (https://github.com/iwillcodesomething/kitapkaydir)"
WIKIDATA = "https://www.wikidata.org/w/api.php"
PAGEVIEWS = "https://wikimedia.org/api/rest_v1/metrics/pageviews/per-article/tr.wikipedia.org/all-access/user/{}/monthly/{}/{}"


def get_json(url: str, tries: int = 8):
    for i in range(tries):
        wait = 5 * (i + 1)
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json"})
            with urllib.request.urlopen(req, timeout=60) as r:
                return json.loads(r.read().decode("utf-8"))
        except urllib.error.HTTPError as e:
            print(f"  HTTP {e.code}, {i + 1}. deneme, Retry-After={e.headers.get('Retry-After')}", flush=True)
            if e.code == 404:
                return None
            if i == tries - 1:
                raise
            if e.code in (429, 503):  # hız sınırı: sunucunun istediği kadar bekle
                ra = e.headers.get("Retry-After", "")
                wait = int(ra) if ra.isdigit() else wait
        except (urllib.error.URLError, TimeoutError):
            if i == tries - 1:
                raise
        time.sleep(wait)
    return None


def period(today: dt.date) -> tuple[str, str]:
    """Son 12 tam ay: [ilk ayın 1'i, son ayın 1'i] (Pageviews biçimi YYYYMMDD)."""
    first_this = today.replace(day=1)
    end = (first_this - dt.timedelta(days=1)).replace(day=1)
    y, m = end.year, end.month - 11
    while m <= 0:
        y, m = y - 1, m + 12
    return f"{y:04d}{m:02d}01", f"{end.year:04d}{end.month:02d}01"


def trwiki_titles(qids: list[str]) -> dict[str, str]:
    out: dict[str, str] = {}
    for i in range(0, len(qids), 50):
        chunk = qids[i:i + 50]
        q = urllib.parse.urlencode({"action": "wbgetentities", "ids": "|".join(chunk), "props": "sitelinks",
                                    "sitefilter": "trwiki", "format": "json", "maxlag": "5"})
        data = get_json(f"{WIKIDATA}?{q}") or {}
        for qid, ent in (data.get("entities") or {}).items():
            title = ((ent.get("sitelinks") or {}).get("trwiki") or {}).get("title")
            if title:
                out[qid] = title
        print(f"wikidata {min(i + 50, len(qids))}/{len(qids)}", flush=True)
        time.sleep(2.0)
    return out


def views(title: str, start: str, end: str) -> int:
    url = PAGEVIEWS.format(urllib.parse.quote(title.replace(" ", "_"), safe=""), start, end)
    data = get_json(url)
    return sum(int(x.get("views", 0)) for x in (data or {}).get("items", []))


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--limit", type=int, default=0)
    args = ap.parse_args()
    books = json.load(gzip.open(CATALOG))["books"]
    qids = sorted({b["id"] for b in books if b["id"].startswith("Q")})
    if args.limit:
        qids = qids[:args.limit]
    today = dt.date.today()
    start, end = period(today)
    cache = OUT.parent / "trwiki_basliklar.json"  # ara önbellek (yeniden başlatmada Wikidata'ya tekrar gidilmez)
    if cache.exists() and not args.limit:
        titles = json.loads(cache.read_text(encoding="utf-8"))
    else:
        titles = trwiki_titles(qids)
        if not args.limit:
            cache.write_text(json.dumps(titles, ensure_ascii=False), encoding="utf-8")
    vcache = OUT.parent / "trwiki_goruntulenme_ara.json"  # ara önbellek: kesilen indirme kaldığı yerden sürer
    done = json.loads(vcache.read_text(encoding="utf-8")) if vcache.exists() and not args.limit else {}
    items = {}
    t0 = time.time()
    for n, (qid, title) in enumerate(sorted(titles.items())):
        if qid in done and done[qid]["title"] == title and done[qid].get("donem") == [start, end]:
            items[qid] = {"title": title, "views": done[qid]["views"]}
            continue
        items[qid] = {"title": title, "views": views(title, start, end)}
        done[qid] = dict(items[qid], donem=[start, end])
        time.sleep(0.25)
        if n % 5 == 0:
            print(f"{n}/{len(titles)} ({time.time() - t0:.0f} sn)", flush=True)
            if not args.limit:
                vcache.write_text(json.dumps(done, ensure_ascii=False), encoding="utf-8")
    OUT.parent.mkdir(parents=True, exist_ok=True)
    snap = {
        "kaynak": "Türkçe Vikipedi madde görüntülenmeleri (kullanıcı, tüm erişim), son 12 tam ay",
        "adresler": [WIKIDATA + " (wbgetentities, sitelink trwiki)", PAGEVIEWS.format("<madde>", start, end)],
        "erisim": today.isoformat(), "donem": [start, end],
        "eser_sayisi": len(qids), "maddeli": len(titles), "items": items,
    }
    with gzip.GzipFile(OUT, "wb", mtime=0) as f:
        f.write(json.dumps(snap, ensure_ascii=False, indent=1, sort_keys=True).encode("utf-8"))
    print(f"{len(titles)}/{len(qids)} eserin Türkçe maddesi var → {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
