#!/usr/bin/env python3
"""KitapKaydır katalog veri hattı (Yönerge v2, Bölüm 6.1; V1 genişletmesi).

Geliştirme zamanında çalışır; kullanıcı telefonları bu kaynaklara bağlanmaz.

1. Wikidata (CC0), ayrı sorgular hâlinde (sonuçlar birleşir, aynı eser bir kez sayılır):
   a) Türkçe Vikipedi maddesi olan yazılı eserler (sınıf başına; "Türkiye'de bilinir" sinyali),
   b) Türk yazarların / Türkçe eserlerin tümü (Türkçe Vikipedi maddesi şartı olmadan),
   c) çocuk/genç ve edebiyat ödülleri (Newbery, Carnegie, Andersen, Astrid Lindgren, Hugo, Nebula, Booker, Nobel),
   d) kişisel gelişim / popüler psikoloji eserleri,
   e) kıyas listelerinde olup yukarıdakilerin kaçırdığı eserler (Wikidata arama ile kimlik çözümü; bulunamazsa
      Open Library) — editoryal tohum. Raporda ayrı sayılır.
2. Open Library: kapak, sayfa, ISBN, konu etiketleri ve popülerlik (okuma listesi / puan sayısı).
3. curation.csv: editoryal katman (kategori, kolay başlangıç, hariç tutma, Türkçe ad, yetişkin işareti).
4. Kalite kapısı + rapor (kıyas listesi kapsamı dahil).

Çıktı: app/src/main/assets/catalog.json.gz ve tools/catalog/out/report.md

Kullanım: python3 tools/catalog/build_catalog.py [--limit 4500] [--no-openlibrary]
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
import benchmark as bm  # noqa: E402
import mapping as m  # noqa: E402
import quality as q  # noqa: E402
import themes as th  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent
OUT_DIR = HERE / "out"
CACHE_DIR = HERE / ".cache"
ASSET = ROOT / "app" / "src" / "main" / "assets" / "catalog.json.gz"

USER_AGENT = "KitapKaydir-catalog/1.1 (https://github.com/iwillcodesomething/kitapkaydir)"
SPARQL = "https://query.wikidata.org/sparql"
OL_SEARCH = "https://openlibrary.org/search.json"

MIN_CATALOG = 3000
MAX_CATALOG = 5000

QUERY = """
SELECT ?work (SAMPLE(?tTr) AS ?titleTr) (SAMPLE(?tEn) AS ?titleEn) (SAMPLE(?dTr) AS ?descTr)
  (SAMPLE(?sl) AS ?sitelinks) (MIN(?p) AS ?pub) (SAMPLE(?trArt) AS ?trwiki)
  (GROUP_CONCAT(DISTINCT ?aName; separator="|") AS ?authors)
  (GROUP_CONCAT(DISTINCT ?aText; separator="|") AS ?authorStrings)
  (GROUP_CONCAT(DISTINCT STRAFTER(STR(?ac), "entity/"); separator="|") AS ?authorCountries)
  (GROUP_CONCAT(DISTINCT ?gEn; separator="|") AS ?genres)
  (GROUP_CONCAT(DISTINCT ?fEn; separator="|") AS ?forms)
  (GROUP_CONCAT(DISTINCT ?mEn; separator="|") AS ?mainSubjects)
  (GROUP_CONCAT(DISTINCT STRAFTER(STR(?c), "entity/"); separator="|") AS ?countries)
  (GROUP_CONCAT(DISTINCT STRAFTER(STR(?l), "entity/"); separator="|") AS ?langs)
  (SAMPLE(?sName) AS ?seriesLabel) (SAMPLE(?ord) AS ?ordinal)
  %(extra_select)s
