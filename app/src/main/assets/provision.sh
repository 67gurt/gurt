set -e
export DEBIAN_FRONTEND=noninteractive

apt-get update
apt-get install -y --no-install-recommends \
    ca-certificates \
    plasma-desktop kwin-x11 plasma-workspace breeze \
    dbus-x11 xdg-utils xkb-data x11-xkb-utils \
    konsole dolphin firefox-esr \
    mesa-vulkan-drivers libgl1-mesa-dri vulkan-tools \
    fonts-noto-core

apt-get clean
touch /root/.provisioned
