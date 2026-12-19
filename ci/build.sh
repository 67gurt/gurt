#!/bin/sh
set -e

rev=707567901d8412f68eacef384b918fcb609d7dc8
root="$(cd "$(dirname "$0")/.." && pwd)"
x11="$root/x11"

python3 "$root/ci/fetch-proot.py"

export ROOTFS_URL=https://raw.githubusercontent.com/debuerreotype/docker-debian-artifacts/c6456e3451089a15330de6fa33c75d47fa1ef247/trixie/slim/oci/blobs/rootfs.tar.gz
rootfs=$(mktemp)
curl -fsSL "$ROOTFS_URL" -o "$rootfs"
export ROOTFS_SHA256=$(sha256sum "$rootfs" | cut -d' ' -f1)
rm -f "$rootfs"

if [ ! -d "$x11/.git" ]; then
    git clone https://github.com/termux/termux-x11 "$x11"
fi
git -C "$x11" checkout -q -f "$rev"
python3 "$root/ci/patch-x11.py" "$x11"
git -C "$x11" submodule update --init --recursive --jobs 8 --depth 1

rm -rf "$x11/plasmadeck"
cp -r "$root/app" "$x11/plasmadeck"

cat > "$x11/settings.gradle" <<'GRADLE'
include ':shell-loader:stub'
project(':shell-loader').buildFileName = 'unused.gradle'
include ':lorie'
include ':plasmadeck'
GRADLE

cd "$x11"
if ! ./gradlew :plasmadeck:assembleDebug > "$RUNNER_TEMP/gradle.log" 2>&1; then
    grep -E "^e: |error:|What went wrong|Execution failed" -A2 "$RUNNER_TEMP/gradle.log" | head -20 | while read -r line; do echo "::error::$line"; done
    exit 1
fi