WHERE {
  %(select)s
  ?work wikibase:sitelinks ?sl . FILTER(?sl >= %(minlinks)d)
  %(title)s
  OPTIONAL { ?work rdfs:label ?tEn . FILTER(LANG(?tEn) = "en") }
  OPTIONAL { ?work schema:description ?dTr . FILTER(LANG(?dTr) = "tr") }
  OPTIONAL {
    ?work wdt:P50|wdt:P170 ?a .
    OPTIONAL { ?a rdfs:label ?aTr . FILTER(LANG(?aTr) = "tr") }
    OPTIONAL { ?a rdfs:label ?aEn . FILTER(LANG(?aEn) = "en") }
    BIND(COALESCE(?aTr, ?aEn) AS ?aName)
    OPTIONAL { ?a wdt:P27 ?ac . }
  }
  OPTIONAL { ?work wdt:P2093 ?aText . }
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

TR_ARTICLE = "?trArt schema:about ?work ; schema:isPartOf <https://tr.wikipedia.org/> ."
TITLE_REQUIRED = '?work rdfs:label ?tTr . FILTER(LANG(?tTr) = "tr")\n  OPTIONAL { ' + TR_ARTICLE + " }"
TITLE_OPTIONAL = 'OPTIONAL { ?work rdfs:label ?tTr . FILTER(LANG(?tTr) = "tr") }\n  OPTIONAL { ' + TR_ARTICLE + " }"
TITLE_TRWIKI = TR_ARTICLE + """
  OPTIONAL { ?work rdfs:label ?labelTr . FILTER(LANG(?labelTr) = "tr") }
  OPTIONAL { ?trArt schema:name ?articleTitle . FILTER(LANG(?articleTitle) = "tr") }
  BIND(COALESCE(?labelTr, ?articleTitle) AS ?tTr)
"""

WORK_CLASSES = "wd:Q7725634 wd:Q8261 wd:Q47461344 wd:Q571 wd:Q149537 wd:Q1279564 wd:Q25379"

TURKISH_SELECT = """
  VALUES ?cls { %s }
  ?work wdt:P31 ?cls .
  { ?work wdt:P407 wd:Q256 } UNION { ?work wdt:P407 wd:Q36730 } UNION
  { ?work wdt:P50/wdt:P27 wd:Q43 } UNION { ?work wdt:P50/wdt:P27 wd:Q12560 }
""" % WORK_CLASSES

# Ödül grupları: (ad, kitle, Wikidata İngilizce etiketleri). Etiketle eşleşir; QID ezberlenmez.
AWARDS = [
    ("cocuk-odulleri", "cocuk", ["Newbery Medal", "Newbery Honor", "Carnegie Medal", "Carnegie Medal in Literature",
                                 "Yoto Carnegie Medal", "Hans Christian Andersen Award", "Astrid Lindgren Memorial Award",
                                 "Guardian Children's Fiction Prize", "Deutscher Jugendliteraturpreis"]),
    ("bilimkurgu-odulleri", None, ["Hugo Award for Best Novel", "Nebula Award for Best Novel",
                                   "Locus Award for Best Fantasy Novel", "World Fantasy Award—Novel"]),
    ("booker", None, ["Booker Prize", "International Booker Prize"]),
    ("nobel", None, ["Nobel Prize in Literature"]),
]

AWARD_SELECT = """
  VALUES ?awl { %(labels)s }
  ?award rdfs:label ?awl .
  { ?work wdt:P166 ?award . } UNION { ?work wdt:P50 ?awAuthor . ?awAuthor wdt:P166 ?award . }
  VALUES ?cls { %(classes)s }
  ?work wdt:P31 ?cls .
"""

SELFHELP_LABELS = ["self-help", "self-help book", "personal development", "popular psychology", "positive psychology",
                   "personal finance", "happiness", "habit", "productivity", "mindfulness", "leadership",
                   "emotional intelligence", "motivation", "success", "interpersonal relationship", "self-esteem"]
SELFHELP_SELECT = """
  VALUES ?gl { %s }
  ?g rdfs:label ?gl .
  { ?work wdt:P136 ?g } UNION { ?work wdt:P921 ?g }
  VALUES ?cls { wd:Q571 wd:Q47461344 wd:Q7725634 }
  ?work wdt:P31 ?cls .
""" % " ".join(f'"{x}"@en' for x in SELFHELP_LABELS)

DETAILS_QUERY = """
SELECT ?work
  (GROUP_CONCAT(DISTINCT ?alt; separator="|") AS ?altTr)
  (GROUP_CONCAT(DISTINCT ?ot; separator="|") AS ?origTitles)
  (GROUP_CONCAT(DISTINCT ?audEn; separator="|") AS ?audiences)
  (MIN(?ma) AS ?minAge)
WHERE {
  VALUES ?work { %s }
  OPTIONAL { ?work skos:altLabel ?alt . FILTER(LANG(?alt) = "tr") }
  OPTIONAL { ?work wdt:P1476 ?ot . }
  OPTIONAL { ?work wdt:P2360 ?au . ?au rdfs:label ?audEn . FILTER(LANG(?audEn) = "en") }
  OPTIONAL { ?work wdt:P2899 ?ma . }
}
GROUP BY ?work
"""

ENTITY_SEARCH = """
SELECT ?item ?aLabel ?sl ?workLabel WHERE {
  SERVICE wikibase:mwapi {
    bd:serviceParam wikibase:api "EntitySearch" ; wikibase:endpoint "www.wikidata.org" ;
                    mwapi:search %(search)s ; mwapi:language "%(lang)s" .
    ?item wikibase:apiOutputItem mwapi:item .
  }
  ?item wdt:P50|wdt:P170 ?a .
  ?item rdfs:label|skos:altLabel ?workLabel . FILTER(LANG(?workLabel) IN ("en", "tr"))
  ?a rdfs:label ?aLabel . FILTER(LANG(?aLabel) IN ("en", "tr"))
  ?item wikibase:sitelinks ?sl .
}
"""


def sparql_literal(text: str) -> str:
    return '"' + text.replace("\\", "\\\\").replace('"', '\\"') + '"'


def http_get_json(url: str, retries: int = 4, timeout: int = 120) -> dict:
    last: Exception | None = None
    for attempt in range(retries):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, "Accept": "application/json"})
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except (urllib.error.URLError, TimeoutError, json.JSONDecodeError, ConnectionError) as e:
            last = e
            time.sleep(5 * (attempt + 1))
    raise RuntimeError(f"İstek başarısız: {url[:120]} ({last})")


def sparql(query: str, retries: int = 2, timeout: int = 90) -> list[dict]:
    url = SPARQL + "?" + urllib.parse.urlencode({"query": query, "format": "json"})
    rows = http_get_json(url, retries=retries, timeout=timeout)["results"]["bindings"]
    return [{k: r[k]["value"] for k in r} for r in rows]


def build_query(select: str, minlinks: int, title: str = TITLE_REQUIRED, extra_select: str = "") -> str:
    return QUERY % {"select": select, "minlinks": minlinks, "title": title, "extra_select": extra_select}


def merge_row(works: dict[str, m.WorkRow], v: dict, source: str, cls: str | None = None) -> m.WorkRow | None:
    qid = m.qid_of(v.get("work"))
    if not qid:
        return None
    split = lambda key: [x for x in (v.get(key) or "").split("|") if x]  # noqa: E731
    w = works.get(qid)
    if w is None:
        w = m.WorkRow(qid=qid, title_tr=v.get("titleTr") or "")
        works[qid] = w
    if not w.title_tr and v.get("titleTr"):
        w.title_tr = v["titleTr"]
    w.sources.add(source)
    if cls:
        w.classes.add(cls if (cls in m.FICTION_CLASSES or cls in m.GENERAL_CLASSES) else "Q7725634")
    elif not w.classes:
        w.classes.add("Q7725634")
    w.sitelinks = max(w.sitelinks, int(float(v.get("sitelinks", "0"))))
    w.has_trwiki = w.has_trwiki or bool(v.get("trwiki"))
    w.title_en = w.title_en or v.get("titleEn")
    w.description_tr = w.description_tr or v.get("descTr")
    for a in split("authors"):
        if a not in w.authors and not (a.startswith("Q") and a[1:].isdigit()):
            w.authors.append(a)
    if not w.authors:
        w.authors.extend(a for a in split("authorStrings") if a.strip() and not a.startswith("http"))
    w.author_countries.update(split("authorCountries"))
    year = m.parse_year(v.get("pub"))
    if year is not None and (w.year is None or year < w.year):
        w.year = year
    w.genre_labels.update(split("genres"))
    w.form_labels.update(split("forms"))
    w.subject_labels.update(split("mainSubjects"))
    w.countries.update(split("countries"))
    w.languages.update(split("langs"))
    w.awards.update(split("awardNames"))
    if v.get("seriesLabel") and not w.series_title:
        w.series_title = v["seriesLabel"]
        w.series_index = m.parse_ordinal(v.get("ordinal"))
    return w


def run_job(works: dict, name: str, make_query, thresholds, source: str, cls: str | None = None) -> int:
    """Eşik yükselterek dener (zaman aşımında daha az eser)."""
    for minlinks in thresholds:
        try:
            rows = sparql(make_query(minlinks))
        except RuntimeError as e:
            print(f"Wikidata {name} eşik {minlinks} başarısız: {e}", flush=True)
            time.sleep(10)
            continue
        for v in rows:
            merge_row(works, v, source, cls)
        print(f"Wikidata {name} (en az {minlinks} site bağlantısı): {len(rows)} eser", flush=True)
        time.sleep(3)
        return len(rows)
    return 0


