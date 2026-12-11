"""Motor v4.1: derleme zamanında üretilen "benzer kitap" grafiği (ağ yok, deterministik).

Her eser için özellik torbası:
- Open Library konu etiketleri (`qualitySubjects`): küçük harf, aksansız; tam etiket, "--" / "," / ":" ile ayrılan
  alt ifadeler ve anlamlı tek kelimeler ("Grey wolf" → "grey wolf" + "wolf"). Genel etiketler
  `genel_etiketler.txt` kara listesiyle (gerekçeli) atılır.
- Kaba özellikler: katalog temaları, 25 yıllık dönem, kategori, özgün Türkçe eser. Ağırlıkları ×0,3.

TF-IDF (ikili tf, idf = ln(N / df)); yalnız 1 eserde ya da eserlerin > %8'inde geçen konu belirteci atılır.
Komşu koşulları: farklı yazar, farklı seri, en az 2 ortak özgül konu etiketi (tek kelime, ortak çok kelimeli bir
ifadenin parçasıysa ayrıca sayılmaz). Eser başına benzerliği en yüksek ≤ 30 komşu (kosinüs, 2 ondalık) ve eser güven
puanı (özgül etiket sayısı × ortalama özgüllük).

Çıktı: app/src/main/resources/similar.json.gz (CanonLists gibi Java kaynağı: alan katmanı Context'siz okur).

Kullanım: python3 tools/catalog/benzer/similar.py [--check] [--report]
"""
from __future__ import annotations

import argparse
import gzip
import io
import json
import math
import random
import re
import sys
import unicodedata
from collections import defaultdict
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
CATALOG = ROOT / "app/src/main/assets/catalog.json.gz"
LISTS = ROOT / "app/src/main/resources/canon_lists.json"
OUT = ROOT / "app/src/main/resources/similar.json.gz"
BLACKLIST = HERE / "genel_etiketler.txt"
REPORT = HERE.parent / "out/benzer-raporu.md"

MAX_NEIGHBORS = 30
MIN_SHARED = 2
MAX_DF_SHARE = 0.08
COARSE_WEIGHT = 0.3
WORD_WEIGHT = 0.7
MIN_SIM = 0.05

STOP = {
    "the", "and", "for", "with", "from", "into", "of", "in", "on", "at", "to", "by", "a", "an", "etc", "des", "les",
    "pour", "la", "le", "de", "del", "los", "las", "et", "und", "der", "die", "das", "ve", "ile", "bir",
    # Esere özgü olmayan genel kelimeler (tek kelime belirteci olarak).
    "fiction", "fictional", "novel", "novels", "general", "juvenile", "children", "childrens", "story", "stories",
    "literature", "literary", "book", "books", "works", "work", "author", "authors", "one", "young", "adult", "adults",
    "readers", "reading", "level", "language", "materials", "english", "american", "translations", "edition",
    "collection", "collections", "anthologies", "anthology", "classic", "classics", "texts", "criticism",
    "interpretation", "history", "life", "people", "nonfiction", "romans", "nouvelles", "jeunesse", "ficcion",
    "juvenil", "novela", "roman",
}


def strip_accents(s: str) -> str:
    s = s.replace("ı", "i").replace("İ", "i")
    return "".join(ch for ch in unicodedata.normalize("NFKD", s) if not unicodedata.combining(ch))


