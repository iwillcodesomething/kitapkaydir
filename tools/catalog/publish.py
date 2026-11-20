"""Üretilen katalogu Firebase Hosting klasörüne hazırlar: catalog.json.gz + version.json.

Kullanım: python tools/catalog/publish.py <catalog.json.gz> <hedef klasör>
Kalite kapısı: 500'den az eserli katalog yayınlanmaz.
"""
import gzip
import json
import shutil
import sys
from pathlib import Path

MIN_BOOKS = 500


def manifest(catalog: dict) -> dict:
    books = catalog.get("books", [])
    if len(books) < MIN_BOOKS:
        raise SystemExit(f"Katalog çok küçük ({len(books)} eser); yayın durduruldu.")
    return {"version": int(catalog["version"]), "count": len(books), "file": "catalog.json.gz"}


def main(src: str, dest: str) -> None:
    src_path, dest_path = Path(src), Path(dest)
    with gzip.open(src_path, "rt", encoding="utf-8") as f:
        catalog = json.load(f)
    info = manifest(catalog)
    dest_path.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(src_path, dest_path / "catalog.json.gz")
    (dest_path / "version.json").write_text(json.dumps(info), encoding="utf-8")
    print(json.dumps(info))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