def fetch_wikidata() -> dict[str, m.WorkRow]:
    works: dict[str, m.WorkRow] = {}
    # a) Türkçe Vikipedi maddesi olan eserler, sınıf başına.
    for cls in list(m.FICTION_CLASSES) + list(m.GENERAL_CLASSES):
        if cls == "Q25379":
            # Oyunlar Wikidata'da çoğunlukla biçim (P7937) ya da tür (P136) olarak işaretli (Hamlet, Macbeth).
            select = "?work wdt:P31|wdt:P7937|wdt:P136 ?pl . VALUES ?pl { wd:Q25379 wd:Q80930 wd:Q40831 }"
        else:
            select = f"?work wdt:P31 wd:{cls} ."
        run_job(works, f"trwiki {cls}", lambda n, s=select: build_query(s, n, TITLE_TRWIKI), (1, 2, 3, 5, 8, 12),
                "trwiki", cls)
    # b) Türk yazarlar / Türkçe eserler (Türkçe Vikipedi maddesi şartı yok; Türkçe ad şart).
    run_job(works, "Türk eserleri", lambda n: build_query(TURKISH_SELECT, n, TITLE_REQUIRED), (1, 2, 3, 5), "turk")
    # c) Ödüller (eserin ya da yazarının). Türkçe ad şart.
    for name, _kitle, labels in AWARDS:
        sel = AWARD_SELECT % {"labels": " ".join(f'"{x}"@en' for x in labels), "classes": WORK_CLASSES}
        extra = '(GROUP_CONCAT(DISTINCT ?awl; separator="|") AS ?awardNames)'
        run_job(works, f"ödül {name}", lambda n, s=sel, e=extra: build_query(s, n, TITLE_REQUIRED, e), (2, 3, 5, 8),
                "odul:" + name)
    # d) Kişisel gelişim / popüler psikoloji. Türkçe ad yoksa Open Library'deki Türkçe baskıdan aranır.
    run_job(works, "kişisel gelişim", lambda n: build_query(SELFHELP_SELECT, n, TITLE_OPTIONAL), (1, 2, 3, 5),
            "gelisim")
    return works


def fetch_details(works: dict[str, m.WorkRow], qids: list[str]) -> None:
    """Seçilen eserler için takma adlar, özgün ad, hedef kitle, en düşük yaş (hafif ayrı sorgu)."""
    qids = [q for q in qids if q.startswith("Q")]
    for i in range(0, len(qids), 150):
        batch = qids[i:i + 150]
        try:
            rows = sparql(DETAILS_QUERY % " ".join("wd:" + q for q in batch), retries=3)
        except RuntimeError as e:
            print(f"Ayrıntı sorgusu atlandı ({i}): {e}", flush=True)
            continue
        for v in rows:
            w = works.get(m.qid_of(v.get("work")) or "")
            if not w:
                continue
            split = lambda key: [x for x in (v.get(key) or "").split("|") if x]  # noqa: E731
            w.tr_aliases.update(split("altTr"))
            w.original_titles.update(split("origTitles"))
            w.audience_labels.update(split("audiences"))
            try:
                w.min_age = int(float(v["minAge"])) if v.get("minAge") else w.min_age
            except ValueError:
                pass
        time.sleep(1)
    print(f"Ayrıntılar alındı: {len(qids)} eser", flush=True)


# ---------------------------------------------------------------------------------------------------------------
# Open Library
# ---------------------------------------------------------------------------------------------------------------

OL_FIELDS = ("key,title,author_name,cover_i,number_of_pages_median,isbn,language,first_publish_year,edition_count,"
             "subject,ratings_count,readinglog_count,want_to_read_count")
OL_EDITION_FIELDS = OL_FIELDS + ",editions,editions.title,editions.language"


def turkish_edition_title(doc: dict) -> str | None:
    """Yalnızca açıkça Türkçe işaretlenmiş baskının gerçek adı kabul edilir."""
    for edition in (doc.get("editions") or {}).get("docs") or []:
        langs = edition.get("language") or []
        if isinstance(langs, str):
            langs = [langs]
        if "tur" in langs and isinstance(edition.get("title"), str) and edition["title"].strip():
            return edition["title"].strip()
    return None
_last_ol = [0.0]


def ol_get(params: dict) -> dict:
    """Open Library'ye saniyede en fazla bir istek (önceki isteğin süresi de sayılır)."""
    wait = 1.0 - (time.monotonic() - _last_ol[0])
    if wait > 0:
        time.sleep(wait)
    try:
        return http_get_json(OL_SEARCH + "?" + urllib.parse.urlencode(params), timeout=60)
    except RuntimeError as e:
        print(f"  OL atlandı: {e}", flush=True)
        return {"docs": []}
    finally:
        _last_ol[0] = time.monotonic()


def ol_work_key(raw: str | None) -> str | None:
    import re
    hit = re.fullmatch(r"(?:/works/)?(OL[0-9]+W)", raw or "")
    return hit.group(1) if hit else None


def edition_metadata(doc: dict, cache: dict, deadline: float) -> tuple[str | None, int | None]:
    """Toplu aramadaki Türkçe baskı eksikse yalnızca dil işaretli eser için gerçek baskıları doğrula."""
    tr = turkish_edition_title(doc)
    if tr:
        return tr, doc.get("cover_i")
    key = ol_work_key(doc.get("key"))
    if not key or "tur" not in (doc.get("language") or []):
        return None, None
    ck = "tr-edition-v1:" + key
    cached = cache.get(ck)
    if cached:
        return cached["title"], cached.get("cover")
    if time.monotonic() >= deadline:
        return None, None
    for offset in (0, 100):
        if time.monotonic() >= deadline:
            break
        wait = 1.0 - (time.monotonic() - _last_ol[0])
        if wait > 0:
            time.sleep(wait)
        try:
            data = http_get_json(f"https://openlibrary.org/works/{key}/editions.json?limit=100&offset={offset}",
                                 retries=1, timeout=20)
        except RuntimeError:
            break
        finally:
            _last_ol[0] = time.monotonic()
        entries = data.get("entries", [])
        for entry in entries:
            langs = {x.get("key") for x in entry.get("languages", []) if isinstance(x, dict)}
            title = entry.get("title")
            if "/languages/tur" in langs and isinstance(title, str) and title.strip():
                covers = [c for c in entry.get("covers", []) if isinstance(c, int) and c > 0]
                result = {"title": title.strip(), "cover": (covers[0] if covers else doc.get("cover_i"))}
                cache[ck] = result
                return result["title"], result["cover"]
        if len(entries) < 100:
            break
    return None, None


def ol_result(doc: dict) -> dict:
    return {
        "olKey": ("/works/" + ol_work_key(doc.get("key"))) if ol_work_key(doc.get("key")) else None,
        "coverId": doc.get("cover_i"),
        "pages": doc.get("number_of_pages_median"),
        "isbns": m.pick_isbns(doc.get("isbn", [])),
        "subjects": (doc.get("subject") or [])[:60],
        "readinglog": doc.get("readinglog_count") or 0,
        "ratings": doc.get("ratings_count") or 0,
        "year": doc.get("first_publish_year"),
        "authors": (doc.get("author_name") or [])[:2],
        "title": doc.get("title"),
        "languages": doc.get("language") or [],
        "titleTr": turkish_edition_title(doc),
    }


