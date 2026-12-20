#!/usr/bin/env python3
"""Google Play listeleme metinlerini denetler (V9): uzunluk sınırları, yasaklı ifadeler, iki dilde dosya eksiksizliği.

Kullanım: python3 tools/store/validate.py [docs/yayin/listeleme]
Çıkış kodu: hata varsa 1.
"""
import pathlib
import re
import sys

LIMITS = {"baslik.txt": 30, "kisa-aciklama.txt": 80, "tam-aciklama.txt": 4000, "surum-notlari.txt": 500}
LANGS = ["tr-TR", "en-US"]
# Play meta veri politikası: üstünlük iddiası, sıralama ve fiyat teşviki yok.
BANNED = [r"\ben iyi\b", r"\b1 numara\b", r"\bbir numaralı\b", r"\bbest\b", r"#1\b", r"\bnumber one\b",
          r"\bücretsiz indir\b", r"\bfree download\b", r"\btop\b", r"\bindirim\b", r"\bdiscount\b"]


def main(root: str) -> int:
    base = pathlib.Path(root)
    errors = []
    for lang in LANGS:
        for name, limit in LIMITS.items():
            p = base / lang / name
            if not p.exists():
                errors.append(f"{lang}/{name}: dosya yok")
                continue
            text = p.read_text(encoding="utf-8").strip()
            if not text:
                errors.append(f"{lang}/{name}: boş")
            if len(text) > limit:
                errors.append(f"{lang}/{name}: {len(text)} karakter (sınır {limit})")
            for pat in BANNED:
                if re.search(pat, text, re.IGNORECASE):
                    errors.append(f"{lang}/{name}: yasaklı ifade '{pat}'")
            print(f"{lang}/{name}: {len(text)}/{limit}")
    for e in errors:
        print("HATA:", e)
    print("Hata:", len(errors))
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "docs/yayin/listeleme"))
