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
    gnome)
        mkdir -p /run/dbus
        rm -f /run/dbus/pid
        dbus-daemon --system --fork 2>/dev/null
        export EGL_PLATFORM=x11
        export MUTTER_DEBUG_FORCE_EGL_STREAM=0
        export GNOME_SHELL_SLOWDOWN_FACTOR=1
        export XDG_CURRENT_DESKTOP=GNOME
        export GNOME_SHELL_SESSION_MODE=ubuntu
        exec dbus-launch --exit-with-session gnome-session
        ;;
    *)
        exec dbus-launch --exit-with-session startplasma-x11
        ;;
esac
