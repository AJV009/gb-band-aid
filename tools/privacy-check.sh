#!/usr/bin/env bash
# Privacy check: fail if any word from a private list appears in the tree, history or commit messages.
#   BANDAID_PRIVATE_WORDS  word list, one per line (default ../private/words.txt next to the repo)
#   BANDAID_PRIVATE_ALLOW  optional allowlist of ERE regexes matched against "path:line-content"
#                          (default ../private/allow.txt)
# Exit 0 clean, 1 hits found, 2 word list missing (fails closed). Matching is case-insensitive, fixed-string.
# The configured git identity (user.name / user.email) is ignored in author/committer fields only.
set -u
shopt -s lastpipe  # so report() can set $fail from the end of a pipeline
top=$(git rev-parse --show-toplevel) || exit 2
cd "$top" || exit 2
words=${BANDAID_PRIVATE_WORDS:-$top/../private/words.txt}
allow=${BANDAID_PRIVATE_ALLOW:-$top/../private/allow.txt}
if [ ! -r "$words" ]; then
  echo "privacy-check: word list not found: $words (set BANDAID_PRIVATE_WORDS)" >&2
  exit 2
fi
[ -r "$allow" ] || allow=/dev/null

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

# 1. working tree (tracked + untracked-not-ignored, text files only)
git ls-files -co --exclude-standard -z | grep -zv '^\.superpowers/' |
  xargs -0 -r grep -I -n '' 2>/dev/null |
  sed 's/^\([^:]*\):\([0-9]*\):/\1:\2\t\1:/' | match | report "working tree"

# 2. full history, added and removed lines
git log -p --all --no-color --format='@@commit %h' |
  awk '/^@@commit /{c=$2; next} /^(\+\+\+|---) /{ if ($1=="+++" && $2!="/dev/null") p=substr($2,3); next }
       /^[+-]/{ if (p !~ /^\.superpowers\//) printf "%s %s\t%s:%s\n", c, p, p, substr($0,2) }' |
  match | report "history"

# 3. commit messages and author/committer fields (configured git identity is allowed there)
me_n=$(git config user.name || true); me_e=$(git config user.email || true)
git log --all --format='%h%x09%an <%ae> %cn <%ce>' | while IFS=$'\t' read -r h who; do
  for s in "$me_n" "$me_e"; do [ -n "$s" ] && who=${who//"$s"/}; done
  printf '%s author/committer\t%s\n' "$h" "$who"
done | match | report "author/committer"
git log --all --format='%h%x09%s' | sed 's/^\([^\t]*\)\t/\1 subject\t/' | match | report "commit subjects"
for h in $(git log --all --format=%h); do
  git log -1 --format=%b "$h" | awk -v h="$h" '{printf "%s body:%d\t%s\n", h, NR, $0}'
done | match | report "commit bodies"

[ "$fail" -eq 0 ] && echo "privacy-check: clean"
exit "$fail"
