#!/usr/bin/env bash
# Makes sure Stockfish's network is downloadable from this repository's GitHub releases.
# The APK does not contain it (that kept every update ~100 MB); the app fetches it once
# from the pre-release `net-<hash>`. Run by scripts/release.sh; safe to run again.
set -euo pipefail

REPO="ttttima/ImproveChess"
die() { echo "host-network: $*" >&2; exit 1; }
cd "$(dirname "$0")/.."

read -r name tag size < <(./gradlew --console=plain -q :app:printNnue | tr -d "\r" | tail -1)
url="https://github.com/$REPO/releases/download/$tag/$name"
code=$(curl -s -o /dev/null -w '%{http_code}' -I -L "$url")
if [ "$code" = 200 ]; then echo "Network $name already hosted"; exit 0; fi

./gradlew --console=plain -q :app:fetchNnue
file=".nnue-cache/$name"
[ "$(stat -c %s "$file")" = "$size" ] || die "$file has the wrong size"

token=$(printf 'protocol=https\nhost=github.com\nusername=%s\n\n' "${REPO%%/*}" | git credential fill | sed -n 's/^password=//p')
[ -n "$token" ] || die "no GitHub login stored for ${REPO%%/*}"
auth=$(mktemp); trap 'rm -f "$auth"' EXIT
printf 'Authorization: Bearer %s\n' "$token" > "$auth"
api="https://api.github.com/repos/$REPO"

id=$(curl -sS -H @"$auth" "$api/releases/tags/$tag" | python -I -c "import json,sys; print(json.load(sys.stdin).get('id',''))")
if [ -z "$id" ]; then
  body="Stockfish's neural network ($name), downloaded once by the app. Not an app release."
  payload=$(python -I -c "import json,sys; print(json.dumps({'tag_name':sys.argv[1],'target_commitish':'main','name':'Engine network '+sys.argv[2],'body':sys.argv[3],'prerelease':True,'make_latest':'false'}))" "$tag" "$name" "$body")
  id=$(curl -sS --fail-with-body -H @"$auth" -X POST "$api/releases" -d "$payload" | python -I -c "import json,sys; print(json.load(sys.stdin)['id'])")
fi
echo "Uploading $name..."
curl -sS --fail-with-body -o /dev/null -H @"$auth" -H "Content-Type: application/octet-stream" \
  --data-binary @"$file" "https://uploads.github.com/repos/$REPO/releases/$id/assets?name=$name"
for _ in 1 2 3 4 5 6; do  # GitHub takes a few seconds to serve a new asset
  code=$(curl -s -o /dev/null -w '%{http_code}' -I -L "$url"); [ "$code" = 200 ] && break; sleep 5
done
[ "$code" = 200 ] || die "upload finished but $url answers $code"
echo "Hosted $url"
