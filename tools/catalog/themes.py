"""Tema sözlüğü (app/src/main/resources/themes.json) ile konu etiketlerinden tema çıkarımı.

Uygulamadaki Themes.kt ile aynı kuralı uygular: etiket küçük harfe çevrilir, anahtar kelime
kelime sınırında aranır; 'exclude' parçalarından birini içeren etiket o temaya sayılmaz.
"""
import json
import re
from collections import Counter
from functools import lru_cache
from pathlib import Path

THEMES_PATH = Path(__file__).resolve().parents[2] / "app" / "src" / "main" / "resources" / "themes.json"
MAX_THEMES = 6


@lru_cache(maxsize=1)
def vocabulary():
    data = json.loads(THEMES_PATH.read_text(encoding="utf-8"))
    out = []
    for t in data["themes"]:
        pats = [re.compile(r"(?<![a-zçğıöşü])" + re.escape(k.lower()) + r"(?![a-zçğıöşü])") for k in t["keywords"]]
        out.append((t["id"], pats, [e.lower() for e in t.get("exclude", [])]))
    return out


def themes_for(labels):
    """Etiketlerden en fazla 6 tema kimliği; en çok eşleşen önce."""
    counts = Counter()
    order = {}
    lowered = [(x or "").lower() for x in labels]
    fiction_work = any("fiction" in s or "novel" in s for s in lowered)
    for i, (tid, pats, excl) in enumerate(vocabulary()):
        order[tid] = i
        # Kurmaca eserde kurgu dışı temalar gürültüdür (Themes.kt ile aynı kural).
        if fiction_work and "fiction" in excl:
            continue
        for raw in labels:
            s = (raw or "").lower().strip()
            if not s or any(e in s for e in excl):
                continue
            if any(p.search(s) for p in pats):
                counts[tid] += 1
    ranked = sorted(counts, key=lambda t: (-counts[t], order[t]))
    return ranked[:MAX_THEMES]
