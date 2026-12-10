"""V3.5 kanon katmanı: kaynaklı okuma listeleri, tanınır başlık, kitle düzeltmesi (ağ yok)."""
import gzip
import json
import sys
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(HERE))
sys.path.insert(0, str(HERE / "kanon"))
import kanon  # noqa: E402

ROOT = HERE.parents[1]


class KanonTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with gzip.open(ROOT / "app/src/main/assets/catalog.json.gz", "rt", encoding="utf-8") as f:
            cls.books = json.load(f)["books"]
        cls.by_id = {b["id"]: b for b in cls.books}
        cls.lists = json.loads((ROOT / "app/src/main/resources/canon_lists.json").read_text(encoding="utf-8"))["lists"]

    def test_katman_guncel_ve_deterministik(self):
        # Gömülü katalog ve liste dosyası kanon.py'nin çıktısıyla aynı (elle düzenlenmemiş, iki kez çalıştırmak aynı).
        self.assertEqual(kanon.run(check=True), 0)

    def test_her_liste_kaynakli_ve_uyeleri_katalogda(self):
        ids = {lid for lid, *_ in kanon.LISTS}
        self.assertEqual(ids, {x["id"] for x in self.lists})
        for x in self.lists:
            self.assertTrue(x["source"].strip(), x["id"])
            self.assertIn(x["kind"], {"okul", "dizi", "odul", "kanon", "cok_satan", "kiyas"})
            self.assertLessEqual(len(x["members"]), x["size"], x["id"])
            for bid in x["members"]:
                self.assertIn(bid, self.by_id, x["id"])

    def test_indirilen_kaynaklar_adres_ve_tarih_tasir(self):
        for lid, _, rel, _ in kanon.LISTS:
            if rel.startswith("listeler/"):
                # Elle aktarılmış ham liste anlık görüntüsü de kaynağını ve tarihini taşımalı.
                raw = (HERE / "kanon" / rel).read_text(encoding="utf-8")
                self.assertRegex(raw, r"(?m)^# Kaynak: https://", lid)
                self.assertRegex(raw, r"(?m)^# Alınış: \d{4}-\d{2}-\d{2}", lid)
                continue
            if not rel.endswith(".json.gz"):
                self.assertEqual(lid, "turk_okur_200", "Yalnızca iç kıyas listesi haricî kaynak değil")
                continue
            with gzip.open(HERE / "kanon" / rel, "rt", encoding="utf-8") as f:
                d = json.load(f)
            self.assertTrue(d["kaynak"].startswith("https://"), lid)
            self.assertRegex(d["erisim"], r"^\d{4}-\d{2}-\d{2}$", lid)
            if lid.startswith("wd_"):
                self.assertIn("SELECT", d["sorgu"])

    def test_taninir_baslik(self):
        orwell = self.by_id["Q208460"]
        self.assertEqual(orwell["title"], "1984")
        self.assertIn("Bin Dokuz Yüz Seksen Dört", orwell["aliases"])
        dumas = [b for b in self.books if "Silahş" in b["title"] and "Dumas" in b["author"]]
        self.assertIn("Üç Silahşörler", [b["title"] for b in dumas])

    def test_kisaltma_ve_uzatma_secilmez(self):
        owners = {}
        poppins = {"id": "x", "title": "Mary Poppins Geri Dönüyor", "aliases": ["Mary Poppins"]}
        self.assertEqual(kanon.display_title(poppins, ["Mary Poppins"], owners), "Mary Poppins Geri Dönüyor")
        aclik = {"id": "y", "title": "Açlık Oyunları", "aliases": ["Açlık Oyunları - 1"]}
        self.assertEqual(kanon.display_title(aclik, ["Açlık Oyunları - 1"], owners), "Açlık Oyunları")
        alt = {"id": "z", "title": "Zamanın Kısa Tarihi: Büyük Patlamadan Karadeliklere", "aliases": ["Zamanın Kısa Tarihi"]}
        self.assertEqual(kanon.display_title(alt, ["Zamanın Kısa Tarihi"], owners), "Zamanın Kısa Tarihi")
        caps = {"id": "w", "title": "Zaman Makinesi", "aliases": ["ZAMAN MAKİNESİ"]}
        self.assertEqual(kanon.display_title(caps, ["ZAMAN MAKİNESİ"], owners), "Zaman Makinesi")

    def test_shakespeare_cocuk_kitabi_degil(self):
        plays = [b for b in self.books if b["author"] == "William Shakespeare" and (b.get("year") or 9999) < 1900]
        self.assertGreater(len(plays), 5)
        for b in plays:
            self.assertNotIn(b.get("audience"), ("cocuk", "genc"), b["title"])
            self.assertNotEqual(b["category"], "cocuk", b["title"])


if __name__ == "__main__":
    unittest.main()

