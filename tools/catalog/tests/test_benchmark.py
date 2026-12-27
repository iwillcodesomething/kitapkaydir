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
import quality as q
from repair_catalog import required_books
import csv


class CatalogBenchmarkTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with gzip.open(HERE.parents[1] / "app/src/main/assets/catalog.json.gz", "rt", encoding="utf-8") as f:
            cls.books = json.load(f)["books"]
        with (HERE/"curation.csv").open(encoding="utf-8") as f:
            cls.curation = {row["wikidata_id"]:row for row in csv.DictReader(l for l in f if not l.startswith("#"))}
        cls.audit = q.audit(cls.books, cls.curation)
        # Android derlenemese bile ölçülen gerçek katalog raporu önizleme için saklanır.
        out = HERE.parents[1] / "app/build/outputs/screenshots"
        out.mkdir(parents=True, exist_ok=True)
        lines = ["# Python katalog kabul raporu (gerçek asset)", "",
                 f"- Katalog: {len(cls.books)} (hedef 3000–5000)",
                 f"- Gelişim: {sum(b['category'] == 'gelisim' for b in cls.books)} (hedef ≥80)"]
        for name, entries, minimum in [("Türk okur", bm.turk_okur(), 180), ("Kapsam", bm.kapsam(), 35)]:
            found, missing = bm.coverage(entries, cls.books)
            lines.append(f"## {name}: {len(found)}/{len(entries)} (hedef ≥{minimum})")
            lines.extend(f"- {e.title} — {e.author}" for e in missing)
        lines.append(f"- Asla düşmemeli: {10-len(required_books(cls.books))}/10")
        invalid_titles = len(cls.audit["titles"])
        lines.extend(["## Kalite",
                      f"- Yinelenen eser (katlanmış ad+soyad, ≤2): {len(cls.audit['duplicates'])}",
                      f"- Türkçe olmayan/özgün adla aynı doğrulanmamış başlık: {invalid_titles}",
                      f"- Yazarsız/rol karışmış yazar: {len(cls.audit['authors'])}",
                      f"- Kapsam dışı kurgu dışı eser: {len(cls.audit['irrelevant'])}",
                      f"- Ham başlık/özgün ad/konu kanıtı eksik: {len(cls.audit['missing_evidence'])}"])
        for a,b in cls.audit["duplicates"]:
            lines.append(f"- Yinelenen: {a['id']} / {b['id']}: {a['title']} — {b['title']}")
        for b,reason in cls.audit["titles"]:
            lines.append(f"- Başlık: {b['id']} {b['title']}: {reason}")
        for kind in ("authors","irrelevant"):
            for b in cls.audit[kind]:
                lines.append(f"- {kind}: {b['id']} {b['title']} — {b['author']}")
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
        for entries, count, minimum in [(bm.turk_okur(), 200, 180), (bm.kapsam(), 39, 35)]:
            self.assertEqual(len(entries), count)
            found, missing = bm.coverage(entries, self.books)
            print(f"{entries[0].source}: {len(found)}/{count}")
            for e in missing:
                print(f"  Eksik: {e.title} — {e.author}")
            self.assertGreaterEqual(len(found), minimum)

    def test_required_books(self):
        self.assertEqual(required_books(self.books), [])

    def test_catalog_size(self):
        self.assertTrue(3000 <= len(self.books) <= 5000, f"Eser: {len(self.books)}")

    def test_development_size(self):
        count = sum(b["category"] == "gelisim" for b in self.books)
        self.assertGreaterEqual(count, 80, f"Gelişim: {count}")

    def test_catalog_quality(self):
        books = self.books
        counts = tuple(len(self.audit[k]) for k in ("duplicates","titles","authors","irrelevant","missing_evidence"))
        print(f"Yinelenen / Türkçe olmayan / yazarsız-rol karışmış / kapsam dışı / kanıt eksik: {counts}")
        self.assertEqual(counts, (0,0,0,0,0))
        for b in books:
            self.assertTrue(m.quality_gate(b)[0], b["id"])
            if b.get("pages") is not None:
                self.assertEqual(m.plausible_pages(b["pages"], b["category"], 0), b["pages"], b["id"])