def ol_fresh(entry) -> bool:
    return entry is None or (isinstance(entry, dict) and "readinglog" in entry)


def same_ol_title(actual: str, target: str) -> bool:
    if not actual or not target:
        return False
    if m.normalize(actual) == m.normalize(target):
        return True
    a, b = (m.normalize(t.split(":", 1)[0]) for t in (actual, target))
    return bool(a and len(a) >= 4 and a == b)


def ol_lookup(work: m.WorkRow, cache: dict, allow_network: bool) -> dict | None:
    """Open Library'de eseri arar; Türkçe baskısı olan sonucu tercih eder. Önbellekteki eski kayıt (popülerlik
    alanı olmayan) anahtarıyla tek istekte yenilenir; ağ bütçesi dolmuşsa eski kayıt olduğu gibi kullanılır."""
    cached = cache.get(work.qid, "yok")
    if cached != "yok" and (ol_fresh(cached) or not allow_network):
        return cached
    if cached == "yok" and not allow_network:
        return None
    if isinstance(cached, dict) and cached.get("olKey"):
        data = ol_get({"q": f'key:"{cached["olKey"]}"', "fields": OL_FIELDS, "limit": "1"})
        docs = data.get("docs", [])
        if docs:
            cache[work.qid] = {**cached, **ol_result(docs[0])}
        else:
            cache[work.qid] = {**cached, "readinglog": 0, "ratings": 0}
        return cache[work.qid]
    author = work.authors[0] if work.authors else ""
    queries = [work.title_tr] if work.title_tr else []
    for t in [work.title_en, *sorted(work.original_titles)]:
        if t and all(m.normalize(t) != m.normalize(q) for q in queries):
            queries.append(t)
    best = None
    for title in queries[:3]:
        data = ol_get({"title": title, "author": author, "fields": OL_FIELDS, "limit": "5"})
        target = m.normalize(title)
        docs = [d for d in data.get("docs", []) if same_ol_title(d.get("title", ""), title)
                and (not author or any(m.author_matches(author, a) for a in d.get("author_name") or []))]
        if not author:
            # Yazarı olmayan Wikidata kaydı yalnızca tek, aynı yıl ve başlıkla doğrulanan OL eseriyle çözülür.
            docs = [d for d in docs if work.year and d.get("first_publish_year") == work.year]
            if len({d.get("key") for d in docs}) != 1:
                continue
        docs.sort(key=lambda d: ("tur" not in d.get("language", []), -(d.get("edition_count") or 0)))
        if docs:
            best = docs[0]
            break
    result = ol_result(best) if best else None
    cache[work.qid] = result
    return result


def ol_turkish_title(title: str, author: str, cache: dict) -> str | None:
    """Open Library'de eserin Türkçe baskısının adı (varsa). Sonuç önbelleğe alınır."""
    key = "trtitle-v3:" + m.normalize(title) + "|" + m.normalize(author)
    if key in cache:
        return cache[key]
    data = ol_get({"q": f"{title} language:tur", "author": author, "limit": "3",
                   "fields": "key,title,author_name,language,editions,editions.title,editions.language"})
    found = None
    for d in data.get("docs", []):
        if not same_ol_title(d.get("title") or "", title):
            continue
        if not any(m.author_matches(author, a) for a in d.get("author_name") or []):
            continue
        found, _ = edition_metadata(d, cache, time.monotonic() + 25)
        if found:
            break
    cache[key] = found
    return found


# ---------------------------------------------------------------------------------------------------------------
# Kıyas listesi tohumu
# ---------------------------------------------------------------------------------------------------------------

OL_GENERAL_TOPICS = (
    ("gelisim", 'subject:"self-help" OR subject:"personal development" OR subject:"self-actualization" OR subject:"personal growth"'),
    ("gelisim", 'subject:"popular psychology" OR subject:"emotional intelligence" OR subject:mindfulness OR subject:productivity'),
    ("gelisim", 'subject:motivation OR subject:"self-esteem" OR subject:"personal finance" OR subject:habits'),
    ("gelisim", 'subject:"self-improvement" OR subject:"conduct of life" OR subject:"success in life"'),
    ("gelisim", 'subject:"interpersonal relations" OR subject:"time management" OR subject:"positive psychology"'),
    ("gelisim", 'subject:psychology OR subject:"personal growth"'),
    ("cocuk", 'subject:"children fiction" OR subject:"juvenile fiction" OR subject:"young adult fiction"'),
    ("roman", 'subject:fiction OR subject:novels'),
    ("fantastik", 'subject:fantasy'),
    ("bilimkurgu", 'subject:"science fiction"'),
    ("polisiye", 'subject:"detective and mystery stories" OR subject:"crime fiction"'),
    ("turk", 'subject:"turkish fiction" OR subject:"turkish literature"'),
    ("tarih", 'subject:history OR subject:biography'),
    ("bilim", 'subject:"popular science"'),
    ("felsefe", 'subject:philosophy'),
)

