"""Kıyas listeleri (V1): Türk okur 200 ve Ekrem'in 39 seçimi.

Ağ gerektirmez. Hem veri hattı (rapor + eksik eserleri tohumlama) hem testler kullanır.
Eşleşme kuralı uygulamadaki CatalogCoverageTest ile aynıdır: başlık (ya da takma ad) katlanmış eşitlik veya
tam kelime dizisi olarak içerme + yazar soyadı.
"""
from __future__ import annotations

import csv
from dataclasses import dataclass
from pathlib import Path

import mapping as m

HERE = Path(__file__).resolve().parent
TURK_OKUR = HERE / "benchmarks" / "turk_okur_200.csv"
EKREM = HERE / "benchmarks" / "ekrem_39.csv"


@dataclass(frozen=True)
class Entry:
    title: str          # Türkçe başlık (kataloğa girerken Wikidata Türkçe adı yoksa bu kullanılır)
    author: str         # tam yazar adı
    original: str       # özgün ad (Wikidata/Open Library'de bulmak için)
    category: str       # uygulama kategorisi
    kitle: str | None   # cocuk | genc | yetiskin
    match_title: str    # eşleşmede kullanılan başlık parçası
    match_author: str   # eşleşmede kullanılan yazar parçası
    source: str         # turk_okur_200 | ekrem_39


def _rows(path: Path) -> list[dict]:
    with path.open(encoding="utf-8") as f:
        return list(csv.DictReader(line for line in f if not line.startswith("#")))


def turk_okur() -> list[Entry]:
    return [
        Entry(r["baslik_tr"].strip(), r["yazar"].strip(), (r.get("ozgun_baslik") or "").strip(), r["tur"].strip(),
              r["kitle"].strip(), r["baslik_tr"].strip(), r["yazar"].strip(), "turk_okur_200")
        for r in _rows(TURK_OKUR)
    ]


def ekrem() -> list[Entry]:
    return [
        Entry(r["baslik_tr"].strip(), r["yazar_tam"].strip(), (r.get("ozgun_baslik") or "").strip(), "",
              None, r["arama"].strip(), r["yazar"].strip(), "ekrem_39")
        for r in _rows(EKREM)
    ]


def ekrem_matches(entry: Entry, book: dict) -> bool:
    """RealUserEvalTest ile aynı kural: başlık (ya da takma adlardan biri) arama parçasını, yazar alanı soyadı
    parçasını içerir (katlanmış)."""
    want = m.normalize(entry.match_title)
    titles = [book.get("title", ""), *(book.get("aliases") or [])]
    return any(want in m.normalize(t) for t in titles) and \
        m.normalize(entry.match_author) in m.normalize(book.get("author", ""))


def turk_matches(entry: Entry, book: dict) -> bool:
    return m.author_matches(entry.match_author, book.get("author", "")) and \
        m.title_matches(entry.match_title, book.get("title", ""), book.get("aliases") or [])


def matches(entry: Entry, book: dict) -> bool:
    return ekrem_matches(entry, book) if entry.source == "ekrem_39" else turk_matches(entry, book)


def coverage(entries: list[Entry], books: list[dict]) -> tuple[list[tuple[Entry, dict]], list[Entry]]:
    """(bulunanlar, eksikler). Yazar soyadına göre ön dizinle hızlı."""
    by_token: dict[str, list[dict]] = {}
    for b in books:
        for tok in set(m.normalize(b.get("author", "")).split()):
            by_token.setdefault(tok, []).append(b)
    found, missing = [], []
    for e in entries:
        parts = m.normalize(e.match_author).split()
        pool = by_token.get(parts[-1], []) if parts else []
        if e.source == "ekrem_39":
            pool = books  # parça eşleşmesi: soyadı parçası tam kelime olmayabilir ("Guin", "Exupéry")
        hit = next((b for b in sorted(pool, key=lambda b: -(b.get("popularity") or 0)) if matches(e, b)), None)
        if hit is None:
            missing.append(e)
        else:
            found.append((e, hit))
    return found, missing
