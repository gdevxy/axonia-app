#!/usr/bin/env bash
# Deletes the Cloud edition's files from a checkout, so what the Self-hosted edition's gates then build and test is proven
# to stand without them. Under backend/ and edge/ everything not named here is taken for the Cloud's, so a new file the
# Self-hosted edition needs fails its gates until it is named.
#
#   without-cloud.sh <checkout>
#
# It deletes tracked files. Outside GitHub Actions it runs on a throwaway clone only: `git clone . /tmp/axonia` first.
set -euo pipefail

checkout="$(cd "${1:?usage: without-cloud.sh <checkout>}" && pwd -P)"
own="$(cd "$(dirname "$0")/../.." && pwd -P)"
if [ "${GITHUB_ACTIONS:-}" != true ] && [ "$checkout" = "$own" ]; then
	echo "$checkout holds this script: name a throwaway clone instead." >&2
	exit 1
fi

selfhosted=(
	.github
	.gitignore
	LICENSE
	NOTICE
	licenses
	backend/.gitattributes
	backend/.gitignore
	backend/.mvn
	backend/config
	backend/core
	backend/lombok.config
	backend/mvnw
	backend/mvnw.cmd
	backend/pom.xml
	backend/selfhosted-app
	deploy
	docs/selfhosted
	edge/src/auth.test.ts
	edge/src/auth.ts
	edge/src/csp.test.ts
	edge/src/csp.ts
	edge/src/edge-gate.ts
	edge/src/oidc-test-support.ts
	edge/src/sealed-cookie.ts
	frontend
	selfhosted-edge
)
cloud=(
	backend/config/spotbugs-exclude-cloud.xml
	frontend/.env.development
	frontend/.env.production
	frontend/.jscpd.json
	frontend/app.html
	frontend/docs
	frontend/e2e/cloud
	frontend/index.html
	frontend/knip.json
	frontend/playwright.config.ts
	frontend/public/og-card.png
	frontend/public/robots.txt
	frontend/public/sitemap.xml
	frontend/scripts/og-card.mjs
	frontend/scripts/prerender.mjs
	frontend/src/cloud
	frontend/vite.config.ts
)

cd "$checkout"
for path in "${selfhosted[@]}" "${cloud[@]}"; do
	[ -e "$path" ] || { echo "$path is listed in $0 but does not exist." >&2; exit 1; }
done
git ls-files -z -- . "${selfhosted[@]/#/:!}" | xargs -0 rm -f --
git ls-files -z -- "${cloud[@]}" | xargs -0 rm -f --
find . -path ./.git -prune -o -type d -empty -delete
