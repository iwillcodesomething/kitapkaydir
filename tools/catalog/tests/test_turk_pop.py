import datetime as dt
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "turk"))
import indir  # noqa: E402
import turk_pop  # noqa: E402


class TurkPopTest(unittest.TestCase):
    def test_score_log_scale(self):
        self.assertEqual(turk_pop.score(0), 0)
        self.assertEqual(turk_pop.score(120), 10)      # ayda 10
        self.assertEqual(turk_pop.score(1200), 20)     # ayda 100
        self.assertEqual(turk_pop.score(12000), 30)    # ayda 1.000
        self.assertEqual(turk_pop.score(-5), 0)

    def test_build_keeps_only_catalog_and_never_invents(self):
        snap = {"items": {"Q1": {"title": "A", "views": 12000}, "Q2": {"title": "B", "views": 0}, "Q9": {"title": "C", "views": 99}}}
        self.assertEqual(turk_pop.build(snap, {"Q1", "Q2", "Q3"}), {"Q1": 30, "Q2": 0})

    def test_period_is_last_twelve_full_months(self):
        self.assertEqual(indir.period(dt.date(2026, 12, 15)), ("20251201", "20261101"))
        self.assertEqual(indir.period(dt.date(2026, 1, 3)), ("20250101", "20251201"))


if __name__ == "__main__":
    unittest.main()
