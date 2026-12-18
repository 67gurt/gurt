#!/bin/sh
set -e

out="$(cd "$(dirname "$0")/.." && pwd)/app/src/main/assets/proot"
repo=https://packages.termux.dev/apt/termux-main
work=$(mktemp -d)
mkdir -p "$out"

curl -fsSL "$repo/dists/stable/main/binary-aarch64/Packages" -o "$work/Packages"

for pkg in proot libtalloc; do
    file=$(awk -v p="$pkg" '$1=="Package:"{cur=$2} $1=="Filename:" && cur==p {print $2; exit}' "$work/Packages")
    mkdir -p "$work/$pkg"
    curl -fsSL "$repo/$file" -o "$work/$pkg.deb"
    (cd "$work/$pkg" && ar x ../$pkg.deb && tar -xf data.tar.xz)
done

base=data/data/com.termux/files/usr
cp -L "$work/proot/$base/bin/proot" "$out/proot"
cp -L "$work/proot/$base/libexec/proot/loader" "$out/proot-loader"
cp -L "$work/libtalloc/$base/lib/libtalloc.so.2" "$out/libtalloc.so.2"
rm -rf "$work"
