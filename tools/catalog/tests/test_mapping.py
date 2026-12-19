import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import mapping as m  # noqa: E402


def row(**kw):
    base = dict(qid="Q1", title_tr="Kitap")
    base.update(kw)
    return m.WorkRow(**base)


class MappingTest(unittest.TestCase):
    def test_yil_ayristirma(self):
        self.assertEqual(m.parse_year("1943-01-01T00:00:00Z"), 1943)
        self.assertIsNone(m.parse_year("-0375-01-01T00:00:00Z"))
        self.assertIsNone(m.parse_year(None))

    def test_sira_numarasi(self):
        self.assertEqual(m.parse_ordinal("3"), 3)
        self.assertIsNone(m.parse_ordinal("III"))

    def test_turkce_normallestirme(self):
        self.assertEqual(m.normalize("Kürk Mantolu Madonna"), m.normalize("KÜRK MANTOLU MADONNA"))
        self.assertEqual(m.normalize("İçimizdeki Şeytan!"), "icimizdeki seytan")

    def test_turk_romani_turk_edebiyatina_gider(self):
        r = row(classes={"Q8261"}, author_countries={"Q43"}, year=1943)
        self.assertEqual(m.categorize(r), "turk")

    def test_eski_yabanci_roman_klasik_olur(self):
        r = row(classes={"Q8261"}, author_countries={"Q34266"}, year=1866)
        self.assertEqual(m.categorize(r), "klasik")

    def test_tur_etiketi_once_gelir(self):
        r = row(classes={"Q8261"}, genre_labels={"science fiction"}, year=1932)
        self.assertEqual(m.categorize(r), "bilimkurgu")
        r = row(classes={"Q8261"}, genre_labels={"detective fiction"}, year=1934)
        self.assertEqual(m.categorize(r), "polisiye")

    def test_genel_kitap_sinifi_yalnizca_taninan_turle_alinir(self):
        self.assertIsNone(m.categorize(row(classes={"Q571"})))
        self.assertIsNone(m.categorize(row(classes={"Q571"}, genre_labels={"religious text"})))
        self.assertEqual(m.categorize(row(classes={"Q571"}, genre_labels={"popular science"})), "bilim")

    def test_edebi_eser_bicimi_roman_ise_kurmaca_sayilir(self):
        r = row(classes={"Q7725634"}, form_labels={"novel"}, author_countries={"Q43"}, year=1943)
        self.assertEqual(m.categorize(r), "turk")
        r = row(classes={"Q7725634"}, genre_labels={"novel"}, year=1866)
        self.assertEqual(m.categorize(r), "klasik")

    def test_bicimsiz_edebi_eser_yalnizca_kurmaca_disi_turle_alinir(self):
        self.assertIsNone(m.categorize(row(classes={"Q7725634"}, author_countries={"Q43"})))
        self.assertEqual(m.categorize(row(classes={"Q7725634"}, genre_labels={"philosophy"})), "felsefe")

    def test_eski_ve_yili_bilinmeyen_yabanci_eserler_klasik(self):
        self.assertEqual(m.categorize(row(classes={"Q7725634"}, form_labels={"epic poem"})), "klasik")
        r = row(classes={"Q7725634"}, form_labels={"novel"}, genre_labels={"crime novel"}, year=1866)
        self.assertEqual(m.categorize(r), "klasik")
        r = row(classes={"Q7725634"}, form_labels={"novel"}, genre_labels={"crime novel"}, year=1934)
        self.assertEqual(m.categorize(r), "polisiye")

    def test_dini_ve_siyasi_metinler_alinmaz(self):
        self.assertIsNone(m.categorize(row(classes={"Q7725634"}, genre_labels={"religious text"})))
        self.assertIsNone(m.categorize(row(classes={"Q571"}, genre_labels={"political manifesto", "autobiography"})))

    def test_turkce_aciklamadan_roman_tespiti(self):
        r = row(classes={"Q7725634"}, author_countries={"Q43"}, description_tr="Sabahattin Ali'nin romanı")
        self.assertEqual(m.categorize(r), "turk")

    def test_kurmaca_disi_etiketi_kurmaca_sayilmaz(self):
        r = row(classes={"Q571"}, genre_labels={"non-fiction"}, author_countries={"Q43"})
        self.assertIsNone(m.categorize(r))
        r = row(classes={"Q571"}, genre_labels={"non-fiction", "history"}, author_countries={"Q43"})
        self.assertEqual(m.categorize(r), "tarih")

    def test_kalite_kapisi(self):
        ok = {"title": "A", "author": "B", "category": "roman", "description": "Bir roman", "coverId": None}
        self.assertTrue(m.quality_gate(ok)[0])
        self.assertFalse(m.quality_gate({**ok, "author": ""})[0])
        self.assertFalse(m.quality_gate({**ok, "description": None})[0])
        self.assertTrue(m.quality_gate({**ok, "description": None, "coverId": 123})[0])
        self.assertFalse(m.quality_gate({**ok, "category": "bilinmeyen"})[0])

    def test_isbn_secimi_turk_onekini_one_alir(self):
        picked = m.pick_isbns(["0140449132", "978-975-07-0000-1", "9780140449136", "abc"])
        self.assertEqual(picked[0], "9789750700001")
        self.assertNotIn("abc", picked)

    def test_kolay_baslangic(self):
        self.assertTrue(m.easy_entry("roman", 180))
        self.assertFalse(m.easy_entry("roman", 600))
        self.assertFalse(m.easy_entry("felsefe", 120))
        self.assertFalse(m.easy_entry("roman", None))

    def test_aciklama_temizligi(self):
        self.assertEqual(m.clean_description("sabahattin Ali'nin romanı", "Kürk"), "Sabahattin Ali'nin romanı")
        self.assertIsNone(m.clean_description("kitap", "Kürk"))

    def test_kategoriler_uygulamayla_ayni(self):
        model = (Path(__file__).resolve().parents[3] / "app/src/main/java/com/kitapkaydir/app/data/Model.kt").read_text()
        for c in m.CATEGORIES:
            self.assertIn(f'"{c}"', model, c)


