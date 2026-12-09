"""V3.5 kanon/editoryal katman: gömülü kataloğa okuma listeleri, tanınır başlık ve kitle düzeltmesi.

Ağ kullanmaz; yalnızca depodaki kaynaklı listelerle (listeler/*.csv, ../benchmarks/*.csv, school_classics.txt) ve
katalogdaki mevcut alanlarla çalışır. Deterministiktir: aynı girdiden aynı çıktı.

Üç iş yapar:
1. Okuma listeleri: her liste satırı katalogdaki esere eşlenir (yazar soyadı + başlık/takma ad). Eşleşme
   `app/src/main/resources/canon_lists.json` dosyasına yazılır (eser kimlikleri). Eşlenemeyen satır uydurma eşle
   kapatılmaz; raporda listelenir. Elle doğrulanmış eşler `eslesme.csv`'dedir (gerekçeli).
2. Tanınır başlık: kartta gösterilen başlık, Türk okuma listelerinde (kıyas listeleri, MEB, yayınevi dizisi, okul
   klasikleri) geçen biçimdir; birden çok biçim geçiyorsa kullanıcının arayacağı en kısa biçim seçilir
   ("Bin Dokuz Yüz Seksen Dört" → "1984"). Eski başlık takma ada geçer; aramada kaybolmaz.
3. Kitle düzeltmesi (genel kural): 1900 öncesi tiyatro oyunlarında çocuk/genç kitlesi Open Library konularındaki
   uyarlama baskılarından geliyor (Hamlet, Macbeth "Children's plays"). Kıyas listesinde elle verilmiş kitle yoksa
   kitle boşaltılır, tür "cocuk" ise "klasik" yapılır.

Kullanım: python3 tools/catalog/kanon/kanon.py [--check]
"""
from __future__ import annotations

import csv
import functools
import gzip
import json
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import mapping as m  # noqa: E402
import quality as q  # noqa: E402

ROOT = HERE.parents[2]
ASSET = ROOT / "app/src/main/assets/catalog.json.gz"
LISTS_OUT = ROOT / "app/src/main/resources/canon_lists.json"
SCHOOL = ROOT / "app/src/main/resources/school_classics.txt"
REPORT = HERE / "out/kanon-raporu.md"
# Katalog sürümü: cihazdaki kurulu katalog bu sürümden eskiyse yeniden kurulur (LibraryRepository.installCatalog).
VERSION = 202612091200

