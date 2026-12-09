"""Moderatörün gerçek f3c3336 örnekleri ve yanlış pozitif korumaları."""
import json,sys,unittest
from pathlib import Path
HERE=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(HERE))
import quality as q

class CatalogQualityRulesTest(unittest.TestCase):
    def setUp(self):
        self.examples=json.loads((HERE/'quality_fixtures.json').read_text(encoding='utf-8'))

    def test_actual_duplicate_pairs_and_wd_priority(self):
        for wd,other in self.examples['duplicatePairs']:
            with self.subTest(wd=wd['id'],other=other['id']):
                self.assertTrue(q.same_work(wd,other))
                self.assertEqual(q.duplicate_rows([other,wd]),[(wd,other)])

    def test_group_keeps_one_identity_and_completes_source_fields(self):
        wd,ol=self.examples["duplicatePairs"][0]
        first={**wd,"coverId":None,"description":None,"pages":None,"aliases":[]}
        second={**ol,"coverId":123,"description":None,"pages":250,"aliases":["Kamelyalı Kadın"]}
        result,pairs=q.merge_rows([second,first],{})
        self.assertEqual(len(result),1)
        self.assertEqual(len(pairs),1)
        self.assertEqual(result[0]["id"],wd["id"])
        self.assertEqual(result[0]["coverId"],123)
        self.assertEqual(result[0]["pages"],250)
        self.assertIsNone(result[0]["description"])
        self.assertTrue(q.same_work(first,second))

    def test_distinct_volumes_are_preserved(self):
        for a,b in self.examples['distinctPairs']:
            self.assertFalse(q.same_work(a,b))

    def test_foreign_title_label_is_not_evidence(self):
        for b in self.examples['foreignTitles']:
            self.assertIsNotNone(q.title_problem(b,{}),b)
        b={'id':'Q230','title':'Untranslated','titleSource':'ol-tr-baski',
           'originalTitles':['Untranslated'],'originalTurkish':False}
        self.assertIsNotNone(q.title_problem(b,{}))
        self.assertIsNone(q.title_problem({'id':'Q1','title':'Hamlet','titleSource':'wikidata-tr','originalTitles':['Hamlet']},
                                         {'Q1':{'title_tr':'Hamlet','same_title_ok':'1','not':'Doğrulanmış yayın adı'}}))
        self.assertIsNotNone(q.title_problem({'id':'Q1','title':'The Iliad','titleSource':'wikidata-tr'},
                                            {'Q1':{'title_tr':'Hamlet','same_title_ok':'1','not':'Doğrulanmış yayın adı'}}))

    def test_bilingual_title(self):
        for item in self.examples["bilingualTitles"]:
            book=item["record"]
            self.assertIsNotNone(q.title_problem(book,{}))
            self.assertEqual(q.turkish_title_part(book["title"]),item["expected"])
            self.assertIsNone(q.title_problem({**book,"title":item["expected"]},{}))
        self.assertFalse(q.english_title("Âlemden Allah'a"))
        self.assertTrue(q.english_title("My Father"))
        self.assertTrue(q.english_title("A New Story"))
        self.assertFalse(q.english_title("Bir Gün"))

    def test_translator_and_irrelevant(self):
        wd,corrupt=self.examples['authorCorruption']
        self.assertTrue(q.suspicious_author(corrupt,[wd]))
        self.assertFalse(q.suspicious_author(wd,[wd]))
        self.assertTrue(q.suspicious_author({'id':'Q1','author':'Ahmet, çevirmen Mehmet','title':'Kitap'}))
        for b in self.examples['irrelevant']:
            self.assertTrue(q.irrelevant(b))
        self.assertTrue(q.irrelevant({'title':'Sanatçı portreleri','category':'tarih','qualitySubjects':['Pop music','Celebrities']}))
        self.assertFalse(q.irrelevant({'title':'İstanbul tarihi','category':'tarih','qualitySubjects':['History']}))