def fetch_ol_general(works: dict[str, m.WorkRow], cache: dict, deadline: float) -> None:
    """Genel konu sorguları: doğrulanmış Türkçe baskı ve gerçek yazar; mevcut WD kimliği korunur."""
    index = {}
    def keys(title, author):
        return (m.normalize(title), m.normalize(author).split()[-1]) if title and author and m.normalize(author).split() else None
    for w in sorted(works.values(), key=lambda w: -w.sitelinks):
        for title in [w.title_tr, w.title_en, *w.original_titles]:
            for author in w.authors:
                k = keys(title, author)
                if k:
                    index.setdefault(k, w)

    def register(doc, category, tr, edition_cover):
        authors = [a.strip() for a in doc.get("author_name") or [] if a and a.strip()]
        key = ol_work_key(doc.get("key"))
        if not tr or not authors or not key:
            return
        title = doc.get("title")
        existing = next((index[k] for t in (tr, title) for a in authors
                         if (k := keys(t, a)) in index), None)
        w = existing or works.get("ol:" + key)
        if w is None:
            w = m.WorkRow(qid="ol:" + key, title_tr=tr, title_en=title, authors=authors[:2],
                          title_source="ol-tr-baski")
            works[w.qid] = w
        if not w.title_tr:
            w.title_tr, w.title_source = tr, "ol-tr-baski"
        if title:
            w.original_titles.add(title)
        w.tr_aliases.add(tr)
        w.sources.add("ol-genel:" + category)
        if not w.year and doc.get("first_publish_year"):
            w.year = m.parse_year(f"{doc['first_publish_year']}-01-01")
        w.subject_labels.update(doc.get("subject") or [])
        data = ol_result(doc)
        data["titleTr"] = tr
        data["coverId"] = data.get("coverId") or edition_cover
        cache[w.qid] = data
        for t in (tr, title):
            for a in authors:
                k = keys(t, a)
                if k:
                    index.setdefault(k, w)

    # Önce bütün konu sayfalarını al. Arama yanıtındaki baskı bilgisi doğrulanmış olanlar ek istek gerektirmez.
    # Kalan baskı denetimi kategorilere sırayla paylaştırılır; gelişim tek başına tüm ağ bütçesini tüketmez.
    pending = defaultdict(list)
    queued = set()
    for category, topic in OL_GENERAL_TOPICS:
        for page in range(1, 9 if category == "gelisim" else 8):
            if time.monotonic() >= deadline:
                break
            query = f"({topic}) language:tur"
            cache_key = f"general-v2:{topic}:{page}"
            if cache_key in cache:
                docs = cache[cache_key]
            else:
                docs = ol_get({"q": query, "fields": OL_EDITION_FIELDS, "sort": "editions", "lang": "tr",
                               "limit": "100", "page": str(page)}).get("docs", [])
                if docs:
                    cache[cache_key] = docs
            if not docs:
                break
            for doc in docs:
                key = ol_work_key(doc.get("key"))
                if not key or not doc.get("author_name"):
                    continue
                tr = turkish_edition_title(doc)
                if tr:
                    register(doc, category, tr, doc.get("cover_i"))
                elif key not in queued and "tur" in (doc.get("language") or []):
                    queued.add(key)
                    pending[category].append(doc)
            if len(docs) < 100:
                break
    from collections import deque
    queues = {c: deque(ds) for c, ds in pending.items()}
    while queues and time.monotonic() < deadline:
        for c in list(queues):
            if time.monotonic() >= deadline:
                break
            doc = queues[c].popleft()
            tr, cover = edition_metadata(doc, cache, deadline)
            if tr:
                register(doc, c, tr, cover)
            if not queues[c]:
                del queues[c]
    print("Open Library genel sorgu adayları:", Counter(
        s for w in works.values() for s in w.sources if s.startswith("ol-genel:")), flush=True)

def find_in_pool(entry: bm.Entry, works: dict[str, m.WorkRow], by_author: dict) -> m.WorkRow | None:
    parts = m.normalize(entry.author).split()
    pool = by_author.get(parts[-1], []) if parts else []
    orig = m.normalize(entry.original) if entry.original else None
    for w in sorted(pool, key=lambda w: -w.sitelinks):
        if w.title_tr and m.title_matches(entry.title, w.title_tr, w.tr_aliases):
            return w
        if orig and any(m.normalize(x or "") == orig for x in [w.title_en, *sorted(w.original_titles)]):
            return w
    return None


def resolve_wikidata(entry: bm.Entry) -> str | None:
    """Wikidata varlık aramasıyla eserin kimliği: yazarı (P50/P170) eşleşen en bilinen sonuç."""
    tries = []
    if entry.original:
        tries.append((entry.original, "en"))
    tries.append((entry.title, "tr"))
    for text, lang in tries:
        try:
            rows = sparql(ENTITY_SEARCH % {"search": sparql_literal(text), "lang": lang}, retries=2, timeout=60)
        except RuntimeError as e:
            print(f"  Varlık araması başarısız ({text}): {e}", flush=True)
            continue
        time.sleep(1)
        cands = [(int(float(r.get("sl", "0"))), m.qid_of(r.get("item"))) for r in rows
                 if m.author_matches(entry.author, r.get("aLabel", ""))
                 and any(same_ol_title(r.get("workLabel", ""), t) for t in (entry.title, entry.original))]
        if cands:
            return max(cands)[1]
    return None


def resolve_openlibrary(entry: bm.Entry, cache: dict) -> dict | None:
    key = "seed-v3:" + m.normalize(entry.title) + "|" + m.normalize(entry.author)
    if key in cache and ol_fresh(cache[key]):
        return cache[key]
    found = None
    titles = list(dict.fromkeys(t for t in (entry.original, entry.title,
                                             entry.original.split(":", 1)[0] if entry.original else "") if t))
    for title in titles:
        data = ol_get({"title": title, "author": entry.author, "fields": OL_EDITION_FIELDS, "limit": "15", "lang": "tr"})
        if not data.get("docs"):
            data = ol_get({"q": f'{title} {entry.author}', "fields": OL_EDITION_FIELDS, "limit": "15", "lang": "tr"})
        target = m.normalize(title)
        docs = [d for d in data.get("docs", []) if same_ol_title(d.get("title", ""), title)
                and any(m.author_matches(entry.author, a) for a in d.get("author_name") or [])]
        docs.sort(key=lambda d: -(d.get("readinglog_count") or 0))
        if docs:
            found = ol_result(docs[0])
            title_tr, cover = edition_metadata(docs[0], cache, time.monotonic() + 25)
            found["titleTr"] = title_tr
            found["coverId"] = found.get("coverId") or cover
            break
    cache[key] = found
    return found


def seed_benchmarks(works: dict[str, m.WorkRow], cache: dict) -> dict[str, list[bm.Entry]]:
    """Kıyas listelerindeki eserleri havuzda bulur; yoksa Wikidata'da kimliğini çözer, o da yoksa Open Library.
    Dönen sözlük: eser kimliği → o esere karşılık gelen kıyas satırları (zorunlu alınır)."""
    entries = bm.turk_okur() + bm.ekrem()
    by_author: dict[str, list[m.WorkRow]] = defaultdict(list)
    for w in works.values():
        for a in w.authors:
            for tok in set(m.normalize(a).split()):
                by_author[tok].append(w)
    seeded: dict[str, list[bm.Entry]] = defaultdict(list)
    to_fetch: dict[str, list[bm.Entry]] = defaultdict(list)
    stats = Counter()
    for e in entries:
        w = find_in_pool(e, works, by_author)
        if w is not None:
            seeded[w.qid].append(e)
            stats["havuzda"] += 1
            continue
        qid = resolve_wikidata(e)
        if qid and qid in works:
            seeded[qid].append(e)
            works[qid].sources.add("tohum")
            stats["havuzda (kimlikle)"] += 1
        elif qid:
            to_fetch[qid].append(e)
        else:
            ol = resolve_openlibrary(e, cache)
            if ol and ol.get("olKey"):
                qid = "ol:" + ol["olKey"].rsplit("/", 1)[-1]
                w = works.get(qid) or m.WorkRow(qid=qid, title_tr="")
                works[qid] = w
                w.sources.add("tohum-openlibrary")
                w.authors = w.authors or list(ol.get("authors") or [e.author])[:1]
                if ol.get("year") and not w.year:
                    w.year = m.parse_year(f"{ol['year']}-01-01")
                cache[qid] = ol
                seeded[qid].append(e)
                stats["Open Library"] += 1
            else:
                stats["bulunamadı"] += 1
                print(f"  Kıyas eseri bulunamadı: {e.title} — {e.author}", flush=True)
    qids = list(to_fetch)
    for i in range(0, len(qids), 60):
        sel = "VALUES ?work { %s }" % " ".join("wd:" + q for q in qids[i:i + 60])
        try:
            rows = sparql(build_query(sel, 0, TITLE_OPTIONAL), retries=3)
        except RuntimeError as e:
            print(f"Tohum sorgusu başarısız: {e}", flush=True)
            continue
        for v in rows:
            w = merge_row(works, v, "tohum")
            if w:
                seeded[w.qid].extend(to_fetch.get(w.qid, []))
                stats["Wikidata tohumu"] += len(to_fetch.get(w.qid, []))
    for qid, resolved in seeded.items():
        if qid in works:
            works[qid].original_titles.update(e.original for e in resolved if e.original)
            works[qid].tr_aliases.update(e.title for e in resolved)
    print(f"Kıyas tohumu: {dict(stats)}", flush=True)
    return seeded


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