# (kimlik, ad, dosya, tür). Tür: okul (okul/MEB listesi), dizi (yayınevi klasik dizisi), odul (ödül kazanan/aday),
# kanon (seçki/“yüzyılın kitapları”), cok_satan (satış/okunma sıralaması), kiyas (projenin kendi kıyas listesi).
# CSV dosyaları elle aktarılmış listelerdir (kaynak satırı dosyanın başında); .json.gz dosyaları indir.py'nin ham
# anlık görüntüleridir (adres, erişim tarihi, Wikidata sorgusu içinde).
LISTS = [
    ("meb_ilkogretim_100", "MEB 100 Temel Eser — İlköğretim (2005)", "listeler/meb_ilkogretim_100.csv", "okul"),
    ("meb_ortaogretim_100", "MEB 100 Temel Eser — Ortaöğretim (2004)", "listeler/meb_ortaogretim_100.csv", "okul"),
    ("is_cocuk_klasikleri", "İş Kültür — İş Çocuk Klasikleri dizisi", "listeler/is_cocuk_klasikleri.csv", "dizi"),
    ("is_hay_roman", "", "kaynak/is_hay_roman.json.gz", "dizi"),
    ("is_modern_klasikler", "", "kaynak/is_modern_klasikler.json.gz", "dizi"),
    ("is_turk_edebiyati_klasikleri", "", "kaynak/is_turk_edebiyati_klasikleri.json.gz", "dizi"),
    ("wd_bilimkurgu_odulleri", "", "kaynak/wd_bilimkurgu_odulleri.json.gz", "odul"),
    ("wd_fantastik_odulleri", "", "kaynak/wd_fantastik_odulleri.json.gz", "odul"),
    ("wd_polisiye_odulleri", "", "kaynak/wd_polisiye_odulleri.json.gz", "odul"),
    ("wd_korku_odulleri", "", "kaynak/wd_korku_odulleri.json.gz", "odul"),
    ("wd_edebiyat_odulleri", "", "kaynak/wd_edebiyat_odulleri.json.gz", "odul"),
    ("wd_cocuk_genc_odulleri", "", "kaynak/wd_cocuk_genc_odulleri.json.gz", "odul"),
    ("wd_turk_edebiyati", "", "kaynak/wd_turk_edebiyati.json.gz", "kanon"),
    ("wd_npr_bk_fantastik_100", "", "kaynak/wd_npr_bk_fantastik_100.json.gz", "kanon"),
    ("wd_yuzyilin_kitaplari", "", "kaynak/wd_yuzyilin_kitaplari.json.gz", "kanon"),
    ("wp_en_cok_satan", "", "kaynak/wp_en_cok_satan.json.gz", "cok_satan"),
    ("bkm_dunya_klasigi_50", "", "kaynak/bkm_dunya_klasigi_50.json.gz", "cok_satan"),
    ("bkm_dunya_klasikleri_top50", "", "kaynak/bkm_dunya_klasikleri_top50.json.gz", "cok_satan"),
    ("bkm_bilimkurgu", "", "kaynak/bkm_bilimkurgu.json.gz", "cok_satan"),
    ("bkm_fantastik", "", "kaynak/bkm_fantastik.json.gz", "cok_satan"),
    ("bkm_gerilim", "", "kaynak/bkm_gerilim.json.gz", "cok_satan"),
    ("bkm_gizemli", "", "kaynak/bkm_gizemli.json.gz", "cok_satan"),
    ("bkm_seri_katil", "", "kaynak/bkm_seri_katil.json.gz", "cok_satan"),
    ("bkm_kisisel_gelisim", "", "kaynak/bkm_kisisel_gelisim.json.gz", "cok_satan"),
    ("bkm_biyografi", "", "kaynak/bkm_biyografi.json.gz", "cok_satan"),
    ("bkm_tarih_100", "", "kaynak/bkm_tarih_100.json.gz", "cok_satan"),
    ("turk_okur_200", "Türk okur kıyas listesi (V1)", "../benchmarks/turk_okur_200.csv", "kiyas"),
]


def turkish_list(lid: str) -> bool:
    """Türkçe başlık biçimi yalnızca Türkçe listelerden alınır (tanınır başlık); Wikidata/Vikipedi kayıtları Türk
    okurun listesi değildir (İngilizce etiket taşırlar)."""
    return not lid.startswith(("wd_", "wp_"))

DRAMA = re.compile(r"^(english drama \((tragedy|comedy|tragicomedy)\)|italian drama|french drama|historical drama|"
                   r"drama texts, plays|english plays|tragedies|comedies)$")


PLAY_DESC = re.compile(r"(?i)\b(oyunu|oyun|tiyatro|tragedya|trajedi|komedya|historical play|play)\b")


def read_csv(path: Path) -> list[dict]:
    with path.open(encoding="utf-8") as f:
        return list(csv.DictReader(line for line in f if not line.startswith("#")))


def title_key(t: str) -> str:
    return q.compact(t)


def tokens(t: str) -> set[str]:
    stop = {"ve", "ile", "bir", "the", "of", "and", "de", "den", "dan", "secmeler", "secme"}
    return {w for w in m.normalize(t).split() if w not in stop and len(w) > 1}


def variants(b: dict) -> list[str]:
    return [b["title"], *(b.get("aliases") or [])]


def match_variants(b: dict) -> list[str]:
    """Eşleme için: Türkçe başlık, takma adlar ve özgün dildeki başlık (Wikidata İngilizce etiketiyle eşleşir)."""
    return [*variants(b), *(b.get("originalTitles") or [])]


