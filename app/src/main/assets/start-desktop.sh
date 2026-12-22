export DISPLAY=:0
export XDG_RUNTIME_DIR=/tmp/runtime-root
export XDG_SESSION_TYPE=x11
export QT_QUICK_BACKEND=software

gpu=0
if [ -f /opt/drivers/icd.json ]; then
    export VK_ICD_FILENAMES=/opt/drivers/icd.json
    [ -d /opt/drivers/lib ] && export LD_LIBRARY_PATH=/opt/drivers/lib
    if ! timeout 25 vulkaninfo --summary > /tmp/vulkan-test.log 2>&1 \
        && grep -q wl_fixes_interface /tmp/vulkan-test.log && [ ! -d /opt/drivers/lib ]; then
        echo "Driver needs a newer libwayland, fetching it"
        base=https://deb.debian.org/debian/pool/main/w/wayland/
        w=/tmp/wl; rm -rf $w; mkdir -p $w
        if aria2c -q -d $w -o idx.html $base; then
            deb=$(grep -o 'libwayland-client0_[0-9][^"]*_arm64\.deb' $w/idx.html | sort -uV | tail -1)
            echo "using $deb"
            if aria2c -q -d $w -o w.deb "$base$deb"; then
                dpkg-deb -x $w/w.deb $w/x
                mkdir -p /opt/drivers/lib
                cp -a $w/x/usr/lib/aarch64-linux-gnu/libwayland-client.so.0* /opt/drivers/lib/
                export LD_LIBRARY_PATH=/opt/drivers/lib
            fi
        fi
    fi
    if timeout 25 vulkaninfo --summary > /tmp/vulkan-test.log 2>&1; then
        gpu=1
    else
        echo "Vulkan test failed, the imported driver does not work here:"
        head -8 /tmp/vulkan-test.log; unset LD_LIBRARY_PATH
    fi
fi

if [ "$gpu" = 1 ]; then
    export MESA_LOADER_DRIVER_OVERRIDE=zink
    export ZINK_DESCRIPTORS=lazy
    export TU_DEBUG=sysmem
    export KWIN_COMPOSE=O2
    command -v glxinfo >/dev/null || apt-get install -y mesa-utils >/dev/null 2>&1
    echo "== glxinfo under zink =="
    LIBGL_DEBUG=verbose MESA_DEBUG=1 timeout 40 glxinfo -B 2>&1 | head -30
    echo "== eglinfo under zink =="
    EGL_LOG_LEVEL=debug MESA_DEBUG=1 timeout 40 eglinfo -p x11 2>&1 | grep -v drirc | head -25
else
    export LIBGL_ALWAYS_SOFTWARE=1
    export KWIN_COMPOSE=N
fi

if [ "$gpu" != 1 ] && command -v kwriteconfig6 >/dev/null; then
    kwriteconfig6 --file kwinrc --group Windows --key MoveMode Transparent
    kwriteconfig6 --file kwinrc --group Windows --key ResizeMode Transparent
    kwriteconfig6 --file kwinrc --group Compositing --key Enabled false
fi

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

kwin_alive() {
    for p in /proc/[0-9]*; do
        case "$(tr '\0' ' ' < "$p/cmdline" 2>/dev/null)" in
            */kwin_x11*|kwin_x11*) return 0 ;;
        esac
    done
    return 1
}

if [ "$gpu" = 1 ] && [ -e /root/.pd-kwin-gl ]; then
    (
        sleep 12
        n=0
        while [ $n -lt 40 ]; do
            if kwin_alive; then
                sleep 20
                echo "== kwin compositing status =="
                for q in qdbus6 qdbus-qt6 qdbus; do command -v $q >/dev/null && { $q org.kde.KWin /KWin supportInformation 2>&1 | grep -i -A6 "compositing\|OpenGL renderer\|^Driver" | head -40; break; }; done
                exit 0
            fi
            sleep 2
            n=$((n + 1))
            [ $n -ge 3 ] && break
        done
        echo "kwin_x11 did not stay up with the default setup"
        export QT_LOGGING_RULES="kwin_*=true;qt.qpa.gl=true;qt.qpa.xcb*=true;qt.glx=true;qt.opengl=true"
        for try in "glx O2" "egl O2" "egl O2ES"; do
            set -- $try
            echo "trying kwin on $1 with KWIN_COMPOSE=$2"
            KWIN_OPENGL_INTERFACE=$1 KWIN_COMPOSE=$2 kwin_x11 --replace > /tmp/kwin-try.log 2>&1 &
            k=$!
            sleep 8
            if kill -0 $k 2>/dev/null; then
                echo "kwin_x11 is running on $1 with KWIN_COMPOSE=$2"
                wait $k
                exit 0
            fi
            echo "failed:"
            grep -i "qt\.\|kwin_scene\|opengl\|context\|egl\|glx" /tmp/kwin-try.log | head -20
        done
        echo "falling back to xfwm4 with software compositing"
        command -v xfwm4 >/dev/null || apt-get install -y xfwm4 >/dev/null 2>&1
        LIBGL_ALWAYS_SOFTWARE=1 MESA_LOADER_DRIVER_OVERRIDE= xfwm4 --compositor=on --replace &
        wait
    ) &
fi

if [ ! -e /root/.pd-kwin-gl ]; then
    command -v xfwm4 >/dev/null || apt-get install -y xfwm4 >/dev/null 2>&1
    if command -v xfwm4 >/dev/null; then
        cat > /usr/local/bin/pd-wm <<'WM'
#!/bin/sh
exec xfwm4 --compositor=on --replace
WM
        chmod +x /usr/local/bin/pd-wm
        export KDEWM=/usr/local/bin/pd-wm
        echo "window manager: xfwm4 with software compositing"
    fi
fi

exec dbus-launch --exit-with-session startplasma-x11
