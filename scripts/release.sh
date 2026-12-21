#!/usr/bin/env bash
# Builds a signed release APK on this machine and publishes it as a GitHub release.
#
#   scripts/release.sh v1.2.3 [notes.md]
#
# Needs: keystore.properties (the permanent release key, never committed), a clean
# working tree whose HEAD is already pushed to origin/main, and a GitHub login stored in
# Git's credential manager for an account that can push to the repository.
# The in-app updater installs the newest release, so every release must use the same key.
set -euo pipefail

REPO="ttttima/ImproveChess"
die() { echo "release: $*" >&2; exit 1; }

tag="${1:-}"
notes_file="${2:-}"
[[ "$tag" =~ ^v([0-9]+)\.([0-9]+)\.([0-9]+)$ ]] || die "usage: scripts/release.sh vMAJOR.MINOR.PATCH [notes.md]"
minor=$((10#${BASH_REMATCH[2]})); patch=$((10#${BASH_REMATCH[3]}))
(( minor <= 99 && patch <= 99 )) || die "minor and patch must be 0-99"
code=$(( 10#${BASH_REMATCH[1]} * 10000 + minor * 100 + patch ))
name="${tag#v}"

cd "$(dirname "$0")/.."
[ -f keystore.properties ] || die "keystore.properties is missing (see README, Release signing)"
git diff --quiet && git diff --cached --quiet || die "commit your changes first"
git fetch -q origin main --tags
[ "$(git rev-parse HEAD)" = "$(git rev-parse origin/main)" ] || die "HEAD is not origin/main: push first"
! git rev-parse -q --verify "refs/tags/$tag" >/dev/null || die "tag $tag already exists"

bash scripts/host-network.sh
echo "Building $tag (versionCode $code)..."
VERSION_CODE=$code VERSION_NAME=$name ./gradlew --console=plain -q testDebugUnitTest assembleRelease

apk=app/build/outputs/apk/release/app-release.apk
sdk=$(sed -n 's/^sdk\.dir=//p' local.properties 2>/dev/null | sed 's/\\:/:/; s/\\\\/\//g')
sdk="${ANDROID_HOME:-${sdk:-}}"
apksigner=$(ls "$sdk"/build-tools/*/apksigner* 2>/dev/null | grep -E 'apksigner(\.bat)?$' | tail -1)
[ -n "$apksigner" ] || die "apksigner not found under $sdk/build-tools"
certs=$("$apksigner" verify --print-certs "$apk")
echo "$certs" | grep -q "CN=Android Debug" && die "APK is debug-signed: check keystore.properties"
echo "$certs" | grep -m1 "certificate DN"
size=$(stat -c %s "$apk")
(( size < 30000000 )) || die "APK is $size bytes: the engine network must not be inside it"

# GitHub token from Git's credential manager; it is never printed.
token=$(printf 'protocol=https\nhost=github.com\nusername=%s\n\n' "${REPO%%/*}" | git credential fill | sed -n 's/^password=//p')
[ -n "$token" ] || die "no GitHub login stored for ${REPO%%/*}"
auth=$(mktemp); trap 'rm -f "$auth"' EXIT
printf 'Authorization: Bearer %s\n' "$token" > "$auth"

git tag -a "$tag" -m "ImproveChess $name"
git push -q origin "$tag"

payload=$(python -I - "$tag" "$name" "$notes_file" <<'PY'
import json, sys
tag, name, notes_file = sys.argv[1:4]
body = open(notes_file, encoding="utf-8").read() if notes_file else ""
print(json.dumps({"tag_name": tag, "name": f"ImproveChess {name}", "body": body,
                  "draft": False, "prerelease": False, "generate_release_notes": not body}))
PY
)
release=$(curl -sS --fail-with-body -H @"$auth" -H "Accept: application/vnd.github+json" \
  -X POST "https://api.github.com/repos/$REPO/releases" -d "$payload")
id=$(printf '%s' "$release" | python -I -c "import json,sys; print(json.load(sys.stdin)['id'])")

echo "Uploading APK..."
curl -sS --fail-with-body -o /dev/null -H @"$auth" -H "Content-Type: application/vnd.android.package-archive" \
  --data-binary @"$apk" "https://uploads.github.com/repos/$REPO/releases/$id/assets?name=ImproveChess-$tag.apk"

echo "Published https://github.com/$REPO/releases/tag/$tag"
