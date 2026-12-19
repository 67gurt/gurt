set -e
export DEBIAN_FRONTEND=noninteractive

DE="$1"

COMMON="ca-certificates dbus-x11 xdg-utils xkb-data x11-xkb-utils x11-utils
    mesa-vulkan-drivers libgl1-mesa-dri vulkan-tools fonts-noto-core"

DESKTOP="plasma-desktop kwin-x11 plasma-workspace plasma-workspace-wallpapers breeze breeze-icon-theme
    systemsettings plasma-nm kscreen konsole dolphin"


PACKAGES="$COMMON $DESKTOP"

apt-get update
apt-get install -y --no-install-recommends aria2

apt-get install -y --no-install-recommends --print-uris $PACKAGES |
    sed -n "s/^'\([^']*\)' \([^ ]*\) .*/\1\n  out=\2/p" > /tmp/uris

(cd /var/cache/apt/archives && aria2c -q -x 1 -s 1 -j 32 --file-allocation=none -i /tmp/uris) || true

attempt=1
until apt-get install -y --no-install-recommends \
    -o Dpkg::Options::=--force-unsafe-io \
    -o Acquire::Languages=none \
    $PACKAGES
do
    if [ "$attempt" -ge 3 ]; then
        exit 100
    fi
    attempt=$((attempt + 1))
    echo "install failed, retrying with fresh downloads (attempt $attempt)"
    apt-get clean
    dpkg --configure -a || true
done

apt-get clean
touch "/root/.provisioned-$DE-4"
