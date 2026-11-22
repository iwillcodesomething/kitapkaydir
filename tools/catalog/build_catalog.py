#!/usr/bin/env python3
"""KitapKaydır katalog veri hattı (Yönerge v2, Bölüm 6.1).

Geliştirme zamanında çalışır; kullanıcı telefonları bu kaynaklara bağlanmaz.

1. Wikidata (CC0): Türkçe Vikipedi maddesi olan edebi eserler, yazarları, türleri, yılları.
2. Open Library: eşleşen baskıların kapak kimliği, sayfa sayısı ve ISBN'leri.
   (Not: Open Library toplu veri dosyaları onlarca GB olduğundan, sınırlı sayıda eser için
   saniyede en fazla bir istekle, tanımlanmış User-Agent ile arama uç noktası kullanılır.
   Yanıtlar önbelleğe alınır; aynı eser için tekrar istek atılmaz.)
3. curation.csv: editoryal katman (kategori düzeltme, giriş kolaylığı, hariç tutma).
4. Kalite kapısı + rapor.

Çıktı: app/src/main/assets/catalog.json.gz ve tools/catalog/out/report.md

Kullanım: python3 tools/catalog/build_catalog.py [--limit 3000] [--no-openlibrary]
"""
from __future__ import annotations

import argparse
import csv
import datetime as dt
import gzip
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from collections import Counter, defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import mapping as m
import themes as th  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent
OUT_DIR = HERE / "out"
CACHE_DIR = HERE / ".cache"
ASSET = ROOT / "app" / "src" / "main" / "assets" / "catalog.json.gz"

USER_AGENT = "KitapKaydir-catalog/1.0 (https://github.com/iwillcodesomething/kitapkaydir)"
SPARQL = "https://query.wikidata.org/sparql"
OL_SEARCH = "https://openlibrary.org/search.json"

QUERY = """
SELECT ?work (SAMPLE(?tTr) AS ?titleTr) (SAMPLE(?tEn) AS ?titleEn) (SAMPLE(?dTr) AS ?descTr)
  (SAMPLE(?sl) AS ?sitelinks) (MIN(?p) AS ?pub)
  (GROUP_CONCAT(DISTINCT ?aName; separator="|") AS ?authors)
  (GROUP_CONCAT(DISTINCT STRAFTER(STR(?ac), "entity/"); separator="|") AS ?authorCountries)
  (GROUP_CONCAT(DISTINCT ?gEn; separator="|") AS ?genres)
  (GROUP_CONCAT(DISTINCT ?fEn; separator="|") AS ?forms)
  (GROUP_CONCAT(DISTINCT ?mEn; separator="|") AS ?mainSubjects)
  (GROUP_CONCAT(DISTINCT STRAFTER(STR(?c), "entity/"); separator="|") AS ?countries)
  (GROUP_CONCAT(DISTINCT STRAFTER(STR(?l), "entity/"); separator="|") AS ?langs)
  (SAMPLE(?sName) AS ?seriesLabel) (SAMPLE(?ord) AS ?ordinal)
WHERE {
  ?work wdt:P31 wd:%(cls)s .
  ?article schema:about ?work ; schema:isPartOf <https://tr.wikipedia.org/> .
  ?work wikibase:sitelinks ?sl . FILTER(?sl >= %(minlinks)d)
  ?work rdfs:label ?tTr . FILTER(LANG(?tTr) = "tr")
  OPTIONAL { ?work rdfs:label ?tEn . FILTER(LANG(?tEn) = "en") }
  OPTIONAL { ?work schema:description ?dTr . FILTER(LANG(?dTr) = "tr") }
  OPTIONAL {
    ?work wdt:P50 ?a .
    OPTIONAL { ?a rdfs:label ?aTr . FILTER(LANG(?aTr) = "tr") }
    OPTIONAL { ?a rdfs:label ?aEn . FILTER(LANG(?aEn) = "en") }
    BIND(COALESCE(?aTr, ?aEn) AS ?aName)
    OPTIONAL { ?a wdt:P27 ?ac . }
  }
  OPTIONAL { ?work wdt:P577 ?p . }
  OPTIONAL { ?work wdt:P136 ?g . ?g rdfs:label ?gEn . FILTER(LANG(?gEn) = "en") }
  OPTIONAL { ?work wdt:P7937 ?f . ?f rdfs:label ?fEn . FILTER(LANG(?fEn) = "en") }
  OPTIONAL { ?work wdt:P921 ?m . ?m rdfs:label ?mEn . FILTER(LANG(?mEn) = "en") }
  OPTIONAL { ?work wdt:P495 ?c . }
  OPTIONAL { ?work wdt:P407 ?l . }
  OPTIONAL {
    ?work p:P179 ?st . ?st ps:P179 ?s .
    OPTIONAL { ?st pq:P1545 ?ord . }
    OPTIONAL { ?s rdfs:label ?sTr . FILTER(LANG(?sTr) = "tr") }
    OPTIONAL { ?s rdfs:label ?sEn . FILTER(LANG(?sEn) = "en") }
    BIND(COALESCE(?sTr, ?sEn) AS ?sName)
  }
}
GROUP BY ?work
"""