def wp_rows(text: str) -> list[dict]:
    """Vikipedi tablosundan (eser, yazar) satırları: satırın ilk italik bağlantısı eser, sonraki bağlantı yazar."""
    out = []
    link = r"\[\[(?:[^\]|]*\|)?([^\]|]+)\]\]"
    for row in re.split(r"\n\|-", text):
        t = re.search(r"''" + link + r"''", row)
        if not t:
            continue
        rest = row[t.end():]
        a = re.search(link, rest.split("||")[1] if "||" in rest else rest)
        out.append({"baslik": t.group(1).strip(), "yazar": a.group(1).strip() if a else ""})
    return out


def load_list(rel: str) -> tuple[list[dict], str, str]:
    """(satırlar, ad, kaynak). Satır: baslik, yazar, [qid, en, isbn]."""
    path = (HERE / rel).resolve()
    if path.suffix == ".csv":
        rows = read_csv(path)
        src = [ln[2:].strip() for ln in path.read_text(encoding="utf-8").splitlines() if ln.startswith("# ")]
        for r in rows:
            r["baslik"] = r.get("baslik") or r.get("baslik_tr")
        return rows, "", " ".join(src[:2])
    with gzip.open(path, "rt", encoding="utf-8") as f:
        d = json.load(f)
    src = f"{d['kaynak']} (erişim {d['erisim']})"
    if "vikimetin" in d:
        return wp_rows(d["vikimetin"]), d["ad"], src
    rows = []
    for k in d["kayitlar"]:
        if "qid" in k:
            rows.append({"baslik": k["tr"] or k["en"], "en": k["en"], "yazar": "; ".join(k["yazar"]), "qid": k["qid"]})
        else:
            rows.append({"baslik": k["baslik"], "yazar": k["yazar"], "isbn": k.get("isbn", "")})
    return rows, d["ad"], src


@functools.lru_cache(maxsize=None)
def _surnames(a: str) -> frozenset:
    return frozenset(q.surnames(a))


@functools.lru_cache(maxsize=None)
def _norm(a: str) -> str:
    return m.normalize(a)


@functools.lru_cache(maxsize=None)
def same_author(entry_author: str, book_author: str) -> bool:
    if not entry_author.strip():
        return False
    if ";" in entry_author:  # birden çok yazar (Wikidata P50)
        return any(same_author(a.strip(), book_author) for a in entry_author.split(";"))
    # Soyadı eşleşmesi ya da tam ad birinin içinde (takma adlar: "Halikarnas Balıkçısı"). Adın tek bir parçası
    # yetmez: "Orhan Kemal" ile "Mustafa Kemal" aynı yazar değildir.
    if _surnames(entry_author) & _surnames(book_author):
        return True
    ea, ba = _norm(entry_author), _norm(book_author)
    return len(ea) > 3 and (ea in ba or ba in ea)


def author_ok(entry_author: str, b: dict) -> bool:
    return same_author(entry_author, b["author"])


def match(entry: dict, books: list[dict], overrides: dict, index: dict | None = None) -> tuple[str | None, str]:
    """(eser kimliği, yöntem). Yöntem: elle | qid | isbn | tam | benzer. Eşleşme yoksa (None, neden)."""
    key = (title_key(entry["baslik"]), title_key(entry.get("yazar", "")))
    if key in overrides:
        # "-": elle incelendi, katalogda aynı eser yok (benzer adlı başka bir eser eşlenmesin).
        return (None, "elle: katalogda aynı eser yok") if overrides[key] == "-" else (overrides[key], "elle")
    index = index or {}
    if entry.get("qid") and entry["qid"] in index.get("id", {}):
        return entry["qid"], "qid"
    isbn = re.sub(r"[^0-9X]", "", (entry.get("isbn") or "").upper())
    if isbn and isbn in index.get("isbn", {}):
        return index["isbn"][isbn], "isbn"
    titles = {title_key(entry["baslik"])} | ({title_key(entry["en"])} if entry.get("en") else set())
    titles.discard("")
    by_author = index.get("author") or {}
    if by_author:
        cands = [b for a, bs in by_author.items() if same_author(entry.get("yazar", ""), a) for b in bs]
    else:
        cands = [b for b in books if author_ok(entry.get("yazar", ""), b)]
    exact = [b for b in cands if titles & {title_key(v) for v in match_variants(b)}]
    if exact:
        return max(exact, key=lambda b: b.get("popularity", 0))["id"], "tam"
    et = tokens(entry["baslik"])
    best, score = None, 0.0
    for b in cands:
        for v in match_variants(b):
            vt = tokens(v)
            if not et or not vt:
                continue
            j = len(et & vt) / len(et | vt)
            if j > score or (j == score and best is not None and b.get("popularity", 0) > best.get("popularity", 0)):
                best, score = b, j
    if best is not None and score >= 0.6:
        return best["id"], f"benzer ({score:.2f})"
    return None, ("yazar katalogda yok" if not cands else "başlık eşleşmedi")


