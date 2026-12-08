#!/bin/bash
# Publishes a new HRSLauncher version on GitHub. Installed copies find it and update themselves.
#
#   ./release.sh "What's new in this version"
#
# Needs: the release key in signing/ (back it up!), JDK 17+, and the GitHub CLI logged in (gh auth login).
set -euo pipefail
cd "$(dirname "$0")"

REPO="hamburger101/HRSLauncher"
NOTES="${1:-Bug fixes and improvements.}"

if [ -d "/c/Program Files/Java/jdk-21" ]; then export JAVA_HOME="/c/Program Files/Java/jdk-21"; fi
if [ -n "${JAVA_HOME:-}" ]; then export PATH="$JAVA_HOME/bin:$PATH"; fi

[ -f signing/keystore.properties ] || { echo "signing/keystore.properties is missing: can't sign the update."; exit 1; }
gh auth status >/dev/null 2>&1 || { echo "Log in to GitHub first: gh auth login"; exit 1; }

code=$(sed -n 's/^versionCode=//p' version.properties | tr -d '\r')
name=$(sed -n 's/^versionName=//p' version.properties | tr -d '\r')
cp version.properties version.properties.bak

# Every published version needs a higher versionCode than the last one.
if gh release view "v$name" --repo "$REPO" >/dev/null 2>&1; then
    code=$((code + 1))
    name="1.$((code - 1))"
    printf '# Bumped by release.sh for every published update. versionCode must always go up.\nversionCode=%s\nversionName=%s\n' "$code" "$name" > version.properties
fi
echo "Building HRSLauncher $name (versionCode $code)…"

if ! ./gradlew :app:assembleRelease -q; then
    mv version.properties.bak version.properties
    echo "Build failed; nothing was published."
    exit 1
fi
rm -f version.properties.bak

mkdir -p dist
apk="dist/HRSLauncher-$name.apk"
cp app/build/outputs/apk/release/app-release.apk "$apk"
cp "$apk" HRSLauncher.apk
sha=$(sha256sum "$apk" | cut -d' ' -f1)

# The feed the app reads: https://github.com/$REPO/releases/latest/download/update.json
python -I -c '
import json, sys
code, name, repo, sha, notes = sys.argv[1:]
print(json.dumps({
    "versionCode": int(code),
    "versionName": name,
    "apkUrl": f"https://github.com/{repo}/releases/download/v{name}/HRSLauncher-{name}.apk",
    "sha256": sha,
    "notes": notes,
}, indent=2))
' "$code" "$name" "$REPO" "$sha" "$NOTES" > dist/update.json

gh release create "v$name" "$apk" dist/update.json \
    --repo "$REPO" \
    --title "HRSLauncher $name" \
    --notes "$NOTES"

echo "Published HRSLauncher $name: https://github.com/$REPO/releases/tag/v$name"
