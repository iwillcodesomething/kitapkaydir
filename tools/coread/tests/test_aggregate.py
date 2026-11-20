import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import aggregate as ag  # noqa: E402


class AggregateTest(unittest.TestCase):
    def test_k_anonimlik(self):
        # 25 kişi A+B okudu, 5 kişi A+C okudu: A-B tutulur, A-C (k altında) atılır.
        lists = [["A", "B"]] * 25 + [["A", "C"]] * 5
        m = ag.aggregate(lists, k=20)
        self.assertEqual(m["minReaders"], 20)
        self.assertEqual(set(m["items"].keys()), {"A", "B"})
        self.assertEqual(m["items"]["B"][0][0], "A")
        self.assertNotIn("C", m["items"])

    def test_tek_kisi_cikmaz(self):
        m = ag.aggregate([["X", "Y", "Z"]], k=20)
        self.assertEqual(m["items"], {})

    def test_kosinus(self):
        lists = [["A", "B"]] * 20 + [["A"]] * 0 + [["A", "D"]] * 20
        m = ag.aggregate(lists, k=20)
        score = dict((n, s) for n, s in m["items"]["B"])["A"]
        self.assertAlmostEqual(score, 20 / (40 * 20) ** 0.5, places=3)


if __name__ == "__main__":
    unittest.main()
