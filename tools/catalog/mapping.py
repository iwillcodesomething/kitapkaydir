"""Wikidata satırlarını KitapKaydır eser modeline dönüştüren saf fonksiyonlar.

Ağ erişimi gerektirmez; tests/ altındaki birim testleriyle doğrulanır.
Yönerge v2, Bölüm 6.1 ve 6.2.
"""
from __future__ import annotations

import re
import unicodedata
from dataclasses import dataclass, field

# Uygulamadaki Category.id değerleriyle birebir aynı olmalı.
CATEGORIES = [
    "turk", "klasik", "cocuk", "roman", "bilimkurgu", "fantastik",
    "polisiye", "tarih", "felsefe", "bilim", "gelisim",
]

# Wikidata sınıfları: hangi tür eserleri aldığımız ve kurmaca olup olmadıkları.
FICTION_CLASSES = {
    "Q8261": "roman",                 # novel
    "Q149537": "novella",             # novella
    "Q1279564": "short_story_collection",
    "Q7725634": "literary_work",
    # Oyunlar (Hamlet, Macbeth, Hırçın Kız…) eskiden hiç sorgulanmıyordu.
    "Q25379": "play",
}
GENERAL_CLASSES = {
    "Q571": "book",
    "Q47461344": "written_work",
}

TURKIYE = {"Q43", "Q12560"}           # Türkiye, Osmanlı İmparatorluğu
TURKCE = {"Q256", "Q36730"}            # Türkçe, Osmanlı Türkçesi

# Tür etiketlerinin (İngilizce) anahtar kelimelerine göre kategori eşlemesi. Sıra önemlidir.
GENRE_KEYWORDS = [
    # "dystopia" tek başına bilim kurgu sayılmaz (Dava, Sineklerin Tanrısı); distopya bir temadır.
    ("bilimkurgu", ("science fiction", "cyberpunk", "space opera")),
    ("fantastik", ("fantasy",)),
    ("polisiye", ("detective", "crime", "mystery", "thriller", "spy fiction", "noir")),
    ("cocuk", ("children", "young adult", "fairy tale", "picture book", "juvenile", "literary nonsense")),
    ("gelisim", ("self-help", "self help", "personal development")),
    ("felsefe", ("philosoph",)),
    ("bilim", ("popular science", "science book", "natural history")),
    ("tarih", ("history", "historical", "historiography", "memoir", "biography", "autobiography")),
]

# Bu türlerdeki eserler kataloğa alınmaz (kutsal/dinî metinler, siyasi manifesto ve propaganda).
# Kelime sınırında aranır. ÖNEMLİ: "political" tek başına YOK — "political fiction" (1984, Cesur Yeni Dünya,
# Fahrenheit 451) gibi romanları kataloğun dışında bırakıyordu. Yalnızca manifesto/propaganda türü siyasi metinler elenir.
EXCLUDE_GENRE_KEYWORDS = (
    "religious text", "religious literature", "scripture", "sacred text", "holy book", "hindu text", "theology",
    "sutra", "veda", "manifesto", "propaganda", "law", "legal text", "constitution", "dictionary", "encyclopedia",
)

# Kurmaca dışı eserler için yalnızca bu kategoriler kabul edilir.
NONFICTION_OK = {"felsefe", "bilim", "tarih", "gelisim", "cocuk"}

CLASSIC_BEFORE_YEAR = 1950

# Wikidata'da romanlar çoğunlukla "edebi eser" sınıfında, biçimi (P7937) ya da türü (P136) "novel"
# olarak kayıtlıdır. Bu anahtar kelimeler kurmaca olduğunu gösterir.
FICTION_KEYWORDS = (
    "novel", "novella", "short story", "fiction", "poetry", "poem", "play", "drama",
    "fable", "fairy tale", "epic", "tale", "romance",
)


@dataclass
class WorkRow:
    """Bir Wikidata eserinin toplanmış hali (SPARQL satırları birleştirildikten sonra)."""
    qid: str
    title_tr: str
    title_en: str | None = None
    description_tr: str | None = None
    authors: list[str] = field(default_factory=list)
    author_countries: set[str] = field(default_factory=set)
    year: int | None = None
    classes: set[str] = field(default_factory=set)
    genre_labels: set[str] = field(default_factory=set)
    countries: set[str] = field(default_factory=set)
    languages: set[str] = field(default_factory=set)
    form_labels: set[str] = field(default_factory=set)
    # Ana konu (P921) etiketleri: yalnızca kurmaca dışı eserin kategorisi ve temalar için kullanılır.
    subject_labels: set[str] = field(default_factory=set)
    series_title: str | None = None
    series_index: int | None = None
    sitelinks: int = 0