def http_get_json(url: str, retries: int = 4, timeout: int = 120) -> dict:
    last: Exception | None = None
    for attempt in range(retries):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, "Accept": "application/json"})
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except (urllib.error.URLError, TimeoutError, json.JSONDecodeError) as e:
            last = e
            time.sleep(5 * (attempt + 1))
    raise RuntimeError(f"İstek başarısız: {url[:120]} ({last})")


TURKISH_FILTER = """
  VALUES ?cls { wd:Q7725634 wd:Q8261 wd:Q47461344 wd:Q571 wd:Q149537 wd:Q1279564 }
  ?work wdt:P31 ?cls .
  { ?work wdt:P407 wd:Q256 } UNION { ?work wdt:P407 wd:Q36730 } UNION
  { ?work wdt:P50/wdt:P27 wd:Q43 } UNION { ?work wdt:P50/wdt:P27 wd:Q12560 }
"""


def turkish_query(minlinks: int) -> str:
    """Türk eserleri için ayrı, daha düşük eşikli sorgu (genel sorguda az site bağlantısı nedeniyle eleniyorlar)."""
    q = QUERY.replace("  ?work wdt:P31 wd:%(cls)s .\n", TURKISH_FILTER)
    return q % {"minlinks": minlinks}


def fetch_wikidata() -> dict[str, m.WorkRow]:
    """Sınıf başına gruplanmış sorgu. Zaman aşımında site bağlantısı eşiği yükseltilerek yeniden denenir."""
    works: dict[str, m.WorkRow] = {}
    jobs = [("tr", None)] + [("cls", c) for c in list(m.FICTION_CLASSES) + list(m.GENERAL_CLASSES)]
    for kind, cls in jobs:
        rows = None
        thresholds = (1, 2, 3, 5) if kind == "tr" else (3, 5, 8, 12)
        for minlinks in thresholds:
            if kind == "tr":
                query = turkish_query(minlinks)
            elif cls == "Q25379":
                # Oyunlar Wikidata'da genellikle "oyun" sınıfıyla değil, biçim (P7937) ya da tür (P136) olarak
                # "oyun / trajedi / komedi" ile işaretli (Hamlet, Macbeth P31=oyun sorgusunda çıkmıyordu).
                query = QUERY.replace(
                    "  ?work wdt:P31 wd:%(cls)s .\n",
                    "  ?work wdt:P31|wdt:P7937|wdt:P136 ?pl . VALUES ?pl { wd:Q25379 wd:Q80930 wd:Q40831 }\n",
                ) % {"minlinks": minlinks}
            else:
                query = QUERY % {"cls": cls, "minlinks": minlinks}
            cls = cls or "Türk eserleri"
            url = SPARQL + "?" + urllib.parse.urlencode({"query": query, "format": "json"})
            try:
                rows = http_get_json(url, retries=2, timeout=90)["results"]["bindings"]
                print(f"Wikidata {cls} (en az {minlinks} site bağlantısı): {len(rows)} eser", flush=True)
                break
            except RuntimeError as e:
                print(f"Wikidata {cls} eşik {minlinks} başarısız: {e}", flush=True)
                time.sleep(10)
        for r in rows or []:
            v = {k: r[k]["value"] for k in r}
            qid = m.qid_of(v.get("work"))
            if not qid or not v.get("titleTr"):
                continue
            split = lambda key: [x for x in (v.get(key) or "").split("|") if x]  # noqa: E731
            w = works.get(qid) or m.WorkRow(qid=qid, title_tr=v["titleTr"])
            works[qid] = w
            if cls in m.FICTION_CLASSES or cls in m.GENERAL_CLASSES:
                w.classes.add(cls)
            else:
                w.classes.add("Q7725634")
            w.sitelinks = max(w.sitelinks, int(float(v.get("sitelinks", "0"))))
            w.title_en = w.title_en or v.get("titleEn")
            w.description_tr = w.description_tr or v.get("descTr")
            for a in split("authors"):
                if a not in w.authors and not a.startswith("Q"):
                    w.authors.append(a)
            w.author_countries.update(split("authorCountries"))
            year = m.parse_year(v.get("pub"))
            if year is not None and (w.year is None or year < w.year):
                w.year = year
            w.genre_labels.update(split("genres"))
            w.form_labels.update(split("forms"))
            w.subject_labels.update(split("mainSubjects"))
            w.countries.update(split("countries"))
            w.languages.update(split("langs"))
            if v.get("seriesLabel") and not w.series_title:
                w.series_title = v["seriesLabel"]
                w.series_index = m.parse_ordinal(v.get("ordinal"))
        time.sleep(3)
    return works


