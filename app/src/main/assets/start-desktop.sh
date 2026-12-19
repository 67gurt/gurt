export DISPLAY=:0
export XDG_RUNTIME_DIR=/tmp/runtime-root
export XDG_SESSION_TYPE=x11
export KWIN_COMPOSE=Q
export QT_QUICK_BACKEND=software
export LIBGL_ALWAYS_SOFTWARE=1
[ -f /opt/drivers/icd.json ] && export VK_ICD_FILENAMES=/opt/drivers/icd.json

mkdir -p "$XDG_RUNTIME_DIR"
chmod 700 "$XDG_RUNTIME_DIR"

(
    for t in 20 40 80; do
        sleep $t
        echo "== processes after ${t}s =="
        for p in /proc/[0-9]*; do
            c=$(tr '\0' ' ' < "$p/cmdline" 2>/dev/null)
            [ -n "$c" ] && echo "${p#/proc/} $c"
        done | grep -E "kwin|plasma|ksmserver|kded|dbus|startplasma"
    done
) &

case "$1" in
    mobile)
        export QT_QPA_PLATFORM=wayland
        export QT_QPA_PLATFORMTHEME=KDE
        export QT_QUICK_CONTROLS_STYLE=org.kde.breeze
        export QT_QUICK_CONTROLS_MOBILE=true
        export QT_ENABLE_GLYPH_CACHE_WORKAROUND=1
        export PLASMA_PLATFORM=phone:handset
        export PLASMA_DEFAULT_SHELL=org.kde.plasma.mobileshell
        export XDG_CONFIG_DIRS="$HOME/.config/plasma-mobile:/etc/xdg"
        export KWIN_COMPOSE=Q
        unset XDG_SESSION_TYPE
        echo "== kwin test =="
        size=$(xdpyinfo 2>/dev/null | sed -n 's/.*dimensions: *\([0-9]*\)x\([0-9]*\) .*/\1 \2/p')
        echo "screen: $size"
        dpkg -l 2>/dev/null | awk '/^ii/ && ($2 ~ /^libqt6(core|gui|waylandclient)/ || $2 ~ /^qt6-wayland/ || $2 ~ /^kwin-wayland/ || $2 ~ /^libkwin/) {print $2, $3}'
        ldd -r /usr/bin/kwin_wayland.real 2>&1 | grep -iE "not found|undefined" | head -8
        find / -xdev \( -iname "*kwinqpa*" -o -iname "*kwin*qpa*" \) 2>/dev/null | head -5
        env -u QT_QPA_PLATFORM QT_DEBUG_PLUGINS=1 timeout 10 /usr/bin/kwin_wayland.real --x11-display "$DISPLAY" --width "${size% *}" --height "${size#* }" --socket wayland-test 2>&1 | tail -40 | cut -c1-220
        echo "== end kwin test =="
        sleep 2
        QT_QPA_PLATFORM=offscreen plasma-mobile-envmanager --apply-settings
        exec dbus-launch --exit-with-session startplasma-wayland --xwayland
        ;;
    *)
        exec dbus-launch --exit-with-session startplasma-x11
        ;;
esac
