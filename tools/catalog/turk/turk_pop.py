"""Türk okur popülerliği: `kaynak/trwiki_goruntulenme.json.gz` anlık görüntüsünden eser başına puan üretir.

Ağ kullanmaz, deterministiktir. Çıktı `app/src/main/resources/turk_pop.json.gz` ({eser kimliği: puan}); motor bu
dosyayı `CanonLists` ile aynı yoldan okur. Puan = round(10 · log10(1 + aylık ortalama görüntülenme)): ayda 10
görüntülenme 10, 100 → 20, 1.000 → 30, 10.000 → 40. Türkçe maddesi olmayan eser dosyada yoktur (puanı uydurulmaz).

Kullanım: python3 tools/catalog/turk/turk_pop.py [--report]
"""
from __future__ import annotations

import argparse
import gzip
import json
import math
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
SNAPSHOT = HERE / "kaynak" / "trwiki_goruntulenme.json.gz"
OUT = ROOT / "app/src/main/resources/turk_pop.json.gz"
REPORT = ROOT / "tools/catalog/out/turk-pop-raporu.md"


def score(views_12m: int) -> int:
    """12 aylık toplam görüntülenmeden puan (log ölçek)."""
    return int(round(10 * math.log10(1 + max(0, views_12m) / 12.0)))


def build(snapshot: dict, catalog_ids: set[str]) -> dict[str, int]:
    return {qid: score(int(it.get("views", 0))) for qid, it in sorted(snapshot.get("items", {}).items()) if qid in catalog_ids}


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--report", action="store_true")
    args = ap.parse_args()
    books = json.load(gzip.open(ROOT / "app/src/main/assets/catalog.json.gz"))["books"]
    snap = json.load(gzip.open(SNAPSHOT))
    scores = build(snap, {b["id"] for b in books})
    with gzip.GzipFile(OUT, "wb", mtime=0) as f:
        f.write(json.dumps({"kaynak": snap["kaynak"], "erisim": snap["erisim"], "donem": snap["donem"], "puan": scores},
                           ensure_ascii=False, sort_keys=True).encode("utf-8"))
    print(f"{len(scores)}/{len(books)} eser puanlandı → {OUT.relative_to(ROOT)}")
    if args.report:
        by = {b["id"]: b for b in books}
        top = sorted(scores.items(), key=lambda kv: -kv[1])
        lines = ["# Türk okur popülerliği raporu", "",
                 f"Kaynak: {snap['kaynak']}; dönem {snap['donem'][0]}–{snap['donem'][1]}, erişim {snap['erisim']}.",
                 f"Puanlanan eser: {len(scores)} / {len(books)}.", "", "## En yüksek 30", ""]
        lines += [f"- {by[q]['title']} — {by[q]['author']} (Türk {s}, genel {by[q]['popularity']})" for q, s in top[:30]]
        lines += ["", "## Genel popülerliği düşük (≤ 30), Türk puanı en yüksek 30", ""]
        low = [(q, s) for q, s in top if by[q]["popularity"] <= 30][:30]
        lines += [f"- {by[q]['title']} — {by[q]['author']} (Türk {s}, genel {by[q]['popularity']})" for q, s in low]
        REPORT.write_text("\n".join(lines) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