def norm(s: str) -> str:
    s = strip_accents(s.lower())
    s = re.sub(r"[^a-z0-9]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def load_blacklist(path: Path = BLACKLIST) -> tuple[set[str], list[re.Pattern]]:
    exact: set[str] = set()
    patterns: list[re.Pattern] = []
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        term = line.split("|", 1)[0].strip()
        if term.startswith("re:"):
            patterns.append(re.compile(term[3:]))
        else:
            exact.add(norm(term))
    return exact, patterns


def blocked(term: str, raw: str, black: tuple[set[str], list[re.Pattern]]) -> bool:
    exact, patterns = black
    if term in exact:
        return True
    low = strip_accents(raw.lower()).strip()
    return any(p.search(low) or p.search(term) for p in patterns)


def subject_tokens(subjects: list[str], black) -> set[str]:
    """Konu etiketlerinden belirteçler: tam etiket, alt ifadeler, anlamlı kelimeler (tek ad alanı)."""
    out: set[str] = set()
    for raw in subjects or []:
        if blocked(norm(raw), raw, black):
            continue
        parts = [raw] + re.split(r"\s*(?:--|,|:|;|\(|\))\s*", raw)
        for p in parts:
            t = norm(p)
            if not t or blocked(t, p, black):
                continue
            if len(t) >= 3 and not t.isdigit():
                out.add(t)
            for w in t.split():
                if len(w) >= 4 and w not in STOP and not w.isdigit() and not blocked(w, w, black):
                    out.add(w)
    return out


def era(year) -> str | None:
    if not isinstance(year, int):
        return None
    return str((year // 25) * 25)


def coarse_tokens(b: dict) -> set[str]:
    out = {"c:" + b.get("category", "-")}
    for t in b.get("themes") or []:
        out.add("t:" + t)
    e = era(b.get("year"))
    if e:
        out.add("e:" + e)
    if b.get("originalTurkish"):
        out.add("o:tr")
    return out


def shared_specific(a: set[str], b: set[str]) -> int:
    """Ortak özgül etiket sayısı: ortak bir çok kelimeli ifadenin parçası olan kelime ayrıca sayılmaz."""
    shared = a & b
    multi = [t for t in shared if " " in t]
    words_in_multi = {w for t in multi for w in t.split()}
    singles = [t for t in shared if " " not in t and t not in words_in_multi]
    # Tek kelimelik bir ifade ile aynı kelime belirteci tek belirteçtir (aynı ad alanı); ek sayım yok.
    return len(multi) + len(singles)


def build(books: list[dict], black=None) -> dict:
    black = black or load_blacklist()
    n = len(books)
    subj = {b["id"]: subject_tokens(b.get("qualitySubjects") or [], black) for b in books}
    df: dict[str, int] = defaultdict(int)
    for toks in subj.values():
        for t in toks:
            df[t] += 1
    max_df = MAX_DF_SHARE * n
    keep = {t for t, c in df.items() if 1 < c <= max_df}
    subj = {k: {t for t in v if t in keep} for k, v in subj.items()}
    coarse = {b["id"]: coarse_tokens(b) for b in books}
    cdf: dict[str, int] = defaultdict(int)
    for toks in coarse.values():
        for t in toks:
            cdf[t] += 1

    def idf(c: int) -> float:
        return math.log(n / c)

    vec: dict[str, dict[str, float]] = {}
    for b in books:
        v: dict[str, float] = {}
        for t in subj[b["id"]]:
            v[t] = idf(df[t]) * (WORD_WEIGHT if " " not in t else 1.0)
        for t in coarse[b["id"]]:
            v[t] = idf(cdf[t]) * COARSE_WEIGHT
        norm2 = math.sqrt(sum(x * x for x in v.values())) or 1.0
        vec[b["id"]] = {t: x / norm2 for t, x in v.items()}

    # Güven: özgül etiket sayısı (doygunluk ~6) × ortalama özgüllük (katalog ortancasına göre, en çok 1).
    all_idf = sorted(idf(df[t]) for t in keep)
    ref = all_idf[len(all_idf) // 2] if all_idf else 1.0
    conf: dict[str, float] = {}
    for b in books:
        toks = subj[b["id"]]
        if not toks:
            conf[b["id"]] = 0.0
            continue
        mean_idf = sum(idf(df[t]) for t in toks) / len(toks)
        c = (1.0 - math.exp(-len(toks) / 6.0)) * min(1.0, mean_idf / ref)
        conf[b["id"]] = round(c, 2)

    postings: dict[str, list[str]] = defaultdict(list)
    for bid, toks in subj.items():
        for t in toks:
            postings[t].append(bid)
    by_id = {b["id"]: b for b in books}
    neighbors: dict[str, list[list]] = {}
    for b in books:
        a = b["id"]
        cand: set[str] = set()
        for t in subj[a]:
            cand.update(postings[t])
        cand.discard(a)
        scored = []
        va = vec[a]
        for c in cand:
            o = by_id[c]
            if o.get("author") == b.get("author"):
                continue
            if b.get("series") and o.get("series") == b.get("series"):
                continue
            if shared_specific(subj[a], subj[c]) < MIN_SHARED:
                continue
            vc = vec[c]
            small, big = (va, vc) if len(va) <= len(vc) else (vc, va)
            s = sum(x * big.get(t, 0.0) for t, x in small.items())
            s = round(s, 2)
            if s >= MIN_SIM:
                scored.append((s, c))
        scored.sort(key=lambda x: (-x[0], x[1]))
        if scored:
            neighbors[a] = [[c, s] for s, c in scored[:MAX_NEIGHBORS]]
    return {"version": 1, "neighbors": neighbors, "confidence": {k: v for k, v in sorted(conf.items()) if v > 0}}


def serialize(graph: dict, catalog_version) -> bytes:
    data = dict(graph)
    data["catalog"] = catalog_version
    text = json.dumps(data, ensure_ascii=False, sort_keys=True, separators=(",", ":"))
    buf = io.BytesIO()
    with gzip.GzipFile(fileobj=buf, mode="wb", mtime=0, compresslevel=9, filename="") as f:
        f.write(text.encode("utf-8"))
    return buf.getvalue()


def load_catalog() -> dict:
    with gzip.open(CATALOG, "rt", encoding="utf-8") as f:
        return json.load(f)


# ---------------------------------------------------------------- Kalite raporu (gerçek kullanıcıdan bağımsız)

def theme_neighbors(books: list[dict], k: int = MAX_NEIGHBORS) -> dict[str, list[list]]:
    """Kıyas: yalnız tema komşuluğu (ReadPredictor'ın eski benzerliğine yakın: ilk 4 tema + tür), aynı yazar hariç."""
    by_theme: dict[str, list[str]] = defaultdict(list)
    th = {b["id"]: (b.get("themes") or [])[:4] for b in books}
    for b in books:
        for t in th[b["id"]]:
            by_theme[t].append(b["id"])
    by_id = {b["id"]: b for b in books}
    out = {}
    for b in books:
        ta = th[b["id"]]
        if not ta:
            continue
        cand = {c for t in ta for c in by_theme[t]} - {b["id"]}
        sc = []
        for c in cand:
            o = by_id[c]
            if o.get("author") == b.get("author"):
                continue
            tc = th[c]
            x = sum((1 - 0.15 * i) * (1 - 0.15 * tc.index(t)) for i, t in enumerate(ta) if t in tc)
            x /= math.sqrt(len(ta) * len(tc))
            if o.get("category") == b.get("category"):
                x += 0.15
            # Eşitlikte popülerlik (eski motorun bilinirlik önseli gibi), sonra kimlik.
            sc.append((round(x, 4), o.get("popularity", 0), c))
        sc.sort(key=lambda z: (-z[0], -z[1], z[2]))
        out[b["id"]] = [[c, s] for s, _, c in sc[:k]]
    return out


def random_neighbors(books: list[dict], seed: int, k: int = MAX_NEIGHBORS) -> dict[str, list[list]]:
    rng = random.Random(seed)
    ids = [b["id"] for b in books]
    by_id = {b["id"]: b for b in books}
    out = {}
    for b in books:
        pool = [c for c in rng.sample(ids, k * 2) if c != b["id"] and by_id[c].get("author") != b.get("author")]
        out[b["id"]] = [[c, 1.0] for c in pool[:k]]
    return out


def popular_neighbors(books: list[dict], k: int = MAX_NEIGHBORS) -> dict[str, list[list]]:
    """Kıyas: herkese aynı en popüler eserler (bilinirlik tabanı)."""
    top = sorted(books, key=lambda b: (-b.get("popularity", 0), b["id"]))[: k * 3]
    out = {}
    for b in books:
        out[b["id"]] = [[o["id"], 1.0] for o in top if o.get("author") != b.get("author")][:k]
    return out


def list_holdout(books: list[dict], lists: list[dict], graph: dict[str, list[list]], seeds=range(5),
                 low_only: bool = False, budget: int = 50) -> tuple[float, int]:
    """Her kaynaklı listede üyelerin %30'u gizlenir; kalan üyelerin komşularından toplanan aday sıralamasının ilk
    `budget` adayında gizlenenlerin bulunma oranı. Kalan üyelerle aynı yazarlı gizlenenler (yazar kaynağı zaten
    bulur) ve kalan üyelerle aynı serideki gizlenenler sayılmaz. `low_only`: yalnız popülerlik alt yarısındaki
    gizlenenler (kuyruk)."""
    by_id = {b["id"]: b for b in books}
    pops = sorted(b.get("popularity", 0) for b in books)
    median = pops[len(pops) // 2]
    found = total = 0
    for seed in seeds:
        rng = random.Random(1000 + seed)
        for lst in lists:
            if lst.get("kind") == "kiyas":
                continue
            members = sorted(m for m in lst["members"] if m in by_id)
            if len(members) < 8:
                continue
            hidden = set(rng.sample(members, max(2, int(len(members) * 0.3))))
            kept = [m for m in members if m not in hidden]
            kept_authors = {by_id[m].get("author") for m in kept}
            kept_series = {by_id[m].get("series") for m in kept if by_id[m].get("series")}
            target = {h for h in hidden if by_id[h].get("author") not in kept_authors
                      and by_id[h].get("series") not in kept_series}
            if low_only:
                target = {h for h in target if by_id[h].get("popularity", 0) <= median}
            if not target:
                continue
            score: dict[str, float] = defaultdict(float)
            for m in kept:
                for c, s in graph.get(m, []):
                    if c in members and c not in hidden:
                        continue
                    score[c] += s
            ranked = sorted(score.items(), key=lambda x: (-x[1], x[0]))[:budget]
            found += sum(1 for c, _ in ranked if c in target)
            total += len(target)
    return (found / total if total else 0.0), total


def quality_report(books: list[dict], lists: list[dict], graph: dict) -> tuple[str, dict]:
    nb = graph["neighbors"]
    methods = {
        "benzerlik grafiği": nb,
        "yalnız tema": theme_neighbors(books),
        "popülerlik": popular_neighbors(books),
        "rastgele": random_neighbors(books, seed=7),
    }
    pops = sorted(b.get("popularity", 0) for b in books)
    median = pops[len(pops) // 2]
    low = [b for b in books if b.get("popularity", 0) <= median]
    lines = ["# Benzerlik grafiği kalite raporu (Motor v4.1)", "",
             "Profil-2'den bağımsız ölçüm: her kaynaklı okuma listesinde (kıyas listesi hariç, ≥ 8 üye) üyelerin %30'u "
             "gizlenir (5 tohum); kalan üyelerin komşularından toplanan adayların ilk 50'sinde gizlenenlerin bulunma "
             "oranı. Kalan üyelerle aynı yazar ya da seriden gizlenenler sayılmaz (onları yazar/seri kaynağı bulur).", "",
             "| Yöntem | Tüm gizlenenler | Kuyruk (alt yarı) gizlenenler |", "|---|---|---|"]
    result = {}
    for name, g in methods.items():
        r_all, n_all = list_holdout(books, lists, g)
        r_low, n_low = list_holdout(books, lists, g, low_only=True)
        result[name] = (r_all, r_low)
        lines.append(f"| {name} | %{100 * r_all:.1f} (n={n_all}) | %{100 * r_low:.1f} (n={n_low}) |")
    with_nb = sum(1 for b in books if nb.get(b["id"]))
    low_nb = sum(1 for b in low if nb.get(b["id"]))
    sizes = [len(v) for v in nb.values()]
    lines += ["", f"- Komşusu olan eser: {with_nb}/{len(books)} (kuyrukta {low_nb}/{len(low)}).",
              f"- Ortalama komşu sayısı (komşusu olanlarda): {sum(sizes) / max(1, len(sizes)):.1f}.",
              f"- Güven puanı > 0 olan eser: {len(graph['confidence'])}."]
    by_id = {b["id"]: b for b in books}
    lines += ["", "## Örnek komşular", ""]
    examples = sorted(books, key=lambda b: (-b.get("popularity", 0), b["id"]))[:4] + \
        sorted(low, key=lambda b: b["id"])[:: max(1, len(low) // 4)][:4]
    for b in examples:
        ns = ", ".join(f"{by_id[c]['title']} ({s})" for c, s in nb.get(b["id"], [])[:5]) or "komşu yok"
        lines.append(f"- {b['title']} (popülerlik {b.get('popularity', 0)}): {ns}")
    return "\n".join(lines) + "\n", result


def main(argv=None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true", help="gömülü dosya bu betiğin çıktısıyla aynı mı")
    ap.add_argument("--report", action="store_true", help="kalite raporunu yaz")
    a = ap.parse_args(argv)
    cat = load_catalog()
    graph = build(cat["books"])
    data = serialize(graph, cat.get("version"))
    if a.check:
        same = OUT.exists() and OUT.read_bytes() == data
        print("similar.json.gz güncel" if same else "similar.json.gz güncel değil: similar.py'yi çalıştırın")
        return 0 if same else 1
    OUT.write_bytes(data)
    print(f"{OUT.relative_to(ROOT)}: {len(data)} bayt, {len(graph['neighbors'])} eserin komşusu var")
    if a.report:
        lists = json.loads(LISTS.read_text(encoding="utf-8"))["lists"]
        text, _ = quality_report(cat["books"], lists, graph)
        REPORT.parent.mkdir(parents=True, exist_ok=True)
        REPORT.write_text(text, encoding="utf-8")
        print(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
