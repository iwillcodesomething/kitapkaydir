#!/usr/bin/env bash
# Bu çalışma dalın güncel derlemesi mi? Önizleme sürümünü yalnız güncel çalışma yazar.
# Dal ucu GITHUB_SHA'dan sonra yalnız belge commit'leri aldıysa (paths-ignore: CI hiç çalışmaz) bu çalışma
# hâlâ güncel sayılır; yoksa önizleme, ucu derleyecek yeni çalışmaya bırakılır.
# Çıkış: 0 güncel, 1 eski.
set -u
B="${1:-$GITHUB_REF_NAME}"; SHA="${2:-$GITHUB_SHA}"
HEAD=$(git ls-remote origin "refs/heads/${B}" | cut -f1)
[ -z "$HEAD" ] && { echo "Dal ucu okunamadı; güncel sayılıyor."; exit 0; }
[ "$HEAD" = "$SHA" ] && exit 0
git fetch -q --no-tags --depth=1 origin "$HEAD" 2>/dev/null || { echo "Dal ucu ($HEAD) alınamadı; eski sayılıyor."; exit 1; }
DEGISEN=$(git diff --name-only "$SHA" "$HEAD") || { echo "Fark okunamadı; eski sayılıyor."; exit 1; }
KOD=$(printf '%s\n' "$DEGISEN" | grep -v -E '^(docs/|LICENSE$|build-local\.sh$)|\.md$' | grep -v '^$' || true)
if [ -n "$KOD" ]; then
  echo "Eski commit: dal ucunda derlenecek değişiklik var ($(printf '%s\n' "$KOD" | head -3 | tr '\n' ' '))."
  exit 1
fi
echo "Dal ucu ($HEAD) yalnız belge değişikliği ekliyor; bu çalışma güncel sayılıyor."
exit 0