def qid_of(uri: str | None) -> str | None:
    if not uri:
        return None
    m = re.search(r"(Q\d+)$", uri)
    return m.group(1) if m else None


def parse_year(value: str | None) -> int | None:
    """'1943-01-01T00:00:00Z' -> 1943. Milattan önceki ve geçersiz tarihler None döner."""
    if not value:
        return None
    m = re.match(r"^(-?)(\d{1,4})-", value)
    if not m or m.group(1) == "-":
        return None
    year = int(m.group(2))
    return year if 1 <= year <= 2100 else None


def parse_ordinal(value: str | None) -> int | None:
    if not value:
        return None
    m = re.match(r"^\s*(\d{1,3})\s*$", value)
    return int(m.group(1)) if m else None


def is_label_usable(label: str | None, qid: str) -> bool:
    """Etiket yoksa ya da yalnızca Q kimliğinden ibaretse kullanılamaz."""
    return bool(label) and label.strip() != "" and label.strip() != qid


def normalize(text: str) -> str:
    """Eşleştirme için Türkçe duyarlı normalleştirme: küçük harf, aksan ve noktalama temizliği."""
    t = text.replace("İ", "i").replace("I", "ı").lower()
    t = t.replace("ı", "i")
    t = unicodedata.normalize("NFKD", t)
    t = "".join(c for c in t if not unicodedata.combining(c))
    t = re.sub(r"[^\w\s]", " ", t)
    return re.sub(r"\s+", " ", t).strip()


def is_turkish(row: WorkRow) -> bool:
    return bool(row.countries & TURKIYE or row.languages & TURKCE or row.author_countries & TURKIYE)


def genre_category(row: WorkRow) -> str | None:
    labels = " | ".join(sorted(row.genre_labels)).lower()
    for category, keywords in GENRE_KEYWORDS:
        if any(k in labels for k in keywords):
            return category
    return None


# Kurmaca dışı eserlerin ana konusundan (P921) kategori.
SUBJECT_KEYWORDS = [
    ("gelisim", ("habit", "self-help", "productivity", "success", "motivation", "personal development", "happiness", "leadership")),
    ("felsefe", ("philosophy", "philosophical", "ethics", "stoicism", "meaning of life", "political science", "politics", "political philosophy")),
    ("bilim", ("science", "physics", "cosmology", "universe", "evolution", "biology", "brain", "neuroscience",
               "psychology", "mathematics", "genetics", "astronomy", "economics", "behavioral economics")),
    ("tarih", ("history", "civilization", "war", "empire", "humankind", "biography")),
]


def subject_category(row: WorkRow) -> str | None:
    labels = " | ".join(sorted(row.subject_labels)).lower()
    for category, keywords in SUBJECT_KEYWORDS:
        if any(_has_word(labels, k) for k in keywords):
            return category
    return None


def is_fiction(row: WorkRow) -> bool:
    strict = {k for k in FICTION_CLASSES if k != "Q7725634"}
    if row.classes & strict:
        return True
    # Kurmaca türü taşıyan eser kurmacadır (Alice: "edebi eser" + "fantasy"; eskiden kategorisiz kalıyordu).
    if genre_category(row) in ("fantastik", "bilimkurgu", "polisiye", "cocuk"):
        return True
    labels = " | ".join(sorted(row.form_labels | row.genre_labels)).lower()
    # "non-fiction" içindeki "fiction" kurmaca sayılmamalı.
    labels = labels.replace("non-fiction", "").replace("nonfiction", "").replace("non fiction", "")
    if any(k in labels for k in FICTION_KEYWORDS):
        return True
    # Türk eserlerinde biçim/tür çoğu zaman eksik; Türkçe açıklama ("... romanı") yol gösterir.
    desc = (row.description_tr or "").lower()
    return any(k in desc for k in ("roman", "öykü", "hikâye", "hikaye", "novella", "şiir kitabı", "masal"))


def _has_word(text: str, keyword: str) -> bool:
    return re.search(r"(?<![a-z])" + re.escape(keyword) + r"(?![a-z])", text) is not None


def is_excluded(row: WorkRow) -> bool:
    labels = " | ".join(sorted(row.genre_labels | row.form_labels)).lower()
    return any(_has_word(labels, k) for k in EXCLUDE_GENRE_KEYWORDS)


