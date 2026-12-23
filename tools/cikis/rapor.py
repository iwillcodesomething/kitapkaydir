#!/usr/bin/env python3
"""V10 çıkış kontrolü: CI'ın ürettiği ölçüm raporlarını okuyup her kabul ölçütünü hedefiyle karşılaştırır.

Kullanım: python3 tools/cikis/rapor.py <rapor klasörü> [çıktı.md]
Rapor klasörü: app/build/outputs/screenshots (CI) ya da önizleme sürümünden indirilen dosyalar.
Tek bir ölçüt kırmızıysa (ya da raporu yoksa) çıkış kodu 1: çıkış yok.
"""
import pathlib
import re
import sys


def oku(d: pathlib.Path, ad: str) -> str:
    p = d / ad
    return p.read_text(encoding="utf-8") if p.exists() else ""


def sayi(metin: str, desen: str):
    m = re.search(desen, metin)
    return float(m.group(1).replace(",", ".")) if m else None


def main(klasor: str, cikti: str = None) -> int:
    d = pathlib.Path(klasor)
    satirlar = []

    def olcut(ad, hedef, deger, gecti):
        satirlar.append((ad, hedef, "rapor yok" if deger is None else deger, "✅" if gecti else "❌"))

    g = oku(d, "gercek-okur-raporu.md").split("Motor + eş-listeleme")[-1] if "Motor + eş-listeleme" in oku(d, "gercek-okur-raporu.md") else ""
    r100 = sayi(g, r"recall@100 ([\d.]+)")
    i100 = sayi(g, r"isabet@100 ([\d.]+)")
    olcut("Gerçek okur recall@100", "≥ 0,60", r100, r100 is not None and r100 >= 0.60)
    olcut("Gerçek okur isabet@100", "≥ 0,85", i100, i100 is not None and i100 >= 0.85)

    t = oku(d, "turk-okur-raporu.md")
    on = sayi(t, r"öneri@100 tanınır ([\d.]+)")
    k1 = sayi(t, r"Keşfet 1–100 tanınır ([\d.]+)")
    k2 = sayi(t, r"Keşfet 101–300 tanınır ([\d.]+)")
    olcut("Türk okur öneri@100 tanınır", "≥ 0,93", on, on is not None and on >= 0.93)
    olcut("Türk okur Keşfet 1–100", "≥ 0,92", k1, k1 is not None and k1 >= 0.92)
    olcut("Türk okur Keşfet 101–300", "≥ 0,77", k2, k2 is not None and k2 >= 0.77)

    for duzen in ("telefon", "kucuk", "buyuk-yazi", "tablet"):
        a = oku(d, f"arayuz-raporu-{duzen}.md")
        s = sayi(a, r"- Sorun: (\d+)")
        olcut(f"Arayüz sorunu ({duzen})", "0", s, s == 0)

    tas = oku(d, "tasarim-raporu.md")
    hb = sayi(tas, r"Belirteç dışı boşluk \(≤ 32dp\): (\d+)")
    olcut("Ham boşluk (tasarım dili)", "0", hb, hb == 0)

    ip = oku(d, "is-parcacigi-raporu.md")
    ana = sayi(ip, r"Ana iş parçacığında: (\d+)")
    olcut("Ana iş parçacığında ağır iş", "0", ana, ana == 0)

    eh = oku(d, "ekran-hesap-raporu.md")
    ekran = sayi(eh, r"Ana iş parçacığında katalog hesabı: (\d+)")
    olcut("Ekranda ana iş parçacığında katalog hesabı", "0", ekran, ekran == 0)

    ks = oku(d, "kapsam-raporu.md")
    kapsam = sayi(ks, r"Satır kapsamı: ([\d.]+)")
    olcut("Test kapsamı raporu (V11.2)", "var, alt sınırda", kapsam, kapsam is not None and "Sonuç: yeşil" in ks)

    ol = oku(d, "olcek-raporu.md")
    deste = sayi(ol, r"Keşfet destesi (\d+) ms")
    olcut("Keşfet destesi (5000 eser)", "< 150 ms", deste, deste is not None and deste < 150)

    r8 = oku(d, "r8-duman-raporu.md")
    cokme = sayi(r8, r"çökme/ANR (\d+)")
    fatal = sayi(r8, r"FATAL EXCEPTION: (\d+)")
    olcut("R8 duman testi çökme/ANR", "0", cokme, cokme == 0)
    olcut("R8 duman testi FATAL", "0", fatal, fatal == 0)

    aab = oku(d, "aab-raporu.md")
    mb = sayi(aab, r"Boyut: ([\d.]+) MB")
    olcut("AAB boyutu", "≤ 15 MB", mb, mb is not None and mb <= 15)

    mg = oku(d, "magaza-raporu.md")
    hata = sayi(mg, r"^Hata: (\d+)") if mg else None
    if hata is None and mg:
        m = re.findall(r"Hata: (\d+)", mg)
        hata = float(m[-1]) if m else None
    olcut("Mağaza denetimi (metin + görsel)", "0 hata", hata, hata == 0)

    cg = oku(d, "cocuk-guvenligi-raporu.md")
    olcut("Çocuk güvenliği raporu", "var", "var" if cg else None, bool(cg))

    kirmizi = [s for s in satirlar if s[3] != "✅"]
    md = ["# Çıkış kontrolü (V10)", "", f"Ölçüt: {len(satirlar)} · kırmızı: {len(kirmizi)}", "",
          "| Ölçüt | Hedef | Ölçülen | Durum |", "|---|---|---|---|"]
    md += [f"| {a} | {h} | {v} | {s} |" for a, h, v, s in satirlar]
    md.append("")
    md.append("Sonuç: " + ("**çıkışa hazır**" if not kirmizi else "**çıkış yok** (kırmızı ölçüt var)"))
    metin = "\n".join(md) + "\n"
    print(metin)
    if cikti:
        pathlib.Path(cikti).write_text(metin, encoding="utf-8")
    return 1 if kirmizi else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None))
