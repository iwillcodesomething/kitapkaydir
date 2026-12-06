"""Mevcut kaynaklı katalogdan deterministik düzeltme üretimi.

Tam veri hattı (build_catalog.py) yeni ağ kaynaklarını toplar. Bu yol V1 kalite
düzeltmelerinde son başarılı kaynak sorgusunun kayıtlarını yeniden işler;
kaynaklara yeniden istek atmaz, gerçek veri eklemez/uydurmaz. Kurtarma kayıtları
önceki f3c3336 üretiminin kimlik, yazar, Türkçe baskı ISBN ve alanlarıdır.
"""
from __future__ import annotations
import csv
import gzip
import json
from pathlib import Path
from collections import Counter
import mapping as m
import quality as q

HERE=Path(__file__).resolve().parent
ASSET=HERE.parents[1]/"app/src/main/assets/catalog.json.gz"

def recover(books):
    prior={b["id"]:b for b in json.loads((HERE/"verified_recovery.json").read_text(encoding="utf-8"))}
    kept=[]
    for b in books:
        # Aynı kimlik sağ kaldıysa doğrulanmış eski Türkçe yazımı takma ad olarak koru.
        old=prior.pop(b["id"],None)
        if old:
            variants=[old["title"],*(old.get("aliases") or [])]
            b={**b,"aliases":list(dict.fromkeys([*(b.get("aliases") or []),*(v for v in variants if v!=b["title"])]))}
        kept.append(b)
    return [*kept,*prior.values()]

def required_books(books):
    missing=[]
    with (HERE/"benchmarks/asla_dusmemeli.csv").open(encoding="utf-8") as f:
        for row in csv.DictReader(f):
            author=m.normalize(row["yazar"]).split()[-1]
            title=q.compact(row["baslik_tr"])
            if not any(author in q.surnames(b["author"]) and title in {q.compact(v) for v in [b["title"],*(b.get("aliases") or [])]} for b in books):
                missing.append(row["baslik_tr"]+" — "+row["yazar"])
    return missing

def repair(books, curation):
    revised=[]
    rejected=Counter()
    # Aynı kaynağın baskı adından mevcut Türkçe kısmı çıkar; eski başlık kanıtı da korunur.
    for book in recover(books):
        b=dict(book)
        original_title=b["title"]
        title=q.turkish_title_part(original_title)
        if title!=original_title:
            b["title"]=title
            b["titleEvidence"]={**b["titleEvidence"],"label":title,"sourceLabel":original_title}
            b["aliases"]=list(dict.fromkeys([*(b.get("aliases") or []),original_title]))
        # Kanıtlanmış gerçek adın aynısı olan yabancı özgün ad istisnaları dışında
        # açıkça yabancı etiketler başka eserin adına dönüştürülmez.
        if q.title_problem(b,curation):
            rejected["Türkçe olmayan/doğrulanmamış başlık"]+=1
            continue
        if q.irrelevant(b):
            rejected["kapsam dışı"]+=1
            continue
        revised.append(b)
    by_title={}
    for b in revised:
        if b["id"].startswith("Q"):by_title.setdefault(q.compact(b["title"]),[]).append(b)
    # Rolü bozuk yazardan hiçbir bilgi aktarılmaz; geçerli WD karşılığı kalır.
    valid=[b for b in revised if not q.suspicious_author(b,by_title.get(q.compact(b["title"]),[]))]
    rejected["yazar"]+=len(revised)-len(valid)
    merged,pairs=q.merge_rows(valid,curation)
    rejected["yinelenen"]+=len(pairs)
    final=[]
    for b in merged:
        ok,reason=m.quality_gate(b)
        if ok and not q.title_problem(b,curation):
            final.append(b)
        else:
            rejected[reason or "birleşim sonrası başlık"]+=1
    # Yeni metadata ekleyip kayıt sırasını yapay değiştirerek ölçütlere ayar yapma.
    # Python sıralaması eşitlikte önceki kaynak sırasını korur.
    final.sort(key=lambda b:-b["popularity"])
    return final,rejected,pairs

def rebuild(limit=4500):
    from build_catalog import load_curation, write_report
    import datetime as dt
    with gzip.open(ASSET,"rt",encoding="utf-8") as f: old=json.load(f)
    books,rejected,pairs=repair(old["books"],load_curation())
    if len(books)>limit:
        raise ValueError("Kalite düzeltme modu katalogu keyfi kesmez; tam üretim gerekir.")
    missing=required_books(books)
    if missing:raise ValueError("Asla düşmemeli: "+", ".join(missing))
    version=int(dt.datetime.now(dt.timezone.utc).strftime("%Y%m%d%H%M"))
    payload={**old,"version":version,"generated":dt.datetime.now(dt.timezone.utc).isoformat(timespec="seconds"),"books":books}
    with gzip.open(ASSET,"wt",encoding="utf-8") as f:json.dump(payload,f,ensure_ascii=False,separators=(",",":"))
    write_report(books,rejected,len(old["books"])+len(recover(old["books"]))-len(old["books"]),version,
                 sources_of={b["id"]:(["onceki-kaynak-uretimi"],b["titleSource"]) for b in books})
    # Kaynak sorgu dağılımı önceki ağ üretiminin raporunda kalır; bu işlem bunları yeniden ölçmez.
    p=HERE/"out/report.md"
    t=p.read_text(encoding="utf-8")
    t=t.replace("# Katalog raporu", "# Katalog raporu (önceki gerçek kaynaklardan kalite yeniden üretimi)",1)
    t=t.replace("Genel sorgularla gelen:", "Önceki üretimden korunan eşleşmeler:").replace("kıyas tohumuyla gelen (Wikidata/Open Library kimlik çözümü):", "önceki üretimde bulunamayan (bu modda yeni sorgu yok):")
    t+="\n## Birleştirilen kaynak kayıtları\n\n"+"\n".join(f"- {a['id']} ← {b['id']}: {a['title']} / {b['title']}" for a,b in pairs)
    t+="\n\n- Asla düşmemeli: 10/10. Ağ sorguları bu kalite düzeltme turunda tekrarlanmadı; mevcut gerçek alanlar kullanıldı.\n"
    p.write_text(t,encoding="utf-8")
    print(f"Kaynaklı katalog yeniden üretildi: {len(books)} eser; {len(pairs)} birleşim")

if __name__=="__main__":
    import argparse
    p=argparse.ArgumentParser()
    p.add_argument("--limit",type=int,default=4500)
    rebuild(p.parse_args().limit)
