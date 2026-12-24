#!/bin/sh
# Size probe for the packaged NW.js application: streams tar archives to wc, writes nothing but the report.
# usage: size_probe.sh <dir that holds the package dir> <package dir name> <report file>
set -eu
BASE=$1; NAME=$2; OUT=$3
cd "$BASE"
KEEP='^(en-US|en-GB|cs|da|de|es|es-419|fr|it|ja|nb|pl|pt-BR|pt-PT|ru|uk|zh-CN|zh-TW)(_FEMININE|_MASCULINE|_NEUTER)?\.pak$'
EXC=$(mktemp)
ls "$NAME/locales" | grep -Ev "$KEEP" | sed "s|^|$NAME/locales/|" > "$EXC"
{
  echo "date: $(date -Iseconds)"
  echo "unpacked_full_kb: $(du -sk "$NAME" | cut -f1)"
  echo "locales_all_kb: $(du -sk "$NAME/locales" | cut -f1)"
  echo "locales_pak_info_kb: $(du -ck "$NAME"/locales/*.pak.info | tail -1 | cut -f1)"
  echo "locales_dropped_files: $(wc -l < "$EXC")"
  echo "locales_kept_files: $(ls "$NAME/locales" | grep -Ec "$KEEP")"
  echo "locales_kept_kb: $(ls "$NAME/locales" | grep -E "$KEEP" | sed "s|^|$NAME/locales/|" | xargs -d '\n' du -ck | tail -1 | cut -f1)"
  for v in full trimmed; do
    if [ $v = full ]; then X=""; else X="--exclude-from=$EXC"; fi
    echo "${v}_tar_bytes: $(tar -cf - $X "$NAME" | wc -c)"
    echo "${v}_gzip6_bytes: $(tar -cf - $X "$NAME" | gzip -6 | wc -c)"
    echo "${v}_xz6_bytes: $(tar -cf - $X "$NAME" | xz -6 -T4 | wc -c)"
    echo "${v}_zstd19_bytes: $(tar -cf - $X "$NAME" | zstd -19 --long=27 -T4 -q | wc -c)"
  done
  echo "site_only_gzip6_bytes: $(tar -cf - "$NAME/package.nw" | gzip -6 | wc -c)"
  echo "site_only_xz6_bytes: $(tar -cf - "$NAME/package.nw" | xz -6 -T4 | wc -c)"
  echo "done: $(date -Iseconds)"
} > "$OUT" 2>&1
rm -f "$EXC"