def ol_lookup(work: m.WorkRow, cache: dict) -> dict | None:
    """Open Library'de eseri arar; Türkçe baskısı olan sonucu tercih eder."""
    cached = cache.get(work.qid, "yok")
    # Tema çıkarımı için konu etiketleri gerekir; eski önbellek kayıtları (subjects alanı olmayan) yeniden sorgulanır.
    if cached is None or (isinstance(cached, dict) and "subjects" in cached):
        return cached
    author = work.authors[0] if work.authors else ""
    queries = [work.title_tr]
    if work.title_en and m.normalize(work.title_en) != m.normalize(work.title_tr):
        queries.append(work.title_en)
    best = None
    for title in queries:
        params = {
            "title": title,
            "author": author,
            "fields": "key,title,cover_i,number_of_pages_median,isbn,language,first_publish_year,edition_count,subject",
            "limit": "5",
        }
        try:
            data = http_get_json(OL_SEARCH + "?" + urllib.parse.urlencode(params), timeout=60)
        except RuntimeError as e:
            print(f"  OL atlandı {work.qid}: {e}", flush=True)
            data = {"docs": []}
        time.sleep(1.0)  # Open Library'ye saniyede en fazla bir istek
        docs = data.get("docs", [])
        target = m.normalize(title)
        docs = [d for d in docs if m.normalize(d.get("title", "")) == target]
        docs.sort(key=lambda d: ("tur" not in d.get("language", []), -(d.get("edition_count") or 0)))
        if docs:
            best = docs[0]
            break
    result = None
    if best:
        result = {
            "olKey": best.get("key"),
            "coverId": best.get("cover_i"),
            "pages": best.get("number_of_pages_median"),
            "isbns": m.pick_isbns(best.get("isbn", [])),
            "subjects": (best.get("subject") or [])[:60],
        }
    cache[work.qid] = result
    return result


def load_curation() -> dict[str, dict]:
    path = HERE / "curation.csv"
    out: dict[str, dict] = {}
    if not path.exists():
        return out
    with path.open(encoding="utf-8") as f:
        for row in csv.DictReader(line for line in f if not line.startswith("#")):
            qid = (row.get("wikidata_id") or "").strip()
            if qid:
                out[qid] = row
    return out


WATCH = {
    "Q92640": "Alice Harikalar Diyarında",
    "Q41567": "Hamlet",
    "Q130283": "Macbeth",
    "Q208460": "1984",
    "Q180736": "Sefiller",
}


