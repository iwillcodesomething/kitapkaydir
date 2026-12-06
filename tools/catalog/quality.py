"""V1 eser kimliği ve başlık/yazar/içerik denetimi. Üretimle test aynı ham alanları değerlendirir."""
from __future__ import annotations

import re
import unicodedata
from collections import defaultdict
import mapping as m

# Türkçe ile çakışan "on", "in", "a", "at" tek başına yabancı dil kanıtı değildir.
ENGLISH_MARKERS = set("the of and with from for into how who what why where between under over about queen story stories book books adventure adventures tales secret habits build break freedom apprentice league day days world english translation".split())
TURKISH_WORDS = set("ve bir iki uc dort bes alti yedi sekiz dokuz on icin ile ya da veya kitap kitabi roman romani cocuk cocuklar dunya hayat hayati ask sevgi ev evi yol yolu deniz denizi tarih tarihi zaman insani insan insanlar kucuk buyuk kara beyaz son yeni eski anne baba kardes kardesler gun gunde gecesi geceleri ders dersler oyun oyunlari okul turkiye turk sir sirri dedektif dedektifler adasi bilim felsefe gelisim aliskanlik aliskanliklar atomik kadin kadinlar toplumu turkce hayatinda yapma hakkinda olan olarak nasil neden ne degil yazar".split())
SURNAME_SUFFIXES = {"fils", "pere", "jr", "sr", "junior", "senior", "ii", "iii"}
ROLE_MARKERS = re.compile(r"\b(ceviren|cevirmen|translator|translated by|editor|edited by|duzenleyen|uyarlayan|adapter)\b")
OUT_OF_SCOPE_SUBJECTS = re.compile(r"\b(pop stars?|pop music|popular music|rock music|celebrity|celebrities|musicians?|singers?|film actors?|television actors?|fashion models?|show business)\b")

def compact(text: str) -> str:
    return "".join(ch for ch in m.normalize(text) if ch.isalnum())

def surnames(author: str) -> set[str]:
    result = set()
    for name in re.split(r"[,;|]", author or ""):
        parts = m.normalize(name).split()
        while parts and parts[-1] in SURNAME_SUFFIXES:
            parts.pop()
        if parts:
            result.add(parts[-1])
    return result

def author_tokens(author: str) -> set[str]:
    return {w for w in m.normalize(author or "").split() if len(w) >= 3 and w not in SURNAME_SUFFIXES}

def distance(a: str, b: str, limit: int = 2) -> int:
    """Düzenleme mesafesi; üst sınır aşılırsa limit+1. Komşu harf değişimi tek işlem."""
    if abs(len(a)-len(b)) > limit:
        return limit+1
    prevprev, prev = None, list(range(len(b)+1))
    for i, x in enumerate(a,1):
        cur = [i] + [0]*len(b)
        for j,y in enumerate(b,1):
            cur[j] = min(prev[j]+1, cur[j-1]+1, prev[j-1]+(x!=y))
            if i>1 and j>1 and x==b[j-2] and a[i-2]==y:
                cur[j] = min(cur[j], prevprev[j-2]+1)
        if min(cur)>limit:
            return limit+1
        prevprev, prev = prev,cur
    return prev[-1]

def main_title(title: str) -> str:
    return re.split(r":|\s+-\s+|=|/|\(", title, maxsplit=1)[0].strip()

def series_marked(book: dict) -> bool:
    return bool(book.get("series") or book.get("seriesIndex") is not None or
                re.match(r"^(harry potter|percy jackson|vampir gunlukleri|tilsim|atesten kanatlar|savasci kediler|pati kedi|yayazula|cuceler|tanrica kizlar|cherub|cevrimici kiz|disney yeni nesil|isadora moon|zogi|kerem ile minik canavarlar|mankafalar cetesi|asteriks|midilli tutkunu prenses|alfred kropp|ferrari ?sini satan bilge)\b", m.normalize(book.get("title", ""))))

def number_signature(title: str) -> tuple[str,...]:
    # Sayılı ve Romen rakamlı ciltler/oyunlar farklı eserlerdir.
    return tuple(re.findall(r"\d+|(?<![A-Za-z])(?:VIII|VII|VI|IV|III|II|IX|X|V|I)(?![A-Za-z])",title))

def title_equivalent(a: str, b: str) -> bool:
    x,y=compact(main_title(a)),compact(main_title(b))
    if not x or not y: return False
    if number_signature(a) != number_signature(b): return False
    return x==y or (min(len(x),len(y))>=6 and (x.startswith(y) or y.startswith(x) or distance(x,y)<=2))

