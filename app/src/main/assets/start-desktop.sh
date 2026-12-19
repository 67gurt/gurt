export DISPLAY=:0
export XDG_RUNTIME_DIR=/tmp/runtime-root
export XDG_SESSION_TYPE=x11
export KWIN_COMPOSE=O
export EGL_PLATFORM=x11
export GALLIUM_DRIVER=llvmpipe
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

screen_size() {
    xdpyinfo 2>/dev/null | sed -n 's/.*dimensions: *\([0-9]*\)x\([0-9]*\) .*/\1x\2/p'
}

if command -v xdpyinfo >/dev/null; then
    last=""
    stable=0
    for i in $(seq 1 40); do
        now=$(screen_size)
        right=1
        if [ -n "$now" ] && [ "$now" = "$last" ] && [ "$right" = 1 ]; then
            stable=$((stable + 1))
        else
            stable=0
        fi
        [ "$stable" -ge 3 ] && break
        last=$now
        sleep 1
    done
    echo "display ready: $now"
else
    sleep 8
fi

kwriteconfig6 --file kwinrc --group Compositing --key Backend OpenGL
kwriteconfig6 --file kwinrc --group Plugins --key wobblywindowsEnabled true
kwriteconfig6 --file kwinrc --group Plugins --key blurEnabled false

(
    sleep 35
    for p in /proc/[0-9]*; do
        case "$(tr '\0' ' ' < "$p/cmdline" 2>/dev/null)" in
            */kwin_x11*|kwin_x11*) exit 0 ;;
        esac
    done
    echo "kwin_x11 did not stay up with OpenGL, restarting without compositing"
    KWIN_COMPOSE=N kwin_x11 --replace &
    wait
) &

exec dbus-launch --exit-with-session startplasma-x11