def award_kind(w: m.WorkRow) -> str | None:
    for name, kitle, labels in AWARDS:
        if kitle and ("odul:" + name in w.sources or set(labels) & w.awards):
            return kitle
    return None


def pre_score(w: m.WorkRow) -> int:
    return w.sitelinks + (15 if w.has_trwiki else 0) + (10 if any(s.startswith("odul:") for s in w.sources) else 0)


def build(limit: int, use_ol: bool) -> None:
    OUT_DIR.mkdir(exist_ok=True)
    CACHE_DIR.mkdir(exist_ok=True)
    cache_path = CACHE_DIR / "openlibrary.json"
    cache = json.loads(cache_path.read_text()) if cache_path.exists() else {}
    curation = load_curation()
    started = time.monotonic()
    budget = float(os.environ.get("OL_BUDGET_MINUTES", "150")) * 60

    works = fetch_wikidata()
    print(f"Toplam benzersiz eser (Wikidata): {len(works)}", flush=True)
    if use_ol:
        fetch_ol_general(works, cache, min(started + budget, time.monotonic() + 55 * 60))
        cache_path.write_text(json.dumps(cache))
    seeded = seed_benchmarks(works, cache) if use_ol else {}
    cache_path.write_text(json.dumps(cache))
    print(f"Toplam benzersiz eser (tohum dahil): {len(works)}", flush=True)
    for qid, name in WATCH.items():
        w = works.get(qid)
        print(f"İZLENEN {name} ({qid}): " + ("YOK" if w is None else
              f"kaynak={sorted(w.sources)} yazar={w.authors[:1]} bağlantı={w.sitelinks} kategori={m.categorize(w)}"),
              flush=True)

    rejected = Counter()
    no_category = []

    def reject(w, reason):
        rejected[reason] += 1
        if w.qid in WATCH:
            print(f"İZLENEN {WATCH[w.qid]} elendi: {reason}", flush=True)

    # Yetişkin sınıfı yazar başına sınır: yalnızca ödül sorgusundan gelen eserlerden yazar başına en bilinen 5'i.
    award_only = defaultdict(list)
    for w in works.values():
        if w.sources and all(s.startswith("odul:") for s in w.sources) and w.authors:
            award_only[w.authors[0]].append(w)
    award_drop = set()
    for ws in award_only.values():
        ws.sort(key=lambda w: -w.sitelinks)
        award_drop.update(w.qid for w in ws[5:])

    candidates = []
    author_deadline = min(started + budget, time.monotonic() + 10 * 60)
    for w in sorted(works.values(), key=lambda w: (not bool(seeded.get(w.qid)), -w.sitelinks)):
        cur = curation.get(w.qid, {})
        bench = seeded.get(w.qid, [])
        if (cur.get("exclude") or "").strip() in ("1", "true", "evet"):
            reject(w, "editoryal hariç")
            continue
        if w.qid in award_drop and not bench:
            reject(w, "ödül kaynağı: yazar başına 5 eser sınırı")
            continue
        if not w.authors and bench and use_ol:
            for entry in bench:
                real = resolve_openlibrary(entry, cache)
                if real and real.get("authors"):
                    w.authors = real["authors"]
                    cache[w.qid] = real
                    break
        if not w.authors and w.year and use_ol and (w.qid in cache or time.monotonic() < author_deadline):
            recovered = ol_lookup(w, cache, time.monotonic() < author_deadline) or {}
            w.authors = list(recovered.get("authors") or [])
        if not w.authors:
            reject(w, "yazar yok")
            continue
        category = (cur.get("category") or "").strip() or m.categorize(w)
        if category not in m.CATEGORIES and not m.is_excluded(w):
            candidate_ol = cache.get(w.qid) or {}
            if candidate_ol.get("subjects"):
                w.subject_labels.update(candidate_ol["subjects"])
                category = m.categorize(w)
        if category not in m.CATEGORIES and bench and not m.is_excluded(w):
            # Kıyas listesindeki eser editoryal kategoriyle alınır (curation.csv ile aynı statü).
            category = next((e.category for e in bench if e.category in m.CATEGORIES), None)
        if category not in m.CATEGORIES and not m.is_excluded(w):
            # Kategorisiz adaylar OL konu etiketleriyle yeniden sınıflandırılabilir.
            category = None
            no_category.append(w)
        elif category not in m.CATEGORIES:
            reject(w, "kategori yok")
            no_category.append(w)
            continue
        candidates.append((w, category, cur, bench))

    # Ön seçim: kategori başına pay, Open Library'ye girecekler (zorunlu kıyas eserleri önce).
    by_cat: dict[str, list] = defaultdict(list)
    forced = []
    for item in candidates:
        (forced if item[3] else by_cat[item[1]]).append(item)
    share = max(200, limit // 3)
    pre = []
    for cat, items in by_cat.items():
        items.sort(key=lambda x: -pre_score(x[0]))
        pre.extend(items[:share])
    pre.sort(key=lambda x: -pre_score(x[0]))
    # Gelişim adayları öncelikli; kalan bütçeyi popülerlik ve doğrulanmış kaynağa göre kullan.
    priority = [x for x in pre if x[1] == "gelisim"][:350]
    priority_ids = {x[0].qid for x in priority}
    pre = forced + priority + [x for x in pre if x[0].qid not in priority_ids][: int(limit * 1.5)]
    print(f"Open Library zenginleştirmesine giren: {len(pre)} (zorunlu kıyas: {len(forced)})", flush=True)

    fetch_details(works, [w.qid for w, _, _, _ in pre])

    built = []
    for i, (w, category, cur, bench) in enumerate(pre):
        allow = use_ol and time.monotonic() - started <= budget
        if use_ol and w.qid not in cache and not allow:
            reject(w, "Open Library bekliyor (sonraki çalışmada)")
            continue
        ol = ol_lookup(w, cache, allow) if use_ol else None
        if use_ol and i % 100 == 0:
            cache_path.write_text(json.dumps(cache))
            print(f"  {i}/{len(pre)} ({int((time.monotonic() - started) / 60)} dk)", flush=True)
        ol = ol or {}
        if bench and use_ol and allow and not ol.get("coverId") and not w.description_tr:
            for entry in bench:
                enriched = resolve_openlibrary(entry, cache)
                if enriched and enriched.get("coverId"):
                    ol = {**ol, **enriched}
                    cache[w.qid] = ol
                    break
        if category not in m.CATEGORIES:
            w.subject_labels.update(ol.get("subjects") or [])
            category = m.categorize(w)
            if category not in m.CATEGORIES:
                reject(w, "kategori yok")
                continue
        # Başlık etiketi kanıt değildir: İngilizce ya da yabancı özgün adla aynı olan adaylar
        # doğrulanmış bir Türkçe alternatif bulunana kadar reddedilir.
        originals = sorted({x for x in [w.title_en, ol.get("title"), *w.original_titles] if x})
        native_tr = bool(w.languages & m.TURKCE) or set(ol.get("languages") or []) == {"tur"}
        options = [
            (cur.get("title_tr"), "curation"),
            (w.title_tr, w.title_source),
            (ol.get("titleTr"), "ol-tr-baski"),
            *[(e.title, "kiyas") for e in bench],
        ]
        def choose_title(choices):
            for candidate, source in choices:
                if not candidate:
                    continue
                clean = m.clean_title(candidate)
                check = {"id": w.qid, "title": clean, "titleSource": source,
                         "originalTitles": originals, "originalTurkish": native_tr}
                if q.title_problem(check, curation) is None:
                    return clean, source
            return None, None
        title, title_source = choose_title(options)
        if not title and use_ol and allow and (w.title_en or w.original_titles):
            translated = ol_turkish_title(w.title_en or next(iter(w.original_titles), ""), w.authors[0], cache)
            title, title_source = choose_title([(translated, "ol-tr-baski")])
        if not title:
            reject(w, "Türkçe olmayan/özgün adla aynı doğrulanmamış başlık")
            continue
        if not w.year and ol.get("year"):
            w.year = m.parse_year(f"{ol['year']}-01-01")
        pages = m.plausible_pages(ol.get("pages"), category, w.sitelinks)
        easy_override = (cur.get("easy") or "").strip()
        subjects = list(ol.get("subjects") or [])
        bench_kitle = next((e.kitle for e in bench if e.kitle), None)
        clean = m.clean_title(title)
        book = {
            "id": w.qid,
            "title": clean,
            "titleSource": title_source,
            "titleEvidence": {"source": title_source, "label": clean},
            "originalTitles": originals,
            "originalTurkish": native_tr,
            "qualitySubjects": sorted(w.genre_labels | w.form_labels | w.subject_labels | set(subjects)),
            "author": ", ".join(w.authors[:2]),
            "year": w.year,
            "category": category,
            "pages": pages,
            "description": m.clean_description(w.description_tr, title),
            "coverId": ol.get("coverId"),
            "series": w.series_title,
            "seriesIndex": w.series_index if w.series_title else None,
            "easy": (easy_override in ("1", "true", "evet")) if easy_override else m.easy_entry(category, pages),
            "popularity": m.popularity(w.sitelinks, ol.get("readinglog"), ol.get("ratings")),
            "isbns": ol.get("isbns") or [],
            # Wikidata tür etiketleri + Open Library konu etiketlerinden temalar (okur profili için).
            "themes": th.themes_for(sorted(w.genre_labels) + sorted(w.subject_labels) + subjects),
            "audience": m.audience(w.audience_labels, w.genre_labels, subjects, award_kind(w), category, bench_kitle),
            "minAge": w.min_age if w.min_age and 0 < w.min_age < 21 else None,
            "adult": m.is_adult(w.genre_labels, subjects, cur.get("adult")),
            "aliases": m.aliases(clean, w.title_en, w.original_titles, w.tr_aliases,
                                 extra=[e.title for e in bench] + [w.title_tr if title_source != "wikidata-tr" else None],
                                 series=w.series_title, series_index=w.series_index),
        }
        ok, reason = m.quality_gate(book)
        if q.irrelevant(book):
            reject(w, "kapsam dışı kurgu dışı eser")
            continue
        if q.suspicious_author(book):
            reject(w, "geçersiz/rol karışmış yazar")
            continue
        if not ok:
            reject(w, reason)
            continue
        score = book["popularity"] + (15 if w.has_trwiki else 0) + \
            (10 if any(s.startswith("odul:") for s in w.sources) else 0)
        built.append((book, score, bool(bench), w, title_source))
    cache_path.write_text(json.dumps(cache))

    # Aynı gerçek eser farklı OL/WD kimliği, ayrık yazım veya bozulmuş yazar ile gelebilir.
    # Önce WD öncelikli birleşim, sonra katalog kesimi: kıyas kaydının eş adı korunur.
    all_books = [x[0] for x in built]
    audit = q.audit(all_books, curation)
    by_id = {x[0]["id"]: x for x in built}
    bad_authors = {b["id"] for b in audit["authors"]}
    duplicates = {b["id"]: a["id"] for a, b in audit["duplicates"] if a["id"] != b["id"]}
    # Aynı doğrulanmış OL iş kimliği de doğrudan eser eşitliği kanıtıdır.
    # Bu kontrolü de son sıralamadan önce WD öncelikli uygula.
    ol_canonical = {}
    for b in sorted(all_books, key=lambda x: (not x["id"].startswith("Q"), -x["popularity"], x["id"])):
        if b["id"] in bad_authors or b["id"] in duplicates:
            continue
        key = (cache.get(b["id"]) or {}).get("olKey")
        if key:
            if key in ol_canonical:
                duplicates[b["id"]] = ol_canonical[key]
            else:
                ol_canonical[key] = b["id"]
    forced_ids = {x[0]["id"] for x in built if x[2]}
    for removed_id, kept_id in duplicates.items():
        if removed_id in bad_authors:
            continue
        if kept_id in bad_authors:
            continue
        kept = by_id[kept_id][0]
        removed = by_id[removed_id][0]
        existing_aliases = list(kept.get("aliases") or [])
        for alias in [removed["title"], *(removed.get("aliases") or [])]:
            if q.compact(alias) != q.compact(kept["title"]) and alias not in existing_aliases:
                existing_aliases.append(alias)
        kept["aliases"] = existing_aliases
        if removed_id in forced_ids:
            forced_ids.add(kept_id)
    cleaned = []
    for book, score, is_bench, w, title_source in built:
        if book["id"] in bad_authors:
            reject(w, "geçersiz/rol karışmış yazar")
            continue
        if book["id"] in duplicates and duplicates[book["id"]] not in bad_authors:
            reject(w, "yinelenen ad+soyad (katlanmış/bulanık)")
            continue
        cleaned.append((book, score, book["id"] in forced_ids, w, title_source))
    built = cleaned

    # Son kesim: 3000–5000 bandı; popülerlik + trwiki + ödül puanı. Kıyas eserleri her zaman kalır.
    previous_ids = set()
    if ASSET.exists():
        with gzip.open(ASSET, "rt", encoding="utf-8") as f:
            previous_ids = {b["id"] for b in json.load(f)["books"]}
    # Kıyas ve gelişim önceliği korunur; yinelenen OL kimliklerinde eski katalog kimliği tercih edilir.
    built.sort(key=lambda x: (not x[2], x[0]["category"] != "gelisim", x[0]["id"] not in previous_ids, -x[1]))
    books, seen_keys, seen_ids, seen_ol, per_cat = [], set(), set(), set(), Counter()
    cap = max(300, limit // 4)
    sources_of = {}
    for book, score, is_bench, w, title_source in built:
        key = (m.normalize(book["title"]), m.normalize(book["author"]))
        ol_key = (cache.get(book["id"]) or {}).get("olKey")
        if key in seen_keys or book["id"] in seen_ids or (ol_key and ol_key in seen_ol):
            reject(w, "yinelenen ad+yazar")
            continue
        if not is_bench and (len(books) >= limit or per_cat[book["category"]] >= cap):
            reject(w, "katalog sınırı (popülerlik kesimi)")
            continue
        seen_keys.add(key)
        seen_ids.add(book["id"])
        if ol_key:
            seen_ol.add(ol_key)
        per_cat[book["category"]] += 1
        books.append(book)
        sources_of[book["id"]] = (sorted(w.sources), title_source)
    books.sort(key=lambda b: -b["popularity"])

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

    write_report(books, rejected, len(works), version, no_category, sources_of)
    print(f"Katalog yazıldı: {ASSET} ({len(books)} eser, sürüm {version})", flush=True)


def benchmark_section(books: list[dict], sources_of: dict) -> list[str]:
    lines = []
    for name, entries, target in (("Türk okur kıyas listesi", bm.turk_okur(), 180), ("Ekrem'in 39 seçimi", bm.ekrem(), 35)):
        found, missing = bm.coverage(entries, books)
        auto = [b for _, b in found if any(not s.startswith("tohum") for s in sources_of.get(b["id"], ([], None))[0])]
        curated = [b for _, b in found if sources_of.get(b["id"], ([], None))[1] == "curation"]
        lines += [
            f"## {name}: {len(found)}/{len(entries)} (hedef ≥ {target})",
            "",
            f"- Genel sorgularla gelen: {len(auto)}; kıyas tohumuyla gelen (Wikidata/Open Library kimlik çözümü): "
            f"{len(found) - len(auto)}",
            f"- Türkçe adı curation ile doğrulanan: {len(curated)}",
            f"- Türkçe adı kıyas listesinden alınan: "
            f"{sum(1 for _, b in found if sources_of.get(b['id'], ([], None))[1] == 'kiyas')}",
            "",
            "Eksikler:" if missing else "Eksik yok.",
            *[f"- {e.title} — {e.author}" for e in missing],
            "",
        ]
    return lines


def write_report(books: list[dict], rejected: Counter, total: int, version: int, no_category: list | None = None,
                 sources_of: dict | None = None) -> None:
    n = len(books) or 1
    sources_of = sources_of or {}
    per_cat = Counter(b["category"] for b in books)
    per_src = Counter(s for b in books for s in sources_of.get(b["id"], ([], None))[0])
    per_aud = Counter(b.get("audience") or "bilinmiyor" for b in books)
    quality_audit = q.audit(books, load_curation())
    lines = [
        f"# Katalog raporu — sürüm {version}",
        "",
        f"- Aday benzersiz eser (Wikidata + tohum): {total}",
        f"- Kataloğa giren: {len(books)} (hedef {MIN_CATALOG}–{MAX_CATALOG})",
        f"- Kapağı olan: {sum(1 for b in books if b['coverId'])} (%{100 * sum(1 for b in books if b['coverId']) // n})",
        f"- Sayfa sayısı olan: {sum(1 for b in books if b['pages'])} (%{100 * sum(1 for b in books if b['pages']) // n})",
        f"- Teması çıkarılan: {sum(1 for b in books if b.get('themes'))} (%{100 * sum(1 for b in books if b.get('themes')) // n})",
        f"- Tanıtım cümlesi olan: {sum(1 for b in books if b['description'])} (%{100 * sum(1 for b in books if b['description']) // n})",
        f"- ISBN'i olan: {sum(1 for b in books if b['isbns'])}",
        f"- Takma adı olan: {sum(1 for b in books if b.get('aliases'))}",
        f"- Kolay başlangıç işaretli: {sum(1 for b in books if b['easy'])}",
        f"- Yetişkin içerik işaretli: {sum(1 for b in books if b.get('adult'))}",
        f"- En düşük yaşı bilinen: {sum(1 for b in books if b.get('minAge'))}",
        f"- Kitle: {', '.join(f'{k} {v}' for k, v in per_aud.most_common())}",
        "",
        *benchmark_section(books, sources_of),
        "## Kaynaklar (bir eser birden çok kaynaktan gelebilir)",
        "",
        "| Kaynak | Eser |",
        "| --- | ---: |",
        *[f"| {k} | {v} |" for k, v in per_src.most_common()],
        "",
        "## Kalite (gerçek eser kimliği ve içerik)",
        "",
        f"- Yinelenen eser: {len(quality_audit['duplicates'])}",
        f"- Türkçe olmayan/özgün adla aynı doğrulanmamış başlık: {len(quality_audit['titles'])}",
        f"- Yazarsız/rol karışmış yazar: {len(quality_audit['authors'])}",
        f"- Kapsam dışı kurgu dışı eser: {len(quality_audit['irrelevant'])}",
        f"- Ham başlık/özgün ad/konu kanıtı eksik: {len(quality_audit['missing_evidence'])}",
        "",
        "## Türkçe başlık kaynakları",
        "",
        *[f"- {src}: {sum(b.get('titleSource') == src for b in books)}" for src in sorted(m.TITLE_SOURCES)],
        f"- Türkçe başlık kaynağı doğrulanmamış: {sum(b.get('titleSource') not in m.TITLE_SOURCES for b in books)}",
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
        *[f"- {b['title']} — {b['author']} ({b['category']}, {b['year'] or '?'}, {b['popularity']})" for b in books[:25]],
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
    ap.add_argument("--limit", type=int, default=4500)
    ap.add_argument("--no-openlibrary", action="store_true")
    args = ap.parse_args()
    build(min(args.limit, MAX_CATALOG), not args.no_openlibrary)
