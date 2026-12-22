"""Türk okur tanınırlığı: `kaynak/trwiki_goruntulenme.json.gz` anlık görüntüsünden eser başına aylık ortalama
Türkçe Vikipedi görüntülenmesi (KARARLAR #77).

Ağ kullanmaz, deterministiktir. Çıktı `app/src/main/resources/turk_tanin.json.gz`:
{"kaynak", "donem", "erisim", "aylik": {eser kimliği: aylık ortalama görüntülenme (tamsayı)}}.
Türkçe maddesi olmayan eser dosyada yoktur; motor onun tanınırlığını genel bilinirlikten (Vikipedi dil sayısı)
tahmin eder (`TurkTanin.kt`). Anlık görüntüyü yenilemek için `indir.py` (wikidata.org + wikimedia.org).

Kullanım: python3 tools/catalog/turk/turk_tanin.py
"""
from __future__ import annotations

import gzip
import json
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
SNAPSHOT = HERE / "kaynak" / "trwiki_goruntulenme.json.gz"
OUT = ROOT / "app/src/main/resources/turk_tanin.json.gz"


def build(snapshot: dict, catalog_ids: set[str]) -> dict[str, int]:
    months = 12
    return {qid: int(round(int(it.get("views", 0)) / months)) for qid, it in sorted(snapshot.get("items", {}).items())
            if qid in catalog_ids}


def main() -> None:
    books = json.load(gzip.open(ROOT / "app/src/main/assets/catalog.json.gz"))["books"]
    snap = json.load(gzip.open(SNAPSHOT))
    aylik = build(snap, {b["id"] for b in books})
    with gzip.GzipFile(OUT, "wb", mtime=0) as f:
        f.write(json.dumps({"kaynak": "Türkçe Vikipedi madde görüntülenmeleri (CC0), son 12 tam ay ortalaması",
                            "donem": snap["donem"], "erisim": snap["erisim"], "aylik": aylik},
                           ensure_ascii=False, sort_keys=True).encode("utf-8"))
    print(f"{len(aylik)}/{len(books)} eser → {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
