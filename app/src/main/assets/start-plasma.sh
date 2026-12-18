export DISPLAY=:0
export XDG_RUNTIME_DIR=/tmp/runtime-root
export XDG_SESSION_TYPE=x11
export KWIN_COMPOSE=Q
[ -f /opt/drivers/icd.json ] && export VK_ICD_FILENAMES=/opt/drivers/icd.json
export QT_QUICK_BACKEND=software

mkdir -p "$XDG_RUNTIME_DIR"
chmod 700 "$XDG_RUNTIME_DIR"

exec dbus-launch --exit-with-session startplasma-x11
