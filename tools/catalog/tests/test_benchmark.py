"""Gerçek gömülü katalog, herhangi bir ağa bağlanmadan ölçülür."""
import gzip
import json
from pathlib import Path
import sys
import unittest

HERE = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(HERE))
import benchmark as bm
import mapping as m


class CatalogBenchmarkTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with gzip.open(HERE.parents[1] / "app/src/main/assets/catalog.json.gz", "rt", encoding="utf-8") as f:
            cls.books = json.load(f)["books"]
        # Android derlenemese bile ölçülen gerçek katalog raporu önizleme için saklanır.
        out = HERE.parents[1] / "app/build/outputs/screenshots"
        out.mkdir(parents=True, exist_ok=True)
        lines = ["# Python katalog kabul raporu (gerçek asset)", "",
                 f"- Katalog: {len(cls.books)} (hedef 3000–5000)",
                 f"- Gelişim: {sum(b['category'] == 'gelisim' for b in cls.books)} (hedef ≥80)"]
        for name, entries, minimum in [("Türk okur", bm.turk_okur(), 180), ("Ekrem", bm.ekrem(), 35)]:
            found, missing = bm.coverage(entries, cls.books)
            lines.append(f"## {name}: {len(found)}/{len(entries)} (hedef ≥{minimum})")
            lines.extend(f"- {e.title} — {e.author}" for e in missing)
        keys = [(m.normalize(b["title"]), m.normalize(b["author"])) for b in cls.books]
        invalid_titles = sum(b.get("titleSource") not in m.TITLE_SOURCES for b in cls.books)
        lines.extend(["## Kalite", f"- Yinelenen başlık+yazar: {len(keys) - len(set(keys))}",
                      f"- Türkçe başlık kaynağı doğrulanmamış: {invalid_titles}",
                      f"- Yazarsız: {sum(not m.normalize(b.get('author', '')) for b in cls.books)}"])
        sources = ["## Türkçe başlık kaynakları", *[f"- {src}: {sum(b.get('titleSource') == src for b in cls.books)}" for src in sorted(m.TITLE_SOURCES)], f"- Türkçe başlık kaynağı doğrulanmamış: {invalid_titles}"]
        lines.extend(sources)
        report = "\n".join(lines) + "\n"
        (out / "katalog-veri-raporu.md").write_text(report, encoding="utf-8")
        coverage = out / "katalog-kapsam-raporu.md"
        if coverage.exists():
            previous = coverage.read_text(encoding="utf-8")
            previous = previous.split("## Türkçe başlık kaynakları", 1)[0].rstrip()
            coverage.write_text(previous + "\n\n" + "\n".join(sources) + "\n", encoding="utf-8")
        else:
            coverage.write_text(report, encoding="utf-8")

    def test_benchmark_coverage(self):
        for entries, count, minimum in [(bm.turk_okur(), 200, 180), (bm.ekrem(), 39, 35)]:
            self.assertEqual(len(entries), count)
            found, missing = bm.coverage(entries, self.books)
            print(f"{entries[0].source}: {len(found)}/{count}")
            for e in missing:
                print(f"  Eksik: {e.title} — {e.author}")
            self.assertGreaterEqual(len(found), minimum)

    def test_catalog_size(self):
        self.assertTrue(3000 <= len(self.books) <= 5000, f"Eser: {len(self.books)}")

    def test_development_size(self):
        count = sum(b["category"] == "gelisim" for b in self.books)
        self.assertGreaterEqual(count, 80, f"Gelişim: {count}")

    def test_catalog_quality(self):
        books = self.books
        ids = [b["id"] for b in books]
        keys = [(m.normalize(b["title"]), m.normalize(b["author"])) for b in books]
        duplicates = max(len(ids) - len(set(ids)), len(keys) - len(set(keys)))
        missing_titles = sum(not m.normalize(b.get("title", "")) or b.get("titleSource") not in
                             m.TITLE_SOURCES for b in books)
        missing_authors = sum(not m.normalize(b.get("author", "")) for b in books)
        print(f"Yinelenen / Türkçe başlık kaynağı doğrulanmamış / yazarsız: {duplicates}/{missing_titles}/{missing_authors}")
        self.assertEqual((duplicates, missing_titles, missing_authors), (0, 0, 0))
        for b in books:
            self.assertTrue(m.quality_gate(b)[0], b["id"])
            if b.get("pages") is not None:
                self.assertEqual(m.plausible_pages(b["pages"], b["category"], 0), b["pages"], b["id"])
