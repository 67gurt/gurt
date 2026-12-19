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
        export QT_QPA_PLATFORMTHEME=KDE
        export QT_QUICK_CONTROLS_STYLE=org.kde.breeze
        export QT_QUICK_CONTROLS_MOBILE=true
        export QT_ENABLE_GLYPH_CACHE_WORKAROUND=1
        export PLASMA_PLATFORM=phone:handset
        export PLASMA_DEFAULT_SHELL=org.kde.plasma.mobileshell
        export XDG_CONFIG_DIRS="$HOME/.config/plasma-mobile:/etc/xdg"
        export KWIN_COMPOSE=Q
        sleep 2
        size=$(xdpyinfo 2>/dev/null | sed -n 's/.*dimensions: *\([0-9]*\)x\([0-9]*\) .*/\1 \2/p')
        env -u QT_QPA_PLATFORM timeout 6 /usr/bin/kwin_wayland.real --x11-display "$DISPLAY" --width "${size% *}" --height "${size#* }" --socket wayland-test >/tmp/kwin-test.log 2>&1
        code=$?
        QT_QPA_PLATFORM=offscreen plasma-mobile-envmanager --apply-settings
        if [ "$code" = 124 ]; then
            echo "kwin_wayland works, starting Wayland session"
            export QT_QPA_PLATFORM=wayland
            unset XDG_SESSION_TYPE
            exec dbus-launch --exit-with-session startplasma-wayland --xwayland
        fi
        echo "kwin_wayland failed (exit $code), starting the mobile shell on X11"
        head -5 /tmp/kwin-test.log
        K=/usr/bin/kwin_wayland.real
        W="--width ${size% *} --height ${size#* }"
        try() {
            label=$1; shift
            echo "== kwin variant: $label =="
            timeout 6 "$@" 2>&1 | grep -v "^$" | head -4 | cut -c1-200
            echo "exit ${PIPESTATUS:-?}"
        }
        try "explicit platform" env QT_QPA_PLATFORM=wayland-org.kde.kwin.qpa $K --x11-display "$DISPLAY" $W --socket w1
        try "virtual backend" env -u QT_QPA_PLATFORM $K --virtual --socket w2
        try "clean environment" env -i PATH="$PATH" HOME=/root XDG_RUNTIME_DIR="$XDG_RUNTIME_DIR" DISPLAY="$DISPLAY" $K --x11-display "$DISPLAY" $W --socket w3
        try "bind now" env -u QT_QPA_PLATFORM LD_BIND_NOW=1 $K --x11-display "$DISPLAY" $W --socket w4
        try "no software flags" env -u QT_QPA_PLATFORM -u LIBGL_ALWAYS_SOFTWARE -u QT_QUICK_BACKEND -u KWIN_COMPOSE $K --x11-display "$DISPLAY" $W --socket w5
        try "plugin path" env -u QT_QPA_PLATFORM QT_QPA_PLATFORM_PLUGIN_PATH=/usr/lib/aarch64-linux-gnu/qt6/plugins/platforms $K --x11-display "$DISPLAY" $W --socket w6
        echo "== kwin variants done =="
        exec dbus-launch --exit-with-session startplasma-x11
        ;;
    *)
        exec dbus-launch --exit-with-session startplasma-x11
        ;;
esac