if __name__ == "__main__":
    unittest.main()


class PublishTest(unittest.TestCase):
    def test_kucuk_katalog_yayinlanmaz(self):
        import publish
        with self.assertRaises(SystemExit):
            publish.manifest({"version": 1, "books": [{}] * 10})

    def test_manifest(self):
        import publish
        m = publish.manifest({"version": 202611200900, "books": [{}] * 600})
        self.assertEqual(m, {"version": 202611200900, "count": 600, "file": "catalog.json.gz"})


class ThemesTest(unittest.TestCase):
    def test_tema_cikarimi(self):
        import themes as th
        self.assertEqual(th.themes_for(["Dystopias", "Totalitarianism", "Political fiction"]), ["distopya", "siyaset"])
        # Büyülü gerçekçilik "büyü" teması sayılmaz.
        self.assertNotIn("buyu", th.themes_for(["Magic realism (Literature)"]))
        # Romanın etiketindeki "history" kurgu dışı Tarih teması sayılmaz.
        self.assertNotIn("tarih", th.themes_for(["Turkey -- History -- Fiction"]))
        # "time travel" yolculuk teması değildir; kelime sınırı ("warrior" ≠ "war").
        self.assertEqual(th.themes_for(["Time travel"]), ["zaman"])
        self.assertEqual(th.themes_for(["Warriors"]), [])

    def test_en_fazla_alti_tema(self):
        import themes as th
        labels = ["Dystopias", "Love stories", "Murder", "Magic", "Friendship", "War stories", "Humor", "Animals"]
        self.assertEqual(len(th.themes_for(labels)), 6)


class Faz6MappingTest(unittest.TestCase):
    def _row(self, **kw):
        base = dict(qid="Q1", title_tr="X", authors=["Y"], year=1949, classes={"Q8261"})
        base.update(kw)
        return m.WorkRow(**base)

    def test_siyasi_kurmaca_elenmez(self):
        # 1984 ve Cesur Yeni Dünya: "political fiction" türü romanı katalog dışında bırakmamalı.
        r = self._row(genre_labels={"dystopian novel", "political fiction", "science fiction"})
        self.assertEqual(m.categorize(r), "bilimkurgu")

    def test_manifesto_ve_kanun_elenir_kelime_siniri(self):
        self.assertTrue(m.is_excluded(self._row(classes={"Q571"}, genre_labels={"political manifesto"})))
        self.assertTrue(m.is_excluded(self._row(classes={"Q571"}, genre_labels={"law"})))
        # "outlaw" kanun değildir.
        self.assertFalse(m.is_excluded(self._row(genre_labels={"outlaw fiction"})))

    def test_kurmaca_disi_ana_konudan_kategorilenir(self):
        sapiens = self._row(classes={"Q571"}, year=2011, genre_labels={"non-fiction"}, subject_labels={"history of humankind"})
        habits = self._row(classes={"Q571"}, year=2018, genre_labels={"non-fiction"}, subject_labels={"habit"})
        self.assertEqual(m.categorize(sapiens), "tarih")
        self.assertEqual(m.categorize(habits), "gelisim")


