#!/bin/bash
# 在 Ubuntu 容器内执行：换国内源 + 安装完整工具链（adb/fastboot/python/桌面/VNC/xdotool）
export DEBIAN_FRONTEND=noninteractive

ARCH=$(dpkg --print-architecture 2>/dev/null)
if [ "$ARCH" = "arm64" ] || [ "$ARCH" = "aarch64" ]; then SUF=ubuntu-ports; else SUF=ubuntu; fi

# 统一 Components，确保 universe 可用
if [ -f /etc/apt/sources.list.d/ubuntu.sources ]; then
  sed -i -E 's#^Components:.*#Components: main restricted universe multiverse#' /etc/apt/sources.list.d/ubuntu.sources
fi

OK=0
for M in http://mirrors.ustc.edu.cn http://mirrors.tuna.tsinghua.edu.cn http://mirrors.aliyun.com http://ports.ubuntu.com http://archive.ubuntu.com; do
  if [ "$SUF" = "ubuntu-ports" ] && [ "$M" = "http://archive.ubuntu.com" ]; then continue; fi
  if [ "$SUF" = "ubuntu" ] && [ "$M" = "http://ports.ubuntu.com" ]; then continue; fi
  URL="$M/$SUF"
  echo "尝试源: $URL"
  if [ -f /etc/apt/sources.list.d/ubuntu.sources ]; then
    sed -i -E "s#^URIs:.*#URIs: $URL/#" /etc/apt/sources.list.d/ubuntu.sources
  else
    printf 'deb %s/ noble main restricted universe multiverse\n' "$URL" > /etc/apt/sources.list.d/extra.list
  fi
  if apt-get -o Acquire::Retries=1 -o Acquire::http::Timeout=15 -o Acquire::https::Timeout=15 update -qq 2>/tmp/apt_err.log; then
    echo "MIRROR_OK=$URL"
    OK=1
    break
  fi
done
if [ "$OK" != "1" ]; then echo "APT_UPDATE_FAILED"; tail -5 /tmp/apt_err.log; exit 4; fi

apt-get install -y --no-install-recommends \
  ca-certificates curl wget xz-utils unzip zip nano vim-tiny less file \
  git python3 python3-pip openssh-client net-tools iproute2 iputils-ping dnsutils procps lsof tcpdump \
  adb fastboot android-sdk-libsparse-utils \
  xvfb x11vnc openbox xterm xdotool x11-utils fonts-wqy-zenhei dbus-x11 \
  || { echo "APT_INSTALL_FAILED"; exit 5; }

echo "TOOLS_DONE"
which adb fastboot python3 x11vnc Xvfb xdotool openbox
