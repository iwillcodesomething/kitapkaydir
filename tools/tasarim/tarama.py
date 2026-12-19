#!/usr/bin/env python3
"""V4 ölçüt 6: ui/ altında tema dışı sabit renk ve dp taraması.

Sayar: ui/theme dışındaki Kotlin dosyalarında Color(0x...), Color.White/Black/... ve N.dp değerleri.
Aynı satırda ya da bir üst satırda "tasarım:" yorumu olanlar gerekçeli sayılır.
Kullanım: python3 tools/tasarim/tarama.py [--rapor cikti.md] [--esik-renk N] [--esik-dp N]
Eşik verilirse gerekçesiz sayı eşiği aşınca çıkış kodu 1 olur (gerileme kapısı).
"""
import argparse, pathlib, re, sys

KOK = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/java/com/kitapkaydir/app"
RENK = re.compile(r"Color\(0x[0-9A-Fa-f]+\)|Color\.(White|Black|Red|Gray|Green|Blue|Yellow)\b")
DP = re.compile(r"(?<![\w.])\d+(\.\d+)?\.dp\b")

def tara():
    sonuc = {"renk": [], "dp": [], "gerekceli": 0}
    dosyalar = sorted(p for p in KOK.rglob("*.kt") if "ui/theme" not in p.as_posix() and ("/ui/" in p.as_posix() or p.name == "MainActivity.kt"))
    for p in dosyalar:
        satirlar = p.read_text(encoding="utf-8").splitlines()
        for i, s in enumerate(satirlar):
            kod = s.split("//")[0]
            gerekce = "tasarım:" in s or (i > 0 and "tasarım:" in satirlar[i - 1])
            for tur, desen in (("renk", RENK), ("dp", DP)):
                for _ in desen.finditer(kod):
                    if gerekce:
                        sonuc["gerekceli"] += 1
                    else:
                        sonuc[tur].append(f"{p.relative_to(KOK)}:{i + 1}")
    return sonuc, len(dosyalar)

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--rapor")
    ap.add_argument("--esik-renk", type=int)
    ap.add_argument("--esik-dp", type=int)
    a = ap.parse_args()
    s, n = tara()
    metin = [
        "# Tasarım taraması (V4 ölçüt 6)", "",
        f"Taranan dosya: {n}. Gerekçeli (yorumlu) değer: {s['gerekceli']}.", "",
        f"- Gerekçesiz sabit renk: **{len(s['renk'])}**",
        f"- Gerekçesiz sabit dp: **{len(s['dp'])}**", "",
    ]
    if s["renk"]:
        metin += ["## Renk", *[f"- {x}" for x in s["renk"]], ""]
    print("\n".join(metin[:7]))
    if a.rapor:
        pathlib.Path(a.rapor).write_text("\n".join(metin) + "\n", encoding="utf-8")
    kotu = (a.esik_renk is not None and len(s["renk"]) > a.esik_renk) or (a.esik_dp is not None and len(s["dp"]) > a.esik_dp)
    sys.exit(1 if kotu else 0)

if __name__ == "__main__":
    main()
