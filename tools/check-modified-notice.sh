#!/usr/bin/env bash
# Apache-2.0 section 4(b): every file changed against the upstream baseline (7f0dd8b) that can carry
# a comment must say "Modified by just-fabs". JSON and PNG cannot carry comments and are covered by NOTICE.
# Prints the files that lack the note and exits 1 if there are any.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
base=${1:-7f0dd8b}
total=0; missing=0
while IFS= read -r f; do
  # README/NOTICE only describe the note; they are not files that carry it as a change marker.
  case "$f" in *.json|*.png|README.md|NOTICE|*/notice.txt) continue;; esac
  total=$((total + 1))
  if ! grep -q 'Modified by just-fabs' "$f"; then echo "missing: $f"; missing=$((missing + 1)); fi
done < <(git diff --diff-filter=M --name-only "$base" HEAD)
echo "checked=$total missing=$missing"
[ "$missing" -eq 0 ]
