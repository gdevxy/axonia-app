#!/usr/bin/env bash
# Fails when the Self-hosted frontend build carries anything of the Cloud edition: one of its
# pages or public files, its production host, its coffee link, a call to an API only the
# Cloud serves, or a permission only the Cloud's modules declare. `hub` is not a
# marker: the open core serves the HUB kind.
# Usage: check-selfhosted-bundle.sh <dist-selfhosted directory>
set -euo pipefail

dist="${1:?usage: check-selfhosted-bundle.sh <dist-selfhosted directory>}"
status=0

if [ ! -f "$dist/index.html" ]; then
  echo "missing: $dist/index.html"
  status=1
fi
for closed in selfhosted.html app.html legal robots.txt sitemap.xml og-card.png; do
  if [ -e "$dist/$closed" ]; then
    echo "a Cloud file in the Self-hosted build: $closed"
    status=1
  fi
done

markers='axonia\.dev|buymeacoffee|/axonia/(hubs|invites|rings|sso|support)|/axonia/me/(sessions|ring)|/public/(hubs|invites)|sso:(read|write)'
# Every file read as bytes (`-a`, `LC_ALL=C`): a NUL byte or an invalid UTF-8 sequence must not
# make grep class a file as binary and skip it. Exit 1 is "no marker"; 2 is a file it could not
# read, which proves nothing about that file.
scan() {
  LC_ALL=C grep -raiE "$@" -- "$markers" "$dist"
}
grep_status=0
found="$(scan -l)" || grep_status=$?
if [ -n "$found" ]; then
  echo "$found"
  echo "Cloud markers in the files above:"
  scan -oh | sort | uniq -c | sort -rn || true
  status=1
fi
if [ "$grep_status" -gt 1 ]; then
  echo "unreadable: grep could not read every file under $dist (exit $grep_status)"
  status=1
fi
exit "$status"
