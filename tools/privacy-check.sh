#!/usr/bin/env bash
# Privacy check: fail if any word from a private list appears in the tree, history or commit messages.
#   BANDAID_PRIVATE_WORDS  word list, one per line (default ../private/words.txt next to the repo)
#   BANDAID_PRIVATE_ALLOW  optional allowlist of ERE regexes matched against "path:line-content"
#                          (default ../private/allow.txt)
# Text files are read line by line; binary files (working tree and every blob in history) through `strings`.
# Exit 0 clean, 1 hits found, 2 word list missing, 3 a git/tool step failed (never reported as clean).
# Matching is case-insensitive, fixed-string. The configured git identity (user.name / user.email) is
# ignored in author/committer fields only.
set -u -o pipefail
shopt -s lastpipe  # so report() can set $fail from the end of a pipeline
die() { echo "privacy-check: $1 failed - NOT clean" >&2; exit 3; }
top=$(git rev-parse --show-toplevel) || exit 3
cd "$top" || exit 3
words=${BANDAID_PRIVATE_WORDS:-$top/../private/words.txt}
allow=${BANDAID_PRIVATE_ALLOW:-$top/../private/allow.txt}
if [ ! -r "$words" ]; then
  echo "privacy-check: word list not found: $words (set BANDAID_PRIVATE_WORDS)" >&2
  exit 2
fi
[ -r "$allow" ] || allow=/dev/null
command -v strings >/dev/null || die "strings (binutils) lookup"
tmp=$(mktemp -d) || die mktemp
trap 'rm -rf "$tmp"' EXIT

# stdin: "LOCATION<TAB>text"; prints LOCATION for each line containing a listed word and not allowlisted.
match() {
  awk -F'\t' -v wf="$words" -v af="$allow" '
    function rd(f, arr, lc,   l, n) { n = 0
      while ((getline l < f) > 0) { sub(/\r$/, "", l); if (l == "" || l ~ /^#/) continue
        arr[++n] = lc ? tolower(l) : l }
      close(f); return n }
    BEGIN { nw = rd(wf, W, 1); na = rd(af, A, 0) }
    { loc = $1; txt = substr($0, length($1) + 2); low = tolower(txt); hit = 0
      for (i = 1; i <= nw; i++) if (index(low, W[i])) { hit = 1; break }
      if (!hit) next
      for (i = 1; i <= na; i++) if (txt ~ A[i]) next
      print loc }'
}

fail=0
report() { # $1 = label; stdin = hit locations
  local out; out=$(sort -u)
  if [ -n "$out" ]; then echo "== $1: hits"; echo "$out"; fail=1; fi
}

# Appends "LOC<TAB>path:text" lines of file $2 (shown as $1) to stdout: text lines, or strings of a binary.
dump() {
  if grep -qI . "$2"; then
    awk -v p="$1" '{ printf "%s:%d\t%s:%s\n", p, NR, p, $0 }' "$2" || die "awk $1"
  else
    strings -a -n 4 "$2" | awk -v p="$1" '{ printf "%s:bin\t%s:%s\n", p, p, $0 }' || die "strings $1"
  fi
}

# 1. working tree (tracked + untracked-not-ignored), text and binary
git ls-files -co --exclude-standard -z > "$tmp/files" || die "git ls-files"
while IFS= read -r -d '' f; do
  case $f in .superpowers/*) continue ;; esac
  [ -f "$f" ] || continue  # deleted but still tracked
  dump "$f" "$f"
done < "$tmp/files" > "$tmp/tree" || die "working tree scan"
match < "$tmp/tree" | report "working tree"

# 2. full history (merges too), added and removed lines
git log -p -m --all --no-color --format='@@commit %h' > "$tmp/log" || die "git log -p"
awk '/^@@commit /{c=$2; next} /^(\+\+\+|---) /{ if ($1=="+++" && $2!="/dev/null") p=substr($2,3); next }
     /^[+-]/{ if (p !~ /^\.superpowers\//) printf "%s %s\t%s:%s\n", c, p, p, substr($0,2) }' "$tmp/log" |
  match | report "history"

# 3. every binary blob in history (diffs above only say "Binary files differ")
git rev-list --objects --all > "$tmp/objs" || die "git rev-list"
cut -d' ' -f1 "$tmp/objs" | git cat-file --batch-check='%(objectname) %(objecttype)' > "$tmp/types" || die "git cat-file --batch-check"
awk 'NR==FNR { if ($2 == "blob") b[$1] = 1; next } ($1 in b) && !seen[$1]++' "$tmp/types" "$tmp/objs" > "$tmp/blobs" || die "blob list"
while read -r sha path; do
  case $path in .superpowers/*) continue ;; esac
  git cat-file blob "$sha" > "$tmp/blob" || die "git cat-file $sha"
  grep -qI . "$tmp/blob" && continue  # text: covered by the history pass
  dump "blob ${sha:0:9} $path" "$tmp/blob"
done < "$tmp/blobs" > "$tmp/bin" || die "history blob scan"
match < "$tmp/bin" | report "history binaries"

# 4. commit messages and author/committer fields (configured git identity is allowed there)
me_n=$(git config user.name || true); me_e=$(git config user.email || true)
git log --all --format='%h%x09%an <%ae> %cn <%ce>' > "$tmp/who" || die "git log authors"
while IFS=$'\t' read -r h who; do
  for s in "$me_n" "$me_e"; do [ -n "$s" ] && who=${who//"$s"/}; done
  printf '%s author/committer\t%s\n' "$h" "$who"
done < "$tmp/who" | match | report "author/committer"
git log --all --format='%h%x09%s' > "$tmp/subj" || die "git log subjects"
sed 's/^\([^\t]*\)\t/\1 subject\t/' "$tmp/subj" | match | report "commit subjects"
git log --all --format='@@%h%n%b' > "$tmp/body" || die "git log bodies"
awk '/^@@[0-9a-f]+$/ { h = substr($0, 3); n = 0; next } { printf "%s body:%d\t%s\n", h, ++n, $0 }' "$tmp/body" |
  match | report "commit bodies"

[ "$fail" -eq 0 ] && echo "privacy-check: clean"
exit "$fail"
