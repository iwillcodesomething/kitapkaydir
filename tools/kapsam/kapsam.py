#!/usr/bin/env python3
"""V11.2 test kapsamı: JaCoCo XML raporundan satır kapsamını özetler ve alt sınırı denetler.

Kullanım: python3 tools/kapsam/kapsam.py <jacoco.xml> <çıktı.md> [--alt <oran>] [--alan-alt <paket>=<oran> ...]
Alt sınırın altında ya da rapor yoksa çıkış kodu 1.
"""
import pathlib
import sys
import xml.etree.ElementTree as ET


def satir(el):
    for c in el.findall("counter"):
        if c.get("type") == "LINE":
            k, d = int(c.get("covered")), int(c.get("missed"))
            return k, k + d
    return 0, 0


def main(argv):
    xml, cikti = pathlib.Path(argv[0]), pathlib.Path(argv[1])
    alt = None
    alan_alt = {}
    i = 2
    while i < len(argv):
        if argv[i] == "--alt":
            alt = float(argv[i + 1]); i += 2
        elif argv[i] == "--alan-alt":
            p, o = argv[i + 1].split("="); alan_alt[p] = float(o); i += 2
        else:
            i += 1
    if not xml.exists():
        cikti.write_text("# Test kapsamı (V11.2)\n\n- Rapor yok\n", encoding="utf-8")
        print("Kapsam raporu yok:", xml)
        return 1
    kok = ET.parse(xml).getroot()
    k, t = satir(kok)
    toplam = k / t if t else 0.0
    alanlar = {}
    for p in kok.findall("package"):
        ad = p.get("name").replace("/", ".")
        kisa = ad.replace("com.kitapkaydir.app.", "").split(".")[0] if ad.startswith("com.kitapkaydir.app.") else "uygulama"
        pk, pt = satir(p)
        a = alanlar.setdefault(kisa, [0, 0]); a[0] += pk; a[1] += pt
    md = ["# Test kapsamı (V11.2)", "", f"- Satır kapsamı: {toplam:.3f} ({k}/{t})"]
    kirmizi = []
    if alt is not None:
        md.append(f"- Alt sınır: {alt:.3f}")
        if toplam < alt:
            kirmizi.append(f"toplam {toplam:.3f} < {alt:.3f}")
    md += ["", "| Alan | Kapsam | Satır |", "|---|---|---|"]
    for ad, (ak, at) in sorted(alanlar.items()):
        oran = ak / at if at else 0.0
        md.append(f"| {ad} | {oran:.3f} | {ak}/{at} |")
        if ad in alan_alt and oran < alan_alt[ad]:
            kirmizi.append(f"{ad} {oran:.3f} < {alan_alt[ad]:.3f}")
    md += ["", "Sonuç: " + ("yeşil" if not kirmizi else "kırmızı (" + "; ".join(kirmizi) + ")")]
    metin = "\n".join(md) + "\n"
    cikti.write_text(metin, encoding="utf-8")
    print(metin)
    return 1 if kirmizi else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