def same_work(a: dict,b: dict) -> bool:
    if a["id"]==b["id"]: return True
    at,bt=a["title"],b["title"]
    if a.get("seriesIndex") is not None and b.get("seriesIndex") is not None and a["seriesIndex"] != b["seriesIndex"]:
        return False
    if number_signature(at) != number_signature(bt):
        return False
    # Başlığı farklı olan seri/cilt kayıtları ayrı eserlerdir.
    if (series_marked(a) or series_marked(b)) and compact(at)!=compact(bt):
        return False
    sa,sb=surnames(a["author"]),surnames(b["author"])
    equivalent=title_equivalent(at,bt)
    # Aynı özgün ad ve soyad, Türkçe farklı çeviri başlıklarını doğrular.
    aa={compact(main_title(x)) for x in a.get("originalTitles",[]) if x}
    ba={compact(main_title(x)) for x in b.get("originalTitles",[]) if x}
    same_original=bool((aa & ba)-{""})
    if sa & sb and (equivalent or same_original):
        return True
    if compact(main_title(at))==compact(main_title(bt)) and any(
            min(len(x),len(y))>=5 and distance(x,y)<=2 for x in sa for y in sb):
        return True
    return compact(at)==compact(bt) and len(author_tokens(a["author"]) & author_tokens(b["author"]))>=2

def suspicious_author(book: dict, canonical: list[dict] = ()) -> bool:
    author=book.get("author","") or ""
    if not m.normalize(author) or re.fullmatch(r"Q[0-9]+",author.strip()): return True
    if ROLE_MARKERS.search(m.normalize(author)): return True
    # Aynı başlık ve yazarın ortak adları varsa Wikidata rol bilgisi olmayan OL birleşimini reddet.
    if book.get("id","").startswith("ol:"):
        for wd in canonical:
            if wd.get("id","").startswith("Q") and compact(wd["title"])==compact(book["title"]):
                if len(author_tokens(author)&author_tokens(wd["author"]))>=2 and not (surnames(author)&surnames(wd["author"])):
                    return True
    return False

def turkish_signal(title: str) -> bool:
    if re.search(r"[çğıöşüÇĞİÖŞÜ]",title):
        return True
    return bool(set(m.normalize(title).split()) & TURKISH_WORDS)

def english_title(title: str) -> bool:
    title=unicodedata.normalize("NFC",title)
    norm=m.normalize(title)
    words=set(norm.split())
    if re.search(r"(?<![\w'’])(the|of|and|my|a|an)(?![\w'’])",title,re.I) and not re.search(r"[çğıöşüÇĞİÖŞÜ]",title):
        return True
    marks=words & ENGLISH_MARKERS
    if not marks: return False
    meaningful=(words & TURKISH_WORDS)-{"anne","on"}
    if words & {"the","of","and","with","from","for","how","who","what","why"} and not meaningful and not re.search(r"[çğıöşüÇĞİÖŞÜ]",title): return True
    if turkish_signal(title) and not norm.startswith("the ") and len(marks)<2: return False
    return not turkish_signal(title) or len(marks)>=2

def turkish_title_part(title: str) -> str:
    """İki dilli etiketlerde mevcut Türkçe parça dışında yeni çeviri üretme."""
    title=unicodedata.normalize("NFC",title)
    parts=[p.strip() for p in re.split(r"\s*[=/]\s*",title) if p.strip()]
    if len(parts)<2: return title.strip()
    turkish=[p for p in parts if not english_title(p) and turkish_signal(p)]
    foreign=[p for p in parts if english_title(p)]
    if len(turkish)==1 and foreign:
        return turkish[0]
    return title.strip()

def title_problem(book: dict, curation: dict[str,dict]) -> str | None:
    title=unicodedata.normalize("NFC",book.get("title","") or "")
    if not compact(title) or book.get("titleSource") not in m.TITLE_SOURCES:
        return "başlık kaynağı doğrulanmamış"
    evidence=book.get("titleEvidence")
    if evidence is not None and (not isinstance(evidence,dict) or evidence.get("source") != book.get("titleSource") or
                                 compact(evidence.get("label","") or "") != compact(title)):
        return "başlık kanıtı kaynakla uyuşmuyor"
    cur=curation.get(book.get("id",""),{})
    allowed=(cur.get("same_title_ok")=="1" and bool((cur.get("not") or "").strip())
             and compact(cur.get("title_tr","") or "")==compact(title))
    if allowed:
        return None
    if turkish_title_part(title) != title or english_title(title):
        return "Türkçe olmayan başlık"
    originals=book.get("originalTitles") or []
    strong_tr = bool(re.search(r"[ğışİĞŞ]", title)) or bool(set(m.normalize(title).split()) & TURKISH_WORDS - {"anne","on"})
    if not book.get("originalTurkish",False) and not strong_tr:
        if any(compact(x)==compact(title) or (":" in x and compact(x.split(":",1)[0])==compact(title)) for x in originals if x):
            return "özgün adla aynı doğrulanmamış başlık"
    # Japonca/Yunanca/Kiril vb. yazıdaki başlık Türkçe çeviri değildir.
    letters=[x for x in title if x.isalpha()]
    if letters and sum("LATIN" not in unicodedata.name(x,"") for x in letters)>len(letters)//2:
        return "Türkçe olmayan başlık"
    return None