def school_entries() -> list[tuple[str, str]]:
    out = []
    for line in SCHOOL.read_text(encoding="utf-8").splitlines():
        if line.strip() and not line.lstrip().startswith("#") and "|" in line:
            t, a = line.split("|", 1)
            out.append((t.strip(), a.strip()))
    return out


def attested_titles(books: list[dict], matched: dict[str, list[str]]) -> dict[str, list[str]]:
    """Eser kimliği → Türk listelerinde geçen başlık biçimleri."""
    by_id = {b["id"]: b for b in books}
    att: dict[str, list[str]] = {}
    for bid, titles in matched.items():
        att.setdefault(bid, []).extend(titles)
    for row in read_csv(HERE.parent / "benchmarks/asla_dusmemeli.csv"):
        for b in books:
            if author_ok(row["yazar"], b) and title_key(row["baslik_tr"]) in {title_key(v) for v in variants(b)}:
                att.setdefault(b["id"], []).append(row["baslik_tr"])
    for t, a in school_entries():
        for b in books:
            if q.compact(a) and any(q.compact(a) in q.compact(x) for x in [b["author"]]) and \
                    title_key(t) in {title_key(v) for v in variants(b)}:
                att.setdefault(b["id"], []).append(t)
    return {k: v for k, v in att.items() if k in by_id}


def display_title(b: dict, attested: list[str], owners: dict[str, set[str]]) -> str:
    """Listelerde geçen biçimlerden, eserin kendi başlığı/takma adıyla aynı (harf-noktalama farkı hariç) olanlar
    aday; en kısa (kullanıcının arayacağı) biçim. Başka bir eserde de başlık/takma ad olan biçim (seri adı:
    "Mary Poppins", "İnce Memed"; aynı adlı başka eser: Çehov'un "Martı"sı) belirsizdir, seçilmez. Aday yoksa
    başlık değişmez."""
    own = {title_key(v) for v in variants(b)}
    cur = m.normalize(b["title"])
    # Başlığın baş kısmı (alt başlık ayracı olmadan) kısaltma sayılır, seçilmez: "Mary Poppins Geri Dönüyor" dizinin
    # ikinci kitabıdır, "Mary Poppins" değildir.
    cands = [t for t in dict.fromkeys(attested)
             if title_key(t) in own and owners.get(title_key(t), set()) <= {b["id"]}
             and not (cur.startswith(m.normalize(t) + " ") and ":" not in b["title"])
             and not m.normalize(t).startswith(cur + " ")]  # uzatma da değil: "Açlık Oyunları - 1", "Saftirik Greg'in…"
    # Yalnızca büyük harf/yazım işareti farkı başlık değişikliği değildir ("Moby-Dick", "Finn’in"); BÜYÜK HARFLİ
    # mağaza biçimi hiç seçilmez. Aynı anahtarlı biçim ancak mevcut başlıkta küçük harfle başlayan sözcük varsa
    # (ör. "Mezarlık kitabı") seçilir.
    def lower_words(t: str) -> int:
        return sum(1 for w in t.split()[1:] if len(w) > 2 and w[0].islower())
    cands = [t for t in cands if not (t.upper() == t and any(ch.isalpha() for ch in t))]
    cands = [t for t in cands if title_key(t) != title_key(b["title"]) or lower_words(t) < lower_words(b["title"])]
    if not cands:
        return b["title"]
    # Eşit uzunlukta listede en sık geçen; o da eşitse alfabetik (deterministik).
    counts = {t: attested.count(t) for t in cands}
    return sorted(cands, key=lambda t: (len(title_key(t)), -counts[t], t))[0]