def categorize(row: WorkRow) -> str | None:
    """Eserin uygulamadaki kategorisini belirler; uygun kategori yoksa None (eser alınmaz)."""
    if is_excluded(row):
        return None
    genre = genre_category(row)
    fiction = is_fiction(row)

    if not fiction:
        # Genel "kitap / yazılı eser" sınıfları çok heterojen (kanun, kutsal metin, ansiklopedi...).
        # Yalnızca tanınan bir kurmaca dışı türe sahip olanları alırız. Tür etiketi genel ("non-fiction")
        # ise ana konudan (P921) karar verilir: Sapiens → tarih, Atomik Alışkanlıklar → gelişim.
        if genre not in NONFICTION_OK:
            genre = subject_category(row)
        return genre if genre in NONFICTION_OK else None

    turkish = is_turkish(row)
    # 1900 öncesi yabancı polisiye/bilim kurgu (ör. Suç ve Ceza) klasik sayılır.
    old = row.year is None or row.year < 1900
    if genre in ("fantastik", "cocuk") or (genre in ("bilimkurgu", "polisiye") and (turkish or not old)):
        return genre
    if turkish:
        return "turk"
    # Yılı bilinmeyen yabancı kurmaca çoğunlukla eski eserlerdir (destanlar, antik metinler).
    if row.year is None or row.year < CLASSIC_BEFORE_YEAR:
        return "klasik"
    return "roman"


def clean_title(title: str) -> str:
    """Wikidata ayrım eklerini atar: 'Sürgün (Salvatore romanı)' → 'Sürgün', 'Tahtakurusu (oyun)' → 'Tahtakurusu'."""
    return re.sub(r"\s*\([^)]*\)\s*$", "", title.strip()) or title.strip()


def plausible_pages(pages: int | None, category: str, sitelinks: int) -> int | None:
    """Open Library'deki sayfa ortancası kısaltılmış baskılardan bozulabilir (Savaş ve Barış 146 s.).
    Güvenilmez değerler bilinmiyor sayılır; böylece eser yanlışlıkla 'kolay başlangıç' olmaz."""
    if pages is None:
        return None
    if pages < 50 and category != "cocuk":
        return None
    # Çok bilinen klasiklerin Türkçe pazarında kısaltılmış (çocuk/gençlik) baskıları çoktur.
    if category == "klasik" and sitelinks >= 50 and pages < 200:
        return None
    return pages


TURKISH_ISBN = ("978605", "978975", "978625", "975", "605")


def has_turkish_edition(title_tr: str, title_en: str | None, isbns: list[str]) -> bool:
    """Türkçe adı İngilizce adıyla aynı olan eser (ör. 'The Adventure of Black Peter') yalnızca Türk ISBN'i
    varsa alınır; aksi hâlde Türkçe yayımlanmamış olma olasılığı yüksektir."""
    if not title_en or normalize(title_tr) != normalize(title_en):
        return True
    return any(i.startswith(TURKISH_ISBN) for i in isbns)


def easy_entry(category: str, pages: int | None) -> bool:
    """Editoryal başlangıç değeri: kısa ve ağır olmayan kurmaca/çocuk kitapları."""
    if pages is None or category in ("felsefe", "bilim"):
        return False
    return pages <= 220


def quality_gate(book: dict) -> tuple[bool, str | None]:
    """Yönerge v2, 6.1/4: doğrulanmış ad ve yazar, kategori, tanıtım cümlesi veya kapak."""
    if not book.get("title"):
        return False, "ad yok"
    if not book.get("author"):
        return False, "yazar yok"
    if book.get("category") not in CATEGORIES:
        return False, "kategori yok"
    if not book.get("description") and not book.get("coverId"):
        return False, "ne tanıtım ne kapak var"
    return True, None


TURKISH_ISBN_PREFIXES = ("978605", "978975", "978625", "975", "605")


def pick_isbns(isbns: list[str], limit: int = 5) -> list[str]:
    """Türkiye ISBN önekli olanları öne alır; yalnızca geçerli uzunlukta olanları tutar."""
    clean = []
    for raw in isbns:
        digits = re.sub(r"[^0-9Xx]", "", raw)
        if len(digits) in (10, 13) and digits not in clean:
            clean.append(digits.upper())
    clean.sort(key=lambda i: (not i.startswith(TURKISH_ISBN_PREFIXES), len(i) != 13))
    return clean[:limit]


def clean_description(text: str | None, title: str) -> str | None:
    """Wikidata açıklamasını kullanılabilir hale getirir; tek kelimelik/anlamsız açıklamaları eler."""
    if not text:
        return None
    t = text.strip()
    if len(t) < 8 or normalize(t) == normalize(title):
        return None
    return t[0].upper() + t[1:]
