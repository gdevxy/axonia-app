#!/usr/bin/env bash
# gitleaks, pinned and checksummed the way deploy/helm/tools.sh pins the chart's tools, run with
# .github/gitleaks.toml. Takes gitleaks' own arguments: `dir <path>` or `git <repo> --log-opts=..`.
set -euo pipefail

version=8.30.1
case "$(uname -s)/$(uname -m)" in
Linux/x86_64) platform=linux_x64 sum=551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb ;;
Darwin/arm64) platform=darwin_arm64 sum=b40ab0ae55c505963e365f271a8d3846efbc170aa17f2607f13df610a9aeb6a5 ;;
*)
	echo "No pinned gitleaks for $(uname -s)/$(uname -m); add its checksum to $0." >&2
	exit 1
	;;
esac

repo="$(cd "$(dirname "$0")/../.." && pwd)"
cache="${XDG_CACHE_HOME:-$HOME/.cache}/axonia-deploy-tools/gitleaks-$version"
binary="$cache/gitleaks"
if [ ! -x "$binary" ]; then
	mkdir -p "$cache"
	archive="$(mktemp)"
	trap 'rm -f "$archive"' EXIT
	curl --fail --silent --show-error --location --retry 3 --output "$archive" \
		"https://github.com/gitleaks/gitleaks/releases/download/v$version/gitleaks_${version}_$platform.tar.gz"
	actual="$( (sha256sum "$archive" 2>/dev/null || shasum -a 256 "$archive") | cut -d' ' -f1)"
	[ "$actual" = "$sum" ] || { echo "gitleaks $version: checksum $actual, expected $sum" >&2; exit 1; }
	tar -xzf "$archive" -C "$cache" gitleaks
fi

exec "$binary" "$@" --config "$repo/.github/gitleaks.toml" --no-banner --redact --exit-code 1