def fix_audience(b: dict, bench_kitle: set[str]) -> str | None:
    """Genel kural (bkz. modül açıklaması). Düzeltme yapıldıysa gerekçe döner."""
    if b.get("audience") not in ("cocuk", "genc") or b["id"] in bench_kitle:
        return None
    if (b.get("year") or 9999) >= 1900:
        return None
    subs = [s.lower() for s in (b.get("qualitySubjects") or [])]
    # Oyun olduğu ya kesin tiyatro konusundan ya da açıklamadan ("Shakespeare'in bir oyunu") anlaşılır. "English
    # drama" gibi genel konular tek başına yetmez: romanların sahne uyarlamaları da bu konuyu taşır (Dickens).
    if not any(DRAMA.match(s) for s in subs) and not PLAY_DESC.search(b.get("description") or ""):
        return None
    old = (b.get("audience"), b["category"])
    b["audienceEvidence"] = {"kanon": {"audience": old[0], "category": old[1]},
                             "kural": "1900 öncesi oyun; çocuk/genç sinyali yalnızca uyarlama baskılarından"}
    b["audience"] = None
    if b["category"] == "cocuk":
        b["category"] = "klasik"
    return f"kitle {old[0]} → boş, tür {old[1]} → {b['category']}"


def run(check: bool = False) -> int:
    with gzip.open(ASSET, "rt", encoding="utf-8") as f:
        payload = json.load(f)
    books = payload["books"]
    # Önceki çalıştırmanın başlık değişikliklerini geri al: katman her zaman veri hattının ürettiği başlıktan
    # yeniden hesaplanır (iki kez çalıştırmak aynı sonucu verir).
    for b in books:
        aud = (b.get("audienceEvidence") or {}).get("kanon")
        if aud:
            b["audience"], b["category"] = aud["audience"], aud["category"]
            del b["audienceEvidence"]
        base = (b.get("titleEvidence") or {}).get("kanon")
        if base:
            b["title"], b["titleSource"], b["titleEvidence"], b["aliases"] = (
                base["title"], base["titleSource"], base["titleEvidence"], base["aliases"])
    with (HERE.parent / "curation.csv").open(encoding="utf-8") as f:
        curation = {r["wikidata_id"]: r for r in csv.DictReader(ln for ln in f if not ln.startswith("#"))}
    overrides = {}
    for row in read_csv(HERE / "eslesme.csv"):
        overrides[(title_key(row["baslik"]), title_key(row["yazar"]))] = row["eser"]

    report = ["# Kanon katmanı raporu (V3.5)\n", "Üretim: `python3 tools/catalog/kanon/kanon.py` (ağ yok, deterministik).\n"]
    lists_json = []
    matched_titles: dict[str, list[str]] = {}
    attested_from: dict[str, list[tuple[str, str]]] = {}
    bench_kitle = set()
    index = {"id": {b["id"]: b["id"] for b in books}, "isbn": {}, "author": {}}
    for b in books:
        index["author"].setdefault(b["author"], []).append(b)
    for b in books:
        for i in b.get("isbns") or []:
            index["isbn"].setdefault(re.sub(r"[^0-9X]", "", i.upper()), b["id"])
    for lid, name0, rel, kind in LISTS:
        rows, name1, source = load_list(rel)
        name = name0 or name1
        members, missing, hows = [], [], {}
        for row in rows:
            title = row["baslik"]
            entry = {k: row.get(k, "") for k in ("baslik", "yazar", "qid", "en", "isbn")}
            bid, how = match(entry, books, overrides, index)
            if bid is None:
                missing.append(f"{title} — {entry['yazar'] or 'anonim'} ({how})")
                continue
            hows[how.split(" ")[0]] = hows.get(how.split(" ")[0], 0) + 1
            if bid not in members:
                members.append(bid)
            if turkish_list(lid):
                matched_titles.setdefault(bid, []).append(title)
                attested_from.setdefault(bid, []).append((lid, title))
            if lid == "turk_okur_200" and row.get("kitle") in ("cocuk", "genc", "yetiskin"):
                bench_kitle.add(bid)
        lists_json.append({"id": lid, "name": name, "kind": kind, "source": source, "size": len(rows), "members": members})
        report.append(f"## {name}\n\nKaynak: {source} · tür: {kind}\n\nSatır {len(rows)}, katalogda eşlenen eser "
                      f"**{len(members)}** ({', '.join(f'{k} {v}' for k, v in sorted(hows.items()))}), "
                      f"eşlenemeyen {len(missing)}.\n")
        if missing and len(rows) <= 210 and kind != "odul":
            report.append("Eşlenemeyenler (katalogda yok ya da farklı adla; uydurma eş yapılmadı):\n")
            report.extend(f"- {x}" for x in missing)
            report.append("")

    attested = attested_titles(books, matched_titles)
    owners: dict[str, set[str]] = {}
    for b in books:
        for v in variants(b):
            owners.setdefault(title_key(v), set()).add(b["id"])
    title_changes, aud_changes = [], []
    for b in books:
        new = display_title(b, attested.get(b["id"], []), owners)
        if new != b["title"] and q.title_problem({**b, "title": new, "titleSource": "kiyas",
                                                  "titleEvidence": {"source": "kiyas", "label": new}}, curation):
            # Veri hattının kalite kapısından geçmeyen biçim seçilmez (ör. özgün dildeki adla aynı başlık).
            new = b["title"]
        if new != b["title"]:
            old = b["title"]
            base = {"title": old, "titleSource": b.get("titleSource"), "titleEvidence": b.get("titleEvidence"),
                    "aliases": list(b.get("aliases") or [])}
            b["aliases"] = [a for a in dict.fromkeys([*(b.get("aliases") or []), old]) if a != new]
            b["title"] = new
            # Kalite kapısının tanıdığı kaynak "kiyas" (Türk okuma/kıyas listeleri); hangi listede geçtiği ve özgün
            # başlık kanıtı saklanır. "kanon" anahtarı katmanın geri alınabilmesini (deterministik yeniden üretim) sağlar.
            b["titleSource"] = "kiyas"
            b["titleEvidence"] = {"source": "kiyas", "label": new, "kanon": base,
                                  "lists": sorted({lid for lid, t in attested_from.get(b["id"], []) if t == new})
                                  or ["benchmarks/asla_dusmemeli.csv | school_classics.txt"]}
            title_changes.append(f"- {old} → **{new}** ({b['author']})")
        why = fix_audience(b, bench_kitle)
        if why:
            aud_changes.append(f"- {b['title']} ({b['author']}, {b.get('year')}): {why}")
    payload["version"] = max(payload["version"], VERSION)
    report.append(f"## Tanınır başlık ({len(title_changes)})\n")
    report.extend(title_changes)
    report.append(f"\n## Kitle düzeltmesi: 1900 öncesi tiyatro, uyarlama baskısı sinyali ({len(aud_changes)})\n")
    report.extend(aud_changes)

    out_lists = {"version": 1, "lists": lists_json}
    new_asset = json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
    new_lists = json.dumps(out_lists, ensure_ascii=False, indent=1) + "\n"
    if check:
        cur = gzip.open(ASSET, "rt", encoding="utf-8").read()
        ok = cur == new_asset and LISTS_OUT.exists() and LISTS_OUT.read_text(encoding="utf-8") == new_lists
        print("kanon katmanı güncel" if ok else "kanon katmanı GÜNCEL DEĞİL: kanon.py çalıştırılmalı")
        return 0 if ok else 1
    with gzip.GzipFile(ASSET, "wb", mtime=0) as f:
        f.write(new_asset.encode("utf-8"))
    LISTS_OUT.write_text(new_lists, encoding="utf-8")
    REPORT.parent.mkdir(exist_ok=True)
    REPORT.write_text("\n".join(report) + "\n", encoding="utf-8")
    print("\n".join(report))
    return 0


if __name__ == "__main__":
    sys.exit(run("--check" in sys.argv))