def build(limit: int, use_ol: bool) -> None:
    OUT_DIR.mkdir(exist_ok=True)
    CACHE_DIR.mkdir(exist_ok=True)
    cache_path = CACHE_DIR / "openlibrary.json"
    cache = json.loads(cache_path.read_text()) if cache_path.exists() else {}
    curation = load_curation()

    works = fetch_wikidata()
    print(f"Toplam benzersiz eser: {len(works)}", flush=True)
    # Tanı: kullanıcı testinde katalogda bulunamayan bilinen eserlerin Wikidata'dan gelip gelmediği.
    for qid, name in WATCH.items():
        w = works.get(qid)
        if w is None:
            print(f"İZLENEN {name} ({qid}): Wikidata sonuçlarında YOK", flush=True)
        else:
            print(f"İZLENEN {name} ({qid}): sınıf={sorted(w.classes)} yazar={w.authors[:1]} tür={sorted(w.genre_labels)[:4]} "
                  f"biçim={sorted(w.form_labels)[:3]} bağlantı={w.sitelinks} kategori={m.categorize(w)}", flush=True)

    rejected = Counter()

    def reject(w, reason):
        rejected[reason] += 1
        if w.qid in WATCH:
            print(f"İZLENEN {WATCH[w.qid]} elendi: {reason}", flush=True)
    candidates = []
    no_category = []
    for w in works.values():
        cur = curation.get(w.qid, {})
        if (cur.get("exclude") or "").strip() in ("1", "true", "evet"):
            reject(w, "editoryal hariç")
            continue
        if not w.authors:
            reject(w, "yazar yok")
            continue
        category = (cur.get("category") or "").strip() or m.categorize(w)
        if category not in m.CATEGORIES:
            reject(w, "kategori yok")
            no_category.append(w)
            continue
        candidates.append((w, category, cur))

    # Kategori başına dengeli seçim: her kategoriden popülerliğe göre en fazla pay kadar.
    by_cat: dict[str, list] = defaultdict(list)
    for item in candidates:
        by_cat[item[1]].append(item)
    # Kategori başına üst sınır genişletildi (eskiden roman/klasik/türk 544, diğerleri 272 eserle kesiliyordu;
    # Beni Asla Bırakma, Dev Şeftali gibi bilinen eserler dışarıda kalıyordu).
    share = max(150, limit // 4)
    selected = []
    for cat, items in by_cat.items():
        items.sort(key=lambda x: -x[0].sitelinks)
        selected.extend(items[:share])
    selected.sort(key=lambda x: -x[0].sitelinks)
    selected = selected[:limit]
    print(f"Open Library zenginleştirmesine giren: {len(selected)}", flush=True)
    chosen = {w.qid for w, _, _ in selected}
    for w, cat, _ in candidates:
        if w.qid in WATCH and w.qid not in chosen:
            print(f"İZLENEN {WATCH[w.qid]} kategori sınırında elendi ({cat})", flush=True)

    books = []
    seen_keys: set = set()
    # Zaman bütçesi: Open Library yavaşladığında iş 5 saatlik sınıra takılıp tüm emeği kaybetmesin. Bütçe
    # dolunca önbellekte olmayan eserler bu çalışmada atlanır; önbellek her 100 eserde kaydedildiği için
    # bir sonraki çalışma kaldığı yerden devam eder.
    started = time.monotonic()
    budget = float(os.environ.get("OL_BUDGET_MINUTES", "150")) * 60
    for i, (w, category, cur) in enumerate(selected):
        if use_ol and w.qid not in cache and time.monotonic() - started > budget:
            reject(w, "Open Library bekliyor (sonraki çalışmada)")
            continue
        ol = ol_lookup(w, cache) if use_ol else None
        if use_ol and i % 100 == 0:
            cache_path.write_text(json.dumps(cache))
            print(f"  {i}/{len(selected)}", flush=True)
        pages = m.plausible_pages((ol or {}).get("pages"), category, w.sitelinks)
        if not m.has_turkish_edition(w.title_tr, w.title_en, (ol or {}).get("isbns") or []):
            reject(w, "Türkçe baskısı yok (İngilizce ad)")
            continue
        easy_override = (cur.get("easy") or "").strip()
        book = {
            "id": w.qid,
            "title": m.clean_title(w.title_tr),
            "author": ", ".join(w.authors[:2]),
            "year": w.year,
            "category": category,
            "pages": pages,
            "description": m.clean_description(w.description_tr, w.title_tr),
            "coverId": (ol or {}).get("coverId"),
            "series": w.series_title,
            "seriesIndex": w.series_index if w.series_title else None,
            "easy": (easy_override in ("1", "true", "evet")) if easy_override else m.easy_entry(category, pages),
            "popularity": w.sitelinks,
            "isbns": (ol or {}).get("isbns") or [],
            # Wikidata tür etiketleri + Open Library konu etiketlerinden temalar (okur profili için).
            "themes": th.themes_for(sorted(w.genre_labels) + sorted(w.subject_labels) + list((ol or {}).get("subjects") or [])),
        }
        ok, reason = m.quality_gate(book)
        if not ok:
            rejected[reason] += 1
            continue
        # Aynı ad ve yazarla ikinci kez gelen eser (ör. romanın ayrı bir Wikidata kaydı) alınmaz;
        # liste popülerliğe göre sıralı olduğundan ilk gelen en bilinenidir.
        key = (m.normalize(book["title"]), m.normalize(book["author"]))
        if key in seen_keys:
            reject(w, "yinelenen ad+yazar")
            continue
        seen_keys.add(key)
        books.append(book)
    cache_path.write_text(json.dumps(cache))

    version = int(dt.datetime.now(dt.timezone.utc).strftime("%Y%m%d%H%M"))
    payload = {
        "version": version,
        "generated": dt.datetime.now(dt.timezone.utc).isoformat(timespec="seconds"),
        "sources": ["Wikidata (CC0)", "Open Library / Internet Archive"],
        "books": books,
    }
    ASSET.parent.mkdir(parents=True, exist_ok=True)
    with gzip.open(ASSET, "wt", encoding="utf-8") as f:
        json.dump(payload, f, ensure_ascii=False, separators=(",", ":"))

    write_report(books, rejected, len(works), version, no_category)
    print(f"Katalog yazıldı: {ASSET} ({len(books)} eser, sürüm {version})", flush=True)


def write_report(books: list[dict], rejected: Counter, total: int, version: int, no_category: list | None = None) -> None:
    n = len(books) or 1
    per_cat = Counter(b["category"] for b in books)
    lines = [
        f"# Katalog raporu — sürüm {version}",
        "",
        f"- Wikidata'dan gelen benzersiz eser: {total}",
        f"- Kataloğa giren: {len(books)}",
        f"- Kapağı olan: {sum(1 for b in books if b['coverId'])} (%{100 * sum(1 for b in books if b['coverId']) // n})",
        f"- Sayfa sayısı olan: {sum(1 for b in books if b['pages'])} (%{100 * sum(1 for b in books if b['pages']) // n})",
        f"- Teması çıkarılan: {sum(1 for b in books if b.get('themes'))} (%{100 * sum(1 for b in books if b.get('themes')) // n})",
        f"- Tanıtım cümlesi olan: {sum(1 for b in books if b['description'])} (%{100 * sum(1 for b in books if b['description']) // n})",
        f"- ISBN'i olan: {sum(1 for b in books if b['isbns'])}",
        f"- Kolay başlangıç işaretli: {sum(1 for b in books if b['easy'])}",
        "",
        "## Kategoriler",
        "",
        "| Kategori | Eser |",
        "| --- | ---: |",
        *[f"| {c} | {per_cat.get(c, 0)} |" for c in m.CATEGORIES],
        "",
        "## Elenenler",
        "",
        "| Neden | Sayı |",
        "| --- | ---: |",
        *[f"| {k} | {v} |" for k, v in rejected.most_common()],
        "",
        "## En popüler 25 eser",
        "",
        *[f"- {b['title']} — {b['author']} ({b['category']}, {b['year'] or '?'})" for b in books[:25]],
        "",
        "## Kategorisiz kalan en bilinen 40 eser (eşlemeyi geliştirmek için)",
        "",
        *[
            f"- {w.title_tr} — {', '.join(w.authors[:1])} · sınıf: {','.join(sorted(w.classes))} · tür: {'; '.join(sorted(w.genre_labels))[:80]} · biçim: {'; '.join(sorted(w.form_labels))[:40]}"
            for w in sorted(no_category or [], key=lambda w: -w.sitelinks)[:40]
        ],
    ]
    (OUT_DIR / "report.md").write_text("\n".join(lines) + "\n", encoding="utf-8")


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--limit", type=int, default=3000)
    ap.add_argument("--no-openlibrary", action="store_true")
    args = ap.parse_args()
    build(args.limit, not args.no_openlibrary)
