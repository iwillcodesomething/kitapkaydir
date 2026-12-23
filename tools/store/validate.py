#!/usr/bin/env python3
"""Google Play listeleme metinlerini denetler (V9): uzunluk sınırları, yasaklı ifadeler, iki dilde dosya eksiksizliği.

Kullanım: python3 tools/store/validate.py [docs/yayin/listeleme] [--gorseller app/build/outputs/screenshots]
V9.5: --gorseller verilirse mağaza görselleri de denetlenir (MagazaGorselleriTest çıktısı): her dilde 2–8 telefon
ekran görüntüsü (kenar 320–3840 px, uzun kenar / kısa kenar ≤ 2), 1024×500 öne çıkan görsel; taslak belgeler var.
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


def png_size(p: pathlib.Path):
    head = p.read_bytes()[:24]
    if head[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    return int.from_bytes(head[16:20], "big"), int.from_bytes(head[20:24], "big")


def check_images(folder: pathlib.Path, errors: list) -> None:
    for lang in ("tr", "en"):
        shots = sorted(p for p in folder.glob(f"magaza-{lang}-*.png") if not p.name.endswith("one-cikan.png"))
        print(f"görsel {lang}: {len(shots)} ekran görüntüsü")
        if not 2 <= len(shots) <= 8:
            errors.append(f"görsel {lang}: {len(shots)} ekran görüntüsü (2–8 olmalı)")
        for p in shots:
            size = png_size(p)
            if size is None:
                errors.append(f"{p.name}: PNG değil")
                continue
            w, h = size
            if min(w, h) < 320 or max(w, h) > 3840:
                errors.append(f"{p.name}: {w}×{h} (kenar 320–3840 px olmalı)")
            if max(w, h) / min(w, h) > 2.0:
                errors.append(f"{p.name}: {w}×{h}, en-boy oranı 2:1'i aşıyor")
        fg = folder / f"magaza-{lang}-one-cikan.png"
        if not fg.exists():
            errors.append(f"{fg.name}: yok")
        elif png_size(fg) != (1024, 500):
            errors.append(f"{fg.name}: {png_size(fg)} (1024×500 olmalı)")


DRAFTS = ["data-safety.md", "icerik-derecelendirmesi.md", "test-kullanicisi-mesaji.md", "kapali-test.md",
          "play-console-listesi.md", "surum-notlari-1.1.md"]
# V11.3: gerçek iletişim bilgisi yalnız Ekrem'in onayıyla girer; yer tutucular uyarı olarak listelenir (hata değil).
PLACEHOLDERS = ["[GELİŞTİRİCİ ADI]", "[İLETİŞİM E-POSTASI]", "[GİZLİLİK SAYFASI ADRESİ]", "[YÜRÜRLÜK TARİHİ]"]


def main(root: str, images: str = None) -> int:
    base = pathlib.Path(root)
    errors = []
    for name in DRAFTS:
        if not (base.parent / name).exists():
            errors.append(f"taslak belge yok: docs/yayin/{name}")
    if images:
        check_images(pathlib.Path(images), errors)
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
    liste = base.parent / "play-console-listesi.md"
    if liste.exists():
        metin = liste.read_text(encoding="utf-8")
        bekleyen = [y for y in PLACEHOLDERS if y in metin]
        print(f"Yer tutucu (Ekrem'in onayıyla doldurulacak): {len(bekleyen)} — " + ", ".join(bekleyen))
    # 1.1 sürüm notları taslağı da Play sınırına uymalı.
    notlar = base.parent / "surum-notlari-1.1.md"
    if notlar.exists():
        for blok in re.split(r"^## ", notlar.read_text(encoding="utf-8"), flags=re.M)[1:]:
            dil, _, govde = blok.partition("\n")
            govde = govde.strip()
            if len(govde) > LIMITS["surum-notlari.txt"]:
                errors.append(f"surum-notlari-1.1.md/{dil.strip()}: {len(govde)} karakter (sınır 500)")
            print(f"1.1 notları {dil.strip()}: {len(govde)}/500")
    for e in errors:
        print("HATA:", e)
    print("Hata:", len(errors))
    return 1 if errors else 0


if __name__ == "__main__":
    args = sys.argv[1:]
    images = None
    if "--gorseller" in args:
        i = args.index("--gorseller")
        images = args[i + 1]
        args = args[:i] + args[i + 2:]
    sys.exit(main(args[0] if args else "docs/yayin/listeleme", images))
