set -e
export DEBIAN_FRONTEND=noninteractive

DE="$1"

COMMON="ca-certificates dbus-x11 xdg-utils xkb-data x11-xkb-utils
    firefox-esr mesa-vulkan-drivers libgl1-mesa-dri vulkan-tools fonts-noto-core"

DESKTOP="plasma-desktop kwin-x11 plasma-workspace plasma-workspace-wallpapers breeze breeze-icon-theme
    systemsettings plasma-nm kscreen konsole dolphin kate ark gwenview"

if [ "$DE" = mobile ]; then
    apt-get update
    if ! apt-cache show plasma-mobile >/dev/null 2>&1; then
        echo "plasma-mobile is not available in this Debian release"
        exit 1
    fi
    DESKTOP="$DESKTOP plasma-mobile"
fi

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
touch "/root/.provisioned-$DE-2"