def irrelevant(book: dict) -> bool:
    title=m.normalize(book.get("title","") or "")
    if re.search(r"\b(queen of pop|king of pop|pop star|pop yildizi)\b",title):
        return True
    if book.get("category") in {"tarih","gelisim","bilim","felsefe"}:
        evidence=" ".join(m.normalize(v) for v in (book.get("qualitySubjects") or []))
        return bool(OUT_OF_SCOPE_SUBJECTS.search(evidence))
    return False

def duplicate_rows(books: list[dict]) -> list[tuple[dict,dict]]:
    """Her çifti, başlık ve soyadı/bozulmuş yazar kanıtıyla değerlendirir; WD önceliklidir."""
    by_surname=defaultdict(list)
    by_title=defaultdict(list)
    by_id={}
    result=[]
    for book in sorted(books,key=lambda b:(not b["id"].startswith("Q"),-b.get("popularity",0),b["id"])):
        candidates={b["id"]:b for name in surnames(book["author"]) for b in by_surname[name]}
        candidates.update({b["id"]:b for b in by_title[compact(main_title(book["title"]))]})
        if book["id"] in by_id: candidates[book["id"]]=by_id[book["id"]]
        match=next((other for other in candidates.values() if same_work(other,book)),None)
        if match is not None:
            result.append((match,book))
            continue
        for name in surnames(book["author"]): by_surname[name].append(book)
        by_title[compact(main_title(book["title"]))].append(book)
        by_id[book["id"]]=book
    return result

def audit(books: list[dict], curation: dict[str,dict]) -> dict:
    canon=defaultdict(list)
    for b in books:
        if b.get("id","").startswith("Q"): canon[compact(b["title"])].append(b)
    return {
        "duplicates": duplicate_rows(books),
        "titles": [(b,title_problem(b,curation)) for b in books if title_problem(b,curation)],
        "authors": [b for b in books if suspicious_author(b,canon[compact(b["title"])])],
        "irrelevant": [b for b in books if irrelevant(b)],
        "missing_evidence": [b for b in books if not isinstance(b.get("titleEvidence"),dict)
                             or not isinstance(b.get("originalTitles"),list)
                             or not isinstance(b.get("originalTurkish"),bool)
                             or not isinstance(b.get("qualitySubjects"),list)],
    }

def merge_rows(books: list[dict], curation: dict[str,dict]) -> tuple[list[dict],list[tuple[dict,dict]]]:
    """Kaynak gruplarından bir geçerli temsilci. Önce tamamını birleştir, sonra ele."""
    import copy
    kept=copy.deepcopy(list({b["id"]:b for b in books}.values()))
    history=[]
    while True:
        pairs=duplicate_rows(kept)
        if not pairs: break
        eliminated=set()
        for first, second in pairs:
            # duplicate_rows already orders by WD > OL, then population.
            if first["id"] == second["id"]:
                continue
            if second["id"] in eliminated: continue
            eliminated.add(second["id"])
            history.append((copy.deepcopy(first),copy.deepcopy(second)))
            for field in ("aliases","isbns","originalTitles","qualitySubjects"):
                extra=[second["title"]] if field=="aliases" else []
                first[field]=list(dict.fromkeys([*(first.get(field) or []), *extra, *(second.get(field) or [])]))
            # Yalnızca aynı eser olduğu belirlenmiş kaynakta mevcut gerçek değerleri tamamla.
            for field in ("coverId","description","pages","year","series","seriesIndex","minAge","audience"):
                if first.get(field) is None and second.get(field) is not None:
                    first[field]=second[field]
            first["adult"]=bool(first.get("adult") or second.get("adult"))
            first["pages"]=m.plausible_pages(first.get("pages"),first["category"],0)
        if not eliminated: break
        kept=[b for b in kept if b["id"] not in eliminated]
    return kept,history
