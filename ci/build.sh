#!/bin/sh
set -e

rev=707567901d8412f68eacef384b918fcb609d7dc8
root="$(cd "$(dirname "$0")/.." && pwd)"
x11="$root/x11"

"$root/ci/fetch-proot.sh"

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
