#!/usr/bin/env python3
"""Bağımsız V1 son kontrolü: sadece gzip, CSV ve Python standart kütüphanesi.
Üretim/kalite/test modüllerini içe aktarmaz; katalogu değiştirmez.
"""
import argparse
import csv
import gzip
import hashlib
import json
import re
import unicodedata
from collections import defaultdict
from pathlib import Path

ROOT=Path(__file__).resolve().parents[2]
HERE=Path(__file__).resolve().parent

def fold(s):
    s=s.casefold().replace("ı","i")
    s="".join(x for x in unicodedata.normalize("NFKD",s) if not unicodedata.combining(x))
    return re.sub(r"[^a-z0-9]+"," ",s).strip()

def compact(s):return fold(s).replace(" ","")
def main(s):return re.split(r":|\s+-\s+|=|/|\(",s,1)[0]
def surnames(s):
    result=set()
    for n in re.split(r"[,;|]",s):
        a=fold(n).split()
        while a and a[-1] in {"fils","pere","jr","sr","junior","senior","ii","iii"}:a.pop()
        if a:result.add(a[-1])
    return result

def dl(a,b):
    if abs(len(a)-len(b))>2:return 3
    table=[list(range(len(b)+1))]
    for i,x in enumerate(a,1):
        row=[i]
        for j,y in enumerate(b,1):
            v=min(row[j-1]+1,table[-1][j]+1,table[-1][j-1]+(x!=y))
            if i>1 and j>1 and a[i-2]==y and b[j-2]==x:v=min(v,table[-2][j-2]+1)
            row.append(v)
        if min(row)>2:return 3
        table.append(row)
    return table[-1][-1]

VOLUME_NAMES=("harry potter","percy jackson","vampir gunlukleri","tilsim","atesten kanatlar","savasci kediler","pati kedi","yayazula","cuceler","tanrica kizlar","cherub","cevrimici kiz","disney yeni nesil","isadora moon","zogi","kerem ile minik canavarlar","mankafalar cetesi","asteriks","midilli tutkunu prenses","alfred kropp","ferrari sini satan bilge","ferrarisini satan bilge")
def series(b):
    title=fold(b["title"])
    return b.get("series") or b.get("seriesIndex") is not None or any(title==x or title.startswith(x+" ") for x in VOLUME_NAMES)
def nums(title):return re.findall(r"\d+|(?<![A-Za-z])(?:VIII|VII|VI|IV|III|II|IX|X|V|I)(?![A-Za-z])",title)

def duplicate(a,b):
    if a["id"]==b["id"]:return True
    at,bt=a["title"],b["title"]
    if a.get("seriesIndex") is not None and b.get("seriesIndex") is not None and a["seriesIndex"]!=b["seriesIndex"]:return False
    if nums(at)!=nums(bt):return False
    if (series(a) or series(b)) and compact(at)!=compact(bt):return False
    x,y=compact(main(at)),compact(main(bt))
    if not x or not y:return False
    oa={compact(main(v)) for v in a.get("originalTitles",[]) if v}
    ob={compact(main(v)) for v in b.get("originalTitles",[]) if v}
    # Çok kısa ve farklı adlar (ör. Kar / Kara Kitap, Ben / Bencilliğin Erdemi) ayrı eser olabilir.
    same=x==y or bool((oa&ob)-{""}) or min(len(x),len(y))>=6 and (x.startswith(y) or y.startswith(x) or dl(x,y)<=2)
    return same and bool(surnames(a["author"]) & surnames(b["author"]))

def foreign(s):
    t=unicodedata.normalize("NFC",s)
    return bool(re.search(r"(?<![\w'’])(the|of|and|my|a|an)(?![\w'’])",t,re.I) and not re.search(r"[çğıöşüÇĞİÖŞÜ]",t))

def main_run(asset,report):
    raw=asset.read_bytes()
    books=json.loads(gzip.decompress(raw))["books"]
    by_author=defaultdict(list)
    dup=[]
    for b in books:
        prior={x["id"]:x for s in surnames(b["author"]) for x in by_author[s]}
        for a in prior.values():
            if duplicate(a,b):dup.append((a,b))
        for s in surnames(b["author"]):by_author[s].append(b)
    with (HERE/"curation.csv").open(encoding="utf-8") as f:
        exceptions={r["wikidata_id"]:compact(r["title_tr"]) for r in csv.DictReader(l for l in f if not l.startswith("#")) if r.get("same_title_ok")=="1" and r.get("not","").strip()}
    english=[]
    for b in books:
        title=b["title"]
        if exceptions.get(b["id"])==compact(title):continue
        if foreign(title) or any(foreign(part) for part in re.split(r"[=/]",title)):english.append(b)
    missing=[]
    with (HERE/"benchmarks/asla_dusmemeli.csv").open(encoding="utf-8") as f:
        for r in csv.DictReader(f):
            author=fold(r["yazar"]).split()[-1]
            wanted=compact(r["baslik_tr"])
            if not any(author in surnames(b["author"]) and wanted in {compact(x) for x in [b["title"],*(b.get("aliases") or [])]} for b in books):
                missing.append(r["baslik_tr"]+" — "+r["yazar"])
    lines=["# Bağımsız katalog denetimi (denetim.py)",f"- SHA256: {hashlib.sha256(raw).hexdigest()}",f"- Eser: {len(books)}",f"- Yinelenen: {len(dup)}",f"- İngilizce başlık: {len(english)}",f"- Eksik asla düşmemeli: {len(missing)}/10"]
    lines.extend(f"- Yinelenen: {a['id']} {a['title']} / {b['id']} {b['title']}" for a,b in dup)
    lines.extend(f"- İngilizce: {b['id']} {b['title']}" for b in english)
    lines.extend(f"- Eksik: {s}" for s in missing)
    text="\n".join(lines)+"\n"
    print(text,end="")
    report.parent.mkdir(parents=True,exist_ok=True)
    report.write_text(text,encoding="utf-8")
    return int(bool(dup or english or missing))

if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("--asset",type=Path,default=ROOT/"app/src/main/assets/catalog.json.gz")
    p.add_argument("--report",type=Path,default=ROOT/"app/build/outputs/screenshots/denetim-raporu.md")
    a=p.parse_args()
    raise SystemExit(main_run(a.asset,a.report))
