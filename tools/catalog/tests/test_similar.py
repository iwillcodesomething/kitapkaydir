"""Motor v4.1 benzerlik grafiği: deterministik, kurallı ve yalnız-tema komşuluğundan iyi (ağ yok)."""
import gzip
import json
import sys
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(HERE / "benzer"))
import similar  # noqa: E402


class SimilarTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.cat = similar.load_catalog()
        cls.books = cls.cat["books"]
        cls.by_id = {b["id"]: b for b in cls.books}
        cls.graph = similar.build(cls.books)
        cls.lists = json.loads(similar.LISTS.read_text(encoding="utf-8"))["lists"]

    def test_gomulu_dosya_guncel_ve_deterministik(self):
        a = similar.serialize(self.graph, self.cat.get("version"))
        b = similar.serialize(similar.build(self.books), self.cat.get("version"))
        self.assertEqual(a, b)
        self.assertEqual(similar.OUT.read_bytes(), a, "similar.json.gz elle düzenlenmiş ya da eski: similar.py'yi çalıştırın")

    def test_boyut_bir_megabayti_gecmez(self):
        self.assertLessEqual(similar.OUT.stat().st_size, 1_000_000)

    def test_kendine_ayni_yazara_ayni_seriye_komsu_yok(self):
        for a, ns in self.graph["neighbors"].items():
            self.assertLessEqual(len(ns), similar.MAX_NEIGHBORS)
            ba = self.by_id[a]
            for c, s in ns:
                self.assertNotEqual(a, c)
                bc = self.by_id[c]
                self.assertNotEqual(ba.get("author"), bc.get("author"), f"{a} → {c} aynı yazar")
                if ba.get("series"):
                    self.assertNotEqual(ba.get("series"), bc.get("series"), f"{a} → {c} aynı seri")
                self.assertGreaterEqual(s, similar.MIN_SIM)
            sims = [s for _, s in ns]
            self.assertEqual(sims, sorted(sims, reverse=True))

    def test_en_az_iki_ortak_ozgul_etiket(self):
        black = similar.load_blacklist()
        toks = {b["id"]: similar.subject_tokens(b.get("qualitySubjects") or [], black) for b in self.books}
        for a, ns in list(self.graph["neighbors"].items())[:400]:
            for c, _ in ns:
                self.assertGreaterEqual(similar.shared_specific(toks[a], toks[c]), 2, f"{a} → {c}")

    def test_kara_liste_ve_kelime_ayirma(self):
        black = similar.load_blacklist()
        t = similar.subject_tokens(["Fiction", "Large type books", "Grey wolf", "nyt:childrens=2015-09-06",
                                    "Reading Level-Grade 12", "England -- Fiction", "Mythologie grecque"], black)
        self.assertIn("grey wolf", t)
        self.assertIn("wolf", t)
        self.assertIn("england", t)
        self.assertIn("mythologie grecque", t)
        self.assertNotIn("fiction", t)
        self.assertNotIn("large type books", t)
        self.assertFalse(any(x.startswith("nyt") for x in t))
        self.assertFalse(any("reading level" in x for x in t))
        # Ortak çok kelimeli ifadenin parçası olan kelime ayrıca sayılmaz.
        self.assertEqual(similar.shared_specific({"grey wolf", "grey", "wolf"}, {"grey wolf", "grey", "wolf"}), 1)
        self.assertEqual(similar.shared_specific({"grey wolf", "wolf", "arctic"}, {"grey wolf", "wolf", "arctic"}), 2)

    def test_guven_puani_sinirli(self):
        for v in self.graph["confidence"].values():
            self.assertGreater(v, 0.0)
            self.assertLessEqual(v, 1.0)

    def test_liste_gizleme_kalitesi_yalniz_temadan_iyi(self):
        # Gerçek kullanıcıdan bağımsız kalite kapısı: okuma listelerinden gizlenen üyeleri kalan üyelerin komşuları
        # yalnız-tema komşuluğundan ve rastgeleden daha iyi bulmalı (tümünde ve kuyrukta).
        g = self.graph["neighbors"]
        theme = similar.theme_neighbors(self.books)
        rnd = similar.random_neighbors(self.books, seed=7)
        g_all, n = similar.list_holdout(self.books, self.lists, g)
        t_all, _ = similar.list_holdout(self.books, self.lists, theme)
        r_all, _ = similar.list_holdout(self.books, self.lists, rnd)
        g_low, _ = similar.list_holdout(self.books, self.lists, g, low_only=True)
        t_low, _ = similar.list_holdout(self.books, self.lists, theme, low_only=True)
        self.assertGreater(n, 300)
        self.assertGreater(g_all, t_all)
        self.assertGreater(g_all, r_all)
        self.assertGreater(g_low, t_low)


if __name__ == "__main__":
    unittest.main()
