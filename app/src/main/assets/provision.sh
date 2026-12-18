set -e
export DEBIAN_FRONTEND=noninteractive

DE="$1"

COMMON="ca-certificates dbus-x11 xdg-utils xkb-data x11-xkb-utils
    firefox-esr mesa-vulkan-drivers libgl1-mesa-dri vulkan-tools fonts-noto-core"

case "$DE" in
    kde) DESKTOP="plasma-desktop kwin-x11 plasma-workspace breeze konsole dolphin" ;;
    gnome) DESKTOP="gnome-session gnome-shell mutter gnome-terminal nautilus adwaita-icon-theme" ;;
    *) echo "unknown desktop: $DE"; exit 1 ;;
esac

PACKAGES="$COMMON $DESKTOP"

apt-get update
apt-get install -y --no-install-recommends aria2

apt-get install -y --no-install-recommends --print-uris $PACKAGES |
    sed -n "s/^'\([^']*\)' \([^ ]*\) .*/\1\n  out=\2/p" > /tmp/uris

(cd /var/cache/apt/archives && aria2c -q -x 4 -s 4 -j 16 --file-allocation=none -i /tmp/uris) || true

apt-get install -y --no-install-recommends \
    -o Dpkg::Options::=--force-unsafe-io \
    -o Acquire::Languages=none \
    $PACKAGES

apt-get clean
touch "/root/.provisioned-$DE"