class Faz6DataQualityTest(unittest.TestCase):
    def test_baslik_ayrim_eki(self):
        self.assertEqual(m.clean_title("Sürgün (Salvatore romanı)"), "Sürgün")
        self.assertEqual(m.clean_title("Kürk Mantolu Madonna"), "Kürk Mantolu Madonna")

    def test_sayfa_akla_yatkinligi(self):
        self.assertIsNone(m.plausible_pages(24, "klasik", 10))
        self.assertIsNone(m.plausible_pages(146, "klasik", 150))  # Savaş ve Barış'ın kısaltılmış baskısı
        self.assertEqual(m.plausible_pages(146, "roman", 150), 146)
        self.assertEqual(m.plausible_pages(30, "cocuk", 50), 30)

    def test_turkce_baskisi_olmayan_ingilizce_ad(self):
        self.assertFalse(m.has_turkish_edition("The Secret Agent", "The Secret Agent", ["9780141441580"]))
        self.assertTrue(m.has_turkish_edition("Dune", "Dune", ["9786053757818"]))
        self.assertTrue(m.has_turkish_edition("Kürk Mantolu Madonna", "Madonna in a Fur Coat", []))

    def test_distopya_tek_basina_bilimkurgu_degil(self):
        row = m.WorkRow(qid="Q1", title_tr="Dava", authors=["Kafka"], year=1925, classes={"Q8261"}, genre_labels={"dystopian novel"})
        self.assertNotEqual(m.categorize(row), "bilimkurgu")


class Faz8MappingTest(unittest.TestCase):
    def test_oyun_kurmacadir(self):
        r = m.WorkRow(qid="Q1", title_tr="Hamlet", authors=["Shakespeare"], year=1603, classes={"Q25379"})
        self.assertEqual(m.categorize(r), "klasik")

    def test_fantastik_turlu_edebi_eser(self):
        r = m.WorkRow(qid="Q2", title_tr="Alice Harikalar Diyarında", authors=["Carroll"], year=1865,
                      classes={"Q7725634"}, genre_labels={"fantasy", "literary nonsense"})
        self.assertIsNotNone(m.categorize(r))

class V1SourceTest(unittest.TestCase):
    def test_turkce_baski_yalnizca_baski_diliyle_dogrulanir(self):
        from build_catalog import turkish_edition_title
        self.assertIsNone(turkish_edition_title({"title": "English", "language": ["tur"]}))
        self.assertIsNone(turkish_edition_title({"editions": {"docs": [{"title": "English", "language": ["eng"]}]}}))
        self.assertEqual(turkish_edition_title({"editions": {"docs": [{"title": "Türkçe başlık", "language": ["tur"]}]}}), "Türkçe başlık")

    def test_ol_konu_etiketi_ile_gelisim(self):
        self.assertEqual(m.categorize(row(subject_labels={"Self-esteem", "Self-actualization"})), "gelisim")

    def test_ol_etiketi_olmayan_kitap_kategorisizdir(self):
        self.assertIsNone(m.categorize(row(classes={"Q571"})))

    def test_ol_eser_basligi_alt_baslikla_dogrulanabilir(self):
        from build_catalog import same_ol_title
        self.assertTrue(same_ol_title("Homo Deus: A Brief History of Tomorrow", "Homo Deus"))
        self.assertTrue(same_ol_title("Çocuklar", "Cocuklar"))
        self.assertFalse(same_ol_title("Emil und die drei Zwillinge", "Emil und die Detektive"))

    def test_v1_baslik_kaynaklari_kesin_degerler(self):
        self.assertEqual(m.TITLE_SOURCES, {"wikidata-tr", "ol-tr-baski", "kiyas", "curation"})
        self.assertEqual(row().title_source, "wikidata-tr")

    def test_ol_work_kimligi_normalize(self):
        from build_catalog import ol_work_key
        self.assertEqual(ol_work_key("/works/OL123W"), "OL123W")
        self.assertEqual(ol_work_key("OL123W"), "OL123W")
        self.assertIsNone(ol_work_key("/books/OL123M"))
