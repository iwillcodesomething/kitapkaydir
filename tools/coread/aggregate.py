"""Anonim eş-okuma modelini üretir (Faz 4c).

Firestore'daki `coread/{uid}` belgelerinden (yalnızca katalog kimlikleri) okuyucu listelerini alır ve
k-anonim bir komşuluk tablosu çıkarır:
  - En az K farklı okuyucunun okuduğu eserler ve en az K okuyucunun birlikte okuduğu çiftler tutulur.
  - Puan kosinüs benzerliğidir: ortak / sqrt(a * b). Her eser için en fazla 15 komşu.
Tek bir kişinin listesi çıktıdan geri çıkarılamaz; okuyucu kimlikleri çıktıya hiç yazılmaz.

Kullanım (hizmet hesabıyla):
  GOOGLE_APPLICATION_CREDENTIALS=sa.json python tools/coread/aggregate.py <proje-id> hosting/catalog/coread.json
"""
import json
import math
import sys
import time
import urllib.parse
import urllib.request
from collections import Counter
from itertools import combinations

K = 20
MAX_NEIGHBORS = 15
MAX_BOOKS_PER_READER = 300


def aggregate(lists, k=K, max_neighbors=MAX_NEIGHBORS):
    lists = [sorted(set(b for b in books if isinstance(b, str)))[:MAX_BOOKS_PER_READER] for books in lists]
    lists = [b for b in lists if len(b) >= 2]
    book_counts = Counter(b for books in lists for b in books)
    frequent = {b for b, c in book_counts.items() if c >= k}
    pairs = Counter()
    for books in lists:
        kept = [b for b in books if b in frequent]
        for a, b in combinations(kept, 2):
            pairs[(a, b)] += 1
    neighbors = {}
    for (a, b), co in pairs.items():
        if co < k:
            continue
        score = round(co / math.sqrt(book_counts[a] * book_counts[b]), 4)
        neighbors.setdefault(a, []).append((b, score))
        neighbors.setdefault(b, []).append((a, score))
    items = {
        book: [[n, s] for n, s in sorted(ns, key=lambda x: (-x[1], x[0]))[:max_neighbors]]
        for book, ns in sorted(neighbors.items())
    }
    return {"version": int(time.strftime("%Y%m%d%H%M")), "minReaders": k, "readers": len(lists), "items": items}


def _token():
    import google.auth
    import google.auth.transport.requests

    creds, _ = google.auth.default(scopes=["https://www.googleapis.com/auth/datastore"])
    creds.refresh(google.auth.transport.requests.Request())
    return creds.token


def fetch_lists(project):
    token = _token()
    base = f"https://firestore.googleapis.com/v1/projects/{project}/databases/(default)/documents/coread"
    page = None
    out = []
    while True:
        url = base + "?pageSize=300" + (f"&pageToken={urllib.parse.quote(page)}" if page else "")
        req = urllib.request.Request(url, headers={"Authorization": f"Bearer {token}"})
        with urllib.request.urlopen(req, timeout=60) as r:
            data = json.load(r)
        for doc in data.get("documents", []):
            values = doc.get("fields", {}).get("books", {}).get("arrayValue", {}).get("values", [])
            out.append([v.get("stringValue") for v in values if "stringValue" in v])
        page = data.get("nextPageToken")
        if not page:
            return out


def main(project, dest):
    model = aggregate(fetch_lists(project))
    with open(dest, "w", encoding="utf-8") as f:
        json.dump(model, f, ensure_ascii=False, separators=(",", ":"))
    print(f"okuyucu: {model['readers']}, komşuluğu olan eser: {len(model['items'])}")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
