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
    DESKTOP="$DESKTOP plasma-mobile kwin-wayland xwayland x11-utils qml6-module-org-kde-kirigamiaddons-formcard"
fi

PACKAGES="$COMMON $DESKTOP"

apt-get update
apt-get install -y --no-install-recommends aria2

apt-get install -y --no-install-recommends --print-uris $PACKAGES |
    sed -n "s/^'\([^']*\)' \([^ ]*\) .*/\1\n  out=\2/p" > /tmp/uris

(cd /var/cache/apt/archives && aria2c -q -x 1 -s 1 -j 16 --file-allocation=none -i /tmp/uris) || true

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
if [ "$DE" = mobile ]; then
    [ -e /usr/bin/kwin_wayland.real ] ||
        dpkg-divert --local --rename --divert /usr/bin/kwin_wayland.real --add /usr/bin/kwin_wayland
    cat > /usr/bin/kwin_wayland <<'SHIM'
#!/bin/sh
size=$(xdpyinfo 2>/dev/null | sed -n 's/.*dimensions: *\([0-9]*\)x\([0-9]*\) .*/\1 \2/p')
if [ -n "$size" ]; then
    set -- "$@" --width "${size% *}" --height "${size#* }"
fi
unset QT_QPA_PLATFORM
exec /usr/bin/kwin_wayland.real "$@"
SHIM
    chmod 755 /usr/bin/kwin_wayland
fi

touch "/root/.provisioned-$DE-4"
