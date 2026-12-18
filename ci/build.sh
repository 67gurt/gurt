#!/bin/sh
set -e

rev=707567901d8412f68eacef384b918fcb609d7dc8
root="$(cd "$(dirname "$0")/.." && pwd)"
x11="$root/x11"

"$root/ci/fetch-proot.sh"

asset=$(curl -fsSL "https://api.github.com/repos/termux/proot-distro/releases?per_page=20" |
    jq -r '[.[].assets[] | select(.name | test("^debian-trixie-aarch64-pd-.*\\.tar\\.xz$"))][0] | "\(.browser_download_url) \(.digest // "")"')
export ROOTFS_URL="${asset%% *}"
export ROOTFS_SHA256="${asset#* }"
ROOTFS_SHA256="${ROOTFS_SHA256#sha256:}"
case "$ROOTFS_URL" in
    https://*) ;;
    *)
        names=$(curl -fsSL "https://api.github.com/repos/termux/proot-distro/releases?per_page=20" | jq -r '[.[] | .tag_name + ":" + ([.assets[].name | select(test("debian"))] | join(","))] | join(" | ")')
        echo "::error::rootfs release not found: $names"
        exit 1
        ;;
esac

if [ ! -d "$x11/.git" ]; then
    git clone https://github.com/termux/termux-x11 "$x11"
fi
git -C "$x11" checkout -q "$rev"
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
./gradlew :plasmadeck:assembleDebug
