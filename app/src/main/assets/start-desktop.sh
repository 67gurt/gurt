export DISPLAY=:0
export XDG_RUNTIME_DIR=/tmp/runtime-root
export XDG_SESSION_TYPE=x11
export KWIN_COMPOSE=N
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

(
    sleep 40
    echo "== kwin opengl test 1 =="
    KWIN_COMPOSE=O EGL_PLATFORM=x11 QT_LOGGING_RULES="kwin_*.debug=true;kwin_*.info=true" EGL_LOG_LEVEL=debug LIBGL_DEBUG=verbose timeout 15 kwin_x11 --replace 2>&1 | grep -v "^$" | head -60 | cut -c1-240
    echo "== kwin opengl test 2 =="
    KWIN_COMPOSE=O EGL_PLATFORM=x11 GALLIUM_DRIVER=llvmpipe MESA_LOADER_DRIVER_OVERRIDE=swrast QT_LOGGING_RULES="kwin_*.debug=true;kwin_*.info=true" EGL_LOG_LEVEL=debug timeout 15 kwin_x11 --replace 2>&1 | grep -v "^$" | head -40 | cut -c1-240
    echo "== kwin opengl tests done =="
    KWIN_COMPOSE=N kwin_x11 --replace &
    wait
) &

exec dbus-launch --exit-with-session startplasma-x11
